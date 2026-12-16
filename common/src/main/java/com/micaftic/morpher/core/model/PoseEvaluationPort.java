package com.micaftic.morpher.core.model;

import java.nio.ByteBuffer;
import java.util.List;

/**
 * Host domain port bridging skeleton/pose matrix evaluation and 144B texel serialization
 * to {@code dev.spm.core.render.cpu.BoneEvaluator} without exposing {@code dev.spm.core.*}.
 */
public interface PoseEvaluationPort {

    int PASS_ALL = 0;
    int PASS_NON_GLOW = 1;
    int PASS_GLOW = 2;
    int BONE_RECORD_BYTES = 144;
    int FULL_BRIGHT_LIGHT = 0xF000F0;

    EvaluatedPose evaluateBonePose(
            List<String> boneNames,
            int[] parents,
            float[] pivotsBlocks,
            float[] boneParams,
            float[] stateBuffer,
            boolean[] staticGlow,
            int boneCount
    );

    void applyLocatorStateBuffer(
            EvaluatedPose pose,
            float[] boneParams,
            float[] stateBuffer
    );

    boolean writeBlaze3DTexelRecords(
            EvaluatedPose pose,
            float[] rootPose16,
            float[] rootNormal9,
            boolean[] staticGlow,
            float[] stateBuffer,
            int packedLight,
            ByteBuffer out,
            int passMode
    );

    void recordShadowDiff(String context, int boneIndex, float maxDelta);

    record EvaluatedPose(
            boolean success,
            int boneCount,
            float[] localTransforms16,
            float[] localNormals9,
            boolean[] visible,
            float[] locatorPositions3,
            String error
    ) {
    }
}
