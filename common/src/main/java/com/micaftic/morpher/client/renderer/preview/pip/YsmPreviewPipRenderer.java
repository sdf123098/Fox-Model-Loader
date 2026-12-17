package com.micaftic.morpher.client.renderer.preview.pip;

import com.micaftic.morpher.client.renderer.preview.CardPreviewTexturePool;
import com.micaftic.morpher.core.gpu.VulkanBoneArena;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.gui.render.pip.PictureInPictureRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher;
import net.minecraft.client.renderer.state.gui.GuiRenderState;

/**
 * Picture-in-picture renderer for Fox Model Loader GUI previews on Minecraft 26.4.
 *
 * <p>MC's base {@link PictureInPictureRenderer} owns a single off-screen {@code GpuTexture} and
 * {@code GpuTextureView}. When two model cards have identical dimensions, calling a singleton
 * renderer twice overwrites the first card's texture before {@code GuiRenderer} executes the
 * queued {@code BlitRenderState}s. This coordinator gives each preview slot its own bounded
 * {@link SlotRenderer} from {@link CardPreviewTexturePool} and reuses cached static card frames
 * until their revision or dimensions change.</p>
 */
public final class YsmPreviewPipRenderer extends PictureInPictureRenderer<YsmPreviewRenderState> {

    public static final YsmPreviewPipRenderer INSTANCE = new YsmPreviewPipRenderer();

    private static final long CARD_PREPARE_DEADLINE_NANOS = 3_000_000L;

    private final CardPreviewTexturePool<SlotRenderer> pool =
            new CardPreviewTexturePool<>(CardPreviewTexturePool.DEFAULT_MAX_ENTRIES,
                    CardPreviewTexturePool.DEFAULT_MAX_PIXELS);
    private int ephemeralIndex;
    private boolean frameActive;
    private long lastPrepareNanos;
    private long currentFramePrepareNanos;
    private boolean pendingClear;

    private YsmPreviewPipRenderer() {
    }

    public void beginFrame() {
        if (this.pendingClear) {
            this.pool.clear();
            this.pendingClear = false;
        }
        this.pool.beginFrame();
        this.ephemeralIndex = 0;
        this.frameActive = true;
        this.currentFramePrepareNanos = 0L;
    }

    public void endFrame() {
        this.frameActive = false;
        this.lastPrepareNanos = this.currentFramePrepareNanos;
        if (this.pendingClear) {
            this.pool.clear();
            this.pendingClear = false;
        }
    }

    public void clearPool() {
        if (this.frameActive) {
            this.pendingClear = true;
        } else {
            this.pool.clear();
        }
    }

    public long consumePrepareNanos() {
        long nanos = this.lastPrepareNanos;
        this.lastPrepareNanos = 0L;
        return nanos;
    }

    public boolean needsRefresh(YsmPreviewCacheKey key, int logicalWidth, int logicalHeight, int guiScale) {
        if (key == null) {
            return true;
        }
        int effectiveScale = key.staticCacheable()
                ? CardPreviewTexturePool.clampedScale(guiScale, logicalWidth, logicalHeight)
                : Math.max(1, guiScale);
        int width = Math.max(1, logicalWidth * effectiveScale);
        int height = Math.max(1, logicalHeight * effectiveScale);
        SlotRenderer slot = this.pool.peek(key.slotKey());
        return slot == null || !slot.canReuse(width, height, key.revision());
    }

