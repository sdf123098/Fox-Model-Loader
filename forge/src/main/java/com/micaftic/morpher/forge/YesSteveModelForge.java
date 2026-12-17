package com.micaftic.morpher.forge;

import com.micaftic.morpher.YesSteveModel;
import com.micaftic.morpher.config.GeneralConfig;
import com.micaftic.morpher.config.ServerConfig;
import com.micaftic.morpher.core.api.network.forge.YSMChannelImpl;
import com.micaftic.morpher.network.NetworkHandler;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;

@Mod(YesSteveModel.MOD_ID)
public final class YesSteveModelForge {

    public YesSteveModelForge() {
        IEventBus modEventBus = FMLJavaModLoadingContext.get().getModEventBus();

        // Register configs in constructor so they're available before any events fire
        ModLoadingContext.get().registerConfig(ModConfig.Type.CLIENT, GeneralConfig.buildSpec());
        ModLoadingContext.get().registerConfig(ModConfig.Type.SERVER, ServerConfig.buildSpec());

        // Init network channel and register packets early (before any player join events)
        YSMChannelImpl.init(NetworkHandler.CHANNEL_ID, NetworkHandler.VERSION);
        NetworkHandler.init();

        YesSteveModel.registerModBusEvents(modEventBus);
        modEventBus.addListener(YesSteveModelForge::onCommonSetup);

        DistExecutor.safeRunWhenOn(Dist.CLIENT, () -> YesSteveModelForgeClient::registerConfigScreen);
    }

    private static void onCommonSetup(FMLCommonSetupEvent event) {
        event.enqueueWork(YesSteveModel::init);
    }
}
