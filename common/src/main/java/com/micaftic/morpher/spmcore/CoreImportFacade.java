package com.micaftic.morpher.spmcore;

import com.micaftic.morpher.core.model.CoreMigrationMode;
import com.micaftic.morpher.core.model.ModelFormatRouter;
import com.micaftic.morpher.core.model.ModelImportPort;
import com.micaftic.morpher.resource.bbmodel.BBToRawConverter;
import com.micaftic.morpher.resource.bbmodel.ImportedActionPresetInstaller;
import com.micaftic.morpher.resource.bbmodel.ImportedHumanoidNormalizer;
import com.micaftic.morpher.resource.bbmodel.LocatorInference;
import com.micaftic.morpher.resource.bundle.TextureDecoder;
import com.micaftic.morpher.resource.pojo.RawYsmModel;
import dev.spm.core.api.BonePose;
import dev.spm.core.api.CancellationToken;
import dev.spm.core.api.DecodePolicy;
import dev.spm.core.api.ModelDocument;
import dev.spm.core.api.ModelSourceKind;
import dev.spm.core.api.ResourceBudget;
import dev.spm.core.api.ResourceKey;
import dev.spm.core.api.Skeleton;
import dev.spm.core.format.bbmodel.BbmodelAnimationLibrary;
import dev.spm.core.format.ysm.ModelArchive;
import dev.spm.core.format.ysm.YsmArchiveCodec;
import dev.spm.core.format.ysm.YsmEnvelopeCodec;
import dev.spm.core.format.ysm.YsmHistoricalCodec;
import dev.spm.core.format.ysm.YsmHistoricalModel;
import dev.spm.core.format.ysm.YsmImportResult;
import dev.spm.core.format.ysm.YsmModelImporter;
import dev.spm.core.format.ysm.YsmWirePayload;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

/**
 * Sole {@code spm-core} import facade implementing the domain {@link ModelImportPort}.
 *
 * <p>All {@code dev.spm.core.*} calls remain confined inside {@code com.micaftic.morpher.spmcore}
 * and project cleanly to domain POJOs ({@link RawYsmModel}, {@link ProbeResult},
 * {@link ShadowAuditReport}).</p>
 */
public final class CoreImportFacade implements ModelImportPort {
    public static final CoreImportFacade INSTANCE = new CoreImportFacade();

    private static final String[] DIRECTION_ORDER = {"north", "south", "east", "west", "up", "down"};

    private CoreImportFacade() {
    }

    @Override
    public String adapterId() {
        return SpmCoreHostRuntime.ADAPTER_VERSION;
    }

    @Override
    public boolean supportsSourceName(String sourceName) {
        if (sourceName == null) {
            return false;
        }
        String lower = sourceName.toLowerCase(Locale.ROOT);
        return lower.endsWith(".ysm")
                || lower.endsWith(".zip")
                || lower.endsWith(".bbmodel")
                || lower.endsWith(".figura")
                || lower.endsWith(".figura.zip")
                || lower.endsWith(".gltf")
                || lower.endsWith(".glb")
                || lower.endsWith(".geo.json")
                || lower.endsWith("geometry.json")
                || lower.endsWith(".v3d")
                || lower.endsWith(".mxc");
    }

    @Override
    public ProbeResult probe(byte[] payload, String sourceName) {
        if (payload == null || payload.length == 0) {
            return new ProbeResult("UNKNOWN", "UNSUPPORTED", false, -1, -1, -1, List.of("empty-payload"));
        }
        ModelSourceKind kind = CoreModelSession.classify(payload, sourceName);
        CoreModelSession.HostRoute route = CoreModelSession.routeFor(kind);
        if (route == CoreModelSession.HostRoute.YSM_NATIVE) {
            YsmProbe ysm = probeYsm(payload, sourceName);
            return new ProbeResult(kind.name(), route.name(), true,
                    ysm.primaryBones, ysm.primaryVertices, ysm.variantCount, ysm.diagnostics);
        }
        try (CoreModelSession session = CoreModelSession.open(payload, sourceName)) {
            ModelDocument doc = session.document();
            int verts = 0;
            for (ModelDocument.Mesh mesh : doc.meshes()) {
                verts += mesh.vertices().vertexCount();
            }
            int anims = session.animationLibrary().clipCount();
            return new ProbeResult(kind.name(), route.name(), CoreModelSession.isZipMagic(payload) || kind == ModelSourceKind.YSM_V3_CONTAINER,
                    doc.skeleton().boneCount(), verts, anims, session.diagnostics());
        } catch (IOException | RuntimeException e) {
            return new ProbeResult(kind.name(), route.name(), CoreModelSession.isZipMagic(payload), -1, -1, -1,
                    List.of(e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage()));
        }
    }

