package com.example.purnima.config;

import com.example.purnima.cache.RequestTrace;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * Records the shape of every HTTP request (method, path, query, status, duration) into
 * {@link RequestTrace} for the admin dashboard. Runs outermost so it also sees requests rejected by
 * the API-key (401) and rate-limit (429) filters.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 5)
public class RequestTraceFilter extends OncePerRequestFilter {

    private final boolean enabled;

    public RequestTraceFilter(@Value("${purnima.request-trace.enabled:true}") boolean enabled) {
        this.enabled = enabled;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        // Do not let the telemetry endpoints (and the dashboard polling them) fill the request log
        // with their own reads — the admin view should show real API traffic.
        String uri = request.getRequestURI();
        return uri.startsWith("/api/cache") || uri.startsWith("/api/trace");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        long start = System.nanoTime();
        try {
            chain.doFilter(request, response);
        } finally {
            if (enabled) {
                long millis = (System.nanoTime() - start) / 1_000_000L;
                RequestTrace.record(request.getMethod(), request.getRequestURI(),
                        request.getQueryString(), response.getStatus(), millis);
            }
        }
    }
}