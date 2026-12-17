package com.micaftic.morpher.core.architectury.event.events.client;

import com.mojang.brigadier.CommandDispatcher;
import com.micaftic.morpher.core.architectury.event.Event;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.commands.CommandBuildContext;

/**
 * Fabric-backed client command registration event using {@link FabricClientCommandSource}
 * directly so runtime {@code ClientSuggestionProvider} instances never fail source casts.
 */
public class ClientCommandRegistrationEvent {
    public static final Event<ClientCommandRegistration> EVENT = new Event<>();

    static {
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, context) ->
                EVENT.fire(handler -> handler.register(dispatcher, context)));
    }

    @FunctionalInterface
    public interface ClientCommandRegistration {
        void register(CommandDispatcher<FabricClientCommandSource> dispatcher, CommandBuildContext context);
    }
}
