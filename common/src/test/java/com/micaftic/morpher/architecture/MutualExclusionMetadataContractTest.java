package com.micaftic.morpher.architecture;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Protects the bidirectional FMLR / SPM mutual-exclusion loader metadata across build edits.
 */
class MutualExclusionMetadataContractTest {
    private static final Pattern NEOFORGE_INCOMPATIBLE_SPM = Pattern.compile(
            "\\[\\[dependencies\\.\\$\\{mod_id\\}\\]\\][^\\[]*modId\\s*=\\s*\"sparkle_morpher\"[^\\[]*type\\s*=\\s*\"incompatible\"",
            Pattern.DOTALL
    );

    @Test
    void fabricModJsonDeclaresBreaksSparkleMorpher() throws IOException {
        Path repo = locateRepository();
        String json = Files.readString(repo.resolve("fabric/src/main/resources/fabric.mod.json"), StandardCharsets.UTF_8);
        JsonObject root = JsonParser.parseString(json).getAsJsonObject();
        assertEquals("foxmodelloader", root.get("id").getAsString());
        JsonObject breaksObj = root.getAsJsonObject("breaks");
        assertNotNull(breaksObj, "fabric.mod.json must declare a breaks block");
        assertTrue(breaksObj.has("sparkle_morpher"), "fabric.mod.json breaks must list sparkle_morpher");
        assertEquals("*", breaksObj.get("sparkle_morpher").getAsString());
    }

    @Test
    void neoforgeModsTomlDeclaresIncompatibleSparkleMorpher() throws IOException {
        Path repo = locateRepository();
        String toml = Files.readString(repo.resolve("neoforge/src/main/resources/META-INF/neoforge.mods.toml"), StandardCharsets.UTF_8);
        assertTrue(NEOFORGE_INCOMPATIBLE_SPM.matcher(toml).find(),
                "neoforge.mods.toml must declare sparkle_morpher as incompatible");
    }

    private static Path locateRepository() {
        Path current = Paths.get("").toAbsolutePath();
        while (current != null && !Files.isRegularFile(current.resolve(".github/workflows/ci.yml"))) {
            current = current.getParent();
        }
        if (current == null) {
            throw new IllegalStateException("Could not locate repository root");
        }
        return current;
    }
}
