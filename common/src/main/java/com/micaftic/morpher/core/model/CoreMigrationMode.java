package com.micaftic.morpher.core.model;

import java.util.Locale;

/**
 * Runtime migration switches isolating each M-series cutover behind reversible gates.
 */
public enum CoreMigrationMode {
    LEGACY,
    SHADOW,
    CORE;

    public static final String IMPORT_MODE_PROPERTY = "foxmodelloader.core.import";
    public static final String ANIMATION_MODE_PROPERTY = "foxmodelloader.core.animation";
    public static final String RENDER_POSE_MODE_PROPERTY = "foxmodelloader.core.renderPose";
    public static final String MXC_ENABLED_PROPERTY = "foxmodelloader.core.mxc";

    public static CoreMigrationMode importMode() {
        return modeFor(IMPORT_MODE_PROPERTY, CORE);
    }

    public static CoreMigrationMode animationMode() {
        return modeFor(ANIMATION_MODE_PROPERTY, CORE);
    }

    public static CoreMigrationMode renderPoseMode() {
        return modeFor(RENDER_POSE_MODE_PROPERTY, CORE);
    }

    public static boolean isMxcEnabled() {
        String configured = System.getProperty(MXC_ENABLED_PROPERTY);
        if (configured == null || configured.isBlank()) {
            return true;
        }
        return Boolean.parseBoolean(configured.trim());
    }

    public static CoreMigrationMode modeFor(String property, CoreMigrationMode fallback) {
        String value = System.getProperty(property);
        if (value == null || value.isBlank()) {
            return fallback;
        }
        return switch (value.trim().toUpperCase(Locale.ROOT)) {
            case "CORE" -> CORE;
            case "SHADOW" -> SHADOW;
            case "LEGACY" -> LEGACY;
            default -> fallback;
        };
    }
}
