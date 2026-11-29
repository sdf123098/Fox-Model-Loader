package com.micaftic.morpher.architecture;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertTrue;

class NativeSimdConfigCompatibilityContractTest {
    @Test
    void onePointTwoOneOneNativeSimdDependenciesArePresent() throws IOException {
        String config = Files.readString(find(Path.of(
                "src", "neoforge", "java", "com", "micaftic", "morpher",
                "config", "GeneralConfig.java")));
        assertTrue(config.contains("enum NativeSimdPolicy"));
        assertTrue(config.contains("NATIVE_SIMD_POLICY"));
        assertTrue(config.contains("safeGet(net.neoforged.neoforge.common.ModConfigSpec.EnumValue"));

        String log = Files.readString(find(Path.of(
                "common", "src", "main", "java", "com", "micaftic", "morpher",
                "core", "gpu", "GpuDebugLog.java")));
        assertTrue(log.contains("static void error"));
    }

    private static Path find(Path relative) throws IOException {
        Path directory = Path.of("").toAbsolutePath();
        while (directory != null) {
            Path candidate = resolveModulePath(directory, relative);
            if (Files.isRegularFile(candidate)) {
                return candidate;
            }
            directory = directory.getParent();
        }
        throw new IOException("Repository file not found: " + relative);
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
