package com.careerpilot.security;

import com.careerpilot.user.User;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Date;

@Service
public class JwtService {

    private final SecurityProperties properties;

    public JwtService(SecurityProperties properties) {
        this.properties = properties;
    }

    public String generateToken(User user, boolean rememberMe) {
        long ttlMs = rememberMe ? properties.getRememberMeExpirationMs() : properties.getJwtExpirationMs();
        Date now = new Date();
        Date expiry = new Date(now.getTime() + ttlMs);

        return Jwts.builder()
                .subject(user.getEmail())
                .claim("uid", user.getId())
                .claim("role", user.getRole())
                .claim("tv", user.getTokenVersion())
                .issuedAt(now)
                .expiration(expiry)
                .signWith(signingKey())
                .compact();
    }

    public Claims parseClaims(String token) {
        return Jwts.parser()
                .verifyWith(signingKey())
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }

    public String extractEmail(String token) {
        return parseClaims(token).getSubject();
    }

    public int extractTokenVersion(Claims claims) {
        Integer tv = claims.get("tv", Integer.class);
        return tv != null ? tv : 0;
    }

    public Claims parseValidClaims(String token) {
        try {
            Claims claims = parseClaims(token);
            if (claims.getSubject() != null && claims.getExpiration() != null && claims.getExpiration().after(new Date())) {
                return claims;
            }
            return null;
        } catch (JwtException | IllegalArgumentException ex) {
            return null;
        }
    }

    public boolean isTokenValid(String token) {
        return parseValidClaims(token) != null;
    }

    private SecretKey signingKey() {
        String secret = properties.getJwtSecret();
        if (secret == null || secret.isBlank()) {
            throw new IllegalStateException("JWT_SECRET environment variable is not configured.");
        }
        byte[] keyBytes = secret.trim().getBytes(StandardCharsets.UTF_8);
        if (keyBytes.length < 32) {
            throw new IllegalStateException("JWT_SECRET must be at least 32 bytes for HS256 signing.");
        }
        return Keys.hmacShaKeyFor(keyBytes);
    }
}
