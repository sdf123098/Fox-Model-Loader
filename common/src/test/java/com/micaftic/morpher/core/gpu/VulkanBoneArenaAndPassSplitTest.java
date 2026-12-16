package com.micaftic.morpher.core.gpu;

import com.elfmcys.yesstevemodel.geckolib3.geo.ModelRendererBridge.BoneRenderPass;
import com.elfmcys.yesstevemodel.geckolib3.geo.render.built.GeoModel;
import com.micaftic.morpher.geckolib3.geo.render.built.GeoBone;
import com.micaftic.morpher.resource.models.GeometryDescription;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.junit.jupiter.api.Test;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

final class VulkanBoneArenaAndPassSplitTest {

    private static final class FakeFence implements VulkanBoneArena.FenceHandle {
        final AtomicBoolean complete;
        final AtomicInteger closeCount = new AtomicInteger();

        FakeFence(boolean initiallyComplete) {
            this.complete = new AtomicBoolean(initiallyComplete);
        }

        @Override
        public boolean isComplete() {
            return complete.get();
        }

        @Override
        public void close() {
            closeCount.incrementAndGet();
        }
    }

    @Test
    void arenaResetsCursorEveryFrameAndNeverOverflowsAcrossLongSessions() {
        VulkanBoneArena.RingState ring = new VulkanBoneArena.RingState(VulkanBoneArena.SLOTS, 256L * 1024L);
        FakeFence[] active = new FakeFence[VulkanBoneArena.SLOTS];
        for (int frame = 0; frame < 1000; frame++) {
            int oldest = (frame + 1) % VulkanBoneArena.SLOTS;
            if (active[oldest] != null) {
                active[oldest].complete.set(true);
            }
            assertTrue(ring.beginFrame(), "frame " + frame + " must acquire a free slot");
            long o1 = ring.allocate(98_064L);
            long o2 = ring.allocate(98_064L);
            assertEquals(0L, o1, "frame " + frame + " first draw must start at offset 0");
            assertTrue(o2 > o1, "frame " + frame + " second draw must follow first");
            FakeFence fence = new FakeFence(false);
            active[ring.slot] = fence;
            ring.endFrame(() -> fence);
        }
        assertEquals(0L, ring.overflowFrames, "Arena must never overflow when per-frame usage fits one slot");
        assertEquals(0L, ring.reuseWaits, "Triple-buffered arena must not stall with <=2 submits in flight");
    }

    @Test
    void arenaPreservesInFlightFencesWhenAllSlotsBusyAndRecoversCleanly() {
        VulkanBoneArena.RingState ring = new VulkanBoneArena.RingState(3, 64L * 1024L);
        FakeFence[] fences = new FakeFence[3];
        for (int i = 0; i < 3; i++) {
            assertTrue(ring.beginFrame());
            assertEquals(0L, ring.allocate(4096L));
            FakeFence f = new FakeFence(false);
            fences[ring.slot] = f;
            ring.endFrame(() -> f);
        }

        assertFalse(ring.beginFrame());
        assertEquals(-1L, ring.allocate(4096L));
        ring.endFrame(() -> fail("must not publish a new fence when no slot was acquired"));
        assertEquals(1L, ring.reuseWaits);
        for (int i = 0; i < 3; i++) {
            assertSame(fences[i], ring.fences[i], "in-flight fence for slot " + i + " must remain intact");
            assertEquals(0, fences[i].closeCount.get(), "in-flight fence must not be closed");
        }

        fences[1].complete.set(true);
        assertTrue(ring.beginFrame());
        assertEquals(1, ring.slot);
        assertEquals(1, fences[1].closeCount.get());
        assertEquals(0L, ring.allocate(4096L));
        FakeFence replacement = new FakeFence(false);
        ring.endFrame(() -> replacement);
        assertSame(fences[0], ring.fences[0]);
        assertSame(replacement, ring.fences[1]);
        assertSame(fences[2], ring.fences[2]);
    }

    @Test
    void splitGlowPassesOnSharedBufferNeverLeaveStaticNonGlowBonesHidden() {
        GeoModel.BakedBone head = new GeoModel.BakedBone();
        head.name = "Head";
        head.parentIdx = -1;
        head.glow = false;

        GeoModel.BakedBone glowArrow = new GeoModel.BakedBone();
        glowArrow.name = "ysmGlow_arrow";
        glowArrow.parentIdx = 0;
        glowArrow.glow = true;

        GeoModel model = new GeoModel(
                new GeoBone[0],
                new String[37][0],
                new boolean[3],
                new GeometryDescription("geometry.test", 64, 64, 1, 1, new double[]{0, 0, 0}),
                new boolean[1]
        );
        model.bakedBones = List.of(head, glowArrow);
        model.bakedBoneOrder = new int[]{0, 1};

        float[] staticParams = new float[2 * 12];
        staticParams[6] = 1.0f; staticParams[7] = 1.0f; staticParams[8] = 1.0f;
        staticParams[12 + 6] = 1.0f; staticParams[12 + 7] = 1.0f; staticParams[12 + 8] = 1.0f;
        float[] stateBuffer = new float[2 * 4];
        ByteBuffer sharedOut = ByteBuffer.allocateDirect(2 * 144).order(ByteOrder.LITTLE_ENDIAN);
        Matrix4f rootPose = new Matrix4f().identity();
        Matrix3f rootNormal = new Matrix3f().identity();

        for (int frame = 0; frame < 5; frame++) {
            assertTrue(Blaze3DBoneMatrices.write(model, rootPose, rootNormal, staticParams, stateBuffer,
                    0x00F0, sharedOut, BoneRenderPass.NON_GLOW));
            assertEquals(0.0f, sharedOut.getFloat(132), "frame " + frame + " NON_GLOW must keep static Head visible");
            assertEquals(1.0f, sharedOut.getFloat(144 + 132), "frame " + frame + " NON_GLOW must hide glowArrow");

            assertTrue(Blaze3DBoneMatrices.write(model, rootPose, rootNormal, staticParams, stateBuffer,
                    0x00F0, sharedOut, BoneRenderPass.GLOW));
            assertEquals(1.0f, sharedOut.getFloat(132), "frame " + frame + " GLOW must hide Head");
            assertEquals(0.0f, sharedOut.getFloat(144 + 132), "frame " + frame + " GLOW must keep glowArrow visible");
        }

        stateBuffer[3] = 16.0f;
        assertTrue(Blaze3DBoneMatrices.write(model, rootPose, rootNormal, staticParams, stateBuffer,
                0x00F0, sharedOut, BoneRenderPass.NON_GLOW));
        assertEquals(1.0f, sharedOut.getFloat(132), "dynamic-glow Head must be hidden in NON_GLOW");
        assertTrue(Blaze3DBoneMatrices.write(model, rootPose, rootNormal, staticParams, stateBuffer,
                0x00F0, sharedOut, BoneRenderPass.GLOW));
        assertEquals(0.0f, sharedOut.getFloat(132), "dynamic-glow Head must be visible in GLOW");

        stateBuffer[3] = 0.0f;
        assertTrue(Blaze3DBoneMatrices.write(model, rootPose, rootNormal, staticParams, stateBuffer,
                0x00F0, sharedOut, BoneRenderPass.ALL));
        assertEquals(0.0f, sharedOut.getFloat(132), "returning to ALL must show Head again");
        assertEquals(0.0f, sharedOut.getFloat(144 + 132), "returning to ALL must show glowArrow again");
    }
}
