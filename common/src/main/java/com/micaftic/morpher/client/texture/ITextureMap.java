package com.micaftic.morpher.client.texture;

import com.micaftic.morpher.core.compat.oculus.ShadersTextureType;
import net.minecraft.client.renderer.texture.TextureHandle;

import java.util.Map;

/**
 * A texture handle that carries optional PBR/suffix variants (normal, specular, ...).
 *
 * <p>26.4 replaced {@code AbstractTexture} with {@link TextureHandle}; the suffix map
 * follows that type.</p>
 */
public interface ITextureMap {
    Map<ShadersTextureType, ? extends TextureHandle> getSuffixTextures();
}
