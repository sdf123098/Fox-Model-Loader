package com.micaftic.morpher.core.model.lifecycle;

/**
 * Scheduling priority for client model parsing/loading tasks.
 * Lower rank executes earlier.
 */
public enum ModelLoadPriority {
    /** User clicked/applied model, restored persisted selection, or equipped player model. */
    CRITICAL_SELECTED(0),
    /** Card hovered past the hover dwell gate or detail view inspection. */
    INTERACTIVE_HOVER(1),
    /** Visible cards on the current model grid page (progressive warmup). */
    VISIBLE_PAGE_WARMUP(2),
    /** Startup local catalog preloading and background disk cache prewarming. */
    BACKGROUND_PRELOAD(3);

    private final int rank;

    ModelLoadPriority(int rank) {
        this.rank = rank;
    }

    public int rank() {
        return this.rank;
    }
}
