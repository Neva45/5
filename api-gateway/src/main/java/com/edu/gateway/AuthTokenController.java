package com.edu.gateway;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.*;
import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.Map;

@RestController
@RequestMapping("/auth")
public class AuthTokenController {
    private final String secret, issuer, audience;
    public AuthTokenController(@Value("${jwt.secret}") String s,
                               @Value("${jwt.issuer}") String i,
                               @Value("${jwt.audience}") String a) { secret=s; issuer=i; audience=a; }

    public record TokenRequest(Long userId, String role, String issuer, String audience,
                               Long ttlSeconds, Boolean invalidSignature) {}

    @PostMapping("/token")
    public Map<String, Object> issue(@RequestBody TokenRequest r) {
        long uid = r.userId() != null ? r.userId() : 101L;
        String role = r.role() == null || r.role().isBlank() ? "STUDENT" : r.role().toUpperCase();
        String iss = r.issuer() == null || r.issuer().isBlank() ? issuer : r.issuer();
        String aud = r.audience() == null || r.audience().isBlank() ? audience : r.audience();
        long ttl = r.ttlSeconds() != null ? r.ttlSeconds() : 3600L;
        boolean bad = Boolean.TRUE.equals(r.invalidSignature());

        String s = bad ? "wrong-secret-key-for-negative-signature-test-2026-hs256" : secret;
        SecretKey key = Keys.hmacShaKeyFor(s.getBytes(StandardCharsets.UTF_8));
        Instant now = Instant.now();

        String token = Jwts.builder()
                .subject(String.valueOf(uid))
                .issuer(iss).audience().add(aud).and()
                .claim("userId", uid).claim("role", role)
                .issuedAt(Date.from(now)).expiration(Date.from(now.plusSeconds(ttl)))
                .signWith(key, Jwts.SIG.HS256).compact();

        Map<String, Object> res = new LinkedHashMap<>();
        res.put("token", token); res.put("userId", uid); res.put("role", role);
        res.put("issuer", iss); res.put("audience", aud);
        res.put("expiresAt", now.plusSeconds(ttl).toString());
        res.put("invalidSignature", bad);
        return res;
    }
}
