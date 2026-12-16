package com.micaftic.morpher.core.model;

import com.micaftic.morpher.YesSteveModel;

import java.util.Objects;

/**
 * Unified domain router selecting between legacy and spm-core import pipelines via
 * {@link CoreMigrationMode#importMode()}.
 *
 * <p>All production code outside {@code com.micaftic.morpher.spmcore} routes through this class
 * and {@link ModelImportPort} without importing any {@code dev.spm.core.*} types.</p>
 */
public final class ModelFormatRouter {
    private static volatile ModelImportPort corePort;

    private ModelFormatRouter() {
    }

    public static void registerCorePort(ModelImportPort port) {
        corePort = Objects.requireNonNull(port, "port");
    }

    public static ModelImportPort activePort(ModelImportPort coreFallback) {
        CoreMigrationMode mode = CoreMigrationMode.importMode();
        if (mode == CoreMigrationMode.LEGACY) {
            return LegacyImportAdapter.INSTANCE;
        }
        return corePort != null ? corePort : (coreFallback != null ? coreFallback : LegacyImportAdapter.INSTANCE);
    }

    public static ProbeComparison probeWithGate(byte[] payload, String sourceName, ModelImportPort coreCandidate) {
        ModelImportPort core = coreCandidate != null ? coreCandidate : corePort;
        ModelImportPort.ProbeResult legacyResult = LegacyImportAdapter.INSTANCE.probe(payload, sourceName);
        CoreMigrationMode mode = CoreMigrationMode.importMode();
        if (mode == CoreMigrationMode.LEGACY || core == null) {
            return new ProbeComparison(mode, legacyResult, legacyResult, true, "");
        }
        ModelImportPort.ProbeResult coreResult = core.probe(payload, sourceName);
        boolean consistent = Objects.equals(legacyResult.route(), coreResult.route())
                || ("LEGACY_UNSUPPORTED_MXC".equals(legacyResult.route()) && "YSM_V3_CONTAINER".equals(coreResult.formatKind()));
        if (mode == CoreMigrationMode.SHADOW) {
            if (!consistent) {
                YesSteveModel.LOGGER.info(
                        "[FMLR-SHADOW] probe diff source={} legacyRoute={} coreKind={} coreRoute={}",
                        sourceName, legacyResult.route(), coreResult.formatKind(), coreResult.route());
            }
            return new ProbeComparison(mode, legacyResult, coreResult, consistent,
                    consistent ? "" : legacyResult.route() + " vs " + coreResult.route());
        }
        return new ProbeComparison(mode, coreResult, coreResult, consistent, "");
    }

    public record ProbeComparison(
            CoreMigrationMode mode,
            ModelImportPort.ProbeResult effective,
            ModelImportPort.ProbeResult shadow,
            boolean routeMatches,
            String mismatchDetail
    ) {
    }
}
