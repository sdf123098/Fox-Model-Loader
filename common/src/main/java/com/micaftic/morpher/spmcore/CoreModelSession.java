package com.micaftic.morpher.spmcore;

import dev.spm.core.api.CancellationToken;
import dev.spm.core.api.DecodePolicy;
import dev.spm.core.api.FormatHint;
import dev.spm.core.api.ImportRequest;
import dev.spm.core.api.ImportResult;
import dev.spm.core.api.ModelDocument;
import dev.spm.core.api.ModelImportException;
import dev.spm.core.api.ModelSource;
import dev.spm.core.api.ModelSourceKind;
import dev.spm.core.api.ResourceBudget;
import dev.spm.core.api.ResourceKey;
import dev.spm.core.api.ResourceResolver;
import dev.spm.core.format.bbmodel.BbmodelAnimationLibrary;
import dev.spm.core.format.bbmodel.BbmodelControllerLibrary;
import dev.spm.core.format.common.PackageClassifier;
import dev.spm.core.parser.SpmModelParser;
import dev.spm.core.scene.ScriptBudget;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * Package-private {@code spm-core} 1.4.0 import session scoped strictly inside
 * {@code com.micaftic.morpher.spmcore}.
 */
final class CoreModelSession implements AutoCloseable {
    static final long IMPORT_BUDGET_BYTES = 512L << 20;
    private static final long ANIMATION_BUDGET_STEPS = 8_000_000L;
    private static final int ANIMATION_BUDGET_DEPTH = 128;
    private static final int MAX_ARCHIVE_ENTRIES = 16_384;
    private static final long MAX_ARCHIVE_ENTRY_BYTES = 64L << 20;

    enum HostRoute {
        YSM_NATIVE,
        FIGURA_PACKAGE,
        BBMODEL_PROJECT,
        BBMODEL_PACK,
        BEDROCK_PACK,
        GLTF,
        KERNEL_AS_IS
    }

    private final ImportResult importResult;
    private final ModelDocument document;
    private final String modelKey;
    private final String sourceName;
    private final byte[] sourceBytes;
    private final ModelSourceKind kind;
    private boolean closed;

    private CoreModelSession(ImportResult importResult, ModelDocument document, String modelKey,
                             String sourceName, byte[] sourceBytes, ModelSourceKind kind) {
        this.importResult = importResult;
        this.document = document;
        this.modelKey = modelKey;
        this.sourceName = sourceName;
        this.sourceBytes = sourceBytes;
        this.kind = kind;
    }

    static ModelSourceKind classify(byte[] data, String sourceName) {
        String name = entryName(sourceName);
        String lower = name.toLowerCase(Locale.ROOT);
        if (lower.endsWith(".mxc")
                || (data != null && dev.spm.core.format.mxc.AssetContainerReader.looksLikeMxc(data, data.length))) {
            return ModelSourceKind.YSM_V3_CONTAINER;
        }
        if (data != null && hasYsgpHeader(data)) {
            return ModelSourceKind.YSM_LEGACY_ARCHIVE;
        }
        if (data != null && hasYsmCompiledWireHeader(data)) {
            return ModelSourceKind.YSM_COMPILED_WIRE;
        }
        if (data != null && isZipMagic(data)) {
            try {
                return PackageClassifier.read(data, DecodePolicy.localModel()).kind();
            } catch (IOException | RuntimeException ignored) {
                // Fall back to extension classification below.
            }
        }
        if (lower.endsWith(".ysm")) {
            return ModelSourceKind.YSM_COMPILED_WIRE;
        }
        try {
            return PackageClassifier.classify(Set.of(new ResourceKey(name)));
        } catch (IllegalArgumentException ignored) {
            return ModelSourceKind.UNKNOWN;
        }
    }

    static HostRoute routeFor(ModelSourceKind kind) {
        return switch (kind) {
            case YSM_MANIFEST, YSM_LEGACY_ARCHIVE, YSM_COMPILED_WIRE -> HostRoute.YSM_NATIVE;
            case FIGURA_AVATAR, FIGURA_NBT -> HostRoute.FIGURA_PACKAGE;
            case BBMODEL_PROJECT -> HostRoute.BBMODEL_PROJECT;
            case BBMODEL_PACK -> HostRoute.BBMODEL_PACK;
            case BEDROCK_PACK -> HostRoute.BEDROCK_PACK;
            case GLTF_GLB -> HostRoute.GLTF;
            case YSM_V3_CONTAINER, V3D_PACKAGE, UNKNOWN -> HostRoute.KERNEL_AS_IS;
        };
    }

