package com.micaftic.morpher.architecture;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ModernHudHandItemRenderContractTest {
    @Test
    void handItemsStayInModernHudAttachmentPath() throws IOException {
        Path renderer = findRepoFile(
                Path.of("common", "src", "main", "java", "com", "micaftic", "morpher", "client",
                        "renderer", "modernhud", "ModernHudRenderer.java"),
                Path.of("src", "main", "java", "com", "micaftic", "morpher", "client",
                        "renderer", "modernhud", "ModernHudRenderer.java"));
        String source = Files.readString(renderer);

        assertTrue(source.contains("getMainHandItem()"));
        assertTrue(source.contains("getOffhandItem()"));
        assertTrue(source.contains("ModernHudHandItemLayout.locate"));
        assertFalse(source.contains("graphics.item("));
        assertFalse(source.contains("graphics.renderItem("));
        assertTrue(source.contains("ItemDisplayContext.THIRD_PERSON_"));
        assertTrue(source.contains("itemRenderer.renderItem") || source.contains("graphics.entity("));

        Path overlay = findRepoFile(
                Path.of("common", "src", "main", "java", "com", "micaftic", "morpher", "client",
                        "renderer", "ExtraPlayerOverlay.java"),
                Path.of("src", "main", "java", "com", "micaftic", "morpher", "client",
                        "renderer", "ExtraPlayerOverlay.java"));
        String overlaySource = Files.readString(overlay);
        assertTrue(overlaySource.contains("ModernHudRenderer.render"));
        assertFalse(overlaySource.contains("!hasHandItem && ModernHudRenderer.render"));
    }

    @Test
    void modernHudConsumesWorldPoseBeforeUsingFallback() throws IOException {
        Path renderer = findRepoFile(
                Path.of("common", "src", "main", "java", "com", "micaftic", "morpher", "client",
                        "renderer", "modernhud", "ModernHudRenderer.java"),
                Path.of("src", "main", "java", "com", "micaftic", "morpher", "client",
                        "renderer", "modernhud", "ModernHudRenderer.java"));
        String source = Files.readString(renderer);

        assertTrue(source.contains("PlayerPoseSnapshot snapshot = ModernHudPoseStore.consume();"));
    }

    private static Path findRepoFile(Path... relativePaths) throws IOException {
        Path directory = Path.of("").toAbsolutePath();
        while (directory != null) {
            for (Path relativePath : relativePaths) {
                Path candidate = resolveModulePath(directory, relativePath);
                if (Files.isRegularFile(candidate)) {
                    return candidate;
                }
            }
            directory = directory.getParent();
        }
        throw new IOException("Repository file not found");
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
