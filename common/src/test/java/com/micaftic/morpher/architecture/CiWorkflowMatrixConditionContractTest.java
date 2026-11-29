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
            Path candidate = directory.resolve(relativePath);
            if (Files.isRegularFile(candidate)) {
                return Files.readString(candidate);
            }
            directory = directory.getParent();
        }
        throw new IOException("Repository file not found: " + relativePath);
    }
}
