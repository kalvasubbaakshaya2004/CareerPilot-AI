package com.careerpilot.security;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

@Component
@ConfigurationProperties(prefix = "careerpilot.security")
public class SecurityProperties {

    private String jwtSecret = "";
    private long jwtExpirationMs = 86_400_000L;
    private long rememberMeExpirationMs = 604_800_000L;
    private String cookieName = "careerpilot_access_token";
    private boolean cookieSecure = false;
    private String cookieSameSite = "Lax";
    private String frontendBaseUrl = "http://localhost:5173";
    private int passwordResetExpirationMinutes = 15;
    private boolean hstsEnabled = false;
    private List<String> allowedOrigins = new ArrayList<>(List.of(
            "http://localhost:5173",
            "http://127.0.0.1:5173",
            "http://localhost:8501",
            "http://127.0.0.1:8501"
    ));

    public String getJwtSecret() {
        return jwtSecret;
    }

    public void setJwtSecret(String jwtSecret) {
        this.jwtSecret = jwtSecret;
    }

    public long getJwtExpirationMs() {
        return jwtExpirationMs;
    }

    public void setJwtExpirationMs(long jwtExpirationMs) {
        this.jwtExpirationMs = jwtExpirationMs;
    }

    public long getRememberMeExpirationMs() {
        return rememberMeExpirationMs;
    }

    public void setRememberMeExpirationMs(long rememberMeExpirationMs) {
        this.rememberMeExpirationMs = rememberMeExpirationMs;
    }

    public String getCookieName() {
        return cookieName;
    }

    public void setCookieName(String cookieName) {
        this.cookieName = cookieName;
    }

    public boolean isCookieSecure() {
        return cookieSecure;
    }

    public void setCookieSecure(boolean cookieSecure) {
        this.cookieSecure = cookieSecure;
    }

    public String getCookieSameSite() {
        return cookieSameSite;
    }

    public void setCookieSameSite(String cookieSameSite) {
        this.cookieSameSite = cookieSameSite;
    }

    public List<String> getAllowedOrigins() {
        return allowedOrigins;
    }

    public void setAllowedOrigins(List<String> allowedOrigins) {
        this.allowedOrigins = allowedOrigins != null ? allowedOrigins : new ArrayList<>();
    }

    public String getFrontendBaseUrl() {
        return frontendBaseUrl;
    }

    public void setFrontendBaseUrl(String frontendBaseUrl) {
        this.frontendBaseUrl = frontendBaseUrl;
    }

    public int getPasswordResetExpirationMinutes() {
        return passwordResetExpirationMinutes;
    }

    public void setPasswordResetExpirationMinutes(int passwordResetExpirationMinutes) {
        this.passwordResetExpirationMinutes = passwordResetExpirationMinutes;
    }

    public boolean isHstsEnabled() {
        return hstsEnabled;
    }

    public void setHstsEnabled(boolean hstsEnabled) {
        this.hstsEnabled = hstsEnabled;
    }
}
