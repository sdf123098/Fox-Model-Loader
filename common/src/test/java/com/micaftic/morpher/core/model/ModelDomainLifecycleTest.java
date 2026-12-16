package com.micaftic.morpher.core.model;

import com.micaftic.morpher.core.storage.ModelStoragePaths;
import com.micaftic.morpher.spmcore.SpmCoreHostRuntime;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class ModelDomainLifecycleTest {

    @Test
    void modelArtifactIsImmutableAndDefensivelyCopied() {
        byte[] raw = "{\"name\":\"cirno\"}".getBytes(StandardCharsets.UTF_8);
        ModelRef ref = ModelRef.of(ModelSourceType.LOCAL, "cirno");
        ModelArtifact artifact = new ModelArtifact(ref, "cirno.bbmodel", "bbmodel", raw);
        raw[0] = 'X';
        assertEquals('{', (char) artifact.payload()[0]);
        byte[] leaked = artifact.payload();
        leaked[0] = 'Y';
        assertEquals('{', (char) artifact.payload()[0]);
        assertEquals(64, artifact.sourceDigestSha256().length());
        assertEquals(artifact.compiledCacheKey(), artifact.compiledCacheKey());
    }

    @Test
    void compiledCacheKeyChangesWhenCoreOrAdapterVersionChanges() {
        CompiledModelCacheKey a = CompiledModelCacheKey.of("1.4.0", "r1", "foxmodelloader", "bbmodel", "abc");
        CompiledModelCacheKey b = CompiledModelCacheKey.of("1.4.1", "r1", "foxmodelloader", "bbmodel", "abc");
        CompiledModelCacheKey c = CompiledModelCacheKey.of("1.4.0", "r2", "foxmodelloader", "bbmodel", "abc");
        CompiledModelCacheKey d = CompiledModelCacheKey.of("1.4.0", "r1", "foxmodelloader", "mxc", "abc");
        assertNotEquals(a.storageHash(), b.storageHash());
        assertNotEquals(a.storageHash(), c.storageHash());
        assertNotEquals(a.storageHash(), d.storageHash());
        assertEquals(SpmCoreHostRuntime.EXPECTED_CORE_VERSION,
                CompiledModelCacheKey.of("abc", "bbmodel").coreVersion());
    }

    @Test
    void runtimeLifecycleSeparatesDescriptorFromLeaseAndClose() {
        ModelRuntimeLifecycle lifecycle = new ModelRuntimeLifecycle();
        ModelRef ref = ModelRef.of(ModelSourceType.LOCAL, "reimu");
        ModelDescriptor desc1 = new ModelDescriptor(ref, "Reimu", "YSM_NATIVE");
        AtomicInteger closes1 = new AtomicInteger();
        AtomicInteger closes2 = new AtomicInteger();
        var r1 = new ModelRuntimeLifecycle.ManagedRuntime(ref, closes1::incrementAndGet);
        var r2 = new ModelRuntimeLifecycle.ManagedRuntime(ref, closes2::incrementAndGet);

        lifecycle.bindOrReplace(desc1, r1);
        assertEquals(desc1, lifecycle.descriptor(ref));
        try (ModelLease lease = lifecycle.acquireLease(ref)) {
            assertNotNull(lease);
            assertFalse(lifecycle.evictIfUnleased(ref), "active lease prevents eviction");
            assertTrue(r1.isLoaded());
        }
        lifecycle.bindOrReplace(desc1, r2);
        assertEquals(1, closes1.get(), "replace must close previous runtime deterministically");
        assertFalse(r1.isLoaded());
        assertTrue(lifecycle.evictIfUnleased(ref));
        assertEquals(1, closes2.get());
        assertEquals(desc1, lifecycle.descriptor(ref), "descriptor survives runtime unload");
    }

    @Test
    void coreCompiledCacheResetLeavesLegacyVersionMarkerAlone(@TempDir Path tempDir) throws Exception {
        ModelStoragePaths.withRoot(tempDir);
        try {
            Path staleFile = ModelStoragePaths.cacheCoreCompiled().resolve("stale.bin");
            Files.createDirectories(staleFile.getParent());
            Files.writeString(staleFile, "old", StandardCharsets.UTF_8);
            Files.writeString(ModelStoragePaths.cacheCoreIdentityFile(), "stale-identity", StandardCharsets.UTF_8);

            ModelStoragePaths.checkCoreCompiledCacheVersionAndReset();
            assertFalse(Files.exists(staleFile), "stale compiled cache entry must be purged on mismatch");
            assertEquals(CompiledModelCacheKey.cacheNamespace(),
                    Files.readString(ModelStoragePaths.cacheCoreIdentityFile(), StandardCharsets.UTF_8));
        } finally {
            ModelStoragePaths.withRoot(null);
        }
    }

    @Test
    void legacyAdapterClassifiesStandardExtensionsWithoutCoreImports() {
        assertEquals("YSM_NATIVE", LegacyImportAdapter.INSTANCE.probe(new byte[]{1, 2, 3, 4}, "demo.ysm").formatKind());
        assertEquals("BBMODEL_PROJECT", LegacyImportAdapter.INSTANCE.probe(new byte[]{1, 2}, "hero.bbmodel").formatKind());
        assertEquals("GLTF_GLB", LegacyImportAdapter.INSTANCE.probe(new byte[]{1, 2}, "hero.glb").formatKind());
        assertEquals("LEGACY_UNSUPPORTED_MXC", LegacyImportAdapter.INSTANCE.probe(new byte[]{1, 2}, "pack.mxc").route());
    }
}
