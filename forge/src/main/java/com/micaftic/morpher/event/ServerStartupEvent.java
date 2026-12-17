package com.micaftic.morpher.event;

import com.micaftic.morpher.YesSteveModel;
import com.micaftic.morpher.model.ServerModelManager;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.server.ServerStartingEvent;

public final class ServerStartupEvent {
    private ServerStartupEvent() {}
    public static void register() { MinecraftForge.EVENT_BUS.addListener(ServerStartupEvent::onStarting); }
    private static void onStarting(ServerStartingEvent event) {
        if (!YesSteveModel.isAvailable()) return;
        ServerModelManager.loadModels(r -> { if (!r.isSuccess()) event.getServer().execute(() -> { throw new RuntimeException("sparkle Loading Failed: " + r.getErrorMessage().getString(256)); }); }, null);
    }
}