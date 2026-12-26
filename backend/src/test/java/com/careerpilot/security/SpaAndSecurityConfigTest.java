package com.careerpilot.security;

import com.careerpilot.mail.EmailProperties;
import com.careerpilot.mail.ResendEmailService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class SpaAndSecurityConfigTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void apiAndActuatorKeepStrictDefaultSrcNoneCsp() throws Exception {
        mockMvc.perform(get("/api/auth/recovery-status"))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Security-Policy", "default-src 'none'; frame-ancestors 'none'"));

        mockMvc.perform(get("/actuator/health"))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Security-Policy", "default-src 'none'; frame-ancestors 'none'"));
    }

    @Test
    void nonApiRoutesApplySpaCompatibleCspAndMissingAssetsReturn404() throws Exception {
        mockMvc.perform(get("/login"))
                .andExpect(header().string("Content-Security-Policy", containsString("default-src 'self'")))
                .andExpect(header().string("Content-Security-Policy", containsString("script-src 'self'")))
                .andExpect(header().string("Content-Security-Policy", containsString("frame-ancestors 'none'")));

        mockMvc.perform(get("/assets/definitely-missing-chunk.js"))
                .andExpect(status().isNotFound());
    }

    @Test
    void reservedApiUnknownPathIsNotRewrittenToSpaHtml() throws Exception {
        mockMvc.perform(get("/api/does-not-exist"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string("Content-Type", containsString("application/json")));
    }

    @Test
    void productionValidatorSupportsResendHttpsProviderWithoutLeakingKeys() {
        SecurityProperties sec = new SecurityProperties();
        sec.setJwtSecret("a9f4c2e1b8d073654298a1c3e5f7b9d1c2e4f6a8b0d2c4e6f8a0b2c4d6e8f0a2");
        sec.setCookieSecure(true);
        sec.setCookieSameSite("Lax");
        sec.setAllowedOrigins(List.of("https://careerpilot.onrender.com"));
        sec.setFrontendBaseUrl("https://careerpilot.onrender.com");

        EmailProperties mail = new EmailProperties();
        mail.setEnabled(true);
        mail.setProvider("resend");
        mail.setFromAddress("noreply@careerpilot.example");
        mail.setResendApiKey("re_secret_value_should_not_leak");

        ProductionConfigValidator valid = new ProductionConfigValidator(sec, mail, "db-pass", "", "", "");
        assertDoesNotThrow(valid::validate);
        assertTrue(new ResendEmailService(mail).isConfigured());

        mail.setResendApiKey("");
        ProductionConfigValidator invalid = new ProductionConfigValidator(sec, mail, "db-pass", "", "", "");
        IllegalStateException ex = assertThrows(IllegalStateException.class, invalid::validate);
        assertTrue(ex.getMessage().contains("RESEND_API_KEY"));
        assertFalse(ex.getMessage().contains("re_secret_value"));
    }
}
