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
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Per-client token-bucket rate limit for {@code /api/**}.
 *
 * <p>Protects a small deployment (a handful of users on a cheap cloud plan) from a runaway client
 * or an accidental flood. Configured with {@code app.rate-limit.enabled} (default true),
 * {@code app.rate-limit.requests-per-minute} (sustained rate, default 120) and
 * {@code app.rate-limit.burst} (bucket size, default 30).
 *
 * <p>The buckets are in-process, so the limit applies per instance. That is correct for the
 * single-instance deployments this service targets; if you scale out, move the counter to a shared
 * store (Redis) or front the service with a gateway limit.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 20)
public class RateLimitFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(RateLimitFilter.class);

    /** Safety valve so a spoofed-IP flood cannot grow the map without bound. */
    private static final int MAX_TRACKED_CLIENTS = 20_000;

    private final boolean enabled;
    private final int requestsPerMinute;
    private final int burst;
    private final double tokensPerSecond;
    private final ConcurrentHashMap<String, Bucket> buckets = new ConcurrentHashMap<>();

    public RateLimitFilter(@Value("${app.rate-limit.enabled:true}") boolean enabled,
                           @Value("${app.rate-limit.requests-per-minute:120}") int requestsPerMinute,
                           @Value("${app.rate-limit.burst:30}") int burst) {
        this.enabled = enabled;
        this.requestsPerMinute = Math.max(1, requestsPerMinute);
        this.burst = Math.max(1, burst);
        this.tokensPerSecond = this.requestsPerMinute / 60.0;
        log.info("Rate limit {}: {} requests/minute per client, burst {}.",
                enabled ? "ENABLED" : "disabled", this.requestsPerMinute, this.burst);
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !enabled || !request.getRequestURI().startsWith("/api");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        if (buckets.size() > MAX_TRACKED_CLIENTS) {
            buckets.clear();
        }
        String client = clientKey(request);
        Bucket bucket = buckets.computeIfAbsent(client, key -> new Bucket(this.burst));
        double retryAfterSeconds = bucket.tryConsume(this.tokensPerSecond);
        if (retryAfterSeconds <= 0) {
            filterChain.doFilter(request, response);
            return;
        }
        long retryAfter = Math.max(1, (long) Math.ceil(retryAfterSeconds));
        log.debug("Rate limit hit by {}", client);
        response.setHeader("Retry-After", Long.toString(retryAfter));
        response.setHeader("X-RateLimit-Limit", Integer.toString(requestsPerMinute));
        ApiKeyFilter.writeJsonError(response, 429, "Too Many Requests",
                "Rate limit exceeded. Retry after " + retryAfter + "s.");
    }

    /** Prefer the proxy-reported client address (Cloud Run/fly/render set it) over the socket peer. */
    private String clientKey(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            String first = forwarded.split(",")[0].trim();
            if (!first.isEmpty()) {
                return first;
            }
        }
        String remote = request.getRemoteAddr();
        return remote == null ? "unknown" : remote;
    }

    /** Drops idle buckets (already full) so memory does not grow with one-off clients. */
    @Scheduled(fixedDelay = 600_000L)
    public void evictIdleBuckets() {
        buckets.entrySet().removeIf(entry -> entry.getValue().isFull());
    }

    int trackedClients() {
        return buckets.size();
    }

    private static final class Bucket {
        private final int capacity;
        private double tokens;
        private long lastRefillNanos;

        private Bucket(int capacity) {
            this.capacity = capacity;
            this.tokens = capacity;
            this.lastRefillNanos = System.nanoTime();
        }

        /**
         * @return 0 when the request is allowed, otherwise the seconds to wait before retrying.
         */
        synchronized double tryConsume(double tokensPerSecond) {
            long now = System.nanoTime();
            double elapsedSeconds = (now - lastRefillNanos) / 1_000_000_000.0;
            lastRefillNanos = now;
            tokens = Math.min(capacity, tokens + elapsedSeconds * tokensPerSecond);
            if (tokens >= 1.0) {
                tokens -= 1.0;
                return 0;
            }
            return (1.0 - tokens) / tokensPerSecond;
        }

        synchronized boolean isFull() {
            return tokens >= capacity;
        }
    }
}
