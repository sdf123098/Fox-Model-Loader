package com.micaftic.morpher.core.api;

import com.micaftic.morpher.core.api.loader.LoaderKind;

import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.loading.FMLEnvironment;

public final class PlatformAPI {
    private PlatformAPI() {}
    public static boolean isServer() { return FMLEnvironment.dist == Dist.DEDICATED_SERVER; }
    public static boolean isClient() { return FMLEnvironment.dist == Dist.CLIENT; }
    public static String getPlatformName() { return "Forge"; }
    public static LoaderKind loaderKind() { return LoaderKind.FORGE; }
}
