package com.micaftic.morpher.spmcore;

import com.micaftic.morpher.client.ClientModelInfo;
import com.micaftic.morpher.core.model.CoreMigrationMode;
import com.micaftic.morpher.core.model.ModelFormatRouter;
import com.micaftic.morpher.core.model.ModelImportPort;
import com.micaftic.morpher.resource.bundle.ClientModelBundleAssembler;
import com.micaftic.morpher.resource.pojo.RawYsmModel;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.junit.jupiter.api.Assertions.*;

class CoreImportFacadeTest {

    private static final String MINIMAL_BBMODEL = """
            {
              "meta": {"format_version": "4.10", "model_format": "bedrock"},
              "name": "core_probe_hero",
              "resolution": {"width": 64, "height": 64},
              "elements": [
                {
                  "uuid": "c1",
                  "name": "cube",
                  "from": [-2, 0, -2],
                  "to": [2, 8, 2],
                  "origin": [0, 0, 0],
                  "faces": {
                    "north": {"uv": [0, 0, 4, 8]},
                    "south": {"uv": [0, 0, 4, 8]},
                    "east": {"uv": [0, 0, 4, 8]},
                    "west": {"uv": [0, 0, 4, 8]},
                    "up": {"uv": [0, 0, 4, 4]},
                    "down": {"uv": [0, 0, 4, 4]}
                  }
                }
              ],
              "outliner": [
                {"name": "Head", "origin": [0, 24, 0], "uuid": "g1", "children": ["c1"]}
              ]
            }
            """;

    @Test
    void probesAndImportsBbmodelWithoutExposingCoreTypes() throws Exception {
        byte[] bytes = MINIMAL_BBMODEL.getBytes(StandardCharsets.UTF_8);
        ModelImportPort port = SpmCoreHostRuntime.importPort();
        ModelImportPort.ProbeResult probe = port.probe(bytes, "hero.bbmodel");
        assertEquals("BBMODEL_PROJECT", probe.formatKind());
        assertEquals("BBMODEL_PROJECT", probe.route());
        assertTrue(probe.primaryBoneCount() >= 1);
        assertTrue(probe.primaryMeshVertexCount() > 0);

        RawYsmModel raw = CoreImportFacade.INSTANCE.importToRawYsmModel(bytes, "hero.bbmodel", "hero");
        assertEquals("hero", raw.modelId);
        assertNotNull(raw.mainEntity.mainModel);
        assertFalse(raw.mainEntity.mainModel.bones.isEmpty());
        assertNotNull(raw.properties.sha256);

        ClientModelInfo bundle = ClientModelBundleAssembler.buildParsedBundle(raw, "hero");
        assertFalse(bundle.getMainModelData().getTextureMap().isEmpty());
    }

    @Test
    void probesPackagedBbmodelArchiveCleanly() throws Exception {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(baos)) {
            zip.putNextEntry(new ZipEntry("pack/model.bbmodel"));
            zip.write(MINIMAL_BBMODEL.getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
        }
        ModelImportPort.ProbeResult probe = CoreImportFacade.INSTANCE.probe(baos.toByteArray(), "pack.zip");
        assertEquals("BBMODEL_PROJECT", probe.route());
        assertTrue(probe.container());
        assertTrue(probe.primaryBoneCount() >= 1);
    }

    @Test
    void modelFormatRouterSwitchesCleanlyAcrossLegacyShadowAndCore() {
        String prior = System.getProperty(CoreMigrationMode.IMPORT_MODE_PROPERTY);
        byte[] bytes = MINIMAL_BBMODEL.getBytes(StandardCharsets.UTF_8);
        try {
            ModelFormatRouter.registerCorePort(SpmCoreHostRuntime.importPort());

            System.setProperty(CoreMigrationMode.IMPORT_MODE_PROPERTY, "legacy");
            var legacyCmp = ModelFormatRouter.probeWithGate(bytes, "hero.bbmodel", SpmCoreHostRuntime.importPort());
            assertEquals(CoreMigrationMode.LEGACY, legacyCmp.mode());
            assertEquals("BBMODEL_PROJECT", legacyCmp.effective().route());

            System.setProperty(CoreMigrationMode.IMPORT_MODE_PROPERTY, "shadow");
            var shadowCmp = ModelFormatRouter.probeWithGate(bytes, "hero.bbmodel", SpmCoreHostRuntime.importPort());
            assertEquals(CoreMigrationMode.SHADOW, shadowCmp.mode());
            assertTrue(shadowCmp.routeMatches());
            assertTrue(shadowCmp.shadow().primaryBoneCount() >= 1);

            System.setProperty(CoreMigrationMode.IMPORT_MODE_PROPERTY, "core");
            var coreCmp = ModelFormatRouter.probeWithGate(bytes, "hero.bbmodel", SpmCoreHostRuntime.importPort());
            assertEquals(CoreMigrationMode.CORE, coreCmp.mode());
            assertTrue(coreCmp.effective().primaryBoneCount() >= 1);
        } finally {
            if (prior == null) {
                System.clearProperty(CoreMigrationMode.IMPORT_MODE_PROPERTY);
            } else {
                System.setProperty(CoreMigrationMode.IMPORT_MODE_PROPERTY, prior);
            }
        }
    }
}
