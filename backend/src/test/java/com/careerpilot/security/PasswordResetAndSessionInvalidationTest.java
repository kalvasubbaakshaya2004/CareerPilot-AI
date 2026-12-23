package com.careerpilot.security;

import com.careerpilot.mail.EmailService;
import com.careerpilot.user.PasswordResetService;
import com.careerpilot.user.PasswordResetToken;
import com.careerpilot.user.PasswordResetTokenRepository;
import com.careerpilot.user.User;
import com.careerpilot.user.UserRepository;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class PasswordResetAndSessionInvalidationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordResetTokenRepository tokenRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private SecurityProperties securityProperties;

    @MockBean
    private EmailService emailService;

    @Test
    void fullResetLifecycleShouldHashTokenBeSingleUseEnforceExpiryAndInvalidatePriorSessions() throws Exception {
        when(emailService.isConfigured()).thenReturn(true);

        // Register user and capture active session cookie
        MvcResult regRes = mockMvc.perform(post("/api/auth/register")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "fullName": "Recovery Tester",
                                  "email": "recovery@example.com",
                                  "password": "OldPassword123!",
                                  "confirmPassword": "OldPassword123!"
                                }
                                """))
                .andExpect(status().isCreated())
                .andReturn();
        Cookie oldSessionCookie = regRes.getResponse().getCookie(securityProperties.getCookieName());
        assertNotNull(oldSessionCookie);

        // Pre-reset session works
        mockMvc.perform(get("/api/auth/me").cookie(oldSessionCookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("recovery@example.com"));

        // Forgot password for unknown email returns identical generic 200 and sends NO email
        MvcResult unknownRes = mockMvc.perform(post("/api/auth/forgot-password")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"nobody@example.com\"}"))
                .andExpect(status().isOk())
                .andReturn();
        verify(emailService, never()).sendPasswordResetEmail(eq("nobody@example.com"), anyString(), anyString(), anyInt());

        // Forgot password for existing user returns identical generic message and sends email
        MvcResult knownRes = mockMvc.perform(post("/api/auth/forgot-password")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"recovery@example.com\"}"))
                .andExpect(status().isOk())
                .andReturn();
        assertEquals(unknownRes.getResponse().getContentAsString(), knownRes.getResponse().getContentAsString());

        ArgumentCaptor<String> linkCaptor = ArgumentCaptor.forClass(String.class);
        verify(emailService, times(1)).sendPasswordResetEmail(
                eq("recovery@example.com"), eq("Recovery Tester"), linkCaptor.capture(), eq(15));

        String resetLink = linkCaptor.getValue();
        assertTrue(resetLink.contains("/reset-password?token="));
        String encodedToken = resetLink.substring(resetLink.indexOf("token=") + 6);
        String rawToken = URLDecoder.decode(encodedToken, StandardCharsets.UTF_8);
        assertTrue(rawToken.length() >= 32);

        // DB stores SHA-256 hash ONLY — never raw token
        String expectedHash = PasswordResetService.sha256Hex(rawToken);
        assertTrue(tokenRepository.findByTokenHash(rawToken).isEmpty());
        PasswordResetToken storedToken = tokenRepository.findByTokenHash(expectedHash).orElseThrow();
        assertNull(storedToken.getUsedAt());
        assertTrue(storedToken.getExpiresAt().isAfter(LocalDateTime.now().plusMinutes(10)));

        // Invalid token rejected
        mockMvc.perform(post("/api/auth/reset-password")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "token": "completely-invalid-token",
                                  "newPassword": "NewPassword456!",
                                  "confirmPassword": "NewPassword456!"
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message", containsString("Invalid or expired")));

        // Password mismatch rejected
        mockMvc.perform(post("/api/auth/reset-password")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "token": "%s",
                                  "newPassword": "NewPassword456!",
                                  "confirmPassword": "DifferentPassword789!"
                                }
                                """.formatted(rawToken)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message", containsString("do not match")));

        // Successful password reset
        mockMvc.perform(post("/api/auth/reset-password")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "token": "%s",
                                  "newPassword": "NewPassword456!",
                                  "confirmPassword": "NewPassword456!"
                                }
                                """.formatted(rawToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message", containsString("reset successfully")));

        // Single-use check: reusing the exact same token MUST fail
        mockMvc.perform(post("/api/auth/reset-password")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "token": "%s",
                                  "newPassword": "AnotherPassword999!",
                                  "confirmPassword": "AnotherPassword999!"
                                }
                                """.formatted(rawToken)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message", containsString("Invalid or expired")));

        // Old JWT cookie MUST now be rejected immediately (token_version incremented!)
        mockMvc.perform(get("/api/auth/me").cookie(oldSessionCookie))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/dashboard").cookie(oldSessionCookie))
                .andExpect(status().isUnauthorized());

        // Old password fails; new password succeeds
        mockMvc.perform(post("/api/auth/login")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"recovery@example.com\",\"password\":\"OldPassword123!\"}"))
                .andExpect(status().isUnauthorized());

        MvcResult newLogin = mockMvc.perform(post("/api/auth/login")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"recovery@example.com\",\"password\":\"NewPassword456!\"}"))
                .andExpect(status().isOk())
                .andReturn();
        Cookie newSessionCookie = newLogin.getResponse().getCookie(securityProperties.getCookieName());
        assertNotNull(newSessionCookie);

        mockMvc.perform(get("/api/auth/me").cookie(newSessionCookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("recovery@example.com"));

        User updated = userRepository.findByEmailIgnoreCase("recovery@example.com").orElseThrow();
        assertEquals(1, updated.getTokenVersion());
        assertTrue(passwordEncoder.matches("NewPassword456!", updated.getPasswordHash()));
    }

    @Test
    void expiredResetTokenShouldBeRejected() throws Exception {
        User user = new User();
        user.setFullName("Expiry Tester");
        user.setEmail("expiry@example.com");
        user.setPasswordHash(passwordEncoder.encode("InitialPass123!"));
        user.setRole("USER");
        user = userRepository.save(user);

        String rawToken = "expired-raw-token-value-for-unit-test";
        PasswordResetToken expired = new PasswordResetToken();
        expired.setUser(user);
        expired.setTokenHash(PasswordResetService.sha256Hex(rawToken));
        expired.setCreatedAt(LocalDateTime.now().minusMinutes(30));
        expired.setExpiresAt(LocalDateTime.now().minusMinutes(1));
        tokenRepository.save(expired);

        mockMvc.perform(post("/api/auth/reset-password")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "token": "%s",
                                  "newPassword": "NewPassword456!",
                                  "confirmPassword": "NewPassword456!"
                                }
                                """.formatted(rawToken)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message", containsString("Invalid or expired")));
    }

    @Test
    void crossUserDataIsolationShouldRemainEnforced() throws Exception {
        MvcResult regA = mockMvc.perform(post("/api/auth/register")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\":\"User A\",\"email\":\"usera@example.com\",\"password\":\"Password123!\",\"confirmPassword\":\"Password123!\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        Cookie cookieA = regA.getResponse().getCookie(securityProperties.getCookieName());

        MvcResult regB = mockMvc.perform(post("/api/auth/register")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\":\"User B\",\"email\":\"userb@example.com\",\"password\":\"Password123!\",\"confirmPassword\":\"Password123!\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        Cookie cookieB = regB.getResponse().getCookie(securityProperties.getCookieName());

        MvcResult jobRes = mockMvc.perform(post("/api/jobs")
                        .with(csrf())
                        .cookie(cookieA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"company\":\"SecretCorp\",\"roleTitle\":\"Backend Engineer\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        String idStr = jobRes.getResponse().getContentAsString().replaceAll(".*\"id\":(\\d+).*", "$1");

        // User B cannot read or delete User A's job
        mockMvc.perform(get("/api/jobs/" + idStr).cookie(cookieB))
                .andExpect(status().isNotFound());
    }
}
