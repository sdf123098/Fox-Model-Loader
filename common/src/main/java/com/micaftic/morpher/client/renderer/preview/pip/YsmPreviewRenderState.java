package com.micaftic.morpher.client.renderer.preview.pip;

import com.micaftic.morpher.client.renderer.preview.PreviewRenderBridge;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.renderer.state.gui.pip.PictureInPictureRenderState;

/**
 * GUI render state for a Fox Model Loader model preview.
 *
 * <p>Minecraft 26.4 draws entity/3D content inside a screen through picture-in-picture
 * renderers: the screen submits a render state, and the {@code GuiRenderer} later renders it
 * into an off-screen texture. This state carries the deferred draw request produced by
 * {@code GuiModelRenderer} so {@link YsmPreviewPipRenderer} can render it.</p>
 */
public final class YsmPreviewRenderState implements PictureInPictureRenderState {

    private final int x0;
    private final int y0;
    private final int x1;
    private final int y1;
    private final float scale;
    private final ScreenRectangle scissorArea;
    private final ScreenRectangle bounds;
    private final PreviewRenderBridge.QueuedPreview request;
    private final YsmPreviewCacheKey cacheKey;

    public YsmPreviewRenderState(int x0, int y0, int x1, int y1, float scale,
                                 ScreenRectangle scissorArea, PreviewRenderBridge.QueuedPreview request) {
        this(x0, y0, x1, y1, scale, scissorArea, request, null);
    }

    public YsmPreviewRenderState(int x0, int y0, int x1, int y1, float scale,
                                 ScreenRectangle scissorArea, PreviewRenderBridge.QueuedPreview request,
                                 YsmPreviewCacheKey cacheKey) {
        this.x0 = x0;
        this.y0 = y0;
        this.x1 = x1;
        this.y1 = y1;
        this.scale = scale;
        this.scissorArea = scissorArea;
        this.bounds = PictureInPictureRenderState.getBounds(x0, y0, x1, y1, scissorArea);
        this.request = request;
        this.cacheKey = cacheKey;
    }

    public PreviewRenderBridge.QueuedPreview request() {
        return this.request;
    }

    public YsmPreviewCacheKey cacheKey() {
        return this.cacheKey;
    }

    @Override
    public int x0() {
        return this.x0;
    }

    @Override
    public int y0() {
        return this.y0;
    }

    @Override
    public int x1() {
        return this.x1;
    }

    @Override
    public int y1() {
        return this.y1;
    }

    @Override
    public float scale() {
        return this.scale;
    }

    @Override
    public ScreenRectangle scissorArea() {
        return this.scissorArea;
    }

    @Override
    public ScreenRectangle bounds() {
        return this.bounds;
    }
}