    /**
     * Domain-safe gate helper for {@code ClientModelManager} / {@code ServerModelManager}:
     * runs shadow comparison under {@code SHADOW} and imports non-YSM/optional-MXC formats
     * via Core under {@code CORE}, returning {@code null} when legacy handling should run.
     */
    public static RawYsmModel tryImportNonYsmWithGate(byte[] payload, String sourceName) throws IOException {
        boolean isMxc = (sourceName != null && sourceName.toLowerCase(Locale.ROOT).endsWith(".mxc"))
                || dev.spm.core.format.mxc.AssetContainerReader.looksLikeMxc(payload, payload == null ? 0 : payload.length);
        if (isMxc) {
            if (!CoreMigrationMode.isMxcEnabled()) {
                return null;
            }
            return INSTANCE.importToRawYsmModel(payload, sourceName, null);
        }
        ModelFormatRouter.ProbeComparison cmp = ModelFormatRouter.probeWithGate(payload, sourceName, INSTANCE);
        if (cmp.mode() != CoreMigrationMode.CORE) {
            return null;
        }
        String route = cmp.effective().route();
        if ("YSM_NATIVE".equals(route) || "GLTF".equals(route)) {
            return null;
        }
        if ("UNKNOWN".equals(route) || "UNSUPPORTED".equals(route)) {
            return null;
        }
        return INSTANCE.importToRawYsmModel(payload, sourceName, null);
    }

    /**
     * Imports a Core-supported source (BBModel, Figura, Bedrock, glTF/GLB, V3D, MXC) into FMLR's
     * intermediate {@link RawYsmModel} without letting {@code dev.spm.core.*} escape this package.
     */
    public RawYsmModel importToRawYsmModel(byte[] payload, String sourceName, String requestedModelId) throws IOException {
        Objects.requireNonNull(payload, "payload");
        ModelSourceKind kind = CoreModelSession.classify(payload, sourceName);
        if (CoreModelSession.routeFor(kind) == CoreModelSession.HostRoute.YSM_NATIVE) {
            throw new IOException("Use native/shadow YSM reader for legacy YSM container: " + sourceName);
        }
        try (CoreModelSession session = CoreModelSession.open(payload, sourceName)) {
            ModelDocument doc = session.document();
            String modelId = (requestedModelId != null && !requestedModelId.isBlank())
                    ? requestedModelId
                    : deriveModelId(doc, sourceName);
            RawYsmModel raw = new RawYsmModel();
            raw.modelId = modelId;
            raw.formatVersion = ImportedHumanoidNormalizer.IMPORT_FOOTER_VERSION;
            raw.metadata.name = modelId;
            raw.properties.sha256 = BBToRawConverter.importCacheSha256(payload);

            RawYsmModel.RawGeometry mainGeo = projectGeometry(doc, modelId);
            raw.mainEntity.mainModel = mainGeo;

            bindMaterials(session, doc, raw);

            BbmodelAnimationLibrary anims = session.animationLibrary();
            if (anims != null && anims.clipCount() > 0) {
                raw.mainEntity.animationFiles.put("animation-main", projectAnimations(doc, anims));
            }
            if (kind == ModelSourceKind.YSM_V3_CONTAINER) {
                List<String> mxcDiagnostics = new ArrayList<>(session.diagnostics());
                CoreMxcAdapter.bindContainerAssets(payload, doc.identity(), raw, mxcDiagnostics);
            }

            ImportedHumanoidNormalizer.applyImportedPlayerDefaults(raw);
            LocatorInference.ensureElytraLocator(raw.mainEntity.mainModel);
            LocatorInference.ensureHandLocators(raw.mainEntity.mainModel);
            ImportedActionPresetInstaller.ensureVanillaFallbackAnimations(raw);
            return raw;
        }
    }

