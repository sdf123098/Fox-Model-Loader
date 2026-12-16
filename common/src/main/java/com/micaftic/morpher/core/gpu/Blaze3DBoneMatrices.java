package com.micaftic.morpher.core.gpu;

import com.elfmcys.yesstevemodel.geckolib3.geo.ModelRendererBridge.BoneRenderPass;
import com.elfmcys.yesstevemodel.geckolib3.geo.render.built.GeoModel;
import com.micaftic.morpher.core.model.CoreMigrationMode;
import com.micaftic.morpher.core.model.PoseEvaluationPort;
import com.micaftic.morpher.spmcore.SpmCoreHostRuntime;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Evaluates FMLR {@link GeoModel} bone transforms into the 144B/bone RGBA32F texel layout
 * shared with SPM's Blaze3D shaders (temporary adapter until M4 replaces GeoModel with Core poses).
 */
public final class Blaze3DBoneMatrices {
    public static final int FULL_BRIGHT_LIGHT = 0xF000F0;

    private static final float[] matrix4Scratch = new float[16];
    private static final float[] matrix3Scratch = new float[9];
    private static final Matrix4f identityScratch = new Matrix4f();
    private static final Matrix4f globalBoneScratch = new Matrix4f();
    private static final Matrix3f localNormalScratch = new Matrix3f();
    private static final Matrix3f globalNormalScratch = new Matrix3f();

    private static Matrix4f[] boneLocalScratch = new Matrix4f[0];
    private static boolean[] boneComputedScratch = new boolean[0];
    private static boolean[] boneVisibleScratch = new boolean[0];

    private Blaze3DBoneMatrices() {
    }

    public static boolean write(
            GeoModel model,
            Matrix4f rootPose,
            Matrix3f rootNormal,
            float[] boneParams,
            float[] stateBuffer,
            int packedLight,
            ByteBuffer out
    ) {
        return write(model, rootPose, rootNormal, boneParams, stateBuffer, packedLight, out, BoneRenderPass.ALL);
    }

    public static boolean write(
            GeoModel model,
            Matrix4f rootPose,
            Matrix3f rootNormal,
            float[] boneParams,
            float[] stateBuffer,
            int packedLight,
            ByteBuffer out,
            BoneRenderPass bonePass
    ) {
        if (model == null || model.bakedBones == null || out == null) {
            return false;
        }
        int boneCount = model.bakedBones.size();
        if (boneCount <= 0 || boneParams == null || boneParams.length < boneCount * 12) {
            return false;
        }

        CoreMigrationMode mode = CoreMigrationMode.renderPoseMode();
        if (mode == CoreMigrationMode.CORE) {
            return writeWithCore(model, rootPose, rootNormal, boneParams, stateBuffer, packedLight, out, bonePass);
        }

        ensureBoneScratch(boneCount);
        Arrays.fill(boneVisibleScratch, 0, boneCount, false);
        out.clear();

        int[] boneOrder = model.bakedBoneOrder;
        if (boneOrder != null && boneOrder.length == boneCount) {
            for (int orderIndex = 0; orderIndex < boneCount; orderIndex++) {
                computeBoneLocalTransformLinear(boneOrder[orderIndex], model.bakedBones, boneParams, stateBuffer);
            }
        } else {
            Arrays.fill(boneComputedScratch, 0, boneCount, false);
            for (int i = 0; i < boneCount; i++) {
                computeBoneLocalTransform(i, model.bakedBones, boneParams, stateBuffer);
            }
        }

        for (int i = 0; i < boneCount; i++) {
            GeoModel.BakedBone bone = model.bakedBones.get(i);
            boolean glowing = isBoneGlowing(bone, i, stateBuffer);
            boolean passVisible = boneVisibleScratch[i]
                    && (bonePass == BoneRenderPass.ALL
                    || (bonePass == BoneRenderPass.NON_GLOW && !glowing)
                    || (bonePass == BoneRenderPass.GLOW && glowing));
            if (!passVisible) {
                writeMatrix4(out, identityScratch.identity());
                writeIdentityNormal(out);
                out.putFloat(0.0f);
                out.putFloat(1.0f);
                out.putFloat(0.0f);
                out.putFloat(0.0f);
                continue;
            }

            Matrix4f localBoneMat = boneLocalScratch[i];
            globalBoneScratch.set(rootPose).mul(localBoneMat);
            writeMatrix4(out, globalBoneScratch);

            localBoneMat.normal(localNormalScratch);
            globalNormalScratch.set(rootNormal).mul(localNormalScratch);
            writeMatrix3AsMatrix4(out, globalNormalScratch);

            int resolvedLight = resolveBonePackedLight(bone, i, stateBuffer, packedLight);
            out.putFloat((float) resolvedLight);
            out.putFloat(0.0f);
            out.putFloat(glowing ? 1.0f : 0.0f);
            out.putFloat(glowing ? 1.0f : 0.0f);
        }

        out.flip();
        if (mode == CoreMigrationMode.SHADOW) {
            auditShadowPose(model, boneParams, stateBuffer, boneCount);
        }
        return true;
    }

