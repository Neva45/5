package com.edu.gateway;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;
import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;

@Component
public class JwtGatewayFilter implements GlobalFilter, Ordered {
    private final SecretKey key;
    private final String issuer, audience;

    public JwtGatewayFilter(@Value("${jwt.secret}") String secret,
                            @Value("${jwt.issuer}") String issuer,
                            @Value("${jwt.audience}") String audience) {
        this.key = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
        this.issuer = issuer;
        this.audience = audience;
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        String path = exchange.getRequest().getURI().getPath();
        if (path.startsWith("/auth/") || path.startsWith("/actuator")) return chain.filter(exchange);

        String auth = exchange.getRequest().getHeaders().getFirst(HttpHeaders.AUTHORIZATION);
        if (auth == null || !auth.startsWith("Bearer ")) return unauthorized(exchange, "Missing bearer token");
        try {
            Jwts.parser().verifyWith(key).requireIssuer(issuer).requireAudience(audience)
                    .build().parseSignedClaims(auth.substring(7).trim());
        } catch (Exception ex) {
            return unauthorized(exchange, "JWT validation failed: " + ex.getMessage());
        }

        // Strip spoofed X-Role; Authorization & API-Version pass through untouched.
        ServerHttpRequest sanitized = exchange.getRequest().mutate()
                .headers(h -> h.remove("X-Role"))
                .build();
        return chain.filter(exchange.mutate().request(sanitized).build());
    }

    private Mono<Void> unauthorized(ServerWebExchange ex, String msg) {
        ex.getResponse().setStatusCode(HttpStatus.UNAUTHORIZED);
        ex.getResponse().getHeaders().setContentType(MediaType.APPLICATION_JSON);
        String safe = msg.replace("\"", "'").replace("\n", " ");
        byte[] body = ("{\"code\":\"GATEWAY_UNAUTHORIZED\",\"message\":\"" + safe + "\"}")
                .getBytes(StandardCharsets.UTF_8);
        DataBuffer buf = ex.getResponse().bufferFactory().wrap(body);
        return ex.getResponse().writeWith(Mono.just(buf));
    }

    @Override public int getOrder() { return -100; }
}
