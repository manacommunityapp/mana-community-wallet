package com.manacommunity.wallet.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.concurrent.Callable;

/**
 * Resilient retry executor with exponential backoff for transient gateway failures.
 */
@Slf4j
@Component
public class PaymentRetryExecutor {

    public <T> T executeWithRetry(String operationName, int maxAttempts, long initialBackoffMs, Callable<T> callable) throws Exception {
        int attempt = 0;
        long currentBackoff = initialBackoffMs;
        Exception lastException = null;

        while (attempt < maxAttempts) {
            attempt++;
            try {
                return callable.call();
            } catch (Exception e) {
                lastException = e;
                log.warn("[RETRY] {} failed on attempt {}/{}: {}", operationName, attempt, maxAttempts, e.getMessage());
                if (attempt >= maxAttempts) {
                    break;
                }
                try {
                    Thread.sleep(currentBackoff);
                } catch (InterruptedException ie) {
                    Thread.currentThread().interrupt();
                    throw ie;
                }
                currentBackoff *= 2; // exponential backoff
            }
        }
        log.error("[RETRY EXHAUSTED] {} failed after {} attempts", operationName, maxAttempts);
        throw lastException != null ? lastException : new RuntimeException("Operation failed after retries: " + operationName);
    }
}
