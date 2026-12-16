package com.micaftic.morpher.core.gpu;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 26.4 removes the raw OpenGL model drawing path; GPU skinning uses only Blaze3D texel buffers.
 */
class RawGlModelPathRemovedContractTest {

    private static final String MAIN = "common/src/main/";
    private static final String GPU = MAIN + "java/com/micaftic/morpher/core/gpu/";

    @Test
    void rawGlModelPathFilesStayRemoved() throws IOException {
        Path root = repoRoot();
        for (String removed : new String[]{
                GPU + "GpuRenderPath.java",
                GPU + "BoneSkinShader.java",
                GPU + "ShaderUtil.java",
                GPU + "GpuMesh.java",
                GPU + "GpuMeshBuilder.java",
                GPU + "GpuMeshData.java",
                GPU + "GpuMeshRegistry.java",
                GPU + "OpenGlGpuRenderBackend.java",
                GPU + "OpenGlModelFeatureRenderer.java",
                "fabric/src/main/java/com/micaftic/morpher/core/gpu/GpuCapability.java",
                "neoforge/src/main/java/com/micaftic/morpher/core/gpu/GpuCapability.java",
                "fabric/src/main/java/com/micaftic/morpher/core/gpu/GpuMeshDataBuilder.java",
                "neoforge/src/main/java/com/micaftic/morpher/core/gpu/GpuMeshDataBuilder.java",
                MAIN + "resources/bone_skin.vsh",
                MAIN + "resources/bone_skin.fsh"}) {
            assertFalse(Files.exists(root.resolve(removed)), "raw OpenGL model path must stay removed: " + removed);
        }
    }

    @Test
    void backendDecisionHasNoRawGlBranch() throws IOException {
        String source = read(MAIN + "java/com/micaftic/morpher/core/render/RenderBackendDecision.java");
        assertTrue(source.contains("Blaze3DRenderPath.isEnabled()"), "decision must route through Blaze3DRenderPath");
        assertFalse(source.contains("GpuCapability"), "raw GL capability probe must stay removed");
        assertFalse(source.contains("isOpenGlLegacyGpuRendererEnabled"), "raw GL gate must stay removed");
        assertFalse(source.contains("Backend.GPU"), "Backend enum must not carry raw GPU value");
    }

    @Test
    void gpuBackendIsBlaze3DOnly() throws IOException {
        String source = read(GPU + "Blaze3DGpuRenderBackend.java");
        assertTrue(source.contains("Blaze3DRenderPath.tryRender"), "GPU backend must be Blaze3D");
        assertFalse(source.contains("GpuRenderPath"), "raw GL direct draw must stay removed");
        String registry = read(MAIN + "java/com/elfmcys/yesstevemodel/geckolib3/geo/RenderBackends.java");
        assertFalse(registry.contains("OpenGlGpuRenderBackend"), "RenderBackends must only expose Blaze3D");
    }

    private static Path repoRoot() throws IOException {
        Path directory = Path.of("").toAbsolutePath();
        while (directory != null) {
            if (Files.isDirectory(directory.resolve("common/src/main/java"))) {
                return directory;
            }
            directory = directory.getParent();
        }
        throw new IOException("Cannot locate repository root");
    }

    private static String read(String repoRelative) throws IOException {
        Path root = repoRoot();
        return Files.readString(root.resolve(repoRelative));
    }
}
