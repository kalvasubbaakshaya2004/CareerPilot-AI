package com.careerpilot.user;

import com.careerpilot.mail.EmailService;
import com.careerpilot.security.SecurityProperties;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Locale;

@Service
public class PasswordResetService {

    private static final String GENERIC_FORGOT_MESSAGE =
            "If an account exists for that email address, a password reset link has been sent.";
    private static final String INVALID_TOKEN_MESSAGE =
            "Invalid or expired password reset token. Please request a new reset link.";

    private final UserRepository userRepository;
    private final PasswordResetTokenRepository tokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final EmailService emailService;
    private final SecurityProperties securityProperties;
    private final Clock clock;
    private final SecureRandom secureRandom = new SecureRandom();

    public PasswordResetService(
            UserRepository userRepository,
            PasswordResetTokenRepository tokenRepository,
            PasswordEncoder passwordEncoder,
            EmailService emailService,
            SecurityProperties securityProperties,
            Clock clock) {
        this.userRepository = userRepository;
        this.tokenRepository = tokenRepository;
        this.passwordEncoder = passwordEncoder;
        this.emailService = emailService;
        this.securityProperties = securityProperties;
        this.clock = clock;
    }

    @Transactional
    public String requestReset(String email) {
        if (email == null || email.isBlank() || !emailService.isConfigured()) {
            return GENERIC_FORGOT_MESSAGE;
        }

        LocalDateTime now = LocalDateTime.now(clock);
        tokenRepository.deleteExpiredBefore(now.minusDays(1));

        String normalizedEmail = email.trim().toLowerCase(Locale.ROOT);
        User user = userRepository.findByEmailIgnoreCase(normalizedEmail).orElse(null);
        if (user == null) {
            return GENERIC_FORGOT_MESSAGE;
        }

        tokenRepository.deleteUnusedByUserId(user.getId());

        String rawToken = generateRawToken();
        String tokenHash = sha256Hex(rawToken);
        int expiresMinutes = Math.max(5, Math.min(60, securityProperties.getPasswordResetExpirationMinutes()));

        PasswordResetToken entity = new PasswordResetToken();
        entity.setUser(user);
        entity.setTokenHash(tokenHash);
        entity.setExpiresAt(now.plusMinutes(expiresMinutes));
        entity.setCreatedAt(now);
        tokenRepository.save(entity);

        String resetLink = buildResetLink(rawToken);
        emailService.sendPasswordResetEmail(user.getEmail(), user.getFullName(), resetLink, expiresMinutes);
        return GENERIC_FORGOT_MESSAGE;
    }

    @Transactional
    public void resetPassword(AuthDtos.ResetPasswordRequest request) {
        if (!request.newPassword().equals(request.confirmPassword())) {
            throw new IllegalArgumentException("Passwords do not match.");
        }
        String rawToken = request.token() == null ? "" : request.token().trim();
        if (rawToken.isEmpty() || rawToken.length() > 256) {
            throw new IllegalArgumentException(INVALID_TOKEN_MESSAGE);
        }

        LocalDateTime now = LocalDateTime.now(clock);
        String tokenHash = sha256Hex(rawToken);
        PasswordResetToken token = tokenRepository.findByTokenHash(tokenHash)
                .orElseThrow(() -> new IllegalArgumentException(INVALID_TOKEN_MESSAGE));

        if (token.isUsed() || token.isExpired(now)) {
            throw new IllegalArgumentException(INVALID_TOKEN_MESSAGE);
        }

        int updated = tokenRepository.markUsedIfActive(token.getId(), now);
        if (updated == 0) {
            throw new IllegalArgumentException(INVALID_TOKEN_MESSAGE);
        }

        User user = token.getUser();
        user.setPasswordHash(passwordEncoder.encode(request.newPassword()));
        user.incrementTokenVersion();
        userRepository.save(user);

        tokenRepository.deleteUnusedByUserId(user.getId());
    }

    public boolean isEmailDeliveryConfigured() {
        return emailService.isConfigured();
    }

    public int getExpirationMinutes() {
        return Math.max(5, Math.min(60, securityProperties.getPasswordResetExpirationMinutes()));
    }

    private String generateRawToken() {
        byte[] bytes = new byte[32];
        secureRandom.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private String buildResetLink(String rawToken) {
        String base = securityProperties.getFrontendBaseUrl();
        if (base == null || base.isBlank()) {
            base = "http://localhost:5173";
        }
        String trimmedBase = base.trim().replaceAll("/+$", "");
        String encoded = URLEncoder.encode(rawToken, StandardCharsets.UTF_8);
        return trimmedBase + "/reset-password?token=" + encoded;
    }

    public static String sha256Hex(String value) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest(value.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 algorithm unavailable.", ex);
        }
    }
}
