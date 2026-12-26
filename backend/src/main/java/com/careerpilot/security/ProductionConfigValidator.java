package com.careerpilot.security;

import com.careerpilot.mail.EmailProperties;
import jakarta.annotation.PostConstruct;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Fails application startup safely when running under the "prod" profile if mandatory security
 * settings or secrets are missing, placeholder-valued, or insecurely configured.
 * Error messages never include secret values.
 */
@Component
@Profile("prod")
public class ProductionConfigValidator {

    private final SecurityProperties securityProperties;
    private final EmailProperties emailProperties;
    private final String dbPassword;
    private final String mailHost;
    private final String mailUsername;
    private final String mailPassword;

    public ProductionConfigValidator(
            SecurityProperties securityProperties,
            EmailProperties emailProperties,
            @Value("${spring.datasource.password:}") String dbPassword,
            @Value("${spring.mail.host:}") String mailHost,
            @Value("${spring.mail.username:}") String mailUsername,
            @Value("${spring.mail.password:}") String mailPassword) {
        this.securityProperties = securityProperties;
        this.emailProperties = emailProperties;
        this.dbPassword = dbPassword;
        this.mailHost = mailHost;
        this.mailUsername = mailUsername;
        this.mailPassword = mailPassword;
    }

    @PostConstruct
    public void validate() {
        List<String> problems = new ArrayList<>();

        if (!StringUtils.hasText(dbPassword)) {
            problems.add("DB_PASSWORD must be set in production.");
        }

        String secret = securityProperties.getJwtSecret();
        if (!StringUtils.hasText(secret)) {
            problems.add("JWT_SECRET must be set in production.");
        } else {
            byte[] bytes = secret.trim().getBytes(StandardCharsets.UTF_8);
            String lower = secret.trim().toLowerCase(Locale.ROOT);
            if (bytes.length < 32) {
                problems.add("JWT_SECRET must be at least 32 UTF-8 bytes in production.");
            }
            if (lower.contains("replace_with") || lower.contains("changeme") || lower.startsWith("test-jwt-")) {
                problems.add("JWT_SECRET appears to be a placeholder value; generate a cryptographically random secret.");
            }
        }

        if (!securityProperties.isCookieSecure()) {
            problems.add("JWT_COOKIE_SECURE must be true in production (HTTPS required).");
        }

        String sameSite = securityProperties.getCookieSameSite();
        if (!StringUtils.hasText(sameSite) || (!"Lax".equalsIgnoreCase(sameSite) && !"Strict".equalsIgnoreCase(sameSite) && !"None".equalsIgnoreCase(sameSite))) {
            problems.add("JWT_COOKIE_SAME_SITE must be one of Lax, Strict, or None.");
        }

        List<String> origins = securityProperties.getAllowedOrigins();
        if (origins == null || origins.isEmpty()) {
            problems.add("CORS_ALLOWED_ORIGINS must define at least one explicit HTTPS origin in production.");
        } else {
            for (String origin : origins) {
                String trimmed = origin == null ? "" : origin.trim();
                if (trimmed.isEmpty() || trimmed.contains("*")) {
                    problems.add("CORS_ALLOWED_ORIGINS must not contain empty or wildcard (*) origins in production.");
                    break;
                }
                if (!trimmed.toLowerCase(Locale.ROOT).startsWith("https://")) {
                    problems.add("CORS_ALLOWED_ORIGINS must use https:// origins in production.");
                    break;
                }
            }
        }

        String frontendUrl = securityProperties.getFrontendBaseUrl();
        if (!StringUtils.hasText(frontendUrl) || !frontendUrl.trim().toLowerCase(Locale.ROOT).startsWith("https://")) {
            problems.add("FRONTEND_BASE_URL must be configured as an https:// URL in production.");
        }

        if (emailProperties.isEnabled()) {
            String provider = emailProperties.getProvider() == null
                    ? "smtp"
                    : emailProperties.getProvider().trim().toLowerCase(Locale.ROOT);
            if ("resend".equals(provider)) {
                if (!StringUtils.hasText(emailProperties.getResendApiKey())) {
                    problems.add("RESEND_API_KEY must be set when MAIL_ENABLED=true and MAIL_PROVIDER=resend.");
                }
                if (!StringUtils.hasText(emailProperties.getFromAddress())) {
                    problems.add("MAIL_FROM_ADDRESS must be set when MAIL_ENABLED=true and MAIL_PROVIDER=resend.");
                }
            } else if ("smtp".equals(provider)) {
                if (!StringUtils.hasText(mailHost)) {
                    problems.add("SPRING_MAIL_HOST must be set when MAIL_ENABLED=true and MAIL_PROVIDER=smtp.");
                }
                if (!StringUtils.hasText(mailUsername)) {
                    problems.add("SPRING_MAIL_USERNAME must be set when MAIL_ENABLED=true and MAIL_PROVIDER=smtp.");
                }
                if (!StringUtils.hasText(mailPassword)) {
                    problems.add("SPRING_MAIL_PASSWORD must be set when MAIL_ENABLED=true and MAIL_PROVIDER=smtp.");
                }
            } else {
                problems.add("MAIL_PROVIDER must be either 'smtp' or 'resend'.");
            }
        }

        if (!problems.isEmpty()) {
            throw new IllegalStateException(
                    "Invalid production configuration:\n - " + String.join("\n - ", problems)
            );
        }
    }
}
