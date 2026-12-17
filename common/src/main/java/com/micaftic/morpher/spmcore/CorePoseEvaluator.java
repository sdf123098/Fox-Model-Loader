package com.micaftic.morpher.spmcore;

import com.micaftic.morpher.YesSteveModel;
import com.micaftic.morpher.core.model.PoseEvaluationPort;
import dev.spm.core.api.BoneMatrices;
import dev.spm.core.api.BonePose;
import dev.spm.core.api.Skeleton;
import dev.spm.core.render.cpu.BoneEvaluator;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * M5 Core-backed pose evaluator using {@code dev.spm.core.render.cpu.BoneEvaluator}.
 * Confined strictly to {@code com.micaftic.morpher.spmcore}.
 */
public final class CorePoseEvaluator implements PoseEvaluationPort {

    public static final CorePoseEvaluator INSTANCE = new CorePoseEvaluator();
    private static final float BLOCK_SCALE = 0.0625f;
    private static final int MAX_LOGGED_DIFFS = 32;

    private final Set<String> loggedDiffs = ConcurrentHashMap.newKeySet();

    private CorePoseEvaluator() {
    }

    @Override
    public EvaluatedPose evaluateBonePose(
            List<String> boneNames,
            int[] parents,
            float[] pivotsBlocks,
            float[] boneParams,
            float[] stateBuffer,
            boolean[] staticGlow,
            int boneCount
    ) {
        if (boneCount <= 0 || boneParams == null || boneParams.length < boneCount * 12) {
            return new EvaluatedPose(false, boneCount, new float[0], new float[0], new boolean[0], new float[0], "invalid-inputs");
        }
        try {
            List<String> safeNames = new ArrayList<>(boneCount);
            int[] safeParents = new int[boneCount];
            float[] safePivots = new float[boneCount * 3];
            for (int i = 0; i < boneCount; i++) {
                String rawName = (boneNames != null && i < boneNames.size()) ? boneNames.get(i) : null;
                safeNames.add((rawName == null || rawName.isBlank()) ? "bone#" + i : rawName + "#" + i);
                int p = (parents != null && i < parents.length) ? parents[i] : -1;
                safeParents[i] = (p >= 0 && p < boneCount && p != i) ? p : -1;
                if (pivotsBlocks != null && i * 3 + 2 < pivotsBlocks.length) {
                    safePivots[i * 3] = pivotsBlocks[i * 3] * BLOCK_SCALE;
                    safePivots[i * 3 + 1] = pivotsBlocks[i * 3 + 1] * BLOCK_SCALE;
                    safePivots[i * 3 + 2] = pivotsBlocks[i * 3 + 2] * BLOCK_SCALE;
                }
            }

            Skeleton skeleton = new Skeleton(safeNames, safeParents, safePivots);
            float[] rotations = new float[boneCount * 3];
            float[] translations = new float[boneCount * 3];
            float[] scales = new float[boneCount * 3];
            boolean[] ownHidden = new boolean[boneCount];
            boolean[] childrenHidden = new boolean[boneCount];
            int[] glow = new int[boneCount];

            for (int i = 0; i < boneCount; i++) {
                int p = i * 12;
                int v = i * 3;
                rotations[v] = boneParams[p];
                rotations[v + 1] = boneParams[p + 1];
                rotations[v + 2] = boneParams[p + 2];
                translations[v] = -boneParams[p + 3] * BLOCK_SCALE;
                translations[v + 1] = boneParams[p + 4] * BLOCK_SCALE;
                translations[v + 2] = boneParams[p + 5] * BLOCK_SCALE;
                scales[v] = boneParams[p + 6];
                scales[v + 1] = boneParams[p + 7];
                scales[v + 2] = boneParams[p + 8];
                ownHidden[i] = boneParams[p + 9] != 0.0f;
                childrenHidden[i] = boneParams[p + 10] != 0.0f;
                glow[i] = isBoneGlowing(staticGlow != null && i < staticGlow.length && staticGlow[i], i, stateBuffer) ? 15 : 255;
            }

            BonePose pose = new BonePose(rotations, translations, scales, ownHidden, childrenHidden, glow);
            BoneMatrices matrices = BoneEvaluator.evaluate(skeleton, pose);
            float[] transforms = matrices.transforms();
            float[] pivotLocators = new float[boneCount * 3];
            for (int i = 0; i < boneCount; i++) {
                int m = i * 16;
                int v = i * 3;
                float px = safePivots[v];
                float py = safePivots[v + 1];
                float pz = safePivots[v + 2];
                pivotLocators[v] = transforms[m] * px + transforms[m + 4] * py + transforms[m + 8] * pz + transforms[m + 12];
                pivotLocators[v + 1] = transforms[m + 1] * px + transforms[m + 5] * py + transforms[m + 9] * pz + transforms[m + 13];
                pivotLocators[v + 2] = transforms[m + 2] * px + transforms[m + 6] * py + transforms[m + 10] * pz + transforms[m + 14];
            }
            return new EvaluatedPose(
                    true,
                    matrices.boneCount(),
                    transforms,
                    matrices.normals(),
                    matrices.visible(),
                    pivotLocators,
                    ""
            );
        } catch (RuntimeException e) {
            return new EvaluatedPose(false, boneCount, new float[0], new float[0], new boolean[0], new float[0],
                    e.getClass().getSimpleName() + ": " + e.getMessage());
        }
    }

