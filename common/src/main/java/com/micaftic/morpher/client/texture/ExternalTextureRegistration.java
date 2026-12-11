package com.micaftic.morpher.client.texture;

import net.minecraft.client.renderer.texture.ExternalTextureProvider;
import net.minecraft.client.renderer.texture.TextureHandle;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.resources.Identifier;

/**
 * Registers an already-created {@link TextureHandle} with the vanilla texture manager.
 *
 * <p>26.4 removed {@code TextureManager.register(Identifier, AbstractTexture)}: the manager
 * now stores a {@code TextureProvider} per path. {@link ExternalTextureProvider} exists for
 * exactly this case — a handle owned by someone else — so registration is a thin wrapper.</p>
 */
public final class ExternalTextureRegistration {

    private ExternalTextureRegistration() {
    }

    public static void register(TextureManager textureManager, Identifier location, TextureHandle handle) {
        textureManager.registerProvider(location, new ExternalTextureProvider(handle, (id, path) -> {
            // External textures are owned by the model cache; nothing to dump.
        }));
    }
}