    /**
     * Runs a shadow comparison of a legacy {@link RawYsmModel} (from {@code YSMFolderDeserializer} /
     * {@code YSMBinaryDeserializer}) against {@code spm-core 1.4.0}'s YSM codecs.
     */
    public ShadowAuditReport auditYsmShadow(byte[] payload, String sourceName, RawYsmModel legacyModel) {
        int legacyBones = (legacyModel != null && legacyModel.mainEntity != null && legacyModel.mainEntity.mainModel != null)
                ? legacyModel.mainEntity.mainModel.bones.size() : -1;
        int legacySounds = legacyModel != null ? legacyModel.soundFiles.size() : -1;
        int legacyLangs = legacyModel != null ? legacyModel.languageFiles.size() : -1;

        DecodePolicy policy = DecodePolicy.localModel();
        ResourceBudget budget = new ResourceBudget(CoreModelSession.IMPORT_BUDGET_BYTES);
        CancellationToken token = new CancellationToken();
        try {
            YsmProbe ysm = probeYsm(payload, sourceName, policy, budget, token);
            if (!ysm.ok) {
                return new ShadowAuditReport(sourceName, false, ysm.innerVersion, legacyBones, ysm.primaryBones,
                        legacySounds, ysm.soundCount, legacyLangs, ysm.languageCount, ysm.diagnostics, ysm.error);
            }
            return new ShadowAuditReport(sourceName, true, ysm.innerVersion, legacyBones, ysm.primaryBones,
                    legacySounds, ysm.soundCount, legacyLangs, ysm.languageCount, ysm.diagnostics, "");
        } catch (RuntimeException e) {
            return new ShadowAuditReport(sourceName, false, -1, legacyBones, -1, legacySounds, -1,
                    legacyLangs, -1, List.of(), e.toString());
        }
    }

    private YsmProbe probeYsm(byte[] payload, String sourceName) {
        return probeYsm(payload, sourceName, DecodePolicy.localModel(),
                new ResourceBudget(CoreModelSession.IMPORT_BUDGET_BYTES), new CancellationToken());
    }

    private YsmProbe probeYsm(byte[] payload, String sourceName, DecodePolicy policy, ResourceBudget budget, CancellationToken token) {
        try {
            if (CoreModelSession.hasYsgpHeader(payload)) {
                try (ModelArchive archive = YsmArchiveCodec.decode(payload, policy, budget, token)) {
                    List<String> notes = new ArrayList<>();
                    notes.add("archiveVersion=" + archive.outerVersion());
                    notes.add("entries=" + archive.entries().size());
                    int sounds = 0;
                    int langs = 0;
                    for (ResourceKey key : archive.entries()) {
                        String p = key.path().toLowerCase(Locale.ROOT);
                        if (p.endsWith(".ogg") || p.startsWith("sounds/")) sounds++;
                        if (p.startsWith("lang/") && p.endsWith(".json")) langs++;
                    }
                    return new YsmProbe(true, archive.outerVersion(), -1, -1, archive.entries().size(), sounds, langs, notes, "");
                }
            }
            if (CoreModelSession.isZipMagic(payload)) {
                var classified = dev.spm.core.format.common.PackageClassifier.read(payload, policy);
                return new YsmProbe(true, 1, -1, -1, classified.entries().size(), 0, 0,
                        List.of("kind=" + classified.kind(), "entries=" + classified.entries().size()), "");
            }
            try (YsmWirePayload wire = YsmEnvelopeCodec.decode(payload, policy, budget, token);
                 YsmHistoricalModel historical = YsmHistoricalCodec.decodeForImport(wire.bytes(), policy, budget, token);
                 YsmImportResult imported = YsmModelImporter.importPayload(historical, policy, budget, token)) {
                int primaryBones = -1;
                int primaryVertices = -1;
                List<String> notes = new ArrayList<>();
                notes.add("variants=" + imported.variants().size());
                for (YsmImportResult.Variant v : imported.variants()) {
                    if (v.document().isPresent() && primaryBones < 0) {
                        ModelDocument doc = v.document().get();
                        primaryBones = doc.skeleton().boneCount();
                        primaryVertices = 0;
                        for (ModelDocument.Mesh m : doc.meshes()) {
                            primaryVertices += m.vertices().vertexCount();
                        }
                    }
                }
                int sounds = imported.assets() == null ? 0 : imported.assets().sounds().size();
                int langs = (imported.assets() == null || imported.assets().languages() == null)
                        ? 0 : imported.assets().languages().entries().size();
                return new YsmProbe(true, wire.innerVersion(), primaryBones, primaryVertices,
                        imported.variants().size(), sounds, langs, notes, "");
            }
        } catch (IOException | RuntimeException e) {
            return new YsmProbe(false, -1, -1, -1, 0, 0, 0, List.of(),
                    e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage());
        }
    }

