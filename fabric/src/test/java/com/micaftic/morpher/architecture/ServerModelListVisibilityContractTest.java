package com.micaftic.morpher.architecture;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertTrue;

class ServerModelListVisibilityContractTest {
    @Test
    void availableModelIdsIncludesServerCatalogEntriesBeforeCacheIsReady() throws IOException {
        Path sourcePath = firstExisting(
                Path.of("common/src/main/java/com/micaftic/morpher/client/ClientModelManager.java"),
                Path.of("../common/src/main/java/com/micaftic/morpher/client/ClientModelManager.java"));
        String source = Files.readString(sourcePath, StandardCharsets.UTF_8);
        int start = source.indexOf("public static Set<String> getAvailableModelIds()");
        int end = source.indexOf("\n    }", start);
        assertTrue(source.substring(start, end).contains("serverModels"));
    }

    private static Path firstExisting(Path... candidates) throws IOException {
        for (Path candidate : expandModules(candidates)) {
            if (Files.isRegularFile(candidate)) {
                return candidate;
            }
        }
        throw new IOException("Required source file not found");
    }

    private static java.util.List<Path> expandModules(Path... candidates) {
        java.util.List<Path> out = new java.util.ArrayList<>();
        java.util.List<Path> bases = new java.util.ArrayList<>();
        Path directory = Path.of("").toAbsolutePath();
        while (directory != null) {
            bases.add(directory);
            directory = directory.getParent();
        }
        for (Path candidate : candidates) {
            String logical = candidate.toString().replace('\\', '/');
            logical = logical.replaceFirst("^(common|fabric|neoforge)/", "");
            logical = logical.replaceFirst("^(\\.\\./)+", "");
            logical = logical.replaceFirst("^src/neoforge/", "src/main/");
            for (Path base : bases) {
                for (String root : new String[]{"common", "fabric", "neoforge"}) {
                    out.add(base.resolve(root).resolve(logical));
                }
                out.add(base.resolve(logical));
            }
        }
        return out;
    }
}
