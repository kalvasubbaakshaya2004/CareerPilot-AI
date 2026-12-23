package com.careerpilot.user;

import com.careerpilot.security.JwtService;
import com.careerpilot.security.SecurityProperties;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Duration;
import java.util.Locale;

@Service
public class AuthService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final SecurityProperties securityProperties;
    private final ProfileService profileService;
    private final CurrentUserService currentUserService;

    public AuthService(
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            JwtService jwtService,
            SecurityProperties securityProperties,
            ProfileService profileService,
            CurrentUserService currentUserService) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.securityProperties = securityProperties;
        this.profileService = profileService;
        this.currentUserService = currentUserService;
    }

    @Transactional
    public AuthSessionResult register(AuthDtos.RegisterRequest request) {
        if (!request.password().equals(request.confirmPassword())) {
            throw new IllegalArgumentException("Passwords do not match.");
        }
        String normalizedEmail = request.email().trim().toLowerCase(Locale.ROOT);
        if (userRepository.existsByEmailIgnoreCase(normalizedEmail)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "An account with this email already exists.");
        }

        User user = new User();
        user.setFullName(request.fullName().trim());
        user.setEmail(normalizedEmail);
        user.setPasswordHash(passwordEncoder.encode(request.password()));
        user.setRole("USER");
        user.setOnboardingCompleted(false);
        User saved = userRepository.save(user);

        ProfileDtos.ProfileResponse profile = profileService.getOrCreateProfileForUser(saved);
        ResponseCookie cookie = buildSessionCookie(saved, false);
        AuthDtos.AuthResponse body = new AuthDtos.AuthResponse(
                "Account created successfully.",
                AuthDtos.UserSummary.from(saved, profile)
        );
        return new AuthSessionResult(body, cookie);
    }

    @Transactional
    public AuthSessionResult login(AuthDtos.LoginRequest request) {
        String normalizedEmail = request.email().trim().toLowerCase(Locale.ROOT);
        User user = userRepository.findByEmailIgnoreCase(normalizedEmail)
                .orElseThrow(() -> new BadCredentialsException("Invalid email or password."));

        if (!passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            throw new BadCredentialsException("Invalid email or password.");
        }

        boolean rememberMe = Boolean.TRUE.equals(request.rememberMe());
        ProfileDtos.ProfileResponse profile = profileService.getOrCreateProfileForUser(user);
        ResponseCookie cookie = buildSessionCookie(user, rememberMe);
        AuthDtos.AuthResponse body = new AuthDtos.AuthResponse(
                "Signed in successfully.",
                AuthDtos.UserSummary.from(user, profile)
        );
        return new AuthSessionResult(body, cookie);
    }

    public ResponseCookie buildLogoutCookie() {
        return ResponseCookie.from(securityProperties.getCookieName(), "")
                .httpOnly(true)
                .secure(securityProperties.isCookieSecure())
                .sameSite(securityProperties.getCookieSameSite())
                .path("/")
                .maxAge(0)
                .build();
    }

    @Transactional
    public AuthDtos.UserSummary getCurrentUserSummary() {
        User user = currentUserService.requireCurrentUser();
        ProfileDtos.ProfileResponse profile = profileService.getOrCreateProfileForUser(user);
        return AuthDtos.UserSummary.from(user, profile);
    }

    private ResponseCookie buildSessionCookie(User user, boolean rememberMe) {
        String token = jwtService.generateToken(user, rememberMe);
        long ttlMs = rememberMe
                ? securityProperties.getRememberMeExpirationMs()
                : securityProperties.getJwtExpirationMs();
        return ResponseCookie.from(securityProperties.getCookieName(), token)
                .httpOnly(true)
                .secure(securityProperties.isCookieSecure())
                .sameSite(securityProperties.getCookieSameSite())
                .path("/")
                .maxAge(Duration.ofMillis(ttlMs))
                .build();
    }

    public record AuthSessionResult(AuthDtos.AuthResponse body, ResponseCookie cookie) {}
}
