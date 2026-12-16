package com.micaftic.morpher.core.model;

import java.util.List;
import java.util.Map;

/**
 * Host domain port bridging animation runtime, Molang evaluation, and locomotion action
 * resolution to {@code dev.spm.core.*} without leaking Core types outside {@code spmcore}.
 */
public interface AnimationRuntimePort {

    MolangEvalResult evaluateMolang(
            String expression,
            boolean isScript,
            Map<String, Double> queries,
            Map<String, Double> variables
    );

    boolean verifyMolangShadowMatch(
            String expression,
            boolean isScript,
            double legacyValue,
            Map<String, Double> queries,
            Map<String, Double> variables
    );

    String resolveLocomotionActionName(ActionSnapshotInput snapshot);

    void recordActionMismatch(String legacyName, String coreName);

    PoseSampleResult evaluateClipAndControllers(
            List<String> boneNames,
            int[] boneParents,
            float[] bonePivots,
            String animationsJson,
            String controllersJson,
            String controllerName,
            String directClipName,
            long tick,
            long frame,
            Map<String, Double> queries,
            Map<String, Double> variables
    );

    ShadowStats shadowStats();

    record MolangEvalResult(
            boolean success,
            double value,
            Map<String, Double> updatedVariables,
            String error
    ) {
    }

    record ActionSnapshotInput(
            boolean deadOrDying,
            boolean riptide,
            boolean sleeping,
            boolean swimming,
            boolean swimmingPose,
            boolean onClimbable,
            boolean flying,
            boolean elytraFlying,
            boolean inWater,
            boolean onGround,
            boolean crouching,
            boolean sprinting,
            boolean attacked,
            boolean moving,
            float verticalSpeed,
            boolean riding
    ) {
    }

    record HostEffectCue(
            String kind,
            String resource,
            Map<String, Double> parameters,
            String controllerScope
    ) {
    }

    record PoseSampleResult(
            boolean success,
            int boneCount,
            float[] rotations,
            float[] translations,
            float[] scales,
            boolean[] ownHidden,
            boolean[] childrenHidden,
            int[] glow,
            int[] colorsRgba,
            List<HostEffectCue> effects,
            Map<String, Double> variables,
            String activeState,
            String error
    ) {
    }

    record ShadowStats(
            long molangChecks,
            long molangMismatches,
            long actionChecks,
            long actionMismatches
    ) {
    }
}