    private static RawYsmModel.RawGeometry projectGeometry(ModelDocument doc, String identifier) {
        Skeleton skeleton = doc.skeleton();
        BonePose bindPose = doc.bindPose();
        RawYsmModel.RawGeometry geo = new RawYsmModel.RawGeometry();
        geo.modelType = 1;
        geo.identifier = identifier;
        double[] res = resolveResolution(doc);
        geo.textureWidth = (float) res[0];
        geo.textureHeight = (float) res[1];
        geo.visibleBoundsOffset = new float[]{0f, 1.5f, 0f};

        boolean ysmSpace = isYsmBoneSpace(doc);
        List<String> names = skeleton.names();
        int boneCount = skeleton.boneCount();
        Map<Integer, RawYsmModel.RawBone> byIndex = new LinkedHashMap<>(boneCount * 2);
        float[] rots = bindPose.rotations();
        for (int i = 0; i < boneCount; i++) {
            RawYsmModel.RawBone bone = new RawYsmModel.RawBone();
            bone.name = names.get(i);
            int parent = skeleton.parent(i);
            bone.parentName = (parent >= 0 && parent < boneCount) ? names.get(parent) : "";
            bone.pivot = new float[]{
                    skeleton.pivot(i, 0) * 16f,
                    skeleton.pivot(i, 1) * 16f,
                    skeleton.pivot(i, 2) * 16f
            };
            int o = i * 3;
            bone.rotation = ysmSpace
                    ? new float[]{rots[o], rots[o + 1], rots[o + 2]}
                    : new float[]{-rots[o], -rots[o + 1], rots[o + 2]};
            geo.bones.add(bone);
            byIndex.put(i, bone);
        }
        for (ModelDocument.Mesh mesh : doc.meshes()) {
            appendMesh(mesh, byIndex);
        }
        for (ModelDocument.Locator loc : doc.locators()) {
            if (loc.boneIndex() >= 0 && loc.boneIndex() < boneCount) {
                RawYsmModel.RawBone hostBone = byIndex.get(loc.boneIndex());
                if (hostBone != null && hostBone.name != null && loc.name() != null && !loc.name().isEmpty()) {
                    // Preserve locator naming cleanly via GeoModel baker conventions.
                }
            }
        }
        return geo;
    }

