package com.micaftic.morpher.core.gpu;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.commands.GpuFence;

/**
 * Single-arena upload storage for the Blaze3D texel-buffer bone channel.
 */
public final class VulkanBoneArena {
    /** Per-slot capacity. Three slots are live at once (2 in-flight GPU submits + 1 CPU recording slot). */
    static final long SLOT_BYTES = Long.getLong("sm.vulkan.boneArenaBytesPerSlot", 16L << 20);
    private static final long ALIGNMENT = 256L;
    private static final long MIN_SLICE = 1024L;

    /** Triple-buffered arena: RenderPearl allows 2 submits in flight, so 3 slots keep 1 free every frame. */
    static final int SLOTS = 3;

    /** Minimal fence view so slot lifecycle and cursor reset can be unit-tested without a Vulkan device. */
    interface FenceHandle {
        boolean isComplete();
        void close();
    }

    /** Pure slot/fence/cursor state machine shared by the live Vulkan arena and unit tests. */
    static final class RingState {
        final int slotCount;
        final long slotBytes;
        final FenceHandle[] fences;
        final long[] cursors;
        int slot;
        boolean open;
        boolean slotAcquired;
        boolean overflowed;
        long allocatedThisFrame;
        long framesServed;
        long overflowFrames;
        long reuseWaits;

        RingState(int slotCount, long slotBytes) {
            this.slotCount = slotCount;
            this.slotBytes = slotBytes;
            this.fences = new FenceHandle[slotCount];
            this.cursors = new long[slotCount];
            this.slot = slotCount - 1;
        }

        boolean beginFrame() {
            open = true;
            overflowed = false;
            slotAcquired = false;
            allocatedThisFrame = 0L;
            framesServed++;

            for (int attempt = 1; attempt <= slotCount; attempt++) {
                int candidate = (slot + attempt) % slotCount;
                FenceHandle pending = fences[candidate];
                if (pending != null) {
                    if (!pending.isComplete()) {
                        continue;
                    }
                    pending.close();
                    fences[candidate] = null;
                }
                slot = candidate;
                cursors[slot] = 0L;
                slotAcquired = true;
                return true;
            }

            reuseWaits++;
            overflowed = true;
            return false;
        }

        long allocate(long bytes) {
            if (!open || !slotAcquired || overflowed) {
                return -1L;
            }
            long need = Math.max(MIN_SLICE, roundUp(bytes, ALIGNMENT));
            long offset = cursors[slot];
            if (offset + need > slotBytes) {
                overflowed = true;
                overflowFrames++;
                return -1L;
            }
            cursors[slot] = offset + need;
            allocatedThisFrame += need;
            return offset;
        }

        void endFrame(java.util.function.Supplier<FenceHandle> fenceSupplier) {
            if (!open) {
                return;
            }
            open = false;
            if (!slotAcquired) {
                return;
            }
            if (allocatedThisFrame > 0L) {
                fences[slot] = fenceSupplier.get();
            } else {
                fences[slot] = null;
            }
        }

        void closeAll() {
            for (int i = 0; i < slotCount; i++) {
                if (fences[i] != null) {
                    fences[i].close();
                    fences[i] = null;
                }
                cursors[i] = 0L;
            }
            open = false;
            slotAcquired = false;
            overflowed = false;
            allocatedThisFrame = 0L;
        }
    }

    private static final GpuBuffer[] buffers = new GpuBuffer[SLOTS];
    private static final RingState ring = new RingState(SLOTS, SLOT_BYTES);
    private static boolean previewFrameOpened;

    private VulkanBoneArena() {
    }

    public static void beginFrame() {
        if (!isAvailable()) {
            return;
        }
        if (!ring.beginFrame()) {
            GpuDebugLog.warn("All {} Vulkan bone arena slots still in flight; skipping GPU skinning for "
                    + "this frame (occurrence {})", SLOTS, ring.reuseWaits);
        }
    }

    public static void beginPreviewFrame() {
        if (!isAvailable() || ring.open) {
            return;
        }
        beginFrame();
        previewFrameOpened = ring.open;
    }

    public static void endPreviewFrame() {
        if (!previewFrameOpened) {
            return;
        }
        previewFrameOpened = false;
        endFrame();
    }

    public static void endFrame() {
        if (!isAvailable() || !ring.open) {
            return;
        }
        ring.endFrame(() -> {
            GpuFence raw = RenderSystem.getDevice().createCommandEncoder().createFence();
            return new FenceHandle() {
                @Override public boolean isComplete() { return raw.awaitCompletion(0L); }
                @Override public void close() { raw.close(); }
            };
        });
        if (ring.framesServed % 600L == 0L) {
            GpuDebugLog.verbose("[SM-VULKAN-ARENA] {}", diagnostics());
        }
    }

    public static long allocate(long bytes) {
        if (!isAvailable() || !ring.open || !ring.slotAcquired || ring.overflowed) {
            return -1L;
        }
        int activeSlot = ring.slot;
        GpuBuffer buffer = buffers[activeSlot];
        if (buffer == null) {
            try {
                buffer = RenderSystem.getDevice().createBuffer(
                        () -> "foxmodelloader_bone_arena_" + activeSlot,
                        Blaze3DBoneStorage.bufferUsage(), SLOT_BYTES);
            } catch (Throwable t) {
                ring.overflowed = true;
                GpuDebugLog.warn("Vulkan bone arena could not allocate slot {}: {}", activeSlot, t.toString());
                return -1L;
            }
            buffers[activeSlot] = buffer;
        }
        long beforeOffset = ring.cursors[activeSlot];
        long offset = ring.allocate(bytes);
        if (offset < 0L) {
            long need = Math.max(MIN_SLICE, roundUp(bytes, ALIGNMENT));
            GpuDebugLog.warn("Vulkan bone arena slot {} overflowed (need {} more bytes, {} of {} used); "
                    + "GPU texel page uploads cannot be served for the rest of this frame",
                    activeSlot, need, beforeOffset, SLOT_BYTES);
            return -1L;
        }
        return offset;
    }

    public static void upload(long offset, java.nio.ByteBuffer data) {
        if (offset < 0L || !ring.slotAcquired || !isAvailable()) {
            return;
        }
        GpuBuffer buffer = buffers[ring.slot];
        if (buffer == null) {
            return;
        }
        RenderSystem.getDevice().createCommandEncoder().writeToBuffer(
                buffer.slice(offset, data.remaining()), data);
    }

    public static GpuBufferSlice slice(long offset, long length) {
        GpuBuffer buffer = (offset < 0L || !ring.slotAcquired) ? null : buffers[ring.slot];
        return buffer == null ? null : buffer.slice(offset, length);
    }

    public static boolean isAvailable() {
        return RenderSystem.getDevice() != null;
    }

    public static void close() {
        ring.closeAll();
        previewFrameOpened = false;
        for (int i = 0; i < SLOTS; i++) {
            if (buffers[i] != null) {
                buffers[i].close();
                buffers[i] = null;
            }
        }
    }

    public static String diagnostics() {
        int live = 0;
        for (int i = 0; i < SLOTS; i++) {
            if (buffers[i] != null) live++;
        }
        return "frames=" + ring.framesServed + " overflow_frames=" + ring.overflowFrames
                + " reuse_waits=" + ring.reuseWaits
                + " slot0_bytes=" + ring.cursors[0] + " slot1_bytes=" + ring.cursors[1]
                + " slot2_bytes=" + ring.cursors[2]
                + " slots_live=" + live;
    }

    private static long roundUp(long value, long alignment) {
        long remainder = value % alignment;
        return remainder == 0L ? value : value + (alignment - remainder);
    }
}
