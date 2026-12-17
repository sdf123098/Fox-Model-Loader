package com.micaftic.morpher.architecture;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Enforces Z2–Z4: zero external {@code dev.architectury} references across the entire
 * 1.21.1 repository, zero {@code forgeconfigapiport} / {@code net.minecraftforge} usage
 * in {@code common/} and {@code fabric/}, and clean {@code fabric.mod.json} depends.
 */
class ZeroExternalDepBoundaryTest {

    private static final Pattern DEV_ARCHITECTURY = Pattern.compile("\\bdev\\.architectury\\b");
    private static final Pattern FORGE_CONFIG_API_PORT = Pattern.compile("\\bfuzs\\.forgeconfigapiport\\b|\\bnet\\.minecraftforge\\b");

    @Test
    void noDevArchitecturyReferencesAnywhere() throws IOException {
        Path repository = locateRepository();
        List<String> violations = scanRoots(repository, List.of(
                repository.resolve("common/src/main/java"),
                repository.resolve("common/src/native/java"),
                repository.resolve("common/src/curseforge/java"),
                repository.resolve("fabric/src/main/java"),
                repository.resolve("fabric/src/native/java"),
                repository.resolve("fabric/src/curseforge/java"),
                repository.resolve("neoforge/src/main/java"),
                repository.resolve("neoforge/src/native/java"),
                repository.resolve("neoforge/src/curseforge/java")
        ), DEV_ARCHITECTURY);
        assertTrue(violations.isEmpty(), "Forbidden dev.architectury references: " + violations);
    }

    @Test
    void noForgeConfigApiPortInCommonOrFabric() throws IOException {
        Path repository = locateRepository();
        List<String> violations = scanRoots(repository, List.of(
                repository.resolve("common/src/main/java"),
                repository.resolve("common/src/native/java"),
                repository.resolve("common/src/curseforge/java"),
                repository.resolve("fabric/src/main/java"),
                repository.resolve("fabric/src/native/java"),
                repository.resolve("fabric/src/curseforge/java")
        ), FORGE_CONFIG_API_PORT);
        assertTrue(violations.isEmpty(), "Forbidden Forge Config API references in common/fabric: " + violations);
    }

    @Test
    void fabricModJsonHasZeroThirdPartyModDepends() throws IOException {
        Path repository = locateRepository();
        Path modJson = repository.resolve("fabric/src/main/resources/fabric.mod.json");
        JsonObject root = JsonParser.parseString(Files.readString(modJson, StandardCharsets.UTF_8)).getAsJsonObject();
        JsonObject depends = root.getAsJsonObject("depends");
        assertFalse(depends.has("architectury"), "fabric.mod.json must not depend on architectury");
        assertFalse(depends.has("forgeconfigapiport"), "fabric.mod.json must not depend on forgeconfigapiport");
        assertTrue(depends.has("fabric-api"));
        assertTrue(depends.has("fabricloader"));
    }

    @Test
    void fabricClientCommandDoesNotUseCustomSourceSubinterface() throws IOException {
        Path repository = locateRepository();
        String clientCmd = Files.readString(repository.resolve(
                "fabric/src/main/java/com/micaftic/morpher/core/architectury/event/events/client/ClientCommandRegistrationEvent.java"),
                StandardCharsets.UTF_8);
        assertFalse(clientCmd.contains("ClientCommandSourceStack"),
                "Fabric ClientCommandRegistrationEvent must use FabricClientCommandSource directly");
    }

    private static List<String> scanRoots(Path repository, List<Path> roots, Pattern pattern) throws IOException {
        List<String> violations = new ArrayList<>();
        for (Path sourceRoot : roots) {
            if (!Files.isDirectory(sourceRoot)) {
                continue;
            }
            try (Stream<Path> files = Files.walk(sourceRoot)) {
                files.filter(path -> path.toString().endsWith(".java")).forEach(file -> {
                    try {
                        String code = Files.readString(file, StandardCharsets.UTF_8);
                        if (pattern.matcher(code).find()) {
                            violations.add(repository.relativize(file).toString());
                        }
                    } catch (IOException exception) {
                        throw new RuntimeException(exception);
                    }
                });
            }
        }
        return violations;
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
