package com.micaftic.morpher.spmcore;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Verifies M1 Core 1.4.0 pinning, module derivation, verification hooks, and classpath linking.
 */
class SpmCoreDependencyContractTest {
    @Test
    void pinnedManifestAndHostGradleAreWiredForBothLoaders() throws IOException {
        Path repo = locateRepository();
        Path pinPath = repo.resolve("gradle/spm-core-artifacts.json");
        assertTrue(Files.isRegularFile(pinPath), "Missing gradle/spm-core-artifacts.json");

        JsonObject pin = JsonParser.parseString(Files.readString(pinPath, StandardCharsets.UTF_8)).getAsJsonObject();
        assertEquals("1.4.0", pin.get("version").getAsString());
        JsonObject sha256 = pin.getAsJsonObject("sha256");
        assertNotNull(sha256);
        assertEquals(17, sha256.size(), "Core 1.4.0 must pin all 17 modules");
        assertTrue(sha256.has("format-mxc"), "Core 1.4.0 pin must include format-mxc");

        String hostGradle = Files.readString(repo.resolve("gradle/spm-core-host.gradle"), StandardCharsets.UTF_8);
        assertTrue(hostGradle.contains("corePin.sha256.keySet()"),
                "spm-core-host.gradle must derive modules from the pinned manifest keys");
        assertTrue(hostGradle.contains("verifySpmCoreArtifacts"),
                "spm-core-host.gradle must register verifySpmCoreArtifacts");
        assertTrue(hostGradle.contains("tasks.named('compileJava') { dependsOn verifyCore }"));
        assertTrue(hostGradle.contains("tasks.named('check') { dependsOn verifyCore }"));

        String fabricGradle = Files.readString(repo.resolve("fabric/build.gradle"), StandardCharsets.UTF_8);
        String neoforgeGradle = Files.readString(repo.resolve("neoforge/build.gradle"), StandardCharsets.UTF_8);
        assertTrue(fabricGradle.contains("gradle/spm-core-host.gradle"),
                "fabric/build.gradle must apply gradle/spm-core-host.gradle");
        assertTrue(neoforgeGradle.contains("gradle/spm-core-host.gradle"),
                "neoforge/build.gradle must apply gradle/spm-core-host.gradle");
    }

    @Test
    void coreApiParserAndMxcClassesLinkAtRuntime() {
        SpmCoreHostRuntime.ProbeResult probe = SpmCoreHostRuntime.probe();
        assertEquals(SpmCoreHostRuntime.ADAPTER_VERSION, probe.adapterVersion());
        assertEquals("1.4.0", probe.expectedCoreVersion());
        assertTrue(probe.formatHintCount() > 0);
        assertTrue(probe.sourceKindCount() > 0);
        assertTrue(probe.mxcPresent());
        assertTrue(probe.parserPresent());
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
