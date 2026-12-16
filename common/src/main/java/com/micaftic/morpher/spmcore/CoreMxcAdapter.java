package com.micaftic.morpher.spmcore;

import com.micaftic.morpher.YesSteveModel;
import com.micaftic.morpher.resource.pojo.RawYsmModel;
import dev.spm.core.api.CancellationToken;
import dev.spm.core.api.DecodePolicy;
import dev.spm.core.api.ResourceBudget;
import dev.spm.core.format.mxc.AssetContainer;
import dev.spm.core.format.mxc.AssetContainerReader;
import dev.spm.core.format.mxc.MxcSchema;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;

/**
 * M6 YSM 3.0 (.mxc) asset container reader, metadata/sound/language binder, and explicit diagnostics helper.
 * Confined strictly to {@code com.micaftic.morpher.spmcore}.
 */
public final class CoreMxcAdapter {

    private CoreMxcAdapter() {
    }

    public record MxcProbeReport(
            boolean looksLikeMxc,
            boolean validContainer,
            String version,
            String schema,
            int chunkCount,
            int soundCount,
            int languageCount,
            List<String> diagnostics
    ) {
    }

    public static MxcProbeReport probeContainer(byte[] payload) {
        if (payload == null || payload.length == 0) {
            return new MxcProbeReport(false, false, "", "", 0, 0, 0, List.of("empty-mxc-payload"));
        }
        boolean looks = AssetContainerReader.looksLikeMxc(payload, payload.length);
        if (!looks) {
            return new MxcProbeReport(false, false, "", "", 0, 0, 0, List.of("missing-ysgp2-mxc-header"));
        }
        DecodePolicy policy = DecodePolicy.localModel();
        ResourceBudget budget = new ResourceBudget(policy.maxExpandedBytes());
        CancellationToken token = new CancellationToken();
        try (AssetContainer container = AssetContainerReader.read(payload, policy, budget, token)) {
            int sounds = 0;
            int langs = 0;
            List<String> notes = new ArrayList<>();
            if (container.hasChunk("manifest")) {
                byte[] manifestBytes = container.readLogical("manifest", policy, budget, token).bytes();
                MxcSchema.Manifest manifest = MxcSchema.decodeManifest(manifestBytes, policy, token);
                if (manifest.commonAssets() != null) {
                    sounds = manifest.commonAssets().sounds().size();
                }
                if (manifest.info() != null) {
                    langs = manifest.info().languageFiles().size();
                }
                notes.add("renderTargets=" + manifest.renderTargets().size());
            } else {
                notes.add("missing-manifest-chunk");
            }
            return new MxcProbeReport(
                    true,
                    true,
                    container.rawVersion(),
                    container.schema(),
                    container.chunksInOrder().size(),
                    sounds,
                    langs,
                    List.copyOf(notes)
            );
        } catch (IOException | RuntimeException e) {
            return new MxcProbeReport(
                    true,
                    false,
                    "",
                    "",
                    0,
                    0,
                    0,
                    List.of("mxc-decode-failed: " + (e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage()))
            );
        }
    }

    static void bindContainerAssets(byte[] payload, String selectedTargetId, RawYsmModel raw, List<String> diagnostics) {
        if (payload == null || payload.length == 0 || raw == null) {
            return;
        }
        DecodePolicy policy = DecodePolicy.localModel();
        ResourceBudget budget = new ResourceBudget(policy.maxExpandedBytes());
        CancellationToken token = new CancellationToken();
        try (AssetContainer container = AssetContainerReader.read(payload, policy, budget, token)) {
            if (!container.hasChunk("manifest")) {
                if (diagnostics != null) {
                    diagnostics.add("mxc-missing-manifest");
                }
                return;
            }
            byte[] manifestBytes = container.readLogical("manifest", policy, budget, token).bytes();
            MxcSchema.Manifest manifest = MxcSchema.decodeManifest(manifestBytes, policy, token);
            bindSounds(container, manifest.commonAssets(), raw, policy, budget, token);
            bindInfoAssets(container, manifest.info(), raw, policy, budget, token);
        } catch (IOException | RuntimeException e) {
            String msg = "Failed to bind MXC container assets: " + e;
            YesSteveModel.LOGGER.warn("[FMLR-MXC] {}", msg);
            if (diagnostics != null) {
                diagnostics.add(msg);
            }
        }
    }

