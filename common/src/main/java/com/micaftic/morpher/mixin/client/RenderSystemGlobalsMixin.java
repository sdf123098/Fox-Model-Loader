package com.micaftic.morpher.mixin.client;

import com.micaftic.morpher.core.gpu.Blaze3DRenderPath;
import com.micaftic.morpher.core.gpu.GlobalsUniformBinder;
import com.micaftic.morpher.core.gpu.VulkanBoneArena;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.commands.RenderPass;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(RenderSystem.class)
public class RenderSystemGlobalsMixin {
    @Inject(method = "bindDefaultUniforms", at = @At("HEAD"))
    private static void fmlr$ensureGlobals(RenderPass pass, CallbackInfo callback) {
        GlobalsUniformBinder.ensureBound();
    }

    @Inject(method = "shutdownRenderer", at = @At("HEAD"))
    private static void fmlr$beforeShutdownRenderer(CallbackInfo callback) {
        Blaze3DRenderPath.disposeAll();
        VulkanBoneArena.close();
        GlobalsUniformBinder.close();
        GlobalsUniformBinder.finishOpenGlIfActive();
    }
}
