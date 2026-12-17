package com.micaftic.morpher.core.vector;

import com.micaftic.morpher.YesSteveModel;
import com.micaftic.morpher.util.log.ChatLogger;
import net.minecraft.network.chat.Component;

public final class VectorApiCapability {
    public static final String JVM_ARGUMENT = "Java 17 (1.20.1) scalar/native fallback";
    private static final boolean AVAILABLE = false;
    private static final String REASON = "Java Vector API is disabled on Java 17 / Minecraft 1.20.1";
    private static boolean warnedUnavailable;

    private VectorApiCapability() {
    }

    public static boolean isAvailable() {
        return AVAILABLE;
    }

    public static String getReason() {
        return REASON;
    }

    public static void warnIfRequested(boolean requested) {
        if (!requested || AVAILABLE || warnedUnavailable) {
            return;
        }
        warnedUnavailable = true;
        YesSteveModel.LOGGER.warn("Java Vector renderer is unavailable on Java 17 / 1.20.1; falling back to standard/native renderer.");
        ChatLogger.INSTANCE.logComponent(Component.literal("Java Vector renderer is disabled on Java 17 / 1.20.1; using fallback renderer."));
    }
}
