package com.micaftic.morpher.mixin.client;

import com.micaftic.morpher.client.renderer.preview.GuiEntityPreviewCache;
import net.minecraft.client.gui.render.pip.GuiEntityRenderer;
import net.minecraft.client.gui.render.pip.PictureInPictureRenderer;
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher;
import net.minecraft.client.renderer.state.gui.GuiRenderState;
import net.minecraft.client.renderer.state.gui.pip.GuiEntityRenderState;
import net.minecraft.client.renderer.state.gui.pip.PictureInPictureRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PictureInPictureRenderer.class)
public abstract class PictureInPictureRendererMixin {

    @Inject(method = "prepare", at = @At("HEAD"), cancellable = true)
    private void ysm$isolateEntityPreview(PictureInPictureRenderState state, GuiRenderState guiRenderState,
                                          FeatureRenderDispatcher dispatcher, int guiScale, CallbackInfo ci) {
        if (!GuiEntityPreviewCache.isDedicatedRenderer(this)
                && (Object) this instanceof GuiEntityRenderer
                && state instanceof GuiEntityRenderState entityState
                && GuiEntityPreviewCache.prepare(entityState, guiRenderState, dispatcher, guiScale)) {
            ci.cancel();
        }
    }
}
