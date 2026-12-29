package com.careerpilot.ai;

import com.careerpilot.common.AiServiceException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * Bounded retry helper with monotonic end-to-end deadline awareness and sanitized timing logs.
 * Retries HTTP 502, 503, 504, and transient network errors. HTTP 429 is retried only when
 * {@code careerpilot.ai.retry-on-rate-limit=true}; in production it fails over immediately to the
 * next configured provider to avoid retry storms and >2 minute waits.
 */
final class AiRetrySupport {

    private static final Logger log = LoggerFactory.getLogger(AiRetrySupport.class);
    private static final Set<Integer> TRANSIENT_SERVER_STATUS_CODES = Set.of(502, 503, 504);
    private static final long MIN_RETRY_BUDGET_MS = 1_500L;
    private static final ThreadLocal<Long> DEADLINE_NS = new ThreadLocal<>();

    @FunctionalInterface
    interface Sleeper {
        void sleep(long millis) throws InterruptedException;
    }

    private AiRetrySupport() {
    }

    static <T> T callWithDeadline(long deadlineMs, Supplier<T> action) {
        Long prev = DEADLINE_NS.get();
        long targetNs = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(Math.max(1_000L, deadlineMs));
        DEADLINE_NS.set(targetNs);
        try {
            return action.get();
        } finally {
            if (prev == null) {
                DEADLINE_NS.remove();
            } else {
                DEADLINE_NS.set(prev);
            }
        }
    }

    static long remainingMs() {
        Long deadline = DEADLINE_NS.get();
        if (deadline == null) {
            return Long.MAX_VALUE;
        }
        return Math.max(0L, TimeUnit.NANOSECONDS.toMillis(deadline - System.nanoTime()));
    }

    static boolean isRetryableStatus(int statusCode, boolean retryOnRateLimit) {
        if (statusCode == 429) {
            return retryOnRateLimit;
        }
        return TRANSIENT_SERVER_STATUS_CODES.contains(statusCode);
    }

    static String executeWithRetry(
            String providerName,
            AiProperties properties,
            Sleeper sleeper,
            Supplier<String> requestCall,
            Function<RestClientResponseException, AiServiceException> responseExceptionMapper,
            Function<RestClientException, AiServiceException> transportExceptionMapper) {

        int maxRetries = Math.max(0, properties.getMaxRetries());
        long baseDelayMs = Math.max(0L, properties.getRetryDelayMs());
        boolean retryOn429 = properties.isRetryOnRateLimit();

        for (int attempt = 0; attempt <= maxRetries; attempt++) {
            long remBefore = remainingMs();
            if (attempt > 0 && remBefore < MIN_RETRY_BUDGET_MS) {
                throw new AiServiceException(
                        "AI deadline exceeded before retry on provider '" + providerName + "'.",
                        HttpStatus.GATEWAY_TIMEOUT
                );
            }
            long attemptStartNs = System.nanoTime();
            try {
                String result = requestCall.get();
                long elapsed = elapsedMs(attemptStartNs);
                log.info("[AI-ATTEMPT] provider={} attempt={} status=200 ms={} remainingMs={}",
                        providerName, attempt + 1, elapsed, formatRemaining(remainingMs()));
                return result;
            } catch (RestClientResponseException ex) {
                long elapsed = elapsedMs(attemptStartNs);
                int statusCode = ex.getStatusCode().value();
                long remAfter = remainingMs();
                log.warn("[AI-ATTEMPT] provider={} attempt={} status={} ms={} remainingMs={}",
                        providerName, attempt + 1, statusCode, elapsed, formatRemaining(remAfter));
                if (!isRetryableStatus(statusCode, retryOn429) || attempt == maxRetries) {
                    throw responseExceptionMapper.apply(ex);
                }
                long delayMs = baseDelayMs * (1L << attempt);
                if (remAfter < delayMs + MIN_RETRY_BUDGET_MS) {
                    log.warn("[AI-ATTEMPT] provider={} skipping retry due to deadline budget (remainingMs={})",
                            providerName, remAfter);
                    throw responseExceptionMapper.apply(ex);
                }
                log.warn("AI provider '{}' returned transient HTTP {} (attempt {}/{}). Retrying in {} ms.",
                        providerName, statusCode, attempt + 1, maxRetries + 1, delayMs);
                sleepBeforeRetry(providerName, delayMs, sleeper, responseExceptionMapper.apply(ex));
            } catch (RestClientException ex) {
                long elapsed = elapsedMs(attemptStartNs);
                long remAfter = remainingMs();
                log.warn("[AI-ATTEMPT] provider={} attempt={} status=TRANSPORT_ERR err={} ms={} remainingMs={}",
                        providerName, attempt + 1, ex.getClass().getSimpleName(), elapsed, formatRemaining(remAfter));
                if (attempt == maxRetries) {
                    throw transportExceptionMapper.apply(ex);
                }
                long delayMs = baseDelayMs * (1L << attempt);
                if (remAfter < delayMs + MIN_RETRY_BUDGET_MS) {
                    log.warn("[AI-ATTEMPT] provider={} skipping transport retry due to deadline budget (remainingMs={})",
                            providerName, remAfter);
                    throw transportExceptionMapper.apply(ex);
                }
                log.warn("AI provider '{}' encountered transport/timeout error (attempt {}/{}). Retrying in {} ms.",
                        providerName, attempt + 1, maxRetries + 1, delayMs);
                sleepBeforeRetry(providerName, delayMs, sleeper, transportExceptionMapper.apply(ex));
            }
        }
        throw new AiServiceException("AI provider '" + providerName + "' failed after retries.", HttpStatus.BAD_GATEWAY);
    }

    private static long elapsedMs(long startNs) {
        return Math.max(0L, (System.nanoTime() - startNs) / 1_000_000L);
    }

    private static String formatRemaining(long remaining) {
        return remaining == Long.MAX_VALUE ? "unbounded" : String.valueOf(remaining);
    }

    private static void sleepBeforeRetry(
            String providerName,
            long delayMs,
            Sleeper sleeper,
            AiServiceException failureToPropagate) {
        if (delayMs <= 0L) {
            return;
        }
        try {
            sleeper.sleep(delayMs);
        } catch (InterruptedException ie) {
            Thread.currentThread().interrupt();
            log.warn("Retry wait interrupted for AI provider '{}'.", providerName);
            throw failureToPropagate;
        }
    }
}
