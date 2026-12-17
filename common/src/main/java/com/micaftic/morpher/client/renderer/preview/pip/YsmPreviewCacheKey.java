package com.micaftic.morpher.client.renderer.preview.pip;

import java.util.Objects;

/**
 * Isolation and static-cache key for a {@link YsmPreviewRenderState}.
 */
public record YsmPreviewCacheKey(
        String slotKey,
        long revision,
        boolean staticCacheable,
        boolean highPriority,
        boolean forceRefresh
) {
    public YsmPreviewCacheKey {
        Objects.requireNonNull(slotKey, "slotKey");
    }

    public static YsmPreviewCacheKey card(String modelKey, long revision, boolean hoveredOrSelected, boolean forceRefresh) {
        return new YsmPreviewCacheKey("card:" + modelKey, revision, !hoveredOrSelected, hoveredOrSelected, forceRefresh);
    }

    public static YsmPreviewCacheKey live(String slotKey) {
        return new YsmPreviewCacheKey(slotKey, 0L, false, true, true);
    }
}
