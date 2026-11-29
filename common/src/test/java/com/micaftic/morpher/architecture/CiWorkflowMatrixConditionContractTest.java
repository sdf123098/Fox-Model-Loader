package com.micaftic.morpher.architecture;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The unified repository builds both loaders from a single checkout, so the historical
 * per-branch matrix gate no longer applies: every push must build every loader, with no
 * branch condition suppressing work and no per-matrix ref override suppressing the pushed
 * commit.
 */
class CiWorkflowMatrixConditionContractTest {
    @Test
    void matrixRunsEveryLoaderOnEveryPush() throws IOException {
        String source = readRepoFile(Path.of(".github", "workflows", "ci.yml"));

        // No job-level branch gate that silently skips loaders.
        assertFalse(source.contains("github.event_name != 'push' || matrix.branch == github.ref_name"),
                "CI must not gate the build job by branch name");
        // No per-matrix checkout ref: the workflow must build the pushed/PR commit.
        assertFalse(source.lines().anyMatch(line -> line.trim().equals("ref: ${{ matrix.branch }}")),
                "CI must not check out a per-matrix branch ref");

        assertTrue(source.contains("- loader: fabric"), "CI matrix must build Fabric");
        assertTrue(source.contains("- loader: neoforge"), "CI matrix must build NeoForge");
        assertTrue(source.contains(":fabric:build"), "CI must build the Fabric module");
        assertTrue(source.contains(":neoforge:build"), "CI must build the NeoForge module");
    }

    private static String readRepoFile(Path relativePath) throws IOException {
        Path directory = Path.of("").toAbsolutePath();
        while (directory != null) {
            Path candidate = resolveModulePath(directory, relativePath);
            if (Files.isRegularFile(candidate)) {
                return Files.readString(candidate);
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
