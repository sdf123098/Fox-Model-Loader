package com.micaftic.morpher.model.cache;

import com.micaftic.morpher.core.storage.CacheIdentityHistory;
import com.micaftic.morpher.core.storage.ModelCacheKeyStore;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class LocalModelDataCacheTest {

    @TempDir
    Path tempDir;

    @Test
    void encryptedLocalCompiledCacheRoundTripsAndDoesNotLeakPlaintext() throws Exception {
        Path keyFile = tempDir.resolve("cache/local_index");
        byte[] key = ModelCacheKeyStore.loadOrCreate(keyFile);
        assertEquals(56, key.length);
        assertArrayEquals(key, ModelCacheKeyStore.loadOrCreate(keyFile));

        Path modelFile = tempDir.resolve("paid_model.ysm");
        Files.writeString(modelFile, "ysm-encrypted-source-v1", StandardCharsets.UTF_8);
        String cacheKey = LocalModelDataCache.computeSourceCacheKey(modelFile, true, "salt-1");
        assertNotNull(cacheKey);

        Path cacheDir = tempDir.resolve("cache/local");
        byte[] payload = "compiled-binary-raw-ysm-payload-secret".getBytes(StandardCharsets.UTF_8);
        assertTrue(LocalModelDataCache.writeLocalCompiled(cacheDir, cacheKey, payload, key));
        assertTrue(LocalModelDataCache.hasLocalCompiled(cacheDir, cacheKey, key));

        Path encryptedFile = cacheDir.resolve(LocalModelDataCache.fileName(LocalModelDataCache.hashes(cacheKey, key)));
        byte[] onDisk = Files.readAllBytes(encryptedFile);
        assertFalse(Arrays.equals(payload, onDisk));
        assertFalse(new String(onDisk, StandardCharsets.ISO_8859_1).contains("compiled-binary-raw-ysm-payload-secret"));

        byte[] readBack = LocalModelDataCache.readLocalCompiled(cacheDir, cacheKey, key);
        assertArrayEquals(payload, readBack);

        // Source change produces a distinct key (cache invalidation without stale reads).
        Files.writeString(modelFile, "ysm-encrypted-source-v2", StandardCharsets.UTF_8);
        String nextKey = LocalModelDataCache.computeSourceCacheKey(modelFile, true, "salt-1");
        assertNotEquals(cacheKey, nextKey);
        assertNull(LocalModelDataCache.readLocalCompiled(cacheDir, nextKey, key));
    }

    @Test
    void budgetEvictsOldestCacheEntries() throws Exception {
        byte[] key = ModelCacheKeyStore.loadOrCreate(tempDir.resolve("local_index"));
        Path cacheDir = tempDir.resolve("local");

        byte[] payload = new byte[1024];
        Arrays.fill(payload, (byte) 0x5A);

        assertTrue(LocalModelDataCache.writeLocalCompiled(cacheDir, "k1", payload, key, 10_000_000L, 10));
        Path f1 = cacheDir.resolve(LocalModelDataCache.fileName(LocalModelDataCache.hashes("k1", key)));
        Files.setLastModifiedTime(f1, FileTime.fromMillis(1_000L));

        assertTrue(LocalModelDataCache.writeLocalCompiled(cacheDir, "k2", payload, key, 10_000_000L, 10));
        Path f2 = cacheDir.resolve(LocalModelDataCache.fileName(LocalModelDataCache.hashes("k2", key)));
        Files.setLastModifiedTime(f2, FileTime.fromMillis(2_000L));

        assertTrue(LocalModelDataCache.writeLocalCompiled(cacheDir, "k3", payload, key, 10_000_000L, 2));
        assertFalse(Files.exists(f1), "oldest entry should be evicted when maxFiles is 2");
        assertTrue(Files.exists(f2));
    }

    @Test
    void identityHistoryRetainsPreviousVersions() throws Exception {
        Path cacheRoot = tempDir.resolve("cache");
        List<String> first = CacheIdentityHistory.retain(cacheRoot, "foxmodelloader:model_cache\nmodVersion=2.1.0");
        assertEquals(List.of("foxmodelloader:model_cache\nmodVersion=2.1.0"), first);
        List<String> second = CacheIdentityHistory.retain(cacheRoot, "foxmodelloader:model_cache\nmodVersion=2.2.0");
        assertEquals(2, second.size());
        assertTrue(second.contains("foxmodelloader:model_cache\nmodVersion=2.1.0"));
        assertTrue(second.contains("foxmodelloader:model_cache\nmodVersion=2.2.0"));
    }
}
