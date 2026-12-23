package com.careerpilot.security;

import com.careerpilot.mail.EmailProperties;
import com.careerpilot.resume.ResumeTextExtractor;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ProductionConfigAndUploadSecurityTest {

    @Test
    void productionValidatorShouldRejectMissingSecretsAndInsecureDefaultsWithoutLeakingValues() {
        SecurityProperties sec = new SecurityProperties();
        sec.setJwtSecret("replace_with_a_random_64_character_secret_key_for_hs256_signing");
        sec.setCookieSecure(false);
        sec.setAllowedOrigins(List.of("*"));
        sec.setFrontendBaseUrl("http://localhost:5173");

        EmailProperties mail = new EmailProperties();
        mail.setEnabled(true);

        ProductionConfigValidator validator = new ProductionConfigValidator(
                sec, mail, "", "", "", "super-secret-mail-pass"
        );

        IllegalStateException ex = assertThrows(IllegalStateException.class, validator::validate);
        String msg = ex.getMessage();
        assertTrue(msg.contains("DB_PASSWORD"));
        assertTrue(msg.contains("JWT_SECRET"));
        assertTrue(msg.contains("JWT_COOKIE_SECURE"));
        assertTrue(msg.contains("CORS_ALLOWED_ORIGINS"));
        assertTrue(msg.contains("FRONTEND_BASE_URL"));
        assertTrue(msg.contains("SPRING_MAIL_HOST"));
        assertFalse(msg.contains("super-secret-mail-pass"));
        assertFalse(msg.contains("replace_with_a_random"));
    }

    @Test
    void productionValidatorShouldAcceptValidHttpsConfig() {
        SecurityProperties sec = new SecurityProperties();
        sec.setJwtSecret("a9f4c2e1b8d073654298a1c3e5f7b9d1c2e4f6a8b0d2c4e6f8a0b2c4d6e8f0a2");
        sec.setCookieSecure(true);
        sec.setCookieSameSite("Lax");
        sec.setAllowedOrigins(List.of("https://app.careerpilot.example"));
        sec.setFrontendBaseUrl("https://app.careerpilot.example");

        EmailProperties mail = new EmailProperties();
        mail.setEnabled(true);

        ProductionConfigValidator validator = new ProductionConfigValidator(
                sec, mail, "strong-db-password", "smtp.gmail.com", "sender@example.com", "app-password"
        );
        assertDoesNotThrow(validator::validate);
    }

    @Test
    void resumeExtractorShouldRejectSpoofedBinaryFilesAndPathTraversal() {
        ResumeTextExtractor extractor = new ResumeTextExtractor();

        MockMultipartFile spoofedPdf = new MockMultipartFile(
                "file", "fake.pdf", "application/pdf", "not actually a pdf file at all".getBytes(StandardCharsets.UTF_8)
        );
        assertThrows(IllegalArgumentException.class, () -> extractor.extractText(spoofedPdf));

        MockMultipartFile spoofedDocx = new MockMultipartFile(
                "file", "fake.docx", "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                "plain text pretending to be docx".getBytes(StandardCharsets.UTF_8)
        );
        assertThrows(IllegalArgumentException.class, () -> extractor.extractText(spoofedDocx));

        MockMultipartFile nullByteTxt = new MockMultipartFile(
                "file", "binary.txt", "text/plain", new byte[]{0x41, 0x00, 0x42, 0x43}
        );
        assertThrows(IllegalArgumentException.class, () -> extractor.extractText(nullByteTxt));

        MockMultipartFile traversal = new MockMultipartFile(
                "file", "../escape.txt", "text/plain", "B.Tech ECE 2026 Java Spring Boot MySQL developer resume content.".getBytes(StandardCharsets.UTF_8)
        );
        assertThrows(IllegalArgumentException.class, () -> extractor.extractText(traversal));

        MockMultipartFile validTxt = new MockMultipartFile(
                "file", "resume.txt", "text/plain", "B.Tech ECE 2026 Java Spring Boot MySQL developer resume content.".getBytes(StandardCharsets.UTF_8)
        );
        assertTrue(extractor.extractText(validTxt).contains("Spring Boot"));
    }
}
