package com.micaftic.morpher.core.api.config;

import com.micaftic.morpher.core.config.YsmTomlConfigSpec;

public final class ConfigRegistration {

    private ConfigRegistration() {
    }

    public static void register(String modId, YsmTomlConfigSpec.Type type, YsmTomlConfigSpec spec) {
        com.micaftic.morpher.core.api.config.fabric.ConfigRegistrationImpl.register(modId, type, spec);
    }
}
