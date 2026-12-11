package com.micaftic.morpher.core.api.command;

import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.suggestions.ServerOnlyCustomSuggestion;
import net.minecraft.commands.suggestions.SuggestionProviders;

import java.util.concurrent.CompletableFuture;
import java.util.function.BiFunction;

/**
 * Tab-completion provider factory for Minecraft 26.4.
 *
 * <p>26.4 turns every {@code .suggests(...)} provider into serializable command-tree data. A plain
 * lambda is rejected at registration time ({@code UnsupportedOperationException: Invalid
 * suggestion type}); the supported modding hook is
 * {@link SuggestionProviders#serverOnly(ServerOnlyCustomSuggestion)}. Its serialized form is
 * vanilla's {@code AskServer} marker, so the client simply asks the server to run the provider.</p>
 *
 * <p>{@code CustomSuggestion} itself is sealed and cannot be implemented by mods, which is why
 * everything goes through {@code serverOnly} — including the client-side providers, whose body
 * reads client caches directly (the provider still runs inside the same JVM for single-player and
 * for the client's own dispatcher).</p>
 */
public final class YsmSuggestions {

    private YsmSuggestions() {
    }

    public static SuggestionProvider<CommandSourceStack> serverOnly(
            BiFunction<CommandContext<?>, SuggestionsBuilder, CompletableFuture<Suggestions>> body) {
        ServerOnlyCustomSuggestion suggestion = (server, context, builder) -> body.apply(context, builder);
        return SuggestionProviders.serverOnly(suggestion);
    }

    /** Provider that reads client-side caches (models, animations, molang vars). */
    public static SuggestionProvider<CommandSourceStack> clientLocal(
            BiFunction<CommandContext<?>, SuggestionsBuilder, CompletableFuture<Suggestions>> body) {
        return serverOnly(body);
    }
}