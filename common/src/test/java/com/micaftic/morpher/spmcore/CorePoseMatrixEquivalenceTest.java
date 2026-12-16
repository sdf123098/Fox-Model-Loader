package com.micaftic.morpher.spmcore;

import com.elfmcys.yesstevemodel.geckolib3.geo.render.built.GeoModel;
import com.micaftic.morpher.audio.AudioTrackData;
import com.micaftic.morpher.core.model.CoreMigrationMode;
import com.micaftic.morpher.core.model.PoseEvaluationPort;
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
    void coreBoneEvaluatorMatchesGlHierarchyMatricesAndTexels() {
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

        float[] boneParams = new float[] {
                0.15f, -0.25f, 0.35f,  2.0f, -1.5f, 0.5f,  1.0f, 1.1f, 0.9f,  0.0f, 0.0f, 0.0f,
                -0.4f, 0.2f, 0.1f,    -1.0f, 3.0f, -2.0f,  1.2f, 1.0f, 0.8f,  0.0f, 0.0f, 1.0f
        };
        float[] coreState = new float[8];
        PoseEvaluationPort.EvaluatedPose pose = SpmCoreHostRuntime.posePort().evaluateBonePose(
                List.of(root.name, arm.name),
                new int[] { root.parentIdx, arm.parentIdx },
                new float[] { root.pivotX, root.pivotY, root.pivotZ, arm.pivotX, arm.pivotY, arm.pivotZ },
                boneParams,
                coreState,
                new boolean[] { root.glow, arm.glow },
                2
        );
        assertTrue(pose.success(), () -> pose.error());
        assertEquals(2, pose.boneCount());

        Matrix4f expectedRoot = new Matrix4f()
                .translate((root.pivotX - boneParams[3]) * 0.0625f, (root.pivotY + boneParams[4]) * 0.0625f, (root.pivotZ + boneParams[5]) * 0.0625f)
                .rotateZ(boneParams[2]).rotateY(boneParams[1]).rotateX(boneParams[0])
                .scale(boneParams[6], boneParams[7], boneParams[8])
                .translate(-root.pivotX / 16f, -root.pivotY / 16f, -root.pivotZ / 16f);

        Matrix4f expectedArm = new Matrix4f(expectedRoot)
                .translate((arm.pivotX - boneParams[15]) * 0.0625f, (arm.pivotY + boneParams[16]) * 0.0625f, (arm.pivotZ + boneParams[17]) * 0.0625f)
                .rotateZ(boneParams[14]).rotateY(boneParams[13]).rotateX(boneParams[12])
                .scale(boneParams[18], boneParams[19], boneParams[20])
                .translate(-arm.pivotX / 16f, -arm.pivotY / 16f, -arm.pivotZ / 16f);

        float[] exp0 = expectedRoot.get(new float[16]);
        float[] exp1 = expectedArm.get(new float[16]);
        for (int i = 0; i < 16; i++) {
            assertEquals(exp0[i], pose.localTransforms16()[i], 1.0e-4f);
            assertEquals(exp1[i], pose.localTransforms16()[16 + i], 1.0e-4f);
        }

        ByteBuffer texels = ByteBuffer.allocateDirect(2 * PoseEvaluationPort.BONE_RECORD_BYTES).order(ByteOrder.LITTLE_ENDIAN);
        float[] id4 = new Matrix4f().get(new float[16]);
        float[] id3 = new float[] {1,0,0, 0,1,0, 0,0,1};
        assertTrue(SpmCoreHostRuntime.posePort().writeBlaze3DTexelRecords(
                pose, id4, id3, new boolean[] {false, true}, coreState, 0x00F000, texels, PoseEvaluationPort.PASS_GLOW));
        assertEquals(1.0f, texels.getFloat(132), 1e-6f);
        assertEquals(0.0f, texels.getFloat(144 + 132), 1e-6f);
        assertEquals(1.0f, texels.getFloat(144 + 140), 1e-6f);
    }

    @Test
    void audioTrackCloseIsIdempotentWithoutLeakingData() {
        ByteBuffer payload = ByteBuffer.wrap(new byte[] {1, 2, 3, 4});
        AudioTrackData track = new AudioTrackData(payload, 1, 48000, 100L);
        assertNotNull(track.getData());
        track.close();
        assertNull(track.getData());
        track.close();
        assertNull(track.getData());
    }
}
