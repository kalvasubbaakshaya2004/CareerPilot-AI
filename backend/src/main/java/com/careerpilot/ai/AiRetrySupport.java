package com.careerpilot.ai;

import com.careerpilot.common.AiServiceException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import java.util.Set;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * Bounded retry helper with exponential backoff for transient AI provider failures.
 * Retries only HTTP 429, 502, 503, 504 and network/timeout RestClientExceptions.
 */
final class AiRetrySupport {

    private static final Logger log = LoggerFactory.getLogger(AiRetrySupport.class);
    private static final Set<Integer> RETRYABLE_STATUS_CODES = Set.of(429, 502, 503, 504);

    @FunctionalInterface
    interface Sleeper {
        void sleep(long millis) throws InterruptedException;
    }

    private AiRetrySupport() {
    }

    static boolean isRetryableStatus(int statusCode) {
        return RETRYABLE_STATUS_CODES.contains(statusCode);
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

        for (int attempt = 0; attempt <= maxRetries; attempt++) {
            try {
                return requestCall.get();
            } catch (RestClientResponseException ex) {
                int statusCode = ex.getStatusCode().value();
                if (!isRetryableStatus(statusCode) || attempt == maxRetries) {
                    throw responseExceptionMapper.apply(ex);
                }
                long delayMs = baseDelayMs * (1L << attempt);
                log.warn("AI provider '{}' returned transient HTTP {} (attempt {}/{}). Retrying in {} ms.",
                        providerName, statusCode, attempt + 1, maxRetries + 1, delayMs);
                sleepBeforeRetry(providerName, delayMs, sleeper, responseExceptionMapper.apply(ex));
            } catch (RestClientException ex) {
                if (attempt == maxRetries) {
                    throw transportExceptionMapper.apply(ex);
                }
                long delayMs = baseDelayMs * (1L << attempt);
                log.warn("AI provider '{}' encountered transport/timeout error (attempt {}/{}). Retrying in {} ms.",
                        providerName, attempt + 1, maxRetries + 1, delayMs);
                sleepBeforeRetry(providerName, delayMs, sleeper, transportExceptionMapper.apply(ex));
            }
        }
        throw new AiServiceException("AI provider '" + providerName + "' failed after retries.", HttpStatus.BAD_GATEWAY);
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
