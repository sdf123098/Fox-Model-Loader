package com.micaftic.morpher.core.compat.oculus;

import net.minecraftforge.fml.ModList;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;

public final class OculusCompat {
    private static final boolean SHADER_MOD_LOADED = isModLoaded("iris") || isModLoaded("oculus");
    private static final IrisApiBridge IRIS_API = SHADER_MOD_LOADED ? new IrisApiBridge() : null;

    private OculusCompat() {
    }

    public static boolean isLoaded() {
        return SHADER_MOD_LOADED;
    }

    public static boolean isPBRActive() {
        return isRenderingShadowPass();
    }

    public static void updatePBRState() {
    }

    public static boolean isShaderPackInUse() {
        return SHADER_MOD_LOADED && IRIS_API.isShaderPackInUse();
    }

    public static boolean isRenderingShadowPass() {
        return SHADER_MOD_LOADED && IRIS_API.isRenderingShadowPass();
    }

    private static boolean isModLoaded(String modId) {
        try {
            return ModList.get().getModContainerById(modId).isPresent();
        } catch (Throwable t) {
            return false;
        }
    }

    private static final class IrisApiBridge {
        private final MethodHandle isShaderPackInUse;
        private final MethodHandle isRenderingShadowPass;

        private IrisApiBridge() {
            MethodHandle shaderPackHandle = null;
            MethodHandle shadowPassHandle = null;
            try {
                Class<?> apiClass;
                try {
                    apiClass = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
                } catch (ClassNotFoundException ignored) {
                    apiClass = Class.forName("net.coderbot.iris.api.v0.IrisApi");
                }
                Object api = apiClass.getMethod("getInstance").invoke(null);
                if (api != null) {
                    MethodHandles.Lookup lookup = MethodHandles.publicLookup();
                    MethodType boolNoArgs = MethodType.methodType(boolean.class);
                    shaderPackHandle = lookup.findVirtual(apiClass, "isShaderPackInUse", boolNoArgs).bindTo(api);
                    shadowPassHandle = lookup.findVirtual(apiClass, "isRenderingShadowPass", boolNoArgs).bindTo(api);
                }
            } catch (Throwable ignored) {
            }
            this.isShaderPackInUse = shaderPackHandle;
            this.isRenderingShadowPass = shadowPassHandle;
        }

        private boolean isShaderPackInUse() {
            return invokeBoolean(this.isShaderPackInUse);
        }

        private boolean isRenderingShadowPass() {
            return invokeBoolean(this.isRenderingShadowPass);
        }

        private static boolean invokeBoolean(MethodHandle handle) {
            if (handle == null) {
                return false;
            }
            try {
                return (boolean) handle.invokeExact();
            } catch (Throwable t) {
                return false;
            }
        }
    }
}
