package com.micaftic.morpher.client.renderer.preview.pip;

import com.micaftic.morpher.client.render.RenderContext;
import com.micaftic.morpher.core.gpu.VulkanBoneArena;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.gui.render.pip.PictureInPictureRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;

/**
 * Self-owned picture-in-picture renderer for Fox Model Loader previews.
 *
 * <p>Before 26.4 the mod piggybacked on vanilla's {@code GuiEntityRenderer} and cancelled its
 * draw through a mixin. 26.4 keeps that renderer, but the mod's models are not vanilla
 * {@code EntityRenderer}s, so the port now registers its own renderer and submits
 * {@link YsmPreviewRenderState} directly. Vanilla's entity pipeline is left untouched.</p>
 */
public final class YsmPreviewPipRenderer extends PictureInPictureRenderer<YsmPreviewRenderState> {

    public static final YsmPreviewPipRenderer INSTANCE = new YsmPreviewPipRenderer();

    private YsmPreviewPipRenderer() {
    }

    @Override
    public Class<YsmPreviewRenderState> getRenderStateClass() {
        return YsmPreviewRenderState.class;
    }

    @Override
    protected void renderToTexture(YsmPreviewRenderState state, PoseStack poseStack, SubmitNodeCollector collector) {
        boolean previous = RenderContext.isModelPreview();
        RenderContext.setModelPreview(true);
        VulkanBoneArena.beginPreviewFrame();
        poseStack.pushPose();
        try {
            state.request().render(poseStack, collector, null);
        } finally {
            poseStack.popPose();
            VulkanBoneArena.endPreviewFrame();
            RenderContext.setModelPreview(previous);
        }
    }

    /**
     * Vertical origin of the model inside the picture-in-picture texture.
     *
     * <p>{@code PictureInPictureRenderer} defaults to the full texture height (model pinned to
     * the bottom edge); the vanilla entity renderer uses half the height so the model is centred
     * and grows upwards. Previews were authored against that behaviour, so match it.</p>
     */
    @Override
    protected float getTranslateY(int height, int guiScale) {
        return height / 2.0f;
    }

    @Override
    protected String getTextureLabel() {
        return "foxmodelloader_model_preview";
    }
}
