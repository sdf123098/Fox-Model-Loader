package com.micaftic.morpher.spmcore;

import com.elfmcys.yesstevemodel.geckolib3.geo.ModelRendererBridge;
import com.elfmcys.yesstevemodel.geckolib3.geo.render.built.GeoModel;
import com.micaftic.morpher.audio.AudioTrackData;
import com.micaftic.morpher.core.gpu.Blaze3DBoneMatrices;
import com.micaftic.morpher.core.model.CoreMigrationMode;
import com.micaftic.morpher.core.model.PoseEvaluationPort;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class CorePoseMatrixEquivalenceTest {

    @AfterEach
    void clearProperty() {
        System.clearProperty(CoreMigrationMode.RENDER_POSE_MODE_PROPERTY);
    }

    @Test
    void coreBoneEvaluatorMatchesBlaze3DTexelBuffersWithinTolerance() {
        GeoModel.BakedBone root = new GeoModel.BakedBone();
        root.name = "Root";
        root.parentIdx = -1;
        root.pivotX = 0.0f;
        root.pivotY = 12.0f;
        root.pivotZ = 0.0f;
        root.glow = false;

        GeoModel.BakedBone arm = new GeoModel.BakedBone();
        arm.name = "RightArm";
        arm.parentIdx = 0;
        arm.pivotX = -5.0f;
        arm.pivotY = 22.0f;
        arm.pivotZ = 1.0f;
        arm.glow = true;

        GeoModel model = new GeoModel(
                new com.micaftic.morpher.geckolib3.geo.render.built.GeoBone[0],
                new String[37][0],
                new boolean[3],
                new com.micaftic.morpher.resource.models.GeometryDescription("geometry.test", 64, 64, 1, 2, new double[] {0, 1, 0}),
                new boolean[1]
        );
        model.bakedBones = List.of(root, arm);
        model.bakedBoneOrder = new int[] { 0, 1 };

        float[] boneParams = new float[] {
                0.15f, -0.25f, 0.35f,  2.0f, -1.5f, 0.5f,  1.0f, 1.1f, 0.9f,  0.0f, 0.0f, 0.0f,
                -0.4f, 0.2f, 0.1f,    -1.0f, 3.0f, -2.0f,  1.2f, 1.0f, 0.8f,  0.0f, 0.0f, 1.0f
        };
        float[] legacyState = new float[8];
        float[] coreState = new float[8];

        Matrix4f rootPose = new Matrix4f().translate(1.5f, -0.25f, 2.0f).rotateY(0.5f);
        Matrix3f rootNormal = new Matrix3f();
        rootPose.normal(rootNormal);

        ByteBuffer legacyBuf = ByteBuffer.allocateDirect(2 * 144).order(ByteOrder.LITTLE_ENDIAN);
        ByteBuffer coreBuf = ByteBuffer.allocateDirect(2 * 144).order(ByteOrder.LITTLE_ENDIAN);

        System.setProperty(CoreMigrationMode.RENDER_POSE_MODE_PROPERTY, "LEGACY");
        assertTrue(Blaze3DBoneMatrices.write(model, rootPose, rootNormal, boneParams, legacyState, 0xF000F0, legacyBuf, ModelRendererBridge.BoneRenderPass.ALL));

        System.setProperty(CoreMigrationMode.RENDER_POSE_MODE_PROPERTY, "CORE");
        assertTrue(Blaze3DBoneMatrices.write(model, rootPose, rootNormal, boneParams, coreState, 0xF000F0, coreBuf, ModelRendererBridge.BoneRenderPass.ALL));

        for (int b = 0; b < 2; b++) {
            for (int f = 0; f < 36; f++) {
                int byteOff = (b * 36 + f) * 4;
                float expected = legacyBuf.getFloat(byteOff);
                float actual = coreBuf.getFloat(byteOff);
                assertEquals(expected, actual, 1.0e-4f, "Mismatch at bone=" + b + " floatIdx=" + f);
            }
        }
        // Verify locator writeback (bone 1 has unk3 == 1.0f; scaled by 16x so 5e-3f == 3e-4 blocks)
        for (int i = 4; i < 7; i++) {
            assertEquals(legacyState[i], coreState[i], 5.0e-3f, "Locator state mismatch at idx=" + i);
        }

        // Verify pass split (GLOW vs NON_GLOW)
        ByteBuffer glowBuf = ByteBuffer.allocateDirect(2 * 144).order(ByteOrder.LITTLE_ENDIAN);
        assertTrue(Blaze3DBoneMatrices.write(model, rootPose, rootNormal, boneParams, coreState, 0x00F000, glowBuf, ModelRendererBridge.BoneRenderPass.GLOW));
        assertEquals(1.0f, glowBuf.getFloat(132), 1e-6f); // root non-glow hidden in GLOW pass
        assertEquals(0.0f, glowBuf.getFloat(144 + 132), 1e-6f); // arm glowing visible in GLOW pass
        assertEquals(1.0f, glowBuf.getFloat(144 + 140), 1e-6f); // arm glow tail w=1
    }

    @Test
    void audioTrackCloseIsIdempotentWithoutLeakingData() {
        ByteBuffer payload = ByteBuffer.wrap(new byte[] {1, 2, 3, 4});
        AudioTrackData track = new AudioTrackData(payload, 1, 48000, 100L);
        assertNotNull(track.getData());
        track.close();
        assertNull(track.getData());
        track.close(); // idempotent second close must not throw
        assertNull(track.getData());

        PoseEvaluationPort.EvaluatedPose invalid = SpmCoreHostRuntime.posePort().evaluateBonePose(
                List.of(), new int[0], new float[0], new float[0], null, null, 0);
        assertFalse(invalid.success());
    }
}
