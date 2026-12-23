package com.careerpilot.security;

import com.careerpilot.user.User;
import com.careerpilot.user.UserRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.util.Date;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class AuthAndSecurityIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private SecurityProperties securityProperties;

    @Test
    void registerLoginMeProfileAndLogoutFlowShouldSucceedWithBCryptAndHttpOnlyCookie() throws Exception {
        String registerPayload = """
                {
                  "fullName": "Ananya Sharma",
                  "email": "Ananya@Example.com",
                  "password": "StrongPass123!",
                  "confirmPassword": "StrongPass123!"
                }
                """;

        MvcResult regResult = mockMvc.perform(post("/api/auth/register")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(registerPayload))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.user.fullName").value("Ananya Sharma"))
                .andExpect(jsonPath("$.user.email").value("ananya@example.com"))
                .andExpect(jsonPath("$.user.onboardingCompleted").value(false))
                .andReturn();

        String setCookie = regResult.getResponse().getHeader(HttpHeaders.SET_COOKIE);
        assertNotNull(setCookie);
        assertTrue(setCookie.contains("HttpOnly"));
        assertTrue(setCookie.contains(securityProperties.getCookieName() + "="));

        // Verify BCrypt password hashing in database
        User stored = userRepository.findByEmailIgnoreCase("ananya@example.com").orElseThrow();
        assertNotEquals("StrongPass123!", stored.getPasswordHash());
        assertTrue(passwordEncoder.matches("StrongPass123!", stored.getPasswordHash()));

        // Duplicate email must be rejected with 409 Conflict
        mockMvc.perform(post("/api/auth/register")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(registerPayload))
                .andExpect(status().isConflict());

        // Login with valid credentials
        MvcResult loginResult = mockMvc.perform(post("/api/auth/login")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"ananya@example.com\",\"password\":\"StrongPass123!\",\"rememberMe\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.user.email").value("ananya@example.com"))
                .andReturn();

        Cookie sessionCookie = loginResult.getResponse().getCookie(securityProperties.getCookieName());
        assertNotNull(sessionCookie);

        // /api/auth/me works with HttpOnly cookie
        mockMvc.perform(get("/api/auth/me").cookie(sessionCookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("ananya@example.com"))
                .andExpect(jsonPath("$.onboardingCompleted").value(false));

        // Update profile & complete onboarding
        mockMvc.perform(put("/api/profile")
                        .with(csrf())
                        .cookie(sessionCookie)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "headline": "Backend Java Engineer",
                                  "location": "Bengaluru",
                                  "educationLevel": "B.Tech Computer Science",
                                  "institution": "NIT",
                                  "graduationYear": 2025,
                                  "skills": ["Java", "Spring Boot", "MySQL"],
                                  "experienceLevel": "Fresher / 0-1 yrs",
                                  "targetRoles": ["Backend Engineer", "Java Developer"],
                                  "careerGoals": "Land a backend engineering role",
                                  "weeklyStudyHours": 14,
                                  "onboardingCompleted": true
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.onboardingCompleted").value(true))
                .andExpect(jsonPath("$.skills[0]").value("Java"))
                .andExpect(jsonPath("$.targetRoles[0]").value("Backend Engineer"));

        // Logout clears cookie
        MvcResult logoutRes = mockMvc.perform(post("/api/auth/logout").with(csrf()).cookie(sessionCookie))
                .andExpect(status().isOk())
                .andReturn();
        String logoutCookie = logoutRes.getResponse().getHeader(HttpHeaders.SET_COOKIE);
        assertNotNull(logoutCookie);
        assertTrue(logoutCookie.contains("Max-Age=0"));
    }

    @Test
    void shouldRejectInvalidLoginAndUnauthorizedOrBadJwtRequests() throws Exception {
        mockMvc.perform(post("/api/auth/register")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "fullName": "Test User",
                                  "email": "testuser@example.com",
                                  "password": "Password123!",
                                  "confirmPassword": "Password123!"
                                }
                                """))
                .andExpect(status().isCreated());

        // Invalid password -> 401
        mockMvc.perform(post("/api/auth/login")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"testuser@example.com\",\"password\":\"WrongPass!\"}"))
                .andExpect(status().isUnauthorized());

        // Unauthenticated requests to protected endpoints -> 401
        for (String endpoint : new String[]{
                "/api/auth/me",
                "/api/profile",
                "/api/dashboard",
                "/api/jobs",
                "/api/resumes",
                "/api/interviews/sessions",
                "/api/skills",
                "/api/planner/tasks"
        }) {
            mockMvc.perform(get(endpoint)).andExpect(status().isUnauthorized());
        }

        // Invalid JWT cookie -> 401
        mockMvc.perform(get("/api/dashboard")
                        .cookie(new Cookie(securityProperties.getCookieName(), "invalid.jwt.token")))
                .andExpect(status().isUnauthorized());

        // Expired JWT -> 401
        String expiredJwt = Jwts.builder()
                .subject("testuser@example.com")
                .issuedAt(new Date(System.currentTimeMillis() - 120_000))
                .expiration(new Date(System.currentTimeMillis() - 60_000))
                .signWith(Keys.hmacShaKeyFor(securityProperties.getJwtSecret().getBytes(StandardCharsets.UTF_8)))
                .compact();

        mockMvc.perform(get("/api/dashboard")
                        .cookie(new Cookie(securityProperties.getCookieName(), expiredJwt)))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void cookieRequestsWithoutCsrfTokenShouldBeRejectedOnMutatingRoutes() throws Exception {
        MvcResult reg = mockMvc.perform(post("/api/auth/register")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "fullName": "CSRF User",
                                  "email": "csrf@example.com",
                                  "password": "Password123!",
                                  "confirmPassword": "Password123!"
                                }
                                """))
                .andExpect(status().isCreated())
                .andReturn();

        Cookie sessionCookie = reg.getResponse().getCookie(securityProperties.getCookieName());
        assertNotNull(sessionCookie);

        // Missing CSRF token on cookie-authenticated POST -> 403 Forbidden
        mockMvc.perform(post("/api/jobs")
                        .cookie(sessionCookie)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"company\":\"Acme\",\"roleTitle\":\"SWE\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void statelessJwtMutationsShouldNotClearXsrfCookieAndStillEnforceCsrf() throws Exception {
        MvcResult csrfRes = mockMvc.perform(get("/api/auth/csrf"))
                .andExpect(status().isOk())
                .andReturn();
        Cookie xsrfCookie = csrfRes.getResponse().getCookie("XSRF-TOKEN");
        assertNotNull(xsrfCookie);
        assertFalse(xsrfCookie.getValue().isBlank());

        MvcResult reg = mockMvc.perform(post("/api/auth/register")
                        .cookie(xsrfCookie)
                        .header("X-XSRF-TOKEN", xsrfCookie.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "fullName": "Stateless CSRF User",
                                  "email": "stateless-csrf@example.com",
                                  "password": "Password123!",
                                  "confirmPassword": "Password123!"
                                }
                                """))
                .andExpect(status().isCreated())
                .andReturn();
        Cookie sessionCookie = reg.getResponse().getCookie(securityProperties.getCookieName());
        assertNotNull(sessionCookie);

        // First authenticated mutation must NOT wipe XSRF-TOKEN cookie
        MvcResult profRes = mockMvc.perform(put("/api/profile")
                        .cookie(sessionCookie, xsrfCookie)
                        .header("X-XSRF-TOKEN", xsrfCookie.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"headline\":\"Java Dev\",\"onboardingCompleted\":true}"))
                .andExpect(status().isOk())
                .andReturn();
        Cookie maybeCleared = profRes.getResponse().getCookie("XSRF-TOKEN");
        assertTrue(maybeCleared == null || !maybeCleared.getValue().isBlank(),
                "Stateless JWT mutation must not emit an empty XSRF-TOKEN cookie");

        // Second consecutive mutation using the same XSRF-TOKEN must succeed (no 403 race)
        mockMvc.perform(post("/api/resumes")
                        .cookie(sessionCookie, xsrfCookie)
                        .header("X-XSRF-TOKEN", xsrfCookie.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"CSRF Safe CV\",\"text\":\"B.Tech ECE 2026 Java Spring Boot MySQL developer resume content.\"}"))
                .andExpect(status().isCreated());

        // Missing header must still be rejected with 403 Forbidden
        mockMvc.perform(post("/api/resumes")
                        .cookie(sessionCookie, xsrfCookie)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Blocked CV\",\"text\":\"B.Tech ECE 2026 Java Spring Boot MySQL developer resume content.\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void forgotPasswordShouldReturnGenericResponseAndExposeSafeRecoveryStatus() throws Exception {
        mockMvc.perform(get("/api/auth/recovery-status"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.emailDeliveryConfigured").value(false))
                .andExpect(jsonPath("$.tokenExpirationMinutes").value(15));

        mockMvc.perform(post("/api/auth/forgot-password")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"user@example.com\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message", containsString("If an account exists")));
    }

    @Test
    void apiResponsesShouldIncludeBaselineSecurityHeaders() throws Exception {
        mockMvc.perform(get("/api/auth/csrf"))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(header().string("X-Frame-Options", "DENY"))
                .andExpect(header().string("Referrer-Policy", "strict-origin-when-cross-origin"))
                .andExpect(header().string("Permissions-Policy", containsString("camera=()")))
                .andExpect(header().string("Content-Security-Policy", containsString("default-src 'none'")));
    }
}
