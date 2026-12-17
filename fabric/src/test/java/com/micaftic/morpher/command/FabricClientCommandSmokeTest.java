package com.micaftic.morpher.command;

import com.micaftic.morpher.core.architectury.event.Event;
import com.micaftic.morpher.core.architectury.event.EventResult;
import com.micaftic.morpher.core.architectury.event.events.client.ClientRawInputEvent;
import com.mojang.brigadier.CommandDispatcher;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FabricClientCommandSmokeTest {

    @Test
    void openYsmClientCommandAcceptsVanillaFabricClientCommandSource() {
        CommandDispatcher<FabricClientCommandSource> dispatcher = new CommandDispatcher<>();
        OpenYSMClientCommand.registerClientCommands(dispatcher);

        FabricClientCommandSource source = (FabricClientCommandSource) Proxy.newProxyInstance(
                FabricClientCommandSource.class.getClassLoader(),
                new Class<?>[]{FabricClientCommandSource.class},
                (proxy, method, args) -> null
        );

        var openysmNode = dispatcher.getRoot().getChild("openysm");
        assertNotNull(openysmNode);
        assertTrue(openysmNode.canUse(source));
        assertNotNull(openysmNode.getChild("cache"));
        assertTrue(openysmNode.getChild("cache").canUse(source));
    }

    @Test
    void clientRawInputEventSupportsConcurrentSafeDispatchAndCancellation() {
        Event<ClientRawInputEvent.KeyPressed> event = new Event<>();
        event.register((client, key, scan, action, mods) -> {
            // Registering during fire must not throw ConcurrentModificationException.
            event.register((c, k, s, a, m) -> EventResult.pass());
            return EventResult.interruptFalse();
        });
        EventResult result = event.fireEventResult(h -> h.keyPressed(null, 65, 0, 1, 0));
        assertTrue(result.isFalse());
        assertFalse(result.isTrue());
    }
}
