package com.micaftic.morpher.client.gui;

/**
 * Per-frame refresh budget for model card 3D previews.
 *
 * <p>Guarantees hovered/selected cards refresh immediately while throttling cold/dirty
 * background cards across frames using EMA render duration and a rotating cursor.</p>
 */
public final class CardPreviewRefreshBudget {

    public static final long FRAME_BUDGET_NANOS = 3_000_000L;
    public static final long ANIMATION_INTERVAL = 33_333_333L;

    private int start;
    private int cursor;
    private int slots;
    private int maxRefreshesThisFrame = 4;
    private int updates;
    private int lastFrameUpdates;
    private int lastRefreshedSlot = -1;
    private int skippedDirtySlot = -1;
    private long frameStartNanos;
    private long workNanos;
    private long emaCardNanos = 400_000L;
    private boolean rotateFirst;

    public void beginFrame(long nowNanos, int visibleSlots, long previousPrepareNanos) {
        this.slots = Math.max(0, visibleSlots);
        if (this.slots == 0) {
            this.cursor = 0;
        } else if (this.skippedDirtySlot >= 0) {
            this.cursor = Math.floorMod(this.skippedDirtySlot, this.slots);
        } else {
            this.cursor = Math.floorMod(this.cursor, this.slots);
        }
        this.start = this.cursor;
        this.updates = 0;
        this.lastFrameUpdates = 0;
        this.lastRefreshedSlot = -1;
        this.skippedDirtySlot = -1;
        this.frameStartNanos = nowNanos;
        this.workNanos = 0L;

        long sample = Math.max(0L, previousPrepareNanos);
        if (sample > 0L && sample > this.emaCardNanos) {
            this.emaCardNanos = (this.emaCardNanos * 3L + sample) / 4L;
        }
        if (this.emaCardNanos > 2_000_000L) {
            this.maxRefreshesThisFrame = 1;
        } else if (this.emaCardNanos > 1_000_000L) {
            this.maxRefreshesThisFrame = 2;
        } else {
            this.maxRefreshesThisFrame = 4;
        }
    }

    public boolean mayRefreshDirty(int slot, boolean priority) {
        if (priority) {
            return true;
        }
        if (this.updates >= this.maxRefreshesThisFrame) {
            markSkipped(slot);
            return false;
        }
        if (this.updates > 0 && (this.workNanos >= FRAME_BUDGET_NANOS
                || System.nanoTime() - this.frameStartNanos >= FRAME_BUDGET_NANOS)) {
            markSkipped(slot);
            return false;
        }
        if (this.slots <= 0 || slot < 0 || slot >= this.slots) {
            return true;
        }
        int window = Math.min(this.slots, this.maxRefreshesThisFrame);
        int offset = Math.floorMod(slot - this.start, this.slots);
        if (offset < window) {
            return true;
        }
        markSkipped(slot);
        return false;
    }

    public boolean mayRefreshDirty(int slot, boolean priority, int totalDirtySlots) {
        if (totalDirtySlots <= this.maxRefreshesThisFrame) {
            return mayRefreshDirty(slot, true);
        }
        return mayRefreshDirty(slot, priority);
    }

    private void markSkipped(int slot) {
        if (this.skippedDirtySlot < 0 && slot >= 0) {
            this.skippedDirtySlot = slot;
        }
    }

    public void recordRefresh(int slot, long elapsedNanos) {
        this.updates++;
        this.lastFrameUpdates = this.updates;
        long clamped = Math.max(0L, elapsedNanos);
        this.workNanos += clamped;
        if (clamped > 0L) {
            this.emaCardNanos = (this.emaCardNanos * 3L + clamped) / 4L;
        }
        if (this.slots > 0 && slot >= 0 && slot < this.slots) {
            this.lastRefreshedSlot = slot;
            if (Math.floorMod(slot - this.start, this.slots) < Math.min(this.slots, this.maxRefreshesThisFrame)) {
                this.cursor = (slot + 1) % this.slots;
            }
        }
    }

    public int maxRefreshesThisFrame() {
        return this.maxRefreshesThisFrame;
    }

    public int cursor() {
        return this.cursor;
    }

    public int lastFrameUpdates() {
        return this.lastFrameUpdates;
    }

    public int firstSlot(int focus) {
        if (focus < 0 || this.slots < 2) {
            return focus;
        }
        this.rotateFirst = !this.rotateFirst;
        return this.rotateFirst ? focus : this.start;
    }

    public static long animationRevision(long nowNanos, int slot, boolean focused) {
        long interval = focused ? 16_666_667L : ANIMATION_INTERVAL;
        return Math.floorDiv(nowNanos + Math.floorMod(slot, 27) * 16_000_000L, interval);
    }
}
