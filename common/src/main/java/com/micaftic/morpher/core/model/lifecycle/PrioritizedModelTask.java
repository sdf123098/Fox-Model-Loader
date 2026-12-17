package com.micaftic.morpher.core.model.lifecycle;

import java.util.Comparator;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Runnable wrapper carrying a {@link ModelLoadPriority} and monotonic sequence number
 * for deterministic ordering inside a {@code PriorityBlockingQueue}.
 */
public final class PrioritizedModelTask implements Runnable, Comparable<PrioritizedModelTask> {

    private static final AtomicLong SEQUENCE_GENERATOR = new AtomicLong();

    public static final Comparator<Runnable> EXECUTOR_COMPARATOR = (left, right) -> {
        if (left instanceof PrioritizedModelTask a && right instanceof PrioritizedModelTask b) {
            return a.compareTo(b);
        }
        int leftRank = left instanceof PrioritizedModelTask a ? a.priority.rank() : ModelLoadPriority.BACKGROUND_PRELOAD.rank();
        int rightRank = right instanceof PrioritizedModelTask b ? b.priority.rank() : ModelLoadPriority.BACKGROUND_PRELOAD.rank();
        return Integer.compare(leftRank, rightRank);
    };

    private final ModelLoadPriority priority;
    private final long sequence;
    private final Runnable delegate;

    public PrioritizedModelTask(ModelLoadPriority priority, Runnable delegate) {
        this.priority = Objects.requireNonNull(priority, "priority");
        this.delegate = Objects.requireNonNull(delegate, "delegate");
        this.sequence = SEQUENCE_GENERATOR.incrementAndGet();
    }

    public ModelLoadPriority priority() {
        return this.priority;
    }

    public long sequence() {
        return this.sequence;
    }

    @Override
    public void run() {
        this.delegate.run();
    }

    @Override
    public int compareTo(PrioritizedModelTask other) {
        int rankCmp = Integer.compare(this.priority.rank(), other.priority.rank());
        return rankCmp != 0 ? rankCmp : Long.compare(this.sequence, other.sequence);
    }
}
