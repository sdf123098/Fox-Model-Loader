package com.micaftic.morpher.core.api.command;

import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;

import java.util.Locale;
import java.util.concurrent.CompletableFuture;

/**
 * String suggestion helper.
 *
 * <p>Minecraft 26.4 removed {@code SharedSuggestionProvider#suggest(Iterable, SuggestionsBuilder)}.
 * The tab-completion plumbing moved to {@code net.minecraft.commands.suggestions.SuggestionContext},
 * which no longer exposes a plain string-list suggester, so the prefix filter lives here.</p>
 */
public final class CommandSuggestions {

    private CommandSuggestions() {
    }

    public static CompletableFuture<Suggestions> suggest(Iterable<String> candidates, SuggestionsBuilder builder) {
        String remaining = builder.getRemainingLowerCase();
        for (String candidate : candidates) {
            if (candidate == null) {
                continue;
            }
            if (candidate.toLowerCase(Locale.ROOT).startsWith(remaining)) {
                builder.suggest(candidate);
            }
        }
        return builder.buildFuture();
    }
}