    @Override
    public void applyLocatorStateBuffer(EvaluatedPose pose, float[] boneParams, float[] stateBuffer) {
        if (pose == null || !pose.success() || boneParams == null || stateBuffer == null) {
            return;
        }
        float[] locators = pose.locatorPositions3();
        boolean[] visible = pose.visible();
        int n = pose.boneCount();
        for (int i = 0; i < n; i++) {
            int p = i * 12;
            if (p + 11 < boneParams.length && boneParams[p + 11] == 1.0f && i < visible.length && visible[i]) {
                int off = i * 4;
                if (off + 2 < stateBuffer.length && i * 3 + 2 < locators.length) {
                    stateBuffer[off] = -locators[i * 3] * 16.0f;
                    stateBuffer[off + 1] = locators[i * 3 + 1] * 16.0f;
                    stateBuffer[off + 2] = locators[i * 3 + 2] * 16.0f;
                }
            }
        }
    }

    @Override
    public boolean writeBlaze3DTexelRecords(
            EvaluatedPose pose,
            float[] rootPose16,
            float[] rootNormal9,
            boolean[] staticGlow,
            float[] stateBuffer,
            int packedLight,
            ByteBuffer out,
            int passMode
    ) {
        if (pose == null || !pose.success() || rootPose16 == null || rootPose16.length < 16
                || rootNormal9 == null || rootNormal9.length < 9 || out == null) {
            return false;
        }
        int boneCount = pose.boneCount();
        if (boneCount <= 0 || out.capacity() < boneCount * BONE_RECORD_BYTES) {
            return false;
        }
        out.clear();

        float r00 = rootPose16[0], r01 = rootPose16[1], r02 = rootPose16[2], r03 = rootPose16[3];
        float r10 = rootPose16[4], r11 = rootPose16[5], r12 = rootPose16[6], r13 = rootPose16[7];
        float r20 = rootPose16[8], r21 = rootPose16[9], r22 = rootPose16[10], r23 = rootPose16[11];
        float r30 = rootPose16[12], r31 = rootPose16[13], r32 = rootPose16[14], r33 = rootPose16[15];

        float rn00 = rootNormal9[0], rn01 = rootNormal9[1], rn02 = rootNormal9[2];
        float rn10 = rootNormal9[3], rn11 = rootNormal9[4], rn12 = rootNormal9[5];
        float rn20 = rootNormal9[6], rn21 = rootNormal9[7], rn22 = rootNormal9[8];

        float[] transforms = pose.localTransforms16();
        float[] normals = pose.localNormals9();
        boolean[] visible = pose.visible();

        for (int i = 0; i < boneCount; i++) {
            boolean boneStaticGlow = staticGlow != null && i < staticGlow.length && staticGlow[i];
            boolean glowing = isBoneGlowing(boneStaticGlow, i, stateBuffer);
            boolean passVisible = i < visible.length && visible[i]
                    && (passMode == PASS_ALL
                    || (passMode == PASS_NON_GLOW && !glowing)
                    || (passMode == PASS_GLOW && glowing));
            if (!passVisible) {
                writeHiddenRecord(out);
                continue;
            }

            int mOff = i * 16;
            float l00 = transforms[mOff], l01 = transforms[mOff + 1], l02 = transforms[mOff + 2], l03 = transforms[mOff + 3];
            float l10 = transforms[mOff + 4], l11 = transforms[mOff + 5], l12 = transforms[mOff + 6], l13 = transforms[mOff + 7];
            float l20 = transforms[mOff + 8], l21 = transforms[mOff + 9], l22 = transforms[mOff + 10], l23 = transforms[mOff + 11];
            float l30 = transforms[mOff + 12], l31 = transforms[mOff + 13], l32 = transforms[mOff + 14], l33 = transforms[mOff + 15];

            out.putFloat(r00 * l00 + r10 * l01 + r20 * l02 + r30 * l03);
            out.putFloat(r01 * l00 + r11 * l01 + r21 * l02 + r31 * l03);
            out.putFloat(r02 * l00 + r12 * l01 + r22 * l02 + r32 * l03);
            out.putFloat(r03 * l00 + r13 * l01 + r23 * l02 + r33 * l03);

            out.putFloat(r00 * l10 + r10 * l11 + r20 * l12 + r30 * l13);
            out.putFloat(r01 * l10 + r11 * l11 + r21 * l12 + r31 * l13);
            out.putFloat(r02 * l10 + r12 * l11 + r22 * l12 + r32 * l13);
            out.putFloat(r03 * l10 + r13 * l11 + r23 * l12 + r33 * l13);

            out.putFloat(r00 * l20 + r10 * l21 + r20 * l22 + r30 * l23);
            out.putFloat(r01 * l20 + r11 * l21 + r21 * l22 + r31 * l23);
            out.putFloat(r02 * l20 + r12 * l21 + r22 * l22 + r32 * l23);
            out.putFloat(r03 * l20 + r13 * l21 + r23 * l22 + r33 * l23);

            out.putFloat(r00 * l30 + r10 * l31 + r20 * l32 + r30 * l33);
            out.putFloat(r01 * l30 + r11 * l31 + r21 * l32 + r31 * l33);
            out.putFloat(r02 * l30 + r12 * l31 + r22 * l32 + r32 * l33);
            out.putFloat(r03 * l30 + r13 * l31 + r23 * l32 + r33 * l33);

            int nOff = i * 9;
            float ln00 = normals[nOff], ln01 = normals[nOff + 1], ln02 = normals[nOff + 2];
            float ln10 = normals[nOff + 3], ln11 = normals[nOff + 4], ln12 = normals[nOff + 5];
            float ln20 = normals[nOff + 6], ln21 = normals[nOff + 7], ln22 = normals[nOff + 8];

            out.putFloat(rn00 * ln00 + rn10 * ln01 + rn20 * ln02);
            out.putFloat(rn01 * ln00 + rn11 * ln01 + rn21 * ln02);
            out.putFloat(rn02 * ln00 + rn12 * ln01 + rn22 * ln02);
            out.putFloat(0.0f);

            out.putFloat(rn00 * ln10 + rn10 * ln11 + rn20 * ln12);
            out.putFloat(rn01 * ln10 + rn11 * ln11 + rn21 * ln12);
            out.putFloat(rn02 * ln10 + rn12 * ln11 + rn22 * ln12);
            out.putFloat(0.0f);

            out.putFloat(rn00 * ln20 + rn10 * ln21 + rn20 * ln22);
            out.putFloat(rn01 * ln20 + rn11 * ln21 + rn21 * ln22);
            out.putFloat(rn02 * ln20 + rn12 * ln21 + rn22 * ln22);
            out.putFloat(0.0f);

            out.putFloat(0.0f);
            out.putFloat(0.0f);
            out.putFloat(0.0f);
            out.putFloat(1.0f);

            int resolvedLight = resolveBonePackedLight(boneStaticGlow, i, stateBuffer, packedLight);
            out.putFloat((float) resolvedLight);
            out.putFloat(0.0f);
            out.putFloat(glowing ? 1.0f : 0.0f);
            out.putFloat(glowing ? 1.0f : 0.0f);
        }
        out.flip();
        return true;
    }

