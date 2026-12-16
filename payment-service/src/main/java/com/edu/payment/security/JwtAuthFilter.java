package com.edu.payment.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import java.io.IOException;
import java.util.List;
import java.util.Map;

@Component
public class JwtAuthFilter extends OncePerRequestFilter {
    public static final String PRINCIPAL_ATTR = "AUTH_PRINCIPAL";
    private static final List<String> REQUIRED_VERSION_PREFIXES = List.of();

    private final JwtService jwtService;
    private final ObjectMapper objectMapper;

    public JwtAuthFilter(JwtService jwtService, ObjectMapper objectMapper) {
        this.jwtService = jwtService;
        this.objectMapper = objectMapper;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getRequestURI();
        return path.startsWith("/api/debug") || path.startsWith("/api/payments/debug") || path.startsWith("/api/simulation") || path.startsWith("/actuator");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String authHeader = request.getHeader("Authorization");
        if (authHeader == null || !authHeader.startsWith("Bearer ")) {
            writeError(response, HttpStatus.UNAUTHORIZED, "UNAUTHORIZED",
                    "Missing or malformed Authorization Bearer token");
            return;
        }
        String token = authHeader.substring(7).trim();
        try {
            AuthPrincipal principal = jwtService.validateAndParse(token);
            // X-Role strictly ignored; role comes ONLY from verified JWT claims.
            request.setAttribute(PRINCIPAL_ATTR, principal);
        } catch (Exception ex) {
            writeError(response, HttpStatus.UNAUTHORIZED, "INVALID_JWT",
                    "JWT validation failed: " + ex.getMessage());
            return;
        }

        String path = request.getRequestURI();
        String apiVersion = request.getHeader("API-Version");
        boolean versionRequired = REQUIRED_VERSION_PREFIXES.stream().anyMatch(path::startsWith);
        boolean valid = "1.0".equals(apiVersion) || "2.0".equals(apiVersion);
        if (versionRequired && !valid) {
            writeError(response, HttpStatus.BAD_REQUEST, "INVALID_API_VERSION",
                    "Header API-Version is required on this endpoint and must be 1.0 or 2.0");
            return;
        }
        if (!versionRequired && apiVersion != null && !apiVersion.isBlank() && !valid) {
            writeError(response, HttpStatus.BAD_REQUEST, "INVALID_API_VERSION",
                    "Unsupported API-Version: " + apiVersion + " (allowed: 1.0, 2.0)");
            return;
        }
        chain.doFilter(request, response);
    }

    private void writeError(HttpServletResponse response, HttpStatus status, String code, String message) throws IOException {
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        objectMapper.writeValue(response.getWriter(), Map.of("code", code, "message", message));
    }
}
