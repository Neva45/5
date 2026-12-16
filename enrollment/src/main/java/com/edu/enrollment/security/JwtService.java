package com.edu.enrollment.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;

@Service
public class JwtService {
    private final SecretKey secretKey;
    private final String expectedIssuer;
    private final String expectedAudience;

    public JwtService(
            @Value("${jwt.secret:edu-platform-lab5-super-secret-jwt-key-2026-hs256}") String secret,
            @Value("${jwt.issuer:edu-platform-auth}") String expectedIssuer,
            @Value("${jwt.audience:edu-platform-api}") String expectedAudience) {
        this.secretKey = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
        this.expectedIssuer = expectedIssuer;
        this.expectedAudience = expectedAudience;
    }

    public AuthPrincipal validateAndParse(String token) {
        Claims claims = Jwts.parser()
                .verifyWith(secretKey)
                .requireIssuer(expectedIssuer)
                .requireAudience(expectedAudience)
                .build()
                .parseSignedClaims(token).getPayload();
        Number uidNum = claims.get("userId", Number.class);
        Long userId = uidNum != null ? uidNum.longValue() : Long.parseLong(claims.getSubject());
        String role = claims.get("role", String.class);
        if (role == null || role.isBlank()) throw new IllegalArgumentException("Missing role claim");
        return new AuthPrincipal(userId, role.toUpperCase());
    }
}
