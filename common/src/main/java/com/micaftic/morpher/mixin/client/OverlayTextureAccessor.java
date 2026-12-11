package com.micaftic.morpher.mixin.client;

import com.mojang.renderpearl.api.textures.GpuTextureView;
import net.minecraft.client.renderer.texture.OverlayTexture;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * Exposes the overlay texture view that Minecraft 26.4 made private.
 *
 * <p>26.4 turned {@code OverlayTexture} into a plain holder of a device texture with no
 * accessor, but the entity pipelines still sample it as {@code Sampler1}. Mod-side render
 * paths that build their own render pass cannot bind the overlay without it.</p>
 */
@Mixin(OverlayTexture.class)
public interface OverlayTextureAccessor {

    @Accessor("textureView")
    GpuTextureView ysm$textureView();
}