    private static void bindSounds(
            AssetContainer container,
            MxcSchema.Common common,
            RawYsmModel raw,
            DecodePolicy policy,
            ResourceBudget budget,
            CancellationToken token
    ) throws IOException {
        if (common == null || common.sounds().isEmpty()) {
            return;
        }
        for (MxcSchema.Sound sound : common.sounds()) {
            if (sound.name() == null || sound.name().isBlank()) {
                continue;
            }
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] firstPage = sound.firstPage();
            if (firstPage != null && firstPage.length > 0) {
                out.writeBytes(firstPage);
            }
            boolean missingChunk = false;
            for (long chunkId : sound.chunkIds()) {
                String chunkType = "blob-" + chunkId;
                if (!container.hasChunk(chunkType)) {
                    missingChunk = true;
                    break;
                }
                out.writeBytes(container.readLogical(chunkType, policy, budget, token).bytes());
            }
            if (missingChunk || out.size() == 0) {
                continue;
            }
            byte[] bytes = out.toByteArray();
            raw.soundFiles.put(sound.name(), new RawYsmModel.RawDataFile(sha256Hex(bytes), bytes));
        }
    }

    private static void bindInfoAssets(
            AssetContainer container,
            MxcSchema.Info info,
            RawYsmModel raw,
            DecodePolicy policy,
            ResourceBudget budget,
            CancellationToken token
    ) throws IOException {
        if (info == null) {
            return;
        }
        for (MxcSchema.LanguageFile lang : info.languageFiles()) {
            if (lang.locale() != null && !lang.locale().isBlank()) {
                raw.languageFiles.put(lang.locale(), new RawYsmModel.RawLanguageFile("", new LinkedHashMap<>(lang.entries())));
            }
        }
        MxcSchema.Metadata meta = info.metadata();
        if (meta != null) {
            if (meta.name() != null && !meta.name().isBlank()) {
                raw.metadata.name = meta.name();
            }
            if (meta.tips() != null && !meta.tips().isBlank()) {
                raw.metadata.tips = meta.tips();
            }
            if (meta.license() != null) {
                if (meta.license().type() != null) raw.metadata.licenseType = meta.license().type();
                if (meta.license().desc() != null) raw.metadata.licenseDescription = meta.license().desc();
            }
            for (MxcSchema.StringPair link : meta.links()) {
                if (link.key() != null) {
                    raw.metadata.links.put(link.key(), link.value() == null ? "" : link.value());
                }
            }
            if (!meta.authors().isEmpty()) {
                raw.metadata.authors.clear();
                for (MxcSchema.Author author : meta.authors()) {
                    RawYsmModel.RawMetadata.Author rawAuthor = new RawYsmModel.RawMetadata.Author();
                    rawAuthor.name = author.name() == null ? "" : author.name();
                    rawAuthor.role = author.role() == null ? "" : author.role();
                    rawAuthor.comment = author.comment() == null ? "" : author.comment();
                    for (MxcSchema.StringPair contact : author.contacts()) {
                        if (contact.key() != null) {
                            rawAuthor.contacts.put(contact.key(), contact.value() == null ? "" : contact.value());
                        }
                    }
                    RawYsmModel.RawImage avatar = decodeImage(container, author.avatar(), rawAuthor.name, policy, budget, token);
                    if (avatar != null) {
                        rawAuthor.avatar = rawAuthor.name;
                        rawAuthor.avatarImage = avatar;
                    }
                    raw.metadata.authors.add(rawAuthor);
                }
            }
        }
        MxcSchema.Settings settings = info.settings();
        if (settings != null) {
            if (settings.defaultTexture() != null && !settings.defaultTexture().isBlank()) {
                raw.properties.defaultTexture = settings.defaultTexture();
            }
            if (settings.previewAnimation() != null && !settings.previewAnimation().isBlank()) {
                raw.properties.previewAnimation = settings.previewAnimation();
            }
            raw.properties.disablePreviewRotation = settings.disablePreviewRotation();
            for (MxcSchema.StringPair extra : settings.extraAnimation()) {
                if (extra.key() != null) {
                    raw.properties.extraAnimations.put(extra.key(), extra.value() == null ? "" : extra.value());
                }
            }
            for (MxcSchema.ExtraAnimationClassify cls : settings.extraAnimationClassifies()) {
                RawYsmModel.ExtraAnimationClassify rawCls = new RawYsmModel.ExtraAnimationClassify();
                rawCls.id = cls.id();
                for (MxcSchema.StringPair entry : cls.extraAnimation()) {
                    if (entry.key() != null) {
                        rawCls.extras.put(entry.key(), entry.value() == null ? "" : entry.value());
                    }
                }
                raw.properties.extraAnimationClassifies.add(rawCls);
            }
            RawYsmModel.RawImage bg = decodeImage(container, settings.guiBackground(), "gui_background", policy, budget, token);
            if (bg != null) {
                raw.properties.guiBackground = "gui_background";
                raw.properties.backgroundImages.add(bg);
            }
            RawYsmModel.RawImage fg = decodeImage(container, settings.guiForeground(), "gui_foreground", policy, budget, token);
            if (fg != null) {
                raw.properties.guiForeground = "gui_foreground";
                raw.properties.backgroundImages.add(fg);
            }
        }
    }

    private static RawYsmModel.RawImage decodeImage(
            AssetContainer container,
            MxcSchema.Image image,
            String name,
            DecodePolicy policy,
            ResourceBudget budget,
            CancellationToken token
    ) throws IOException {
        if (image == null || image.blobId() <= 0L) {
            return null;
        }
        String chunkType = "blob-" + image.blobId();
        if (!container.hasChunk(chunkType)) {
            return null;
        }
        byte[] bytes = container.readLogical(chunkType, policy, budget, token).bytes();
        if (bytes.length == 0) {
            return null;
        }
        int width = (int) image.width();
        int height = (int) image.height();
        if (width <= 0 || height <= 0) {
            BufferedImage decoded = ImageIO.read(new ByteArrayInputStream(bytes));
            if (decoded != null) {
                width = decoded.getWidth();
                height = decoded.getHeight();
                decoded.flush();
            }
        }
        RawYsmModel.RawImage rawImage = new RawYsmModel.RawImage();
        rawImage.name = name;
        rawImage.data = bytes;
        rawImage.width = width;
        rawImage.height = height;
        rawImage.format = 0;
        rawImage.unknownFlag = 1;
        return rawImage;
    }

    private static String sha256Hex(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (NoSuchAlgorithmException e) {
            throw new AssertionError(e);
        }
    }
}
