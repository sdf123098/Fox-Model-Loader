package com.micaftic.morpher.core.model.lifecycle;

import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Tracks one active request lease per key so stale or superseded loads cannot clobber newer ones.
 */
public final class KeyedRequestLeaseRegistry<K> {

    private final AtomicLong nextId = new AtomicLong();
    private final ConcurrentHashMap<K, Lease<K>> inFlight = new ConcurrentHashMap<>();

    public Lease<K> begin(K key) {
        Objects.requireNonNull(key, "key");
        Lease<K> lease = new Lease<>(key, this.nextId.incrementAndGet());
        return this.inFlight.putIfAbsent(key, lease) == null ? lease : null;
    }

    /** Replaces any existing lease for {@code key} and returns a newly active owner lease. */
    public Lease<K> forceBegin(K key) {
        Objects.requireNonNull(key, "key");
        Lease<K> lease = new Lease<>(key, this.nextId.incrementAndGet());
        this.inFlight.put(key, lease);
        return lease;
    }

    public boolean isCurrent(Lease<K> lease) {
        return lease != null && this.inFlight.get(lease.key) == lease;
    }

    public boolean complete(Lease<K> lease) {
        return isCurrent(lease) && this.inFlight.remove(lease.key, lease);
    }

    public boolean invalidate(K key) {
        return this.inFlight.remove(Objects.requireNonNull(key, "key")) != null;
    }

    public boolean isInFlight(K key) {
        return key != null && this.inFlight.containsKey(key);
    }

    public boolean isAnyInFlight() {
        return !this.inFlight.isEmpty();
    }

    public void clearAll() {
        this.inFlight.clear();
    }

    public static final class Lease<K> {
        private final K key;
        private final long id;

        private Lease(K key, long id) {
            this.key = key;
            this.id = id;
        }

        public K key() {
            return this.key;
        }

        public long id() {
            return this.id;
        }
    }
}
