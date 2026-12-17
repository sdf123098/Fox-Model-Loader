package com.micaftic.morpher.forge;

import com.micaftic.morpher.client.ClientModelManager;
import com.micaftic.morpher.client.compat.touhoulittlemaid.TouhouLittleMaidClientCompat;
import com.micaftic.morpher.client.gui.ModernPlayerModelScreen;
import com.micaftic.morpher.client.renderer.AnimationDebugOverlay;
import com.micaftic.morpher.client.renderer.ExtraPlayerOverlay;
import com.micaftic.morpher.client.renderer.ModelSyncStateOverlay;
import com.micaftic.morpher.command.OpenYSMClientCommand;
import com.micaftic.morpher.command.RootClientCommand;
import com.micaftic.morpher.core.api.client.HudOverlay;
import net.minecraft.client.Minecraft;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.ConfigScreenHandler;
import net.minecraftforge.client.event.RegisterClientCommandsEvent;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

@Mod.EventBusSubscriber(modid = com.micaftic.morpher.YesSteveModel.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class YesSteveModelForgeClient {
    private static HudOverlay debugOverlay;
    private static HudOverlay loadingOverlay;
    private static HudOverlay syncOverlay;

    private YesSteveModelForgeClient() {}

    static void registerConfigScreen() {
        ModLoadingContext.get().registerExtensionPoint(
                ConfigScreenHandler.ConfigScreenFactory.class,
                () -> new ConfigScreenHandler.ConfigScreenFactory((mc, parentScreen) -> ModernPlayerModelScreen.settings(parentScreen))
        );
    }

    @SubscribeEvent
    public static void onClientSetup(FMLClientSetupEvent event) {
        TouhouLittleMaidClientCompat.initOfficialCompat();
        debugOverlay = AnimationDebugOverlay.createOverlay();
        loadingOverlay = new ExtraPlayerOverlay();
        syncOverlay = new ModelSyncStateOverlay();
        ClientModelManager.loadDefaultModel();
        ClientModelManager.reloadLocalModels(null);
    }

    public static void sendUnavailableMessage() {
        var player = Minecraft.getInstance().player;
        if (player != null) {
            player.sendSystemMessage(com.micaftic.morpher.YesSteveModel.getUnavailableComponent());
        }
    }

    @Mod.EventBusSubscriber(modid = com.micaftic.morpher.YesSteveModel.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.FORGE)
    public static class GameBus {
        @SubscribeEvent
        public static void onRegisterClientCommands(RegisterClientCommandsEvent event) {
            if (!com.micaftic.morpher.YesSteveModel.isAvailable()) {
                return;
            }
            OpenYSMClientCommand.registerClientCommands(event.getDispatcher());
            RootClientCommand.registerClientCommands(event.getDispatcher());
        }

        @SubscribeEvent
        public static void onRenderGui(RenderGuiEvent.Post event) {
            if (debugOverlay == null || loadingOverlay == null || syncOverlay == null) {
                return;
            }
            Minecraft mc = Minecraft.getInstance();
            float delta = event.getPartialTick();
            int w = mc.getWindow().getGuiScaledWidth();
            int h = mc.getWindow().getGuiScaledHeight();
            debugOverlay.render(event.getGuiGraphics(), mc.font, delta, w, h);
            loadingOverlay.render(event.getGuiGraphics(), mc.font, delta, w, h);
            syncOverlay.render(event.getGuiGraphics(), mc.font, delta, w, h);
        }
    }
}