    private static boolean writeWithCore(
            GeoModel model,
            Matrix4f rootPose,
            Matrix3f rootNormal,
            float[] boneParams,
            float[] stateBuffer,
            int packedLight,
            ByteBuffer out,
            BoneRenderPass bonePass
    ) {
        int boneCount = model.bakedBones.size();
        TopologySnapshot topology = snapshotTopology(model.bakedBones, boneCount);
        PoseEvaluationPort.EvaluatedPose pose = SpmCoreHostRuntime.posePort().evaluateBonePose(
                topology.names,
                topology.parents,
                topology.pivots,
                boneParams,
                stateBuffer,
                topology.glow,
                boneCount
        );
        if (!pose.success()) {
            return false;
        }
        SpmCoreHostRuntime.posePort().applyLocatorStateBuffer(pose, boneParams, stateBuffer);
        rootPose.get(matrix4Scratch);
        rootNormal.get(matrix3Scratch);
        int passMode = bonePass == BoneRenderPass.GLOW
                ? PoseEvaluationPort.PASS_GLOW
                : (bonePass == BoneRenderPass.NON_GLOW ? PoseEvaluationPort.PASS_NON_GLOW : PoseEvaluationPort.PASS_ALL);
        return SpmCoreHostRuntime.posePort().writeBlaze3DTexelRecords(
                pose,
                matrix4Scratch,
                matrix3Scratch,
                topology.glow,
                stateBuffer,
                packedLight,
                out,
                passMode
        );
    }

    private static void auditShadowPose(GeoModel model, float[] boneParams, float[] stateBuffer, int boneCount) {
        TopologySnapshot topology = snapshotTopology(model.bakedBones, boneCount);
        PoseEvaluationPort.EvaluatedPose pose = SpmCoreHostRuntime.posePort().evaluateBonePose(
                topology.names,
                topology.parents,
                topology.pivots,
                boneParams,
                stateBuffer,
                topology.glow,
                boneCount
        );
        if (!pose.success()) {
            return;
        }
        float[] transforms = pose.localTransforms16();
        for (int i = 0; i < boneCount; i++) {
            Matrix4f legacyMat = boneLocalScratch[i];
            if (legacyMat == null) {
                continue;
            }
            legacyMat.get(matrix4Scratch);
            float maxDelta = 0.0f;
            int off = i * 16;
            for (int j = 0; j < 16; j++) {
                maxDelta = Math.max(maxDelta, Math.abs(matrix4Scratch[j] - transforms[off + j]));
            }
            if (maxDelta > 1.0e-3f) {
                SpmCoreHostRuntime.posePort().recordShadowDiff("blaze3d", i, maxDelta);
            }
        }
    }

    private static TopologySnapshot snapshotTopology(List<GeoModel.BakedBone> bones, int boneCount) {
        List<String> names = new ArrayList<>(boneCount);
        int[] parents = new int[boneCount];
        float[] pivots = new float[boneCount * 3];
        boolean[] glow = new boolean[boneCount];
        for (int i = 0; i < boneCount; i++) {
            GeoModel.BakedBone bone = bones.get(i);
            names.add(bone.name);
            parents[i] = bone.parentIdx;
            pivots[i * 3] = bone.pivotX;
            pivots[i * 3 + 1] = bone.pivotY;
            pivots[i * 3 + 2] = bone.pivotZ;
            glow[i] = bone.glow;
        }
        return new TopologySnapshot(names, parents, pivots, glow);
    }

