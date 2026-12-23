package com.careerpilot.security;

import com.careerpilot.common.ApiError;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Duration;
import java.util.regex.Pattern;

@Component
public class RateLimitFilter extends OncePerRequestFilter {

    private static final Pattern RESUME_ANALYZE_PATH = Pattern.compile("^/api/resumes/\\d+/analyze$");
    private static final Pattern SKILL_ROADMAP_PATH = Pattern.compile("^/api/skills/\\d+/roadmap$");
    private static final Pattern INTERVIEW_AI_PATH = Pattern.compile(
            "^/api/interviews/(sessions(/\\d+/next)?|questions/\\d+/(hint|evaluate)|prep-plans(/\\d+/regenerate)?)$"
    );

    private final RateLimitService rateLimitService;
    private final RateLimitProperties properties;
    private final ObjectMapper objectMapper;

    public RateLimitFilter(
            RateLimitService rateLimitService,
            RateLimitProperties properties,
            ObjectMapper objectMapper) {
        this.rateLimitService = rateLimitService;
        this.properties = properties;
        this.objectMapper = objectMapper;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain) throws ServletException, IOException {

        if (!properties.isEnabled() || !HttpMethod.POST.matches(request.getMethod())) {
            filterChain.doFilter(request, response);
            return;
        }

        String path = request.getRequestURI();
        LimitRule rule = matchRule(path);
        if (rule == null) {
            filterChain.doFilter(request, response);
            return;
        }

        String key = rule.name + ":" + (rule.byPrincipal ? resolvePrincipalOrIp(request) : resolveClientIp(request));
        RateLimitService.RateLimitDecision decision = rateLimitService.tryAcquire(key, rule.maxRequests, rule.window);
        if (!decision.allowed()) {
            response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            response.setHeader(HttpHeaders.RETRY_AFTER, String.valueOf(decision.retryAfterSeconds()));
            objectMapper.writeValue(
                    response.getWriter(),
                    new ApiError(
                            HttpStatus.TOO_MANY_REQUESTS.value(),
                            "Too Many Requests",
                            rule.message + " Please wait " + decision.retryAfterSeconds() + " seconds and try again.",
                            path
                    )
            );
            return;
        }

        filterChain.doFilter(request, response);
    }

    private LimitRule matchRule(String path) {
        if ("/api/auth/login".equals(path)) {
            return new LimitRule("login", properties.getLoginPerMinute(), Duration.ofMinutes(1), false,
                    "Too many sign-in attempts.");
        }
        if ("/api/auth/register".equals(path)) {
            return new LimitRule("register", properties.getRegisterPerHour(), Duration.ofHours(1), false,
                    "Too many registration attempts from this network.");
        }
        if ("/api/auth/forgot-password".equals(path)) {
            return new LimitRule("forgot_pw", properties.getForgotPasswordPerHour(), Duration.ofHours(1), false,
                    "Too many password reset requests.");
        }
        if ("/api/auth/reset-password".equals(path)) {
            return new LimitRule("reset_pw", properties.getResetPasswordPerHour(), Duration.ofHours(1), false,
                    "Too many password reset attempts.");
        }
        if ("/api/assistant/chat".equals(path)) {
            return new LimitRule("assistant", properties.getAssistantPerMinute(), Duration.ofMinutes(1), true,
                    "AI Assistant rate limit reached.");
        }
        if ("/api/comparisons".equals(path) || RESUME_ANALYZE_PATH.matcher(path).matches()) {
            return new LimitRule("resume_ai", properties.getResumeAiPerMinute(), Duration.ofMinutes(1), true,
                    "Resume analysis rate limit reached.");
        }
        if (INTERVIEW_AI_PATH.matcher(path).matches()) {
            return new LimitRule("interview_ai", properties.getInterviewAiPerMinute(), Duration.ofMinutes(1), true,
                    "Mock Interview AI rate limit reached.");
        }
        if ("/api/planner/ai-plan".equals(path)) {
            return new LimitRule("planner_ai", properties.getPlannerAiPerMinute(), Duration.ofMinutes(1), true,
                    "AI Daily Planner rate limit reached.");
        }
        if (SKILL_ROADMAP_PATH.matcher(path).matches()) {
            return new LimitRule("roadmap_ai", properties.getRoadmapAiPerMinute(), Duration.ofMinutes(1), true,
                    "AI Career Roadmap rate limit reached.");
        }
        return null;
    }

    private String resolvePrincipalOrIp(HttpServletRequest request) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.isAuthenticated() && auth.getPrincipal() instanceof String principal && !"anonymousUser".equals(principal)) {
            return "u:" + principal;
        }
        return resolveClientIp(request);
    }

    public String resolveClientIp(HttpServletRequest request) {
        if (properties.isTrustProxyHeaders()) {
            String forwarded = request.getHeader("X-Forwarded-For");
            if (forwarded != null && !forwarded.isBlank()) {
                int comma = forwarded.indexOf(',');
                return (comma > 0 ? forwarded.substring(0, comma) : forwarded).trim();
            }
        }
        String addr = request.getRemoteAddr();
        return addr != null ? addr : "unknown";
    }

    private record LimitRule(String name, int maxRequests, Duration window, boolean byPrincipal, String message) {}
}
