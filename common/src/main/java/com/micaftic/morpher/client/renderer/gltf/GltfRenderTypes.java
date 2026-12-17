package com.micaftic.morpher.client.renderer.gltf;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.Util;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;

import java.util.function.Function;

/** Render types owned by the independent glTF renderer. */
public final class GltfRenderTypes {
    private static final Function<Key, RenderType> CACHE = Util.memoize(GltfRenderTypes::create);

    private GltfRenderTypes() {
    }

    /** The only primitive topology accepted by the glTF render adapter. */
    public static VertexFormat.Mode topology() {
        return VertexFormat.Mode.TRIANGLES;
    }

    public static RenderType get(ResourceLocation texture, AlphaMode alphaMode, boolean doubleSided) {
        if (texture == null) {
            throw new IllegalArgumentException("glTF texture must not be null");
        }
        return CACHE.apply(new Key(texture, alphaMode == null ? AlphaMode.OPAQUE : alphaMode, doubleSided));
    }

    private static RenderType create(Key key) {
        return Access.build(key);
    }

    /** Subclasses RenderType to access protected RenderStateShard and CompositeState builders in 1.20.1. */
    private static final class Access extends RenderType {
        private Access() {
            super("foxmodelloader_gltf_access", DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.TRIANGLES,
                    256, false, false, () -> {}, () -> {});
        }

        private static RenderType build(Key key) {
            boolean translucent = key.alphaMode() == AlphaMode.BLEND;
            ShaderStateShard shader = translucent
                    ? RENDERTYPE_ENTITY_TRANSLUCENT_SHADER
                    : RENDERTYPE_ENTITY_CUTOUT_SHADER;
            CompositeState state = CompositeState.builder()
                    .setShaderState(shader)
                    .setTextureState(new TextureStateShard(key.texture(), false, false))
                    .setTransparencyState(translucent ? TRANSLUCENT_TRANSPARENCY : NO_TRANSPARENCY)
                    .setCullState(key.doubleSided() ? NO_CULL : CULL)
                    .setLightmapState(LIGHTMAP)
                    .setOverlayState(OVERLAY)
                    .createCompositeState(false);
            return create("foxmodelloader_gltf_" + key.alphaMode().name().toLowerCase(),
                    DefaultVertexFormat.NEW_ENTITY, topology(), 256, true, translucent, state);
        }
    }

    public enum AlphaMode {
        OPAQUE,
        MASK,
        BLEND
    }

    private record Key(ResourceLocation texture, AlphaMode alphaMode, boolean doubleSided) {
    }
}
