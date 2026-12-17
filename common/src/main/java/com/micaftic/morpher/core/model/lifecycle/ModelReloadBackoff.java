package com.micaftic.morpher.core.model.lifecycle;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

/**
 * Exponential retry backoff for failing model reloads, keyed by model ID and source identity.
 */
public final class ModelReloadBackoff<K> {

    private static final long INITIAL_DELAY_MILLIS = 2_000L;
    private static final long MAX_DELAY_MILLIS = 60_000L;

    private final Map<K, Failure> failures = new HashMap<>();

    private record Failure(Object source, long failedAtMillis, long delayMillis) { }

    public synchronized boolean allows(K key, Object source, long nowMillis) {
        Failure failure = this.failures.get(key);
        return failure == null || failure.source != source
                || nowMillis - failure.failedAtMillis >= failure.delayMillis;
    }

    public synchronized void failed(K key, Object source, long nowMillis) {
        Objects.requireNonNull(key, "key");
        Objects.requireNonNull(source, "source");
        Failure previous = this.failures.get(key);
        long delay = previous != null && previous.source == source
                ? Math.min(MAX_DELAY_MILLIS, previous.delayMillis * 2L)
                : INITIAL_DELAY_MILLIS;
        this.failures.put(key, new Failure(source, nowMillis, delay));
    }

    public synchronized void clear(K key) {
        this.failures.remove(key);
    }

    public synchronized void clearAll() {
        this.failures.clear();
    }
}
