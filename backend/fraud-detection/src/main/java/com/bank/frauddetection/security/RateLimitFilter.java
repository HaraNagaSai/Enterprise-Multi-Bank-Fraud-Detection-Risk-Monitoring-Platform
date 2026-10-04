package com.bank.frauddetection.security;

import io.github.bucket4j.Bandwidth;
import io.github.bucket4j.Bucket;
import io.github.bucket4j.Refill;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Gap 1 — API Gateway Rate Limiting.
 * Per-IP in-memory token bucket using Bucket4j.
 * Applied to all /api/** endpoints to prevent brute-force and abuse.
 *
 * Configurable via application.properties:
 *   app.rate-limit.capacity=100      (tokens per window)
 *   app.rate-limit.refill-tokens=100 (tokens refilled)
 *   app.rate-limit.refill-minutes=1  (refill interval in minutes)
 *
 * Transaction ingest and auth endpoints get a stricter limit.
 */
@Component
public class RateLimitFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(RateLimitFilter.class);

    @Value("${app.rate-limit.capacity:100}")
    private int capacity;

    @Value("${app.rate-limit.refill-tokens:100}")
    private int refillTokens;

    @Value("${app.rate-limit.refill-minutes:1}")
    private int refillMinutes;

    @Value("${app.rate-limit.auth-capacity:20}")
    private int authCapacity;

    /** Standard bucket per IP. */
    private final Map<String, Bucket> buckets = new ConcurrentHashMap<>();

    /** Stricter bucket for auth and transaction ingest. */
    private final Map<String, Bucket> strictBuckets = new ConcurrentHashMap<>();

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getRequestURI();
        // Only rate-limit API endpoints; allow health-check and static resources
        return !path.startsWith("/api/");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain)
            throws ServletException, IOException {

        String ip = resolveClientIp(request);
        String path = request.getRequestURI();

        Bucket bucket = isStrictEndpoint(path)
                ? strictBuckets.computeIfAbsent(ip, k -> buildBucket(authCapacity, authCapacity))
                : buckets.computeIfAbsent(ip, k -> buildBucket(capacity, refillTokens));

        if (bucket.tryConsume(1)) {
            filterChain.doFilter(request, response);
        } else {
            log.warn("RATE_LIMIT_EXCEEDED ip={} path={}", ip, path);
            response.setStatus(429);
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            response.getWriter().write(
                    "{\"code\":\"RATE_LIMIT_EXCEEDED\","
                    + "\"message\":\"Too many requests. Please slow down.\"}");
        }
    }

    private Bucket buildBucket(int cap, int refill) {
        Bandwidth limit = Bandwidth.classic(
                cap, Refill.intervally(refill, Duration.ofMinutes(refillMinutes)));
        return Bucket.builder().addLimit(limit).build();
    }

    private boolean isStrictEndpoint(String path) {
        return path.startsWith("/api/auth/login")
                || path.startsWith("/api/auth/mfa")
                || path.startsWith("/api/transactions/ingest");
    }

    private String resolveClientIp(HttpServletRequest request) {
        String xff = request.getHeader("X-Forwarded-For");
        if (xff != null && !xff.isBlank()) {
            return xff.split(",")[0].trim();
        }
        String realIp = request.getHeader("X-Real-IP");
        if (realIp != null && !realIp.isBlank()) {
            return realIp.trim();
        }
        return request.getRemoteAddr();
    }
}
