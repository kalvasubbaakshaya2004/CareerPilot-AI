package com.careerpilot.user;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.LocalDateTime;

public final class AuthDtos {

    private AuthDtos() {
    }

    public record RegisterRequest(
            @NotBlank(message = "Full name is required.")
            @Size(min = 2, max = 150, message = "Full name must be between 2 and 150 characters.")
            String fullName,

            @NotBlank(message = "Email is required.")
            @Email(message = "Please enter a valid email address.")
            @Size(max = 190)
            String email,

            @NotBlank(message = "Password is required.")
            @Size(min = 8, max = 100, message = "Password must be at least 8 characters.")
            String password,

            @NotBlank(message = "Please confirm your password.")
            String confirmPassword
    ) {}

    public record LoginRequest(
            @NotBlank(message = "Email is required.")
            @Email(message = "Please enter a valid email address.")
            String email,

            @NotBlank(message = "Password is required.")
            String password,

            Boolean rememberMe
    ) {}

    public record ForgotPasswordRequest(
            @NotBlank(message = "Email is required.")
            @Email(message = "Please enter a valid email address.")
            @Size(max = 190)
            String email
    ) {}

    public record ResetPasswordRequest(
            @NotBlank(message = "Reset token is required.")
            @Size(max = 256, message = "Invalid reset token.")
            String token,

            @NotBlank(message = "New password is required.")
            @Size(min = 8, max = 100, message = "Password must be at least 8 characters.")
            String newPassword,

            @NotBlank(message = "Please confirm your new password.")
            String confirmPassword
    ) {}

    public record UserSummary(
            Long id,
            String fullName,
            String email,
            String role,
            boolean onboardingCompleted,
            LocalDateTime createdAt,
            ProfileDtos.ProfileResponse profile
    ) {
        public static UserSummary from(User user, ProfileDtos.ProfileResponse profile) {
            return new UserSummary(
                    user.getId(),
                    user.getFullName(),
                    user.getEmail(),
                    user.getRole(),
                    user.isOnboardingCompleted(),
                    user.getCreatedAt(),
                    profile
            );
        }
    }

    public record AuthResponse(
            String message,
            UserSummary user
    ) {}
}