    private record TopologySnapshot(List<String> names, int[] parents, float[] pivots, boolean[] glow) {
    }

    public static boolean isBoneGlowing(GeoModel.BakedBone bone, int boneIndex, float[] stateBuffer) {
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
        return bone != null && bone.glow;
    }

    private static int resolveBonePackedLight(GeoModel.BakedBone bone, int boneIndex, float[] stateBuffer, int packedLight) {
        if (stateBuffer != null) {
            int off = boneIndex * 4 + 3;
            if (off >= 3 && off < stateBuffer.length) {
                float override = stateBuffer[off];
                if (override < 0.0f) {
                    return packedLight;
                }
                if (override >= 1.0f) {
                    int level = Math.clamp(Math.round(override) - 1, 0, 15);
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
        return (bone != null && bone.glow) ? FULL_BRIGHT_LIGHT : packedLight;
    }

    private static void ensureBoneScratch(int boneCount) {
        if (boneLocalScratch.length < boneCount) {
            boneLocalScratch = Arrays.copyOf(boneLocalScratch, boneCount);
            boneComputedScratch = Arrays.copyOf(boneComputedScratch, boneCount);
            boneVisibleScratch = Arrays.copyOf(boneVisibleScratch, boneCount);
        }
    }

    private static void computeBoneLocalTransformLinear(int idx, List<GeoModel.BakedBone> bones, float[] boneParams, float[] stateBuffer) {
        GeoModel.BakedBone bone = bones.get(idx);
        Matrix4f parentMatrix = identityScratch.identity();
        boolean isVisible = true;

        if (bone.parentIdx != -1) {
            parentMatrix = boneLocalScratch[bone.parentIdx];
            if (!boneVisibleScratch[bone.parentIdx]) {
                isVisible = false;
            }
        }

        Matrix4f localMat = boneLocalScratch[idx];
        if (localMat == null) {
            localMat = new Matrix4f();
            boneLocalScratch[idx] = localMat;
        }
        localMat.set(parentMatrix);

        int pOffset = idx * 12;
        float animRx = boneParams[pOffset];
        float animRy = boneParams[pOffset + 1];
        float animRz = boneParams[pOffset + 2];
        float animTx = boneParams[pOffset + 3];
        float animTy = boneParams[pOffset + 4];
        float animTz = boneParams[pOffset + 5];
        float animSx = boneParams[pOffset + 6];
        float animSy = boneParams[pOffset + 7];
        float animSz = boneParams[pOffset + 8];
        float unk1 = boneParams[pOffset + 9];
        float unk2 = boneParams[pOffset + 10];
        float unk3 = boneParams[pOffset + 11];

        if ((animSx == 0.0f || animSy == 0.0f || animSz == 0.0f) || unk1 == 1.0f || unk2 == 1.0f) {
            isVisible = false;
        }

        localMat.translate((bone.pivotX - animTx) * 0.0625f, (bone.pivotY + animTy) * 0.0625f, (bone.pivotZ + animTz) * 0.0625f);
        localMat.rotateZ(animRz);
        localMat.rotateY(animRy);
        localMat.rotateX(animRx);
        if (animSx != 1.0f || animSy != 1.0f || animSz != 1.0f) {
            localMat.scale(animSx, animSy, animSz);
        }

        if (unk3 == 1.0F && stateBuffer != null && isVisible) {
            int stateOffset = idx * 4;
            if (stateOffset + 2 < stateBuffer.length) {
                stateBuffer[stateOffset] = -localMat.m30() * 16.0f;
                stateBuffer[stateOffset + 1] = localMat.m31() * 16.0f;
                stateBuffer[stateOffset + 2] = localMat.m32() * 16.0f;
            }
        }

        localMat.translate(-bone.pivotX / 16.0f, -bone.pivotY / 16.0f, -bone.pivotZ / 16.0f);
        boneVisibleScratch[idx] = isVisible;
    }

    private static Matrix4f computeBoneLocalTransform(int idx, List<GeoModel.BakedBone> bones, float[] boneParams, float[] stateBuffer) {
        if (boneComputedScratch[idx]) {
            return boneLocalScratch[idx];
        }

        GeoModel.BakedBone bone = bones.get(idx);
        Matrix4f parentMatrix = identityScratch.identity();
        boolean isVisible = true;

        if (bone.parentIdx != -1) {
            parentMatrix = computeBoneLocalTransform(bone.parentIdx, bones, boneParams, stateBuffer);
            if (!boneVisibleScratch[bone.parentIdx]) {
                isVisible = false;
            }
        }

        Matrix4f localMat = boneLocalScratch[idx];
        if (localMat == null) {
            localMat = new Matrix4f();
            boneLocalScratch[idx] = localMat;
        }
        localMat.set(parentMatrix);

        int pOffset = idx * 12;
        float animRx = boneParams[pOffset];
        float animRy = boneParams[pOffset + 1];
        float animRz = boneParams[pOffset + 2];
        float animTx = boneParams[pOffset + 3];
        float animTy = boneParams[pOffset + 4];
        float animTz = boneParams[pOffset + 5];
        float animSx = boneParams[pOffset + 6];
        float animSy = boneParams[pOffset + 7];
        float animSz = boneParams[pOffset + 8];
        float unk1 = boneParams[pOffset + 9];
        float unk2 = boneParams[pOffset + 10];
        float unk3 = boneParams[pOffset + 11];

        if ((animSx == 0.0f || animSy == 0.0f || animSz == 0.0f) || unk1 == 1.0f || unk2 == 1.0f) {
            isVisible = false;
        }

        localMat.translate((bone.pivotX - animTx) * 0.0625f, (bone.pivotY + animTy) * 0.0625f, (bone.pivotZ + animTz) * 0.0625f);
        localMat.rotateZ(animRz);
        localMat.rotateY(animRy);
        localMat.rotateX(animRx);
        if (animSx != 1.0f || animSy != 1.0f || animSz != 1.0f) {
            localMat.scale(animSx, animSy, animSz);
        }

        if (unk3 == 1.0F && stateBuffer != null && isVisible) {
            int stateOffset = idx * 4;
            if (stateOffset + 2 < stateBuffer.length) {
                stateBuffer[stateOffset] = -localMat.m30() * 16.0f;
                stateBuffer[stateOffset + 1] = localMat.m31() * 16.0f;
                stateBuffer[stateOffset + 2] = localMat.m32() * 16.0f;
            }
        }

        localMat.translate(-bone.pivotX / 16.0f, -bone.pivotY / 16.0f, -bone.pivotZ / 16.0f);
        boneVisibleScratch[idx] = isVisible;
        boneComputedScratch[idx] = true;
        return localMat;
    }

    private static void writeMatrix4(ByteBuffer out, Matrix4f matrix) {
        matrix.get(matrix4Scratch);
        for (int i = 0; i < 16; i++) {
            out.putFloat(matrix4Scratch[i]);
        }
    }

    private static void writeMatrix3AsMatrix4(ByteBuffer out, Matrix3f matrix) {
        matrix.get(matrix3Scratch);
        out.putFloat(matrix3Scratch[0]);
        out.putFloat(matrix3Scratch[1]);
        out.putFloat(matrix3Scratch[2]);
        out.putFloat(0.0f);
        out.putFloat(matrix3Scratch[3]);
        out.putFloat(matrix3Scratch[4]);
        out.putFloat(matrix3Scratch[5]);
        out.putFloat(0.0f);
        out.putFloat(matrix3Scratch[6]);
        out.putFloat(matrix3Scratch[7]);
        out.putFloat(matrix3Scratch[8]);
        out.putFloat(0.0f);
        out.putFloat(0.0f);
        out.putFloat(0.0f);
        out.putFloat(0.0f);
        out.putFloat(1.0f);
    }

    private static void writeIdentityNormal(ByteBuffer out) {
        out.putFloat(1.0f);
        out.putFloat(0.0f);
        out.putFloat(0.0f);
        out.putFloat(0.0f);
        out.putFloat(0.0f);
        out.putFloat(1.0f);
        out.putFloat(0.0f);
        out.putFloat(0.0f);
        out.putFloat(0.0f);
        out.putFloat(0.0f);
        out.putFloat(1.0f);
        out.putFloat(0.0f);
        out.putFloat(0.0f);
        out.putFloat(0.0f);
        out.putFloat(0.0f);
        out.putFloat(1.0f);
    }
}