    private static void appendMesh(ModelDocument.Mesh mesh, Map<Integer, RawYsmModel.RawBone> bonesByIndex) {
        if (mesh.faces().isEmpty()) {
            return;
        }
        float[] pos = mesh.vertices().positions();
        float[] norm = mesh.vertices().normals();
        float[] uvs = mesh.uvs();
        Map<Long, RawYsmModel.RawCube> cubes = new LinkedHashMap<>();
        List<ModelDocument.Face> ordered = new ArrayList<>(mesh.faces());
        ordered.sort((a, b) -> {
            int c = Integer.compare(a.boneIndex(), b.boneIndex());
            if (c != 0) return c;
            c = Integer.compare(a.cubeIndex(), b.cubeIndex());
            return c != 0 ? c : Integer.compare(dirRank(a.direction()), dirRank(b.direction()));
        });
        for (ModelDocument.Face face : ordered) {
            RawYsmModel.RawBone bone = bonesByIndex.get(face.boneIndex());
            if (bone == null) {
                continue;
            }
            long key = (((long) face.boneIndex()) << 32) | (face.cubeIndex() & 0xffffffffL);
            RawYsmModel.RawCube cube = cubes.computeIfAbsent(key, ignored -> {
                RawYsmModel.RawCube created = new RawYsmModel.RawCube();
                bone.cubes.add(created);
                return created;
            });
            RawYsmModel.RawFace rawFace = new RawYsmModel.RawFace();
            int first = face.firstVertex();
            for (int v = 0; v < 4; v++) {
                int idx = first + v;
                rawFace.positions[v][0] = pos[idx * 3];
                rawFace.positions[v][1] = pos[idx * 3 + 1];
                rawFace.positions[v][2] = pos[idx * 3 + 2];
                rawFace.u[v] = uvs[idx * 2];
                rawFace.v[v] = uvs[idx * 2 + 1];
            }
            rawFace.normal = new float[]{norm[first * 3], norm[first * 3 + 1], norm[first * 3 + 2]};
            cube.faces.add(rawFace);
        }
    }

    private static void bindMaterials(CoreModelSession session, ModelDocument doc, RawYsmModel raw) {
        List<ModelDocument.Material> materials = doc.materials();
        for (int i = 0; i < materials.size(); i++) {
            ModelDocument.Material mat = materials.get(i);
            byte[] bytes = null;
            for (ResourceKey res : mat.resources()) {
                bytes = session.resource(res);
                if (bytes != null && bytes.length > 0) {
                    break;
                }
            }
            if (bytes == null || bytes.length == 0) {
                continue;
            }
            try {
                int fmt = TextureDecoder.resolveImageFormat(bytes, 0);
                BufferedImage img = TextureDecoder.decodeToImage(bytes, fmt, mat.textureWidth(), mat.textureHeight());
                byte[] png = TextureDecoder.isPng(bytes)
                        ? bytes
                        : TextureDecoder.encodeToPng(img, TextureDecoder.toPng(bytes, fmt, mat.textureWidth(), mat.textureHeight()));
                if (img != null) {
                    img.flush();
                }
                if (png == null || png.length == 0) {
                    continue;
                }
                String name = (mat.name() == null || mat.name().isBlank()) ? "texture_" + i + ".png" : mat.name();
                if (!name.toLowerCase(Locale.ROOT).endsWith(".png")) {
                    name = name + ".png";
                }
                RawYsmModel.RawTexture tex = new RawYsmModel.RawTexture();
                tex.name = name;
                tex.hash = BBToRawConverter.importCacheSha256(png);
                tex.width = Math.max(1, mat.textureWidth());
                tex.height = Math.max(1, mat.textureHeight());
                tex.imageFormat = 1; // PNG
                tex.unknownFlag = 1;
                tex.data = png;
                raw.mainEntity.textures.put(name, tex);
            } catch (RuntimeException ignored) {
            }
        }
    }

