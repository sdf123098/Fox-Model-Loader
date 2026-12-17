package com.micaftic.morpher.core.api.config.fabric;

import com.micaftic.morpher.core.architectury.platform.Platform;
import com.micaftic.morpher.core.config.YsmTomlConfigSpec;

import java.nio.file.Path;

public final class ConfigRegistrationImpl {

    private ConfigRegistrationImpl() {
    }

    public static void register(String modId, YsmTomlConfigSpec.Type type, YsmTomlConfigSpec spec) {
        String suffix = switch (type) {
            case CLIENT -> "client";
            case COMMON -> "common";
            case SERVER -> "server";
        };
        Path file = Platform.getConfigFolder().resolve(modId + "-" + suffix + ".toml");
        spec.loadAndSync(file);
    }
}
