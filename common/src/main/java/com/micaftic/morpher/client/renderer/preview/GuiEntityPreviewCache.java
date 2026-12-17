package com.micaftic.morpher.client.renderer.preview;

import com.micaftic.morpher.client.renderer.preview.pip.YsmPreviewCacheKey;
import com.micaftic.morpher.mixin.client.PictureInPictureRendererAccessor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.render.pip.GuiEntityRenderer;
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher;
import net.minecraft.client.renderer.state.gui.GuiRenderState;
import net.minecraft.client.renderer.state.gui.pip.GuiEntityRenderState;
import org.jetbrains.annotations.Nullable;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Set;

/**
 * Per-card PIP isolation and static-texture cache for MC 26.2 / 26.3 {@link GuiEntityRenderer}.
 */
public final class GuiEntityPreviewCache {

    private static final long CARD_PREPARE_DEADLINE_NANOS = 3_000_000L;

    private static final Map<Object, YsmPreviewCacheKey> ASSOCIATED_KEYS =
            Collections.synchronizedMap(new IdentityHashMap<>());
    private static final Set<Object> DEDICATED_RENDERERS =
            Collections.synchronizedSet(Collections.newSetFromMap(new IdentityHashMap<>()));
    private static final CardPreviewTexturePool<SlotEntry> POOL =
            new CardPreviewTexturePool<>(CardPreviewTexturePool.DEFAULT_MAX_ENTRIES,
                    CardPreviewTexturePool.DEFAULT_MAX_PIXELS);

    private static int ephemeralIndex;
    private static boolean frameActive;
    private static boolean pendingClear;
    private static long lastPrepareNanos;
    private static long currentFramePrepareNanos;

    private GuiEntityPreviewCache() {
    }

    public static void associate(Object entityRenderState, @Nullable YsmPreviewCacheKey key) {
        if (entityRenderState != null && key != null) {
            ASSOCIATED_KEYS.put(entityRenderState, key);
        }
    }

    public static boolean isDedicatedRenderer(Object renderer) {
        return renderer != null && DEDICATED_RENDERERS.contains(renderer);
    }

    public static void beginFrame() {
        if (pendingClear) {
            POOL.clear();
            pendingClear = false;
        }
        POOL.beginFrame();
        ephemeralIndex = 0;
        frameActive = true;
        currentFramePrepareNanos = 0L;
    }

    public static void endFrame() {
        frameActive = false;
        lastPrepareNanos = currentFramePrepareNanos;
        if (pendingClear) {
            POOL.clear();
            pendingClear = false;
        }
    }

    public static void clear() {
        ASSOCIATED_KEYS.clear();
        if (frameActive) {
            pendingClear = true;
        } else {
            POOL.clear();
        }
    }

    public static long consumePrepareNanos() {
        long nanos = lastPrepareNanos;
        lastPrepareNanos = 0L;
        return nanos;
    }

    public static boolean needsRefresh(@Nullable YsmPreviewCacheKey key, int logicalWidth, int logicalHeight, int guiScale) {
        if (key == null) {
            return true;
        }
        int effectiveScale = key.staticCacheable()
                ? CardPreviewTexturePool.clampedScale(guiScale, logicalWidth, logicalHeight)
                : Math.max(1, guiScale);
        int width = Math.max(1, logicalWidth * effectiveScale);
        int height = Math.max(1, logicalHeight * effectiveScale);
        SlotEntry slot = POOL.peek(key.slotKey());
        return slot == null || !slot.canReuse(width, height, key.revision());
    }

    public static boolean prepare(GuiEntityRenderState state, GuiRenderState guiRenderState,
                                  FeatureRenderDispatcher dispatcher, int guiScale) {
        YsmPreviewCacheKey key = ASSOCIATED_KEYS.remove(state.renderState());
        int logicalW = Math.max(1, state.x1() - state.x0());
        int logicalH = Math.max(1, state.y1() - state.y0());
        int effectiveScale = (key != null && key.staticCacheable())
                ? CardPreviewTexturePool.clampedScale(guiScale, logicalW, logicalH)
                : Math.max(1, guiScale);
        int width = logicalW * effectiveScale;
        int height = logicalH * effectiveScale;
        String poolKey = key != null ? key.slotKey() : "ephemeral:" + (ephemeralIndex++);
        SlotEntry slot = POOL.acquire(poolKey, (long) width * height, SlotEntry::new);
        if (slot == null) {
            return false;
        }
        if (key != null && key.staticCacheable() && !key.forceRefresh()
                && slot.canReuse(width, height, key.revision())) {
            ((PictureInPictureRendererAccessor) (Object) slot.renderer).ysm$blitTexture(state, guiRenderState);
            return true;
        }
        if (key != null && key.staticCacheable() && !key.highPriority()
                && slot.hasRenderedSameDimensions(width, height)
                && currentFramePrepareNanos >= CARD_PREPARE_DEADLINE_NANOS) {
            ((PictureInPictureRendererAccessor) (Object) slot.renderer).ysm$blitTexture(state, guiRenderState);
            return true;
        }
        long start = System.nanoTime();
        slot.prepare(state, guiRenderState, dispatcher, effectiveScale,
                key != null ? key.revision() : 0L, width, height);
        currentFramePrepareNanos += Math.max(0L, System.nanoTime() - start);
        return true;
    }

    private static final class SlotEntry implements AutoCloseable {
        final GuiEntityRenderer renderer;
        boolean rendered;
        int lastWidth;
        int lastHeight;
        long renderedRevision;

        SlotEntry() {
            this.renderer = new GuiEntityRenderer(Minecraft.getInstance().getEntityRenderDispatcher());
            DEDICATED_RENDERERS.add(this.renderer);
        }

        boolean hasRenderedSameDimensions(int width, int height) {
            return this.rendered && this.lastWidth == width && this.lastHeight == height;
        }

        boolean canReuse(int width, int height, long revision) {
            return hasRenderedSameDimensions(width, height) && this.renderedRevision == revision;
        }

        void prepare(GuiEntityRenderState state, GuiRenderState guiRenderState,
                     FeatureRenderDispatcher dispatcher, int scale,
                     long revision, int width, int height) {
            this.rendered = false;
            this.renderer.prepare(state, guiRenderState, dispatcher, scale);
            this.rendered = true;
            this.lastWidth = width;
            this.lastHeight = height;
            this.renderedRevision = revision;
        }

        @Override
        public void close() {
            DEDICATED_RENDERERS.remove(this.renderer);
            this.renderer.close();
        }
    }
}
