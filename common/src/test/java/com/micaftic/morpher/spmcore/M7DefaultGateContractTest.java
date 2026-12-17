package com.micaftic.morpher.spmcore;

import com.micaftic.morpher.core.model.CompiledModelCacheKey;
import com.micaftic.morpher.core.model.CoreMigrationMode;
import com.micaftic.morpher.core.model.ModelFormatRouter;
import com.micaftic.morpher.core.storage.ModelStoragePaths;
import dev.spm.core.format.mxc.AssetContainerConstant;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class M7DefaultGateContractTest {

    @AfterEach
    void cleanup() {
        System.clearProperty(CoreMigrationMode.IMPORT_MODE_PROPERTY);
        System.clearProperty(CoreMigrationMode.ANIMATION_MODE_PROPERTY);
        System.clearProperty(CoreMigrationMode.RENDER_POSE_MODE_PROPERTY);
        System.clearProperty(CoreMigrationMode.MXC_ENABLED_PROPERTY);
        ModelStoragePaths.withRoot(null);
    }

    @Test
    void productionDefaultsEnableCoreAndRemainReversible() {
        assertEquals(CoreMigrationMode.CORE, CoreMigrationMode.importMode());
        assertEquals(CoreMigrationMode.CORE, CoreMigrationMode.animationMode());
        assertEquals(CoreMigrationMode.CORE, CoreMigrationMode.renderPoseMode());
        assertTrue(CoreMigrationMode.isMxcEnabled());

        System.setProperty(CoreMigrationMode.IMPORT_MODE_PROPERTY, "legacy");
        System.setProperty(CoreMigrationMode.ANIMATION_MODE_PROPERTY, "shadow");
        System.setProperty(CoreMigrationMode.RENDER_POSE_MODE_PROPERTY, "legacy");
        System.setProperty(CoreMigrationMode.MXC_ENABLED_PROPERTY, "false");

        assertEquals(CoreMigrationMode.LEGACY, CoreMigrationMode.importMode());
        assertEquals(CoreMigrationMode.SHADOW, CoreMigrationMode.animationMode());
        assertEquals(CoreMigrationMode.LEGACY, CoreMigrationMode.renderPoseMode());
        assertFalse(CoreMigrationMode.isMxcEnabled());
    }

    @Test
    void startupStorageInitRegistersCorePortAndValidatesCompiledCache(@TempDir Path tempDir) throws Exception {
        ModelStoragePaths.init(tempDir);
        assertEquals(CompiledModelCacheKey.cacheNamespace(),
                Files.readString(ModelStoragePaths.cacheCoreIdentityFile(), StandardCharsets.UTF_8));

        var ysmCmp = ModelFormatRouter.probeWithGate(new byte[] {'Y', 'S', 'G', 'P', 1}, "hero.ysm", null);
        assertEquals("YSM_NATIVE", ysmCmp.effective().route());

        byte[] ysmV3 = new byte[] {(byte) 0xEF, (byte) 0xBB, (byte) 0xBF, 'Y', 'S', 'G', 'P', 0, 3, 0, 0, 0};
        var ysmV3Cmp = ModelFormatRouter.probeWithGate(ysmV3, "hero_v3.ysm", null);
        assertEquals("YSM_NATIVE", ysmV3Cmp.effective().route());
        assertTrue(ysmV3Cmp.routeMatches());
        assertNull(CoreImportFacade.tryImportNonYsmWithGate(ysmV3, "hero_v3.ysm"));

        var mxcCmp = ModelFormatRouter.probeWithGate(AssetContainerConstant.magic(), "pack.mxc", null);
        assertEquals("YSM_V3_CONTAINER", mxcCmp.effective().formatKind());
    }
}
