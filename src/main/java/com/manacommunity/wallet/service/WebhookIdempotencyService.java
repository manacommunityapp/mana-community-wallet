package com.manacommunity.wallet.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Ensures payment gateway callbacks and webhooks are processed with strict idempotency.
 * Guards against duplicate network deliveries and concurrent replay attacks.
 */
@Slf4j
@Service
public class WebhookIdempotencyService {

    private final Set<String> processedEventIds = ConcurrentHashMap.newKeySet();
    private final Map<String, Object> inFlightLocks = new ConcurrentHashMap<>();

    /**
     * Checks if the event has already been successfully processed.
     */
    public synchronized boolean isEventProcessed(String eventId) {
        if (eventId == null || eventId.trim().isEmpty()) {
            return false;
        }
        return processedEventIds.contains(eventId);
    }

    /**
     * Marks an event as successfully processed.
     */
    public synchronized void markEventProcessed(String eventId) {
        if (eventId != null && !eventId.trim().isEmpty()) {
            processedEventIds.add(eventId);
            inFlightLocks.remove(eventId);
            log.info("[IDEMPOTENCY] Event {} recorded as processed", eventId);
        }
    }

    /**
     * Attempts to acquire an execution lock for an in-flight event.
     * Returns true if lock acquired (first arrival), false if already processing or completed.
     */
    public synchronized boolean tryAcquireLock(String eventId) {
        if (eventId == null || eventId.trim().isEmpty()) {
            return true;
        }
        if (processedEventIds.contains(eventId)) {
            return false; // Already completed
        }
        return inFlightLocks.putIfAbsent(eventId, Boolean.TRUE) == null;
    }

    /**
     * Releases lock if processing failed so it can be retried.
     */
    public synchronized void releaseLock(String eventId) {
        if (eventId != null) {
            inFlightLocks.remove(eventId);
        }
    }

    public synchronized void clear() {
        processedEventIds.clear();
        inFlightLocks.clear();
    }
}
