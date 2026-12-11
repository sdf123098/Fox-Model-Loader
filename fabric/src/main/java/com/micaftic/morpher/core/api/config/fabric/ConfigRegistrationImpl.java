package com.micaftic.morpher.core.api.config.fabric;

import fuzs.forgeconfigapiport.fabric.api.v6.ConfigRegistry;
import net.neoforged.fml.config.IConfigSpec;

public final class ConfigRegistrationImpl {

    private ConfigRegistrationImpl() {
    }

    /**
     * Registers a config spec with forgeconfigapiport v6.
     *
     * <p>v6 moved the bundled NeoForge config classes out of {@code net.neoforged.fml}
     * into {@code fuzs.forgeconfigapiport.fabric.fml}; the type enum gained
     * {@code LOCAL}/{@code SYNCED} in place of {@code COMMON}/{@code SERVER}.</p>
     */
    public static void register(String modId, net.minecraftforge.fml.config.ModConfig.Type type, Object spec) {
        fuzs.forgeconfigapiport.fabric.fml.config.ModConfig.Type portType =
                fuzs.forgeconfigapiport.fabric.fml.config.ModConfig.Type.valueOf(type.name());
        if (!(spec instanceof IConfigSpec configSpec)) {
            throw new IllegalArgumentException("Config spec for " + modId + " does not implement IConfigSpec: " + spec);
        }
        ConfigRegistry.INSTANCE.register(modId, portType, configSpec);
    }
}
