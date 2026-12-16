package com.micaftic.morpher.core.render;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * RULE-GFX-5：Blaze3D portable 路径按「能力」选择，而不是按后端名字
 * （OpenGL 与 Vulkan 共用同一条 texel-buffer Blaze3D 管线）。
 */
class VulkanBackendRoutingTest {

    private static SmGraphicsCapabilities caps(boolean portable, boolean rawOpenGl) {
        return new SmGraphicsCapabilities(
                portable, /*gpuMesh*/ portable, /*gpuSkinning*/ portable, /*customShader*/ portable,
                rawOpenGl, /*timestamp*/ false, /*asyncUpload*/ false, /*storageBuffer*/ portable);
    }

    @Test
    void usesPortablePathWhenRawOpenGlUnavailable() {
        assertTrue(RenderBackendDecision.supportsBlaze3DPortablePath(caps(true, false), true));
    }

    @Test
    void usesBlaze3DOnOpenGlToo() {
        assertTrue(RenderBackendDecision.supportsBlaze3DPortablePath(caps(true, true), true));
    }

    @Test
    void requiresPortablePipelineCapability() {
        assertFalse(RenderBackendDecision.supportsBlaze3DPortablePath(caps(false, false), true));
    }

    @Test
    void requiresBlaze3DVersionSupport() {
        assertFalse(RenderBackendDecision.supportsBlaze3DPortablePath(caps(true, false), false));
    }
}
