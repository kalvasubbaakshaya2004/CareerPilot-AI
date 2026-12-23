package com.careerpilot.mail;

public interface EmailService {

    boolean isConfigured();

    void sendPasswordResetEmail(String toEmail, String fullName, String resetLink, int expiresMinutes);
}