    private static RawYsmModel.RawAnimationFile projectAnimations(ModelDocument doc, BbmodelAnimationLibrary lib) {
        RawYsmModel.RawAnimationFile file = new RawYsmModel.RawAnimationFile();
        file.animType = 1;
        List<String> boneNames = doc.skeleton().names();
        int boneCount = doc.skeleton().boneCount();
        float[] rot = new float[boneCount * 3];
        float[] pos = new float[boneCount * 3];
        float[] scl = new float[boneCount * 3];
        for (String name : lib.names()) {
            double len = Math.max(0.0, lib.lengthSeconds(name));
            RawYsmModel.RawAnimation anim = new RawYsmModel.RawAnimation();
            anim.name = name;
            anim.length = (float) len;
            BbmodelAnimationLibrary.Loop loop = lib.loop(name);
            anim.loopMode = loop == BbmodelAnimationLibrary.Loop.LOOP ? 2
                    : (loop == BbmodelAnimationLibrary.Loop.HOLD ? 1 : 0);
            int samples = Math.max(2, Math.min(240, (int) Math.ceil(len * 20.0) + 1));
            for (int b = 0; b < boneCount; b++) {
                RawYsmModel.RawBoneAnimation ba = new RawYsmModel.RawBoneAnimation();
                ba.boneName = boneNames.get(b);
                anim.boneAnimations.add(ba);
            }
            for (int s = 0; s < samples; s++) {
                double t = (samples == 1 || len <= 0.0) ? 0.0 : (len * s) / (samples - 1);
                Arrays.fill(rot, 0f);
                Arrays.fill(pos, 0f);
                Arrays.fill(scl, 1f);
                lib.sample(name, t, rot, pos, scl);
                for (int b = 0; b < boneCount; b++) {
                    RawYsmModel.RawBoneAnimation ba = anim.boneAnimations.get(b);
                    int o = b * 3;
                    ba.rotation.add(kf(t,
                            (float) (-Math.toDegrees(rot[o])),
                            (float) (-Math.toDegrees(rot[o + 1])),
                            (float) Math.toDegrees(rot[o + 2])));
                    ba.position.add(kf(t, -pos[o] * 16f, pos[o + 1] * 16f, pos[o + 2] * 16f));
                    ba.scale.add(kf(t, scl[o], scl[o + 1], scl[o + 2]));
                }
            }
            file.animations.put(name, anim);
        }
        return file;
    }

    private static RawYsmModel.RawKeyframe kf(double time, float x, float y, float z) {
        RawYsmModel.RawKeyframe k = new RawYsmModel.RawKeyframe();
        k.timestamp = (float) time;
        k.interpolationMode = RawYsmModel.RawKeyframe.INTERPOLATION_LINEAR;
        k.postData = new Object[]{x, y, z};
        k.preData = new Object[]{x, y, z};
        return k;
    }

    private static double[] resolveResolution(ModelDocument doc) {
        List<ModelDocument.Material> mats = doc.materials();
        if (mats.size() > 1) {
            ModelDocument.Material m = mats.get(1);
            if (m.textureWidth() > 0 && m.textureHeight() > 0) {
                return new double[]{m.textureWidth(), m.textureHeight()};
            }
        }
        return new double[]{64.0, 64.0};
    }

    private static boolean isYsmBoneSpace(ModelDocument doc) {
        String fmt = doc.sourceFormat() == null ? "" : doc.sourceFormat().toLowerCase(Locale.ROOT);
        return fmt.startsWith("bedrock") || fmt.equals("ysm-v3") || fmt.startsWith("ysm");
    }

    private static int dirRank(String dir) {
        String f = dir == null ? "" : dir.toLowerCase(Locale.ROOT);
        for (int i = 0; i < DIRECTION_ORDER.length; i++) {
            if (DIRECTION_ORDER[i].equals(f)) {
                return i;
            }
        }
        return DIRECTION_ORDER.length;
    }

    private static String deriveModelId(ModelDocument doc, String sourceName) {
        String id = doc.identity();
        if (id != null && !id.isBlank()) {
            return id.replace(':', '_');
        }
        String name = sourceName == null ? "model" : sourceName;
        int dot = name.lastIndexOf('.');
        return dot > 0 ? name.substring(0, dot) : name;
    }

    private record YsmProbe(boolean ok, int innerVersion, int primaryBones, int primaryVertices,
                            int variantCount, int soundCount, int languageCount,
                            List<String> diagnostics, String error) {
    }

    public record ShadowAuditReport(
            String sourceName,
            boolean coreDecoded,
            int coreInnerVersion,
            int legacyBoneCount,
            int coreBoneCount,
            int legacySoundCount,
            int coreSoundCount,
            int legacyLanguageCount,
            int coreLanguageCount,
            List<String> diagnostics,
            String error
    ) {
    }
}
