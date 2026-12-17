package com.micaftic.morpher.core.model.lifecycle;

/**
 * Memory/size admission gate for synchronous import preview decodes.
 */
public final class ModelDecodeAdmission {

    public static final long DEFAULT_MAX_PREVIEW_BYTES = 128L * 1024L * 1024L;

    private ModelDecodeAdmission() {
    }

    public static boolean previewFits(long byteLength) {
        return byteLength >= 0L && byteLength <= DEFAULT_MAX_PREVIEW_BYTES;
    }
}
