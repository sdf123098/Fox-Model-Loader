package com.elfmcys.yesstevemodel.geckolib3.geo;

import com.micaftic.morpher.core.gpu.Blaze3DGpuRenderBackend;
import com.micaftic.morpher.core.render.RenderBackend;
import com.micaftic.morpher.core.render.RenderBackendDecision;

/**
 * R10.1/R10.2 RenderBackend 注册表：Backend 决策 → 具体实现。
 *
 * <p>26.4 已移除 raw OpenGL 模型直绘路径，GPU 蒙皮统一使用 Blaze3D texel-buffer 后端。</p>
 */
public final class RenderBackends {

    private RenderBackends() {
    }

    public static RenderBackend get(RenderBackendDecision.Backend backend) {
        return switch (backend) {
            case BLAZE3D_GPU -> Blaze3DGpuRenderBackend.INSTANCE;
            case NATIVE_SIMD -> NativeSimdRenderBackend.INSTANCE;
            case JAVA -> JavaRenderBackend.INSTANCE;
        };
    }

    /** Blaze3D GPU 后端（持有 Blaze3D mesh 租约，release 需经此 revoke）。 */
    public static RenderBackend gpu() {
        return Blaze3DGpuRenderBackend.INSTANCE;
    }

    /** Blaze3D GPU 后端（持有 Blaze3D mesh 租约，release 需经此 revoke）。 */
    public static RenderBackend blaze3d() {
        return Blaze3DGpuRenderBackend.INSTANCE;
    }
}
