package com.micaftic.morpher.client.gui;

/**
 * Delays lazy-load requests while cursor merely sweeps across uncached cards.
 */
public final class LazyCardHoverGate {

    public static final long HOVER_DELAY_MILLIS = 250L;

    private String hoveredId = "";
    private long hoveredSinceMillis;

    public boolean shouldTriggerLoad(String modelId, long nowMillis) {
        if (modelId == null || modelId.isBlank()) {
            reset();
            return false;
        }
        if (!modelId.equals(this.hoveredId)) {
            this.hoveredId = modelId;
            this.hoveredSinceMillis = nowMillis;
            return false;
        }
        return nowMillis - this.hoveredSinceMillis >= HOVER_DELAY_MILLIS;
    }

    public void reset() {
        this.hoveredId = "";
        this.hoveredSinceMillis = 0L;
    }
}
