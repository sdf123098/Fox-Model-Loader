package com.micaftic.morpher.core.model;

import com.micaftic.morpher.YesSteveModel;
import com.micaftic.morpher.spmcore.SpmCoreHostRuntime;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Objects;

/**
 * Versioned cache key for compiled Core artifacts, kept separate from legacy YSM sync hashes.
 *
 * <p>Changing {@code coreVersion}, {@code adapterVersion}, {@code modId}, {@code formatHint}, or
 * {@code sourceDigest} naturally invalidates stale compiled caches without breaking wire compatibility.</p>
 */
public record CompiledModelCacheKey(
        String coreVersion,
        String adapterVersion,
        String modId,
        String formatHint,
        String sourceDigest,
        String storageHash
) {
    public static CompiledModelCacheKey of(String sourceDigest, String formatHint) {
        return of(SpmCoreHostRuntime.EXPECTED_CORE_VERSION, SpmCoreHostRuntime.ADAPTER_VERSION,
                YesSteveModel.MOD_ID, formatHint, sourceDigest);
    }

    public static CompiledModelCacheKey of(
            String coreVersion,
            String adapterVersion,
            String modId,
            String formatHint,
            String sourceDigest
    ) {
        String c = requireNonBlank(coreVersion, "coreVersion");
        String a = requireNonBlank(adapterVersion, "adapterVersion");
        String m = requireNonBlank(modId, "modId");
        String f = (formatHint == null || formatHint.isBlank()) ? "auto" : formatHint.trim();
        String d = requireNonBlank(sourceDigest, "sourceDigest");
        String hash = deriveStorageHash(c, a, m, f, d);
        return new CompiledModelCacheKey(c, a, m, f, d, hash);
    }

    public static String cacheNamespace() {
        return cacheNamespace(SpmCoreHostRuntime.EXPECTED_CORE_VERSION, SpmCoreHostRuntime.ADAPTER_VERSION, YesSteveModel.MOD_ID);
    }

    public static String cacheNamespace(String coreVersion, String adapterVersion, String modId) {
        return modId + ":compiled_cache\ncoreVersion=" + coreVersion + "\nadapterVersion=" + adapterVersion;
    }

    private static String deriveStorageHash(String coreVersion, String adapterVersion, String modId,
                                            String formatHint, String sourceDigest) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            String payload = cacheNamespace(coreVersion, adapterVersion, modId)
                    + "\nformat=" + formatHint + "\ndigest=" + sourceDigest;
            return HexFormat.of().formatHex(md.digest(payload.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }

    private static String requireNonBlank(String value, String name) {
        Objects.requireNonNull(value, name);
        String trimmed = value.trim();
        if (trimmed.isEmpty()) {
            throw new IllegalArgumentException(name + " must not be blank");
        }
        return trimmed;
    }
}
