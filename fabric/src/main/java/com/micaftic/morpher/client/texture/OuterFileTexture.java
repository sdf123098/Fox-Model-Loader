package com.micaftic.morpher.client.texture;

import com.micaftic.morpher.YesSteveModel;
import com.micaftic.morpher.util.ModelMemoryProfiler;
import com.micaftic.morpher.util.ResourceLifecycleStats;
import com.micaftic.morpher.core.compat.oculus.ShadersTextureType;
import com.micaftic.morpher.client.upload.UploadManager;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.textures.GpuSampler;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import com.mojang.renderpearl.api.textures.FilterMode;
import it.unimi.dsi.fastutil.objects.Reference2ReferenceMaps;
import it.unimi.dsi.fastutil.objects.Reference2ReferenceOpenHashMap;
import net.minecraft.client.renderer.texture.TextureHandle;
import net.minecraft.client.renderer.texture.TextureResources;
import org.jetbrains.annotations.NotNull;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.Map;
import java.util.Objects;

/**
 * Lazily decoded YSM texture owned by the mod.
 *
 * <p>26.4 replaced {@code AbstractTexture} with the handle interfaces
 * ({@link TextureHandle}) backed by {@link TextureResources}; the GPU objects are
 * created through {@code TextureResources.from2dImage}, which performs the
 * device upload that this class used to do by hand.</p>
 */
public class OuterFileTexture implements TextureHandle, ITextureMap, AutoCloseable {
    private final byte[] data;
    private final String modelId;

    private Map<ShadersTextureType, OuterFileTexture> suffixTextures = Reference2ReferenceMaps.emptyMap();

    private volatile TextureResources resources;
    private volatile boolean uploaded;
    private volatile boolean closed;

    public OuterFileTexture(byte[] data) {
        this(data, null);
    }

    public OuterFileTexture(byte[] data, String modelId) {
        this.data = Objects.requireNonNull(data, "Texture source data must not be null");
        if (data.length == 0) throw new IllegalArgumentException("Texture source data must not be empty");
        this.modelId = modelId;
    }

    public void load(@NotNull net.minecraft.server.packs.resources.ResourceManager resourceManager) {
        doLoad();
    }

    public void doLoad() {
        RenderSystem.assertOnRenderThread();
        if (this.uploaded && this.resources != null) {
            return;
        }
        NativeImage image;
        byte[] textureData = this.data;
        try {
            ModelMemoryProfiler.logBytes("texture-decode-start", null, textureData);
            image = NativeImage.read(new ByteArrayInputStream(textureData));
        } catch (IOException e) {
            YesSteveModel.LOGGER.warn("Failed to decode YSM texture, using fallback texture", e);
            image = createFallbackImage();
        }
        uploadImage(image);
        UploadManager.onTextureUploaded(this);
    }

    public boolean isLoaded() {
        return this.uploaded && this.resources != null;
    }

    @Override
    public GpuTextureView textureView() {
        if (!isLoaded() && RenderSystem.isOnRenderThread()) {
            doLoad();
        }
        TextureResources current = this.resources;
        return current == null ? null : current.textureView();
    }

    @Override
    public GpuSampler sampler() {
        TextureResources current = this.resources;
        return current == null ? null : current.sampler();
    }

    private void uploadImage(NativeImage image) {
        try (image) {
            int width = Math.max(1, image.getWidth());
            int height = Math.max(1, image.getHeight());
            long sourceBytes = this.data.length;
            TextureResources previous = this.resources;
            if (previous != null) {
                previous.close();
                this.resources = null;
            }
            GpuSampler sampler = RenderSystem.getSamplerCache().getRepeat(FilterMode.NEAREST);
            this.resources = TextureResources.from2dImage(() -> "YSM outer texture", image, sampler);
            this.uploaded = true;
            this.closed = false;
            ResourceLifecycleStats.onTextureUploaded(modelId, width, height, sourceBytes);
            ModelMemoryProfiler.log("texture-uploaded", null);
        }
    }

    private static NativeImage createFallbackImage() {
        NativeImage image = new NativeImage(1, 1, false);
        image.setPixel(0, 0, 0xFFFF00FF);
        return image;
    }

    public void setSuffixTextures(Map<ShadersTextureType, OuterFileTexture> map) {
        this.suffixTextures = Reference2ReferenceMaps.unmodifiable(new Reference2ReferenceOpenHashMap<>(map));
    }

    @Override
    public Map<ShadersTextureType, ? extends TextureHandle> getSuffixTextures() {
        return this.suffixTextures;
    }

    /** Original PNG data exposed to optional runtime material integrations. */
    public byte[] getResourceData() {
        return this.data;
    }

    @Override
    public void close() {
        releaseGpuBinding();
    }

    public void closeAndReleaseSource() {
        if (closed) {
            return;
        }
        closed = true;
        releaseGpuBinding();
        for (OuterFileTexture texture : this.suffixTextures.values()) {
            if (texture != null) {
                texture.closeAndReleaseSource();
            }
        }
        this.suffixTextures = Reference2ReferenceMaps.emptyMap();
        long retainedBytes = this.data.length;
        if (retainedBytes > 0L) {
            ResourceLifecycleStats.onTextureSourceBytesReleased(modelId, retainedBytes);
        }
    }

    private void releaseGpuBinding() {
        for (OuterFileTexture texture : this.suffixTextures.values()) {
            if (texture != null) {
                texture.releaseGpuBinding();
            }
        }
        boolean hadGpuBinding = this.uploaded || this.resources != null;
        TextureResources current = this.resources;
        this.resources = null;
        if (current != null) {
            current.close();
        }
        this.uploaded = false;
        if (hadGpuBinding) {
            ResourceLifecycleStats.onTextureClosed(modelId);
        }
    }
}
