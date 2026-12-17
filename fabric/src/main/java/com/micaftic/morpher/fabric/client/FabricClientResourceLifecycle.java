package com.micaftic.morpher.fabric.client;

import com.micaftic.morpher.capability.fabric.client.PlayerCapabilityClientStore;
import com.micaftic.morpher.capability.fabric.client.ProjectileCapabilityClientStore;
import com.micaftic.morpher.capability.fabric.client.VehicleCapabilityClientStore;
import com.micaftic.morpher.core.architectury.event.events.client.ClientLifecycleEvent;
import com.micaftic.morpher.core.architectury.event.events.client.ClientPlayerEvent;

public final class FabricClientResourceLifecycle {
    private FabricClientResourceLifecycle() {
    }

    public static void register() {
        ClientPlayerEvent.CLIENT_PLAYER_QUIT.register(player -> clearAll("client disconnect"));
        ClientPlayerEvent.CLIENT_PLAYER_RESPAWN.register((oldPlayer, newPlayer) -> clearAll("client player respawn"));
        ClientLifecycleEvent.CLIENT_STOPPING.register(client -> clearAll("client stopping"));
    }

    private static void clearAll(String reason) {
        PlayerCapabilityClientStore.clear(reason);
        ProjectileCapabilityClientStore.clear(reason);
        VehicleCapabilityClientStore.clear(reason);
    }
}
