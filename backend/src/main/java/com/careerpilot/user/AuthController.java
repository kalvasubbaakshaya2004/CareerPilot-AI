package com.careerpilot.user;

import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;
    private final PasswordResetService passwordResetService;

    public AuthController(AuthService authService, PasswordResetService passwordResetService) {
        this.authService = authService;
        this.passwordResetService = passwordResetService;
    }

    @GetMapping("/csrf")
    public Map<String, String> csrf(CsrfToken token) {
        return Map.of("headerName", token.getHeaderName());
    }

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public AuthDtos.AuthResponse register(
            @Valid @RequestBody AuthDtos.RegisterRequest request,
            HttpServletResponse response) {
        AuthService.AuthSessionResult result = authService.register(request);
        response.addHeader(HttpHeaders.SET_COOKIE, result.cookie().toString());
        return result.body();
    }

    @PostMapping("/login")
    public AuthDtos.AuthResponse login(
            @Valid @RequestBody AuthDtos.LoginRequest request,
            HttpServletResponse response) {
        AuthService.AuthSessionResult result = authService.login(request);
        response.addHeader(HttpHeaders.SET_COOKIE, result.cookie().toString());
        return result.body();
    }

    @PostMapping("/logout")
    public Map<String, String> logout(HttpServletResponse response) {
        response.addHeader(HttpHeaders.SET_COOKIE, authService.buildLogoutCookie().toString());
        return Map.of("message", "Signed out successfully.");
    }

    @GetMapping("/me")
    public AuthDtos.UserSummary me() {
        return authService.getCurrentUserSummary();
    }

    @GetMapping("/recovery-status")
    public Map<String, Object> recoveryStatus() {
        return Map.of(
                "emailDeliveryConfigured", passwordResetService.isEmailDeliveryConfigured(),
                "tokenExpirationMinutes", passwordResetService.getExpirationMinutes()
        );
    }

    @PostMapping("/forgot-password")
    public Map<String, String> forgotPassword(@Valid @RequestBody AuthDtos.ForgotPasswordRequest request) {
        String message = passwordResetService.requestReset(request.email());
        return Map.of("message", message);
    }

    @PostMapping("/reset-password")
    public Map<String, String> resetPassword(
            @Valid @RequestBody AuthDtos.ResetPasswordRequest request,
            HttpServletResponse response) {
        passwordResetService.resetPassword(request);
        response.addHeader(HttpHeaders.SET_COOKIE, authService.buildLogoutCookie().toString());
        return Map.of("message", "Password reset successfully. Please sign in with your new password.");
    }
}
