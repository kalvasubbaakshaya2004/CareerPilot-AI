package com.careerpilot.mail;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;
import org.springframework.web.util.HtmlUtils;

import java.util.List;
import java.util.Map;

/**
 * HTTPS-based email delivery adapter (Resend REST API, port 443) for cloud hosts such as Render Free
 * that block outbound SMTP ports (25, 465, 587). Preserves SmtpEmailService for local Gmail SMTP.
 */
@Service
@ConditionalOnProperty(name = "careerpilot.mail.provider", havingValue = "resend")
public class ResendEmailService implements EmailService {

    private static final Logger log = LoggerFactory.getLogger(ResendEmailService.class);
    private static final String RESEND_ENDPOINT = "https://api.resend.com/emails";

    private final EmailProperties emailProperties;
    private final RestClient restClient;

    public ResendEmailService(EmailProperties emailProperties) {
        this.emailProperties = emailProperties;
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(5000);
        factory.setReadTimeout(8000);
        this.restClient = RestClient.builder().requestFactory(factory).build();
    }

    @Override
    public boolean isConfigured() {
        return emailProperties.isEnabled()
                && StringUtils.hasText(emailProperties.getResendApiKey())
                && StringUtils.hasText(emailProperties.getFromAddress());
    }

    @Override
    public void sendPasswordResetEmail(String toEmail, String fullName, String resetLink, int expiresMinutes) {
        if (!isConfigured()) {
            log.warn("Resend email delivery is not configured; skipping password reset email dispatch.");
            return;
        }

        String safeName = StringUtils.hasText(fullName) ? fullName.trim() : "there";
        String escapedName = HtmlUtils.htmlEscape(safeName);
        String escapedLink = HtmlUtils.htmlEscape(resetLink);

        String plainText = """
                Hi %s,

                We received a request to reset the password for your CareerPilot AI account.
                Use the link below to set a new password (expires in %d minutes, single-use):

                %s

                If you did not request a password reset, you can safely ignore this email.

                — CareerPilot AI
                """.formatted(safeName, expiresMinutes, resetLink);

        String html = """
                <!DOCTYPE html>
                <html lang="en">
                <body style="margin:0;padding:24px;background:#FBF7F2;font-family:Inter,Arial,sans-serif;color:#2E221D;">
                  <div style="max-width:560px;margin:0 auto;background:#FFFFFF;border:1px solid #EBDCD1;border-radius:16px;padding:32px;">
                    <div style="font-size:13px;font-weight:700;color:#D86D4E;letter-spacing:0.04em;text-transform:uppercase;">CareerPilot AI</div>
                    <h1 style="margin:12px 0 8px;font-size:22px;line-height:1.3;color:#2E221D;">Reset your password</h1>
                    <p style="margin:0 0 16px;font-size:15px;line-height:1.6;color:#5A4841;">Hi %s,</p>
                    <p style="margin:0 0 22px;font-size:15px;line-height:1.6;color:#5A4841;">
                      We received a request to reset your CareerPilot AI password. Click below to choose a new password.
                      This link expires in <strong>%d minutes</strong> and can only be used once.
                    </p>
                    <p style="margin:0 0 24px;">
                      <a href="%s" style="display:inline-block;padding:12px 24px;background:#D86D4E;color:#FFFFFF;text-decoration:none;border-radius:999px;font-weight:700;font-size:14px;">
                        Reset Password
                      </a>
                    </p>
                    <p style="margin:0 0 10px;font-size:13px;color:#6F5C53;">Or copy this link:</p>
                    <p style="margin:0 0 22px;font-size:12px;word-break:break-all;color:#6F5C53;">%s</p>
                    <hr style="border:none;border-top:1px solid #EFE3DA;margin:20px 0;" />
                    <p style="margin:0;font-size:12px;color:#7A665C;">
                      If you did not request a password reset, you can safely ignore this email.
                    </p>
                  </div>
                </body>
                </html>
                """.formatted(escapedName, expiresMinutes, escapedLink, escapedLink);

        String fromHeader = StringUtils.hasText(emailProperties.getFromName())
                ? emailProperties.getFromName().trim() + " <" + emailProperties.getFromAddress().trim() + ">"
                : emailProperties.getFromAddress().trim();

        Map<String, Object> payload = Map.of(
                "from", fromHeader,
                "to", List.of(toEmail),
                "subject", "Reset your CareerPilot AI password",
                "text", plainText,
                "html", html
        );

        try {
            restClient.post()
                    .uri(RESEND_ENDPOINT)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + emailProperties.getResendApiKey().trim())
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(payload)
                    .retrieve()
                    .toBodilessEntity();
        } catch (Exception ex) {
            // Never log API keys, raw reset tokens, or full reset URLs.
            log.error("Failed to dispatch password reset email via Resend API: {}", ex.getClass().getSimpleName());
        }
    }
}