    static CoreModelSession open(byte[] data, String sourceName) throws IOException {
        Objects.requireNonNull(data, "data");
        String entryName = entryName(sourceName);
        if (data.length == 0) {
            throw new IOException("Model source is empty: " + entryName);
        }
        ModelSourceKind kind = classify(data, sourceName);
        HostRoute route = routeFor(kind);
        boolean archiveProject = isZipMagic(data)
                && (kind == ModelSourceKind.BBMODEL_PROJECT
                || kind == ModelSourceKind.BBMODEL_PACK
                || kind == ModelSourceKind.BEDROCK_PACK);

        byte[] domainBytes = data;
        ResourceKey entry;
        ResourceResolver resolver;
        FormatHint hint;
        switch (route) {
            case BBMODEL_PACK, BBMODEL_PROJECT, BEDROCK_PACK -> {
                if (!archiveProject) {
                    entry = safeResourceKey(entryName);
                    resolver = key -> key.equals(entry) ? new ByteArrayInputStream(data) : null;
                    hint = kind == ModelSourceKind.BEDROCK_PACK ? FormatHint.BEDROCK : FormatHint.BBMODEL;
                } else {
                    Set<ResourceKey> entries = classifyEntries(data);
                    Map<ResourceKey, byte[]> domain = readArchive(data, entries);
                    String projectEntry = null;
                    for (ResourceKey key : domain.keySet()) {
                        String path = key.path();
                        if (isProjectEntry(path) && (projectEntry == null || path.compareTo(projectEntry) < 0)) {
                            projectEntry = path;
                        }
                    }
                    if (projectEntry == null) {
                        throw new IOException("Model pack has no project entry: " + entryName);
                    }
                    entry = new ResourceKey(projectEntry);
                    resolver = key -> {
                        byte[] bytes = domain.get(key);
                        return bytes == null ? null : new ByteArrayInputStream(bytes);
                    };
                    domainBytes = domain.get(entry);
                    hint = kind == ModelSourceKind.BEDROCK_PACK ? FormatHint.BEDROCK : FormatHint.BBMODEL;
                }
            }
            case GLTF -> {
                entry = safeResourceKey(entryName);
                resolver = key -> key.equals(entry) ? new ByteArrayInputStream(data) : null;
                hint = entryName.toLowerCase(Locale.ROOT).endsWith(".glb") ? FormatHint.GLB : FormatHint.GLTF;
            }
            case FIGURA_PACKAGE, KERNEL_AS_IS -> {
                entry = safeResourceKey(entryName);
                resolver = key -> key.equals(entry) ? new ByteArrayInputStream(data) : null;
                hint = hintFor(kind, entryName);
            }
            case YSM_NATIVE -> throw new IOException("YSM native source uses YsmModelImporter: " + entryName);
            default -> throw new IOException("Unhandled Core route: " + route);
        }

        ImportResult imported = parse(domainBytes, entry, resolver, hint, sourceName);
        try {
            ImportResult.Model selected = null;
            for (ImportResult.Model model : imported.models()) {
                if (selected == null) {
                    selected = model;
                    continue;
                }
                if (kind == ModelSourceKind.YSM_V3_CONTAINER
                        ? model.key().equals("main")
                        : compareModels(model.asset().document(), selected.asset().document(), model.key(), selected.key()) < 0) {
                    selected = model;
                }
            }
            if (selected == null) {
                throw new IOException("Core import produced no model: " + entry.path());
            }
            return new CoreModelSession(imported, selected.asset().document(), selected.key(), entryName, data, kind);
        } catch (IOException | RuntimeException | Error failure) {
            imported.close();
            throw failure;
        }
    }

    ModelDocument document() {
        return document;
    }

    ModelSourceKind kind() {
        return kind;
    }

    String modelKey() {
        return modelKey;
    }

    String sourceName() {
        return sourceName;
    }

