package com.micaftic.morpher.spmcore;

import com.micaftic.morpher.core.model.AnimationRuntimePort;
import com.micaftic.morpher.core.model.ModelImportPort;
import com.micaftic.morpher.core.model.PoseEvaluationPort;
import dev.spm.core.api.FormatHint;
import dev.spm.core.api.ModelSourceKind;
import dev.spm.core.format.mxc.MxcModelAdapter;
import dev.spm.core.parser.SpmModelParser;

/**
 * Unique FMLR host entrypoint into {@code dev.spm.core} (M1 zero-behavior-switch binding).
 *
 * <p>All production code outside {@code com.micaftic.morpher.spmcore} is forbidden from importing
 * or referencing {@code dev.spm.core} directly (enforced by {@code SpmCoreBoundaryTest}).</p>
 */
public final class SpmCoreHostRuntime {
    public static final String EXPECTED_CORE_VERSION = "1.4.0";
    public static final String ADAPTER_VERSION = "fmlr-spmcore-1.4.0-r1";

    private SpmCoreHostRuntime() {
    }

    /** Returns the Core-backed {@link ModelImportPort} without exposing {@code dev.spm.core.*}. */
    public static ModelImportPort importPort() {
        return CoreImportFacade.INSTANCE;
    }

    /** Returns the Core-backed {@link AnimationRuntimePort} without exposing {@code dev.spm.core.*}. */
    public static AnimationRuntimePort animationPort() {
        return CoreRuntimeBridge.INSTANCE;
    }

    /** Returns the Core-backed {@link PoseEvaluationPort} without exposing {@code dev.spm.core.*}. */
    public static PoseEvaluationPort posePort() {
        return CorePoseEvaluator.INSTANCE;
    }

    /** Verifies that the pinned Core 1.4.0 API, parser, and MXC format modules are linked. */
    public static ProbeResult probe() {
        return new ProbeResult(
                ADAPTER_VERSION,
                EXPECTED_CORE_VERSION,
                FormatHint.values().length,
                ModelSourceKind.values().length,
                MxcModelAdapter.class != null,
                SpmModelParser.class != null
        );
    }

    public record ProbeResult(
            String adapterVersion,
            String expectedCoreVersion,
            int formatHintCount,
            int sourceKindCount,
            boolean mxcPresent,
            boolean parserPresent
    ) {
    }
}
