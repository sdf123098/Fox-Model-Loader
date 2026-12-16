package com.micaftic.morpher.core.gpu;

import com.micaftic.morpher.core.render.SmGraphicsBackend;
import com.micaftic.morpher.core.render.SmGraphicsBackendDetector;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GlobalSettingsUniform;
import net.minecraft.world.phys.Vec3;

/**
 * Makes sure the engine-owned {@code Globals} uniform exists before a render pass asks for it.
 */
public final class GlobalsUniformBinder {
    private static GlobalSettingsUniform own;
    private static boolean failing;

    private GlobalsUniformBinder() {}

    /** Called at the head of {@code RenderSystem.bindDefaultUniforms}. */
    public static void ensureBound() {
        if (failing || RenderSystem.getGlobalSettingsUniform() != null) return;
        if (SmGraphicsBackendDetector.currentBackend() != SmGraphicsBackend.VULKAN) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.getWindow() == null) return;
        try {
            if (own == null) own = new GlobalSettingsUniform();
            own.update(mc.getWindow().getWidth(), mc.getWindow().getHeight(), mc.options.glintStrength().get(),
                    0L, mc.getDeltaTracker().getGameTimeDeltaPartialTick(false), 0, Vec3.ZERO, false);
        } catch (RuntimeException | LinkageError failure) {
            failing = true;
        }
    }
}