    byte[] resource(ResourceKey key) {
        if (key == null) {
            return null;
        }
        try (InputStream in = importResult.resources().open(key)) {
            return in == null ? null : in.readAllBytes();
        } catch (IOException | RuntimeException ignored) {
            return null;
        }
    }

    BbmodelAnimationLibrary animationLibrary() {
        return BbmodelAnimationLibrary.compile(document, animationBudget());
    }

    BbmodelControllerLibrary controllerLibrary() {
        return BbmodelControllerLibrary.compile(document, animationBudget());
    }

    List<String> diagnostics() {
        List<String> notes = new ArrayList<>();
        for (var d : importResult.diagnostics()) {
            notes.add(d.severity() + ":" + d.code() + ":" + d.message());
        }
        return notes;
    }

    @Override
    public void close() {
        if (!closed) {
            closed = true;
            importResult.close();
        }
    }

    private static ImportResult parse(byte[] data, ResourceKey entry, ResourceResolver resolver,
                                      FormatHint hint, String sourceName) throws IOException {
        ImportRequest request = new ImportRequest(
                new ModelSource(identity(sourceName), entry, resolver),
                hint,
                DecodePolicy.localModel(),
                new ResourceBudget(IMPORT_BUDGET_BYTES),
                new CancellationToken());
        try {
            ImportResult result = new SpmModelParser().importModel(request);
            if (result.models().isEmpty()) {
                result.close();
                throw new IOException("Core import produced no model: " + entry.path());
            }
            return result;
        } catch (ModelImportException rejected) {
            throw new IOException("Core rejected model import: " + entry.path() + " ("
                    + rejected.diagnostic().code() + "): " + rejected.getMessage(), rejected);
        }
    }

    private static ScriptBudget animationBudget() {
        return new ScriptBudget(ANIMATION_BUDGET_STEPS, ANIMATION_BUDGET_DEPTH, new CancellationToken());
    }

    private static FormatHint hintFor(ModelSourceKind kind, String entryName) {
        return switch (kind) {
            case YSM_V3_CONTAINER -> FormatHint.YSM_V3;
            case BBMODEL_PROJECT, BBMODEL_PACK -> FormatHint.BBMODEL;
            case FIGURA_AVATAR, FIGURA_NBT -> FormatHint.FIGURA;
            case V3D_PACKAGE -> FormatHint.V3D;
            default -> {
                String lower = entryName.toLowerCase(Locale.ROOT);
                yield (lower.endsWith(".figura") || lower.endsWith(".figura.zip")) ? FormatHint.FIGURA : FormatHint.AUTO;
            }
        };
    }

    private static Set<ResourceKey> classifyEntries(byte[] data) {
        try {
            return PackageClassifier.read(data, DecodePolicy.localModel()).entries();
        } catch (IOException | RuntimeException ignored) {
            return Set.of();
        }
    }

    private static Map<ResourceKey, byte[]> readArchive(byte[] data, Set<ResourceKey> allowedEntries) throws IOException {
        try {
            return readArchiveWithCharset(data, allowedEntries, StandardCharsets.UTF_8);
        } catch (IllegalArgumentException malformed) {
            return readArchiveWithCharset(data, allowedEntries, Charset.forName("GBK"));
        }
    }

