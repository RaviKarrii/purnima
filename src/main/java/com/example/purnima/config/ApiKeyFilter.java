package com.example.purnima.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

/**
 * Optional API-key gate for {@code /api/**}.
 *
 * <p>The gate is active only when {@code app.security.api-key} (env {@code PURNIMA_API_KEY}) is
 * non-blank, so the default behaviour — an open local API — is unchanged. When it is set, every
 * API call must present the key either in the configured header (default {@code X-API-Key}) or as
 * {@code Authorization: Bearer <key>}. Actuator/health endpoints are never gated so platform
 * health checks keep working.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 10)
public class ApiKeyFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(ApiKeyFilter.class);

    private final byte[] apiKey;
    private final String headerName;

    public ApiKeyFilter(@Value("${app.security.api-key:}") String apiKey,
                        @Value("${app.security.header-name:X-API-Key}") String headerName) {
        this.apiKey = apiKey == null ? new byte[0] : apiKey.trim().getBytes(StandardCharsets.UTF_8);
        this.headerName = headerName == null || headerName.isBlank() ? "X-API-Key" : headerName.trim();
        if (this.apiKey.length > 0) {
            log.info("API key protection is ENABLED for /api/** (header '{}').", this.headerName);
        } else {
            log.info("API key protection is disabled (app.security.api-key is not set).");
        }
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return apiKey.length == 0 || !request.getRequestURI().startsWith("/api");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        if (isAuthorized(request)) {
            filterChain.doFilter(request, response);
            return;
        }
        log.debug("Rejected unauthenticated request to {}", request.getRequestURI());
        writeJsonError(response, HttpServletResponse.SC_UNAUTHORIZED, "Unauthorized",
                "Missing or invalid API key. Send it in the " + headerName + " header.");
    }

    private boolean isAuthorized(HttpServletRequest request) {
        String provided = request.getHeader(headerName);
        if (provided == null || provided.isBlank()) {
            String authorization = request.getHeader("Authorization");
            if (authorization != null && authorization.regionMatches(true, 0, "Bearer ", 0, 7)) {
                provided = authorization.substring(7).trim();
            }
        }
        if (provided == null || provided.isBlank()) {
            return false;
        }
        // Constant-time comparison so response timing does not leak the expected key.
        return MessageDigest.isEqual(provided.trim().getBytes(StandardCharsets.UTF_8), apiKey);
    }

    static void writeJsonError(HttpServletResponse response, int status, String error, String message)
            throws IOException {
        response.setStatus(status);
        response.setContentType("application/json");
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.getWriter().write(String.format(
                "{\"status\":%d,\"error\":\"%s\",\"message\":\"%s\"}", status, error, message));
    }
}
