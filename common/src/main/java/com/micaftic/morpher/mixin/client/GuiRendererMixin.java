package com.micaftic.morpher.mixin.client;

import com.micaftic.morpher.client.renderer.preview.GuiEntityPreviewCache;
import net.minecraft.client.gui.render.GuiRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GuiRenderer.class)
public class GuiRendererMixin {

    @Inject(method = "preparePictureInPicture", at = @At("HEAD"))
    private void ysm$beginPreviewFrame(CallbackInfo ci) {
        GuiEntityPreviewCache.beginFrame();
    }

    @Inject(method = "preparePictureInPicture", at = @At("RETURN"))
    private void ysm$endPreviewFrame(CallbackInfo ci) {
        GuiEntityPreviewCache.endFrame();
    }

    @Inject(method = "close", at = @At("HEAD"))
    private void ysm$closePreviewPool(CallbackInfo ci) {
        GuiEntityPreviewCache.clear();
    }
}