    @Override
    public void prepare(YsmPreviewRenderState state, GuiRenderState guiRenderState,
                        FeatureRenderDispatcher featureRenderDispatcher, int guiScale) {
        int logicalW = Math.max(1, state.x1() - state.x0());
        int logicalH = Math.max(1, state.y1() - state.y0());
        YsmPreviewCacheKey key = state.cacheKey();
        int effectiveScale = (key != null && key.staticCacheable())
                ? CardPreviewTexturePool.clampedScale(guiScale, logicalW, logicalH)
                : Math.max(1, guiScale);
        int width = logicalW * effectiveScale;
        int height = logicalH * effectiveScale;
        String poolKey = key != null ? key.slotKey() : "ephemeral:" + (this.ephemeralIndex++);
        SlotRenderer slot = this.pool.acquire(poolKey, (long) width * height, SlotRenderer::new);
        if (slot == null) {
            // Budget exhausted during a huge burst: render via singleton fallback without evicting active cards.
            super.prepare(state, guiRenderState, featureRenderDispatcher, effectiveScale);
            return;
        }
        if (key != null && key.staticCacheable() && !key.forceRefresh()
                && slot.canReuse(width, height, key.revision())) {
            slot.blitOnly(state, guiRenderState);
            return;
        }
        if (key != null && key.staticCacheable() && !key.highPriority()
                && slot.hasRenderedSameDimensions(width, height)
                && this.currentFramePrepareNanos >= CARD_PREPARE_DEADLINE_NANOS) {
            // Reuse previous card texture until next frame instead of stalling the UI thread.
            slot.blitOnly(state, guiRenderState);
            return;
        }
        long start = System.nanoTime();
        slot.prepareAndRecord(state, guiRenderState, featureRenderDispatcher, effectiveScale,
                key != null ? key.revision() : 0L, width, height);
        this.currentFramePrepareNanos += Math.max(0L, System.nanoTime() - start);
    }

    @Override
    public Class<YsmPreviewRenderState> getRenderStateClass() {
        return YsmPreviewRenderState.class;
    }

    @Override
    protected void renderToTexture(YsmPreviewRenderState state, PoseStack poseStack, SubmitNodeCollector collector) {
        renderStateToTexture(state, poseStack, collector);
    }

    @Override
    protected float getTranslateY(int height, int guiScale) {
        return height / 2.0f;
    }

    @Override
    protected String getTextureLabel() {
        return "foxmodelloader preview";
    }

    @Override
    public void close() {
        this.pool.clear();
        super.close();
    }

    private static void renderStateToTexture(YsmPreviewRenderState state, PoseStack poseStack, SubmitNodeCollector collector) {
        VulkanBoneArena.beginPreviewFrame();
        try {
            state.request().render(poseStack, collector, null);
        } finally {
            VulkanBoneArena.endPreviewFrame();
        }
    }

    private static final class SlotRenderer extends PictureInPictureRenderer<YsmPreviewRenderState> {
        private boolean rendered;
        private int lastWidth;
        private int lastHeight;
        private long renderedRevision;

        boolean hasRenderedSameDimensions(int width, int height) {
            return this.rendered && this.lastWidth == width && this.lastHeight == height;
        }

        boolean canReuse(int width, int height, long revision) {
            return hasRenderedSameDimensions(width, height) && this.renderedRevision == revision;
        }

        void blitOnly(YsmPreviewRenderState state, GuiRenderState guiRenderState) {
            blitTexture(state, guiRenderState);
        }

        void prepareAndRecord(YsmPreviewRenderState state, GuiRenderState guiRenderState,
                              FeatureRenderDispatcher dispatcher, int scale,
                              long revision, int width, int height) {
            this.rendered = false;
            super.prepare(state, guiRenderState, dispatcher, scale);
            this.rendered = true;
            this.lastWidth = width;
            this.lastHeight = height;
            this.renderedRevision = revision;
        }

        @Override
        protected boolean textureIsReadyToBlit(YsmPreviewRenderState state) {
            // Never trigger vanilla's cross-entity skip unless explicitly handled by blitOnly.
            return false;
        }

        @Override
        public Class<YsmPreviewRenderState> getRenderStateClass() {
            return YsmPreviewRenderState.class;
        }

        @Override
        protected void renderToTexture(YsmPreviewRenderState state, PoseStack poseStack, SubmitNodeCollector collector) {
            renderStateToTexture(state, poseStack, collector);
        }

        @Override
        protected float getTranslateY(int height, int guiScale) {
            return height / 2.0f;
        }

        @Override
        protected String getTextureLabel() {
            return "foxmodelloader slot preview";
        }
    }
}
