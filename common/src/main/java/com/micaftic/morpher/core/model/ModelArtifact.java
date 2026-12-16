package com.micaftic.morpher.core.model;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.Objects;

/**
 * Immutable source artifact before compilation/import into a runtime assembly.
 *
 * <p>Keeps uncompiled container/file bytes separated from compiled {@link ModelRuntime} and
 * {@link ModelDescriptor} domain state so source caches and compiled caches evolve independently.</p>
 */
public final class ModelArtifact {
    private final ModelRef ref;
    private final String sourceName;
    private final String formatHint;
    private final String sourceDigestSha256;
    private final byte[] payload;

    public ModelArtifact(ModelRef ref, String sourceName, String formatHint, byte[] payload) {
        this.ref = Objects.requireNonNull(ref, "ref");
        this.sourceName = Objects.requireNonNull(sourceName, "sourceName");
        this.formatHint = (formatHint == null || formatHint.isBlank()) ? "auto" : formatHint;
        Objects.requireNonNull(payload, "payload");
        this.payload = payload.clone();
        this.sourceDigestSha256 = sha256Hex(this.payload);
    }

    public ModelRef ref() {
        return ref;
    }

    public String sourceName() {
        return sourceName;
    }

    public String formatHint() {
        return formatHint;
    }

    public String sourceDigestSha256() {
        return sourceDigestSha256;
    }

    public int payloadSize() {
        return payload.length;
    }

    public boolean isEmpty() {
        return payload.length == 0;
    }

    public byte[] payload() {
        return payload.clone();
    }

    public CompiledModelCacheKey compiledCacheKey() {
        return CompiledModelCacheKey.of(sourceDigestSha256, formatHint);
    }

    public static String sha256Hex(byte[] bytes) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(bytes));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof ModelArtifact other)) {
            return false;
        }
        return ref.equals(other.ref)
                && sourceName.equals(other.sourceName)
                && formatHint.equals(other.formatHint)
                && sourceDigestSha256.equals(other.sourceDigestSha256)
                && Arrays.equals(payload, other.payload);
    }

    @Override
    public int hashCode() {
        return Objects.hash(ref, sourceName, formatHint, sourceDigestSha256);
    }

    @Override
    public String toString() {
        return "ModelArtifact[ref=" + ref + ", sourceName=" + sourceName
                + ", formatHint=" + formatHint + ", bytes=" + payload.length + "]";
    }
}
