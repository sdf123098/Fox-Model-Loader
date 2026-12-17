package com.micaftic.morpher.core.model.lifecycle;

/**
 * Monotonic revision gate for asynchronous local model catalog scans.
 */
public final class ModelScanRevision {

    private long current;

    public synchronized long begin() {
        return ++this.current;
    }

    public synchronized long invalidate() {
        return ++this.current;
    }

    public synchronized boolean isCurrent(long revision) {
        return this.current == revision;
    }

    public synchronized boolean runIfCurrent(long revision, Runnable apply) {
        if (this.current != revision) {
            return false;
        }
        apply.run();
        return true;
    }
}