    @Override
    public void recordShadowDiff(String context, int boneIndex, float maxDelta) {
        String key = context + "#" + boneIndex;
        if (loggedDiffs.size() < MAX_LOGGED_DIFFS && loggedDiffs.add(key)) {
            YesSteveModel.LOGGER.debug("[M5-SHADOW] pose matrix diff bone={} maxDelta={}", key, maxDelta);
        }
    }

    private static boolean isBoneGlowing(boolean staticGlow, int boneIndex, float[] stateBuffer) {
        if (stateBuffer != null) {
            int off = boneIndex * 4 + 3;
            if (off >= 3 && off < stateBuffer.length) {
                float override = stateBuffer[off];
                if (override < 0.0f) {
                    return false;
                }
                if (override >= 1.0f) {
                    return Math.round(override) - 1 > 0;
                }
            }
        }
        return staticGlow;
    }

    private static int resolveBonePackedLight(boolean staticGlow, int boneIndex, float[] stateBuffer, int packedLight) {
        if (stateBuffer != null) {
            int off = boneIndex * 4 + 3;
            if (off >= 3 && off < stateBuffer.length) {
                float override = stateBuffer[off];
                if (override < 0.0f) {
                    return packedLight;
                }
                if (override >= 1.0f) {
                    int level = Math.max(0, Math.min(15, Math.round(override) - 1));
                    if (level == 0) {
                        return packedLight;
                    }
                    if (level >= 15) {
                        return FULL_BRIGHT_LIGHT;
                    }
                    int block = Math.max((packedLight >>> 4) & 0xF, level);
                    int sky = Math.max((packedLight >>> 20) & 0xF, level);
                    return (sky << 20) | (block << 4);
                }
            }
        }
        return staticGlow ? FULL_BRIGHT_LIGHT : packedLight;
    }

    private static void writeHiddenRecord(ByteBuffer out) {
        out.putFloat(1.0f); out.putFloat(0.0f); out.putFloat(0.0f); out.putFloat(0.0f);
        out.putFloat(0.0f); out.putFloat(1.0f); out.putFloat(0.0f); out.putFloat(0.0f);
        out.putFloat(0.0f); out.putFloat(0.0f); out.putFloat(1.0f); out.putFloat(0.0f);
        out.putFloat(0.0f); out.putFloat(0.0f); out.putFloat(0.0f); out.putFloat(1.0f);
        out.putFloat(1.0f); out.putFloat(0.0f); out.putFloat(0.0f); out.putFloat(0.0f);
        out.putFloat(0.0f); out.putFloat(1.0f); out.putFloat(0.0f); out.putFloat(0.0f);
        out.putFloat(0.0f); out.putFloat(0.0f); out.putFloat(1.0f); out.putFloat(0.0f);
        out.putFloat(0.0f); out.putFloat(0.0f); out.putFloat(0.0f); out.putFloat(1.0f);
        out.putFloat(0.0f); out.putFloat(1.0f); out.putFloat(0.0f); out.putFloat(0.0f);
    }
}