    private static Map<ResourceKey, byte[]> readArchiveWithCharset(byte[] data, Set<ResourceKey> allowedEntries, Charset charset)
            throws IOException {
        Map<String, byte[]> raw = new LinkedHashMap<>();
        long total = 0L;
        int count = 0;
        try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(data), charset)) {
            ZipEntry ze;
            byte[] buf = new byte[8192];
            while ((ze = zip.getNextEntry()) != null) {
                if (ze.isDirectory()) {
                    continue;
                }
                String name = ze.getName().replace('\\', '/');
                while (name.startsWith("./")) {
                    name = name.substring(2);
                }
                while (name.endsWith("/")) {
                    name = name.substring(0, name.length() - 1);
                }
                if (name.isEmpty()) {
                    continue;
                }
                if (++count > MAX_ARCHIVE_ENTRIES) {
                    throw new IOException("Model archive exceeds max entry limit");
                }
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                int read;
                while ((read = zip.read(buf)) != -1) {
                    if (out.size() + read > MAX_ARCHIVE_ENTRY_BYTES) {
                        throw new IOException("Archive entry too large: " + name);
                    }
                    out.write(buf, 0, read);
                }
                total += out.size();
                if (total > IMPORT_BUDGET_BYTES) {
                    throw new IOException("Archive exceeds import budget");
                }
                raw.put(name, out.toByteArray());
            }
        }
        String wrapper = wrapperPrefix(raw.keySet());
        Map<ResourceKey, byte[]> files = new LinkedHashMap<>();
        for (Map.Entry<String, byte[]> e : raw.entrySet()) {
            String name = wrapper == null ? e.getKey() : e.getKey().substring(wrapper.length() + 1);
            if (name.isEmpty()) {
                continue;
            }
            try {
                ResourceKey key = new ResourceKey(name);
                if (allowedEntries.isEmpty() || allowedEntries.contains(key)) {
                    files.put(key, e.getValue());
                }
            } catch (IllegalArgumentException ignored) {
            }
        }
        return files;
    }

    private static String wrapperPrefix(Set<String> names) {
        String wrapper = null;
        for (String name : names) {
            int slash = name.indexOf('/');
            if (slash < 0) {
                return null;
            }
            String first = name.substring(0, slash);
            if (wrapper == null) {
                wrapper = first;
            } else if (!wrapper.equals(first)) {
                return null;
            }
        }
        return wrapper;
    }

    private static boolean isProjectEntry(String path) {
        String lower = path.toLowerCase(Locale.ROOT);
        String base = lower.substring(lower.lastIndexOf('/') + 1);
        return lower.endsWith(".bbmodel") || lower.endsWith(".geo.json") || base.equals("geometry.json");
    }

    private static int compareModels(ModelDocument a, ModelDocument b, String aKey, String bKey) {
        boolean aAvatar = isAvatarModel(aKey, a);
        boolean bAvatar = isAvatarModel(bKey, b);
        if (aAvatar != bAvatar) {
            return aAvatar ? -1 : 1;
        }
        return aKey.compareTo(bKey);
    }

    private static boolean isAvatarModel(String key, ModelDocument document) {
        String lowerKey = key == null ? "" : key.toLowerCase(Locale.ROOT);
        if (lowerKey.endsWith("/avatar.bbmodel") || lowerKey.equals("avatar.bbmodel")) {
            return true;
        }
        String id = document.identity() == null ? "" : document.identity().toLowerCase(Locale.ROOT);
        return id.contains("avatar") && !id.contains("avatar.nbt");
    }

    private static ResourceKey safeResourceKey(String entryName) throws IOException {
        try {
            return new ResourceKey(entryName);
        } catch (IllegalArgumentException invalid) {
            throw new IOException("Invalid model entry name: " + entryName, invalid);
        }
    }

    private static String identity(String sourceName) {
        String safe = (sourceName == null || sourceName.isBlank()) ? "model" : sourceName;
        return safe.length() > 1024 ? "core:" + safe.substring(safe.length() - 1024) : "core:" + safe;
    }

    private static String entryName(String sourceName) {
        String name = sourceName == null ? "" : sourceName.replace('\\', '/').trim();
        int slash = name.lastIndexOf('/');
        if (slash >= 0) {
            name = name.substring(slash + 1);
        }
        if (name.isEmpty()) {
            return "model.bbmodel";
        }
        StringBuilder sb = new StringBuilder(name.length());
        for (int i = 0; i < name.length(); i++) {
            char c = name.charAt(i);
            sb.append(Character.isISOControl(c) || c == ':' ? '_' : c);
        }
        return sb.toString();
    }

    static boolean hasYsgpHeader(byte[] data) {
        return data != null && data.length >= 4 && data[0] == 'Y' && data[1] == 'S' && data[2] == 'G' && data[3] == 'P';
    }

    static boolean hasYsmCompiledWireHeader(byte[] data) {
        return data != null && data.length >= 7
                && (data[0] & 0xFF) == 0xEF
                && (data[1] & 0xFF) == 0xBB
                && (data[2] & 0xFF) == 0xBF
                && data[3] == 'Y' && data[4] == 'S' && data[5] == 'G' && data[6] == 'P';
    }

    static boolean isZipMagic(byte[] data) {
        return data.length >= 4 && data[0] == 'P' && data[1] == 'K';
    }
}
