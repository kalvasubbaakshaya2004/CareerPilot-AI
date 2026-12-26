package com.careerpilot.mail;

import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.util.HtmlUtils;

import java.nio.charset.StandardCharsets;

@Service
@ConditionalOnProperty(name = "careerpilot.mail.provider", havingValue = "smtp", matchIfMissing = true)
public class SmtpEmailService implements EmailService {

    private static final Logger log = LoggerFactory.getLogger(SmtpEmailService.class);

    private final ObjectProvider<JavaMailSender> mailSenderProvider;
    private final EmailProperties emailProperties;
    private final String mailHost;
    private final String mailUsername;

    public SmtpEmailService(
            ObjectProvider<JavaMailSender> mailSenderProvider,
            EmailProperties emailProperties,
            @Value("${spring.mail.host:}") String mailHost,
            @Value("${spring.mail.username:}") String mailUsername) {
        this.mailSenderProvider = mailSenderProvider;
        this.emailProperties = emailProperties;
        this.mailHost = mailHost;
        this.mailUsername = mailUsername;
    }

    @Override
    public boolean isConfigured() {
        return emailProperties.isEnabled()
                && StringUtils.hasText(mailHost)
                && StringUtils.hasText(resolveFromAddress())
                && mailSenderProvider.getIfAvailable() != null;
    }

    @Override
    public void sendPasswordResetEmail(String toEmail, String fullName, String resetLink, int expiresMinutes) {
        if (!isConfigured()) {
            log.warn("SMTP email delivery is not enabled or configured; skipping password reset email dispatch.");
            return;
        }
        JavaMailSender sender = mailSenderProvider.getIfAvailable();
        if (sender == null) {
            log.warn("JavaMailSender bean unavailable; skipping password reset email dispatch.");
            return;
        }

        String safeName = StringUtils.hasText(fullName) ? fullName.trim() : "there";
        String escapedName = HtmlUtils.htmlEscape(safeName);
        String escapedLink = HtmlUtils.htmlEscape(resetLink);

        String plainText = """
                Hi %s,

                We received a request to reset the password for your CareerPilot AI account.
                Use the link below to set a new password (this link expires in %d minutes and can only be used once):

                %s

                If you did not request a password reset, you can safely ignore this email. Your existing password will remain unchanged.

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
                      We received a request to reset your CareerPilot AI password. Click the button below to choose a new password.
                      This link expires in <strong>%d minutes</strong> and can only be used once.
                    </p>
                    <p style="margin:0 0 24px;">
                      <a href="%s" style="display:inline-block;padding:12px 24px;background:#D86D4E;color:#FFFFFF;text-decoration:none;border-radius:999px;font-weight:700;font-size:14px;">
                        Reset Password
                      </a>
                    </p>
                    <p style="margin:0 0 10px;font-size:13px;line-height:1.5;color:#6F5C53;">
                      If the button does not work, copy and paste this link into your browser:
                    </p>
                    <p style="margin:0 0 22px;font-size:12px;word-break:break-all;color:#6F5C53;">%s</p>
                    <hr style="border:none;border-top:1px solid #EFE3DA;margin:20px 0;" />
                    <p style="margin:0;font-size:12px;line-height:1.5;color:#7A665C;">
                      If you did not request a password reset, you can safely ignore this email. Your account remains secure and unchanged.
                    </p>
                  </div>
                </body>
                </html>
                """.formatted(escapedName, expiresMinutes, escapedLink, escapedLink);

        try {
            MimeMessage message = sender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(
                    message,
                    MimeMessageHelper.MULTIPART_MODE_MIXED_RELATED,
                    StandardCharsets.UTF_8.name()
            );
            String fromAddress = resolveFromAddress();
            helper.setFrom(new InternetAddress(fromAddress, emailProperties.getFromName(), StandardCharsets.UTF_8.name()));
            helper.setTo(toEmail);
            helper.setSubject("Reset your CareerPilot AI password");
            helper.setText(plainText, html);
            sender.send(message);
        } catch (Exception ex) {
            // Never log recipient token links, SMTP credentials, or sensitive headers.
            log.error("Failed to dispatch password reset email via SMTP: {}", ex.getClass().getSimpleName());
        }
    }

    private String resolveFromAddress() {
        if (StringUtils.hasText(emailProperties.getFromAddress())) {
            return emailProperties.getFromAddress().trim();
        }
        return mailUsername != null ? mailUsername.trim() : "";
    }
}
