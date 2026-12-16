package com.micaftic.morpher.spmcore;

import com.micaftic.morpher.core.model.CoreMigrationMode;
import com.micaftic.morpher.core.model.ModelFormatRouter;
import com.micaftic.morpher.core.model.catalog.LocalModelCatalog;
import com.micaftic.morpher.core.model.catalog.LocalModelScanner;
import com.micaftic.morpher.util.FileTypeUtil;
import dev.spm.core.format.mxc.AssetContainerConstant;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class MxcContainerSupportTest {

    @TempDir
    Path tempDir;

    @AfterEach
    void clearProperties() {
        System.clearProperty(CoreMigrationMode.MXC_ENABLED_PROPERTY);
        System.clearProperty(CoreMigrationMode.IMPORT_MODE_PROPERTY);
    }

    @Test
    void scannerCatalogAndFileTypeRecognizeMxcExtensions() throws Exception {
        assertEquals(LocalModelScanner.Kind.MXC, LocalModelScanner.kindFromFileName("avatar.ysm.MXC"));
        assertEquals(".mxc", LocalModelScanner.extensionFor(LocalModelScanner.Kind.MXC));
        assertEquals("avatar.ysm", LocalModelScanner.stripImportExtension("avatar.ysm.MXC"));
        assertEquals("hero", LocalModelCatalog.stripImportExtension("hero.mxc"));
        assertEquals("miku", FileTypeUtil.getNameWithoutArchiveExtension("models/miku.mxc"));

        Path mxcFile = tempDir.resolve("demo.mxc");
        Files.write(mxcFile, AssetContainerConstant.magic());

        List<LocalModelScanner.Hit> hits = new ArrayList<>();
        LocalModelScanner.scan(tempDir, p -> false, hits::add);
        assertEquals(1, hits.size());
        assertEquals(LocalModelScanner.Kind.MXC, hits.get(0).kind());
        assertEquals("demo", hits.get(0).modelId());

        LocalModelCatalog catalog = new LocalModelCatalog();
        Map<String, LocalModelCatalog.Entry> entries = new LinkedHashMap<>();
        var res = catalog.scan(tempDir, false, p -> false, Map.of(), entries);
        assertTrue(res.foundAny());
        assertTrue(entries.containsKey("demo"));
    }

    @Test
    void mxcGateAndCorruptContainerSurfaceExplicitDiagnosticsWithoutCrashing() throws Exception {
        byte[] corrupt = new byte[] { 1, 2, 3, 4 };
        CoreMxcAdapter.MxcProbeReport nonMagic = CoreMxcAdapter.probeContainer(corrupt);
        assertFalse(nonMagic.looksLikeMxc());
        assertFalse(nonMagic.validContainer());
        assertTrue(nonMagic.diagnostics().contains("missing-ysgp2-mxc-header"));

        byte[] truncatedHeader = AssetContainerConstant.magic();
        CoreMxcAdapter.MxcProbeReport truncated = CoreMxcAdapter.probeContainer(truncatedHeader);
        assertTrue(truncated.looksLikeMxc());
        assertFalse(truncated.validContainer());
        assertFalse(truncated.diagnostics().isEmpty());

        System.setProperty(CoreMigrationMode.IMPORT_MODE_PROPERTY, "shadow");
        ModelFormatRouter.ProbeComparison cmp = ModelFormatRouter.probeWithGate(
                truncatedHeader, "broken.mxc", SpmCoreHostRuntime.importPort());
        assertTrue(cmp.routeMatches());
        assertEquals("YSM_V3_CONTAINER", cmp.shadow().formatKind());

        System.setProperty(CoreMigrationMode.MXC_ENABLED_PROPERTY, "false");
        assertNull(CoreImportFacade.tryImportNonYsmWithGate(truncatedHeader, "broken.mxc"));

        System.setProperty(CoreMigrationMode.MXC_ENABLED_PROPERTY, "true");
        assertThrows(java.io.IOException.class,
                () -> CoreImportFacade.tryImportNonYsmWithGate(truncatedHeader, "broken.mxc"));
    }
}
