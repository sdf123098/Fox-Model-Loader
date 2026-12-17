package com.micaftic.morpher.core.vector;

import com.elfmcys.yesstevemodel.geckolib3.geo.render.built.GeoModel;
import org.joml.Matrix4f;

/**
 * Java 17 scalar fallback for the optional JDK Vector API math helper.
 * The incubating {@code jdk.incubator.vector} module is not enabled on 1.20.1 / Java 17.
 */
public final class JdkVectorModelMath {
    private JdkVectorModelMath() {
    }

    public static boolean isAvailable() {
        return false;
    }

    public static void transformQuadPositions(GeoModel.BakedQuad quad, Matrix4f matrix, float[] outX, float[] outY, float[] outZ) {
        for (int i = 0; i < 4; i++) {
            float x = quad.x(i);
            float y = quad.y(i);
            float z = quad.z(i);
            outX[i] = matrix.m00() * x + matrix.m10() * y + matrix.m20() * z + matrix.m30();
            outY[i] = matrix.m01() * x + matrix.m11() * y + matrix.m21() * z + matrix.m31();
            outZ[i] = matrix.m02() * x + matrix.m12() * y + matrix.m22() * z + matrix.m32();
        }
    }
}
