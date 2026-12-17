package com.micaftic.morpher.mixin.client;

import com.micaftic.morpher.client.renderer.preview.pip.YsmPreviewPipRenderer;
import net.minecraft.client.gui.render.GuiRenderer;
import net.minecraft.client.gui.render.pip.PictureInPictureRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

import java.util.ArrayList;
import java.util.List;

/**
 * Registers the mod's own picture-in-picture renderer with the GUI renderer.
 *
 * <p>26.4 builds {@code GuiRenderer} with a fixed renderer list. Fabric exposes no event for it
 * and NeoForge's {@code RegisterPictureInPictureRenderersEvent} only covers the NeoForge side,
 * so the list is extended here for both loaders.</p>
 */
@Mixin(GuiRenderer.class)
public class GuiRendererMixin {

    @ModifyVariable(method = "<init>", at = @At("HEAD"), argsOnly = true)
    private static List<PictureInPictureRenderer<?>> ysm$addPreviewRenderer(List<PictureInPictureRenderer<?>> renderers) {
        List<PictureInPictureRenderer<?>> extended = new ArrayList<>(renderers);
        extended.add(YsmPreviewPipRenderer.INSTANCE);
        return extended;
    }

    @org.spongepowered.asm.mixin.injection.Inject(method = "preparePictureInPicture", at = @At("HEAD"))
    private void ysm$beginPreviewFrame(org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
        YsmPreviewPipRenderer.INSTANCE.beginFrame();
    }

    @org.spongepowered.asm.mixin.injection.Inject(method = "preparePictureInPicture", at = @At("RETURN"))
    private void ysm$endPreviewFrame(org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
        YsmPreviewPipRenderer.INSTANCE.endFrame();
    }
}
