package com.micaftic.morpher.core.api.config;

import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.config.ModConfig;

public final class ConfigRegistration {
    private ConfigRegistration() {}
    public static void register(String modId, ModConfig.Type type, Object spec) {
        ModLoadingContext.get().registerConfig(type, (ForgeConfigSpec) spec);
    }
}
