package com.micaftic.morpher.core.model.lifecycle;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.PriorityBlockingQueue;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.*;

class LocalModelLifecycleTest {

    @Test
    void priorityQueueOrdersSelectedBeforeHoverWarmupAndBackground() {
        PriorityBlockingQueue<Runnable> queue = new PriorityBlockingQueue<>(16, PrioritizedModelTask.EXECUTOR_COMPARATOR);
        List<String> executed = new ArrayList<>();

        queue.add(new PrioritizedModelTask(ModelLoadPriority.BACKGROUND_PRELOAD, () -> executed.add("bg-1")));
        queue.add(new PrioritizedModelTask(ModelLoadPriority.VISIBLE_PAGE_WARMUP, () -> executed.add("warm-1")));
        queue.add(new PrioritizedModelTask(ModelLoadPriority.BACKGROUND_PRELOAD, () -> executed.add("bg-2")));
        queue.add(new PrioritizedModelTask(ModelLoadPriority.INTERACTIVE_HOVER, () -> executed.add("hover-1")));
        queue.add(new PrioritizedModelTask(ModelLoadPriority.CRITICAL_SELECTED, () -> executed.add("selected-1")));
        queue.add(new PrioritizedModelTask(ModelLoadPriority.CRITICAL_SELECTED, () -> executed.add("selected-2")));

        while (!queue.isEmpty()) {
            queue.poll().run();
        }
        assertEquals(List.of("selected-1", "selected-2", "hover-1", "warm-1", "bg-1", "bg-2"), executed);
    }

    @Test
    void reloadBackoffGrowsExponentiallyAndResetsOnNewSourceOrClear() {
        ModelReloadBackoff<String> backoff = new ModelReloadBackoff<>();
        Object srcA = new Object();
        Object srcB = new Object();
        assertTrue(backoff.allows("m1", srcA, 1_000L));

        backoff.failed("m1", srcA, 1_000L);
        assertFalse(backoff.allows("m1", srcA, 2_500L));
        assertTrue(backoff.allows("m1", srcA, 3_000L));

        backoff.failed("m1", srcA, 3_000L);
        assertFalse(backoff.allows("m1", srcA, 6_000L));
        assertTrue(backoff.allows("m1", srcA, 7_000L));

        // Replacement source resets backoff immediately.
        assertTrue(backoff.allows("m1", srcB, 3_100L));

        backoff.clear("m1");
        assertTrue(backoff.allows("m1", srcA, 3_100L));
    }

    @Test
    void scanRevisionAndKeyedLeaseInvalidateStaleWork() {
        ModelScanRevision revision = new ModelScanRevision();
        long rev1 = revision.begin();
        long rev2 = revision.begin();
        AtomicBoolean applied = new AtomicBoolean();
        assertFalse(revision.runIfCurrent(rev1, () -> applied.set(true)));
        assertFalse(applied.get());
        assertTrue(revision.runIfCurrent(rev2, () -> applied.set(true)));
        assertTrue(applied.get());

        KeyedRequestLeaseRegistry<String> leases = new KeyedRequestLeaseRegistry<>();
        var lease1 = leases.begin("alice");
        assertNotNull(lease1);
        assertNull(leases.begin("alice"));
        var lease2 = leases.forceBegin("alice");
        assertFalse(leases.isCurrent(lease1));
        assertTrue(leases.isCurrent(lease2));
        assertFalse(leases.complete(lease1));
        assertTrue(leases.complete(lease2));
        assertFalse(leases.isInFlight("alice"));
    }
}
