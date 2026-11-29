package com.micaftic.morpher.architecture;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertTrue;

class VehicleModelSyncContractTest {
    @Test
    void vehicleStateIsSentToReconnectTrackingClientsAndRider() throws IOException {
        String capabilityEvent = readFirstExisting(
                Path.of("common/src/main/java/com/micaftic/morpher/event/CapabilityEvent.java"),
                Path.of("neoforge/src/main/java/com/micaftic/morpher/event/CapabilityEvent.java"),
                Path.of("../common/src/main/java/com/micaftic/morpher/event/CapabilityEvent.java"),
                Path.of("../neoforge/src/main/java/com/micaftic/morpher/event/CapabilityEvent.java"));

        assertTrue(capabilityEvent.contains("syncVehicleModelToReceiver"));
        assertTrue(capabilityEvent.contains("VehicleModelCapability::isInitialized"));
        assertTrue(capabilityEvent.contains("sendToClientPlayer(packet, receiver)"));
        assertTrue(capabilityEvent.contains("sendToClientPlayer(packet, serverPlayer)"));
    }

    private static String readFirstExisting(Path... candidates) throws IOException {
        for (Path candidate : expandModules(candidates)) {
            if (Files.isRegularFile(candidate)) {
                return Files.readString(candidate, StandardCharsets.UTF_8);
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
