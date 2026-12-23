package com.careerpilot.security;

import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Thread-safe fixed-window in-memory rate limiter for single-instance deployments.
 * Not shared across multiple JVMs/containers; see RateLimitProperties Javadoc for distributed options.
 */
@Service
public class RateLimitService {

    private static final int CLEANUP_THRESHOLD = 5000;

    private final RateLimitProperties properties;
    private final ConcurrentHashMap<String, WindowCounter> buckets = new ConcurrentHashMap<>();
    private final AtomicInteger opsSinceCleanup = new AtomicInteger(0);

    public RateLimitService(RateLimitProperties properties) {
        this.properties = properties;
    }

    public RateLimitDecision tryAcquire(String bucketKey, int maxRequests, Duration window) {
        if (!properties.isEnabled() || maxRequests <= 0) {
            return RateLimitDecision.allowed(maxRequests, 0L);
        }

        long nowMs = System.currentTimeMillis();
        long windowMs = Math.max(1000L, window.toMillis());

        if (opsSinceCleanup.incrementAndGet() >= CLEANUP_THRESHOLD) {
            opsSinceCleanup.set(0);
            evictExpired(nowMs);
        }

        WindowCounter counter = buckets.compute(bucketKey, (key, existing) -> {
            if (existing == null || nowMs >= existing.resetAtMs) {
                return new WindowCounter(1, nowMs + windowMs);
            }
            existing.count += 1;
            return existing;
        });

        long retryAfterSeconds = Math.max(1L, (counter.resetAtMs - nowMs + 999L) / 1000L);
        if (counter.count > maxRequests) {
            return RateLimitDecision.blocked(retryAfterSeconds);
        }
        return RateLimitDecision.allowed(Math.max(0, maxRequests - counter.count), retryAfterSeconds);
    }

    public void reset() {
        buckets.clear();
    }

    private void evictExpired(long nowMs) {
        for (Map.Entry<String, WindowCounter> entry : buckets.entrySet()) {
            if (nowMs >= entry.getValue().resetAtMs) {
                buckets.remove(entry.getKey(), entry.getValue());
            }
        }
    }

    private static final class WindowCounter {
        int count;
        final long resetAtMs;

        WindowCounter(int count, long resetAtMs) {
            this.count = count;
            this.resetAtMs = resetAtMs;
        }
    }

    public record RateLimitDecision(boolean allowed, int remaining, long retryAfterSeconds) {
        static RateLimitDecision allowed(int remaining, long resetSeconds) {
            return new RateLimitDecision(true, remaining, resetSeconds);
        }

        static RateLimitDecision blocked(long retryAfterSeconds) {
            return new RateLimitDecision(false, 0, retryAfterSeconds);
        }
    }
}
