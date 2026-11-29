package com.micaftic.morpher.architecture;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertTrue;

class SlashBladeModelAttachmentContractTest {
    @Test
    void mainHandBladeUsesModelLocatorsBeforeEntitySpaceMmdFallback() throws IOException {
        Path facade = findRepoFile(Path.of("common", "src", "main", "java", "com", "micaftic", "morpher",
                "core", "compat", "slashblade", "SlashBladeRenderer.java"));
        Path bridge = findRepoFile(Path.of("src", "neoforge", "java", "com", "micaftic", "morpher",
                "core", "compat", "slashblade", "SlashBladeBridge.java"));
        String facadeSource = Files.readString(facade);
        String bridgeSource = Files.readString(bridge);

        assertTrue(facadeSource.contains("renderMainHandBlade(entity, model"));
        assertTrue(bridgeSource.contains("model.bladeBones()"));
        assertTrue(bridgeSource.contains("model.leftHandBones()"));
        assertTrue(bridgeSource.contains("model.sheathBones()"));
        assertTrue(bridgeSource.contains("RenderUtils.prepMatrixForLocator"));
        assertTrue(bridgeSource.contains("poseStack.scale((float) MODEL_SCALE_BASE"));
    }

    private static Path findRepoFile(Path relativePath) throws IOException {
        Path directory = Path.of("").toAbsolutePath();
        while (directory != null) {
            Path candidate = resolveModulePath(directory, relativePath);
            if (Files.isRegularFile(candidate)) {
                return candidate;
            }
            directory = directory.getParent();
        }
        throw new IOException("Repository file not found: " + relativePath);
    }

    /**
     * Resolves a path written for the pre-merge layout against every module root: the unified
     * repository keeps byte-identical sources in {@code common/} and loader-specific ones in
     * {@code fabric/} or {@code neoforge/}.
     */
    private static java.nio.file.Path resolveModulePath(java.nio.file.Path base, java.nio.file.Path relative) {
        String logical = relative.toString().replace('\\', '/');
        logical = logical.replaceFirst("^(common|fabric|neoforge)/", "");
        logical = logical.replaceFirst("^src/neoforge/", "src/main/");
        for (String root : new String[]{"common", "fabric", "neoforge"}) {
            java.nio.file.Path candidate = base.resolve(root).resolve(logical);
            if (java.nio.file.Files.isRegularFile(candidate)) return candidate;
        }
        java.nio.file.Path direct = base.resolve(logical);
        if (java.nio.file.Files.isRegularFile(direct)) return direct;
        return base.resolve("common").resolve(logical);
    }

    private static java.nio.file.Path resolveModulePath(java.nio.file.Path base, String relative) {
        return resolveModulePath(base, java.nio.file.Path.of(relative));
    }
}
