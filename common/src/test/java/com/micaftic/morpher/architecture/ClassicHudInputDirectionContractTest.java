package com.micaftic.morpher.architecture;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Regression contract for classic HUD animation input direction. */
class ClassicHudInputDirectionContractTest {

    @Test
    void classicHudPreviewDoesNotReplaceEntityViewYawBeforeAnimationEvaluation() throws IOException {
        // 1.2.6 Slice C: the GUI/HUD preview draw moved out of ModelPreviewRenderer into
        // GuiModelRenderer. In the unified repository both files are loader-local, so the
        // candidates are resolved against the repository root instead of the task working
        // directory.
        Path root = repositoryRoot();
        String[] relativeCandidates = {
                "common/src/main/java/com/micaftic/morpher/client/renderer/preview/GuiModelRenderer.java",
                "fabric/src/main/java/com/micaftic/morpher/client/renderer/preview/GuiModelRenderer.java",
                "neoforge/src/main/java/com/micaftic/morpher/client/renderer/preview/GuiModelRenderer.java",
                "common/src/main/java/com/micaftic/morpher/client/renderer/ModelPreviewRenderer.java",
                "fabric/src/main/java/com/micaftic/morpher/client/renderer/ModelPreviewRenderer.java",
                "neoforge/src/main/java/com/micaftic/morpher/client/renderer/ModelPreviewRenderer.java"
        };
        Path source = null;
        for (String relative : relativeCandidates) {
            Path candidate = root.resolve(relative);
            if (Files.isRegularFile(candidate)) {
                source = candidate;
                break;
            }
        }
        assertTrue(source != null, "classic HUD preview renderer source must exist");

        String text = Files.readString(source, StandardCharsets.UTF_8);
        int methodStart = text.indexOf("private static void renderLivingGuiPreview(");
        int methodEnd = text.indexOf("private static void renderFreeGuiPreview(", methodStart);
        assertTrue(methodStart >= 0 && methodEnd > methodStart,
                "classic HUD preview method must remain present");

        String method = text.substring(methodStart, methodEnd);
        assertTrue(method.contains("livingEntity.yBodyRot = previewYaw"),
                "classic HUD must keep its presentation body rotation");
        assertTrue(method.contains("renderer.renderEntity(animatable"),
                "classic HUD must render the animated entity");
        assertFalse(method.contains("livingEntity.setYRot(previewYaw)"),
                "classic HUD must not replace the entity view yaw used by input_vertical");
        assertFalse(method.contains("livingEntity.yRotO = previewYaw"),
                "classic HUD must not replace the previous entity view yaw used by input_vertical");
    }

    private static Path repositoryRoot() {
        Path current = Path.of("").toAbsolutePath();
        while (current != null && !Files.isRegularFile(current.resolve(".github/workflows/ci.yml"))) {
            current = current.getParent();
        }
        if (current == null) throw new IllegalStateException("Could not locate repository root");
        return current;
    }
}
