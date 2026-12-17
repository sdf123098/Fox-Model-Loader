package com.micaftic.morpher.model.cache;

import com.micaftic.morpher.core.security.YsmCrypt;
import com.micaftic.morpher.core.storage.AtomicFileMover;
import com.micaftic.morpher.core.storage.CacheIdentityHistory;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.nio.file.attribute.FileTime;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.stream.Stream;

/**
 * Local model data cache: handles encrypted binary disk cache for parsed local models
 * (content-addressed invalidation, bounded LRU eviction, and compatible legacy reads).
 */
public final class LocalModelDataCache {

    public static final long DEFAULT_MAX_LOCAL_BYTES = 2L * 1024L * 1024L * 1024L;
    public static final int DEFAULT_MAX_LOCAL_FILES = 512;
    public static final int MAX_CACHED_PAYLOAD_BYTES = 128 * 1024 * 1024;
    private static final long TOUCH_INTERVAL_MILLIS = 60_000L;

    private record CacheFileEntry(Path path, long size, long lastModifiedMillis) { }

    private LocalModelDataCache() {
    }

    public static long[] hashes(String sha256, byte[] serverKey) {
        return YsmCrypt.calculateModelHashes(sha256, serverKey);
    }

    public static String fileName(long[] hashes) {
        return String.format("%016x%016x", hashes[0], hashes[1]);
    }

    public static byte[] readCompatible(Path directory, String sha256, byte[] serverKey) throws IOException {
        LinkedHashSet<String> identities = new LinkedHashSet<>();
        identities.add(YsmCrypt.getModelCacheIdentity());
        identities.addAll(CacheIdentityHistory.read(directory.getParent()));
        for (String identity : identities) {
            long[] hashes = YsmCrypt.calculateModelHashes(sha256, serverKey, identity);
            Path candidate = directory.resolve(fileName(hashes));
            if (!Files.isRegularFile(candidate)) {
                continue;
            }
            byte[] bytes = Files.readAllBytes(candidate);
            if (!isValid(bytes, hashes, serverKey)) {
                continue;
            }
            try {
                return YsmCrypt.read(bytes, serverKey);
            } catch (Exception ignored) {
            }
        }
        throw new IOException("No readable model cache for content hash " + sha256);
    }

    public static boolean isValid(byte[] cacheData, long[] hashes, byte[] serverKey) {
        if (cacheData == null || cacheData.length == 0) {
            return false;
        }
        try {
            if (!YsmCrypt.verifyServerCache(cacheData, hashes[0], hashes[1])) {
                return false;
            }
            YsmCrypt.read(cacheData, serverKey);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    public static void write(Path cacheFile, byte[] serialized, long[] hashes, byte[] serverKey) throws IOException {
        Path parent = cacheFile.getParent();
        Files.createDirectories(parent);
        byte[] encrypted;
        try {
            encrypted = YsmCrypt.encryptServerCache(serialized, serverKey, hashes[0], hashes[1]);
        } catch (Exception e) {
            throw new IOException("Failed to encrypt model cache", e);
        }
        Path cacheTmp = Files.createTempFile(parent, cacheFile.getFileName().toString(), ".tmp");
        try {
            Files.write(cacheTmp, encrypted);
            AtomicFileMover.moveWithRetry(cacheTmp, cacheFile);
        } finally {
            Files.deleteIfExists(cacheTmp);
        }
    }

    public static boolean hasLocalCompiled(Path directory, @Nullable String cacheKey, @Nullable byte[] localKey) {
        if (directory == null || cacheKey == null || cacheKey.isEmpty() || localKey == null) {
            return false;
        }
        try {
            Path candidate = directory.resolve(fileName(hashes(cacheKey, localKey)));
            return Files.isRegularFile(candidate) && Files.size(candidate) > 8L;
        } catch (Exception ignored) {
            return false;
        }
    }

    public static byte @Nullable [] readLocalCompiled(Path directory, @Nullable String cacheKey, @Nullable byte[] localKey) {
        if (directory == null || cacheKey == null || cacheKey.isEmpty() || localKey == null || !Files.isDirectory(directory)) {
            return null;
        }
        try {
            long[] hashes = hashes(cacheKey, localKey);
            Path candidate = directory.resolve(fileName(hashes));
            if (!Files.isRegularFile(candidate)) {
                return null;
            }
            byte[] encrypted = Files.readAllBytes(candidate);
            if (!YsmCrypt.verifyServerCache(encrypted, hashes[0], hashes[1])) {
                return null;
            }
            byte[] decrypted = YsmCrypt.read(encrypted, localKey);
            touchLru(candidate);
            return decrypted;
        } catch (Exception ignored) {
            return null;
        }
    }

    public static boolean writeLocalCompiled(Path directory, @Nullable String cacheKey,
                                             byte @Nullable [] serialized, @Nullable byte[] localKey) {
        return writeLocalCompiled(directory, cacheKey, serialized, localKey,
                DEFAULT_MAX_LOCAL_BYTES, DEFAULT_MAX_LOCAL_FILES);
    }

    public static boolean writeLocalCompiled(Path directory, @Nullable String cacheKey,
                                             byte @Nullable [] serialized, @Nullable byte[] localKey,
                                             long maxBytes, int maxFiles) {
        if (directory == null || cacheKey == null || cacheKey.isEmpty() || serialized == null
                || serialized.length == 0 || serialized.length > MAX_CACHED_PAYLOAD_BYTES || localKey == null) {
            return false;
        }
        try {
            long[] hashes = hashes(cacheKey, localKey);
            Path cacheFile = directory.resolve(fileName(hashes));
            write(cacheFile, serialized, hashes, localKey);
            enforceBudget(directory, maxBytes, maxFiles);
            return true;
        } catch (Exception ignored) {
            return false;
        }
    }

    public static void enforceBudget(Path directory, long maxBytes, int maxFiles) {
        if (directory == null || !Files.isDirectory(directory)) {
            return;
        }
        try {
            List<CacheFileEntry> entries = new ArrayList<>();
            long totalBytes = 0L;
            try (Stream<Path> stream = Files.list(directory)) {
                for (Path p : stream.toList()) {
                    String name = p.getFileName().toString();
                    if (name.endsWith(".tmp") || name.endsWith(".lock") || !Files.isRegularFile(p)) {
                        continue;
                    }
                    BasicFileAttributes attrs = Files.readAttributes(p, BasicFileAttributes.class);
                    long size = attrs.size();
                    totalBytes += size;
                    entries.add(new CacheFileEntry(p, size, attrs.lastModifiedTime().toMillis()));
                }
            }
            if (entries.size() <= maxFiles && totalBytes <= maxBytes) {
                return;
            }
            entries.sort(Comparator.comparingLong(CacheFileEntry::lastModifiedMillis));
            int remainingCount = entries.size();
            for (CacheFileEntry entry : entries) {
                if (remainingCount <= maxFiles && totalBytes <= maxBytes) {
                    break;
                }
                if (Files.deleteIfExists(entry.path())) {
                    remainingCount--;
                    totalBytes -= entry.size();
                }
            }
        } catch (IOException ignored) {
        }
    }

    public static void clearDirectory(Path directory) {
        if (directory == null || !Files.isDirectory(directory)) {
            return;
        }
        try (Stream<Path> stream = Files.list(directory)) {
            for (Path p : stream.toList()) {
                if (Files.isRegularFile(p)) {
                    Files.deleteIfExists(p);
                }
            }
        } catch (IOException ignored) {
        }
    }

    @Nullable
    public static String computeSourceCacheKey(@Nullable Path sourcePath, boolean auth, @Nullable String extraSalt) {
        if (sourcePath == null || !Files.exists(sourcePath)) {
            return null;
        }
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            updateString(digest, "v1|auth=" + auth + "|salt=" + (extraSalt == null ? "" : extraSalt) + "|");
            if (Files.isDirectory(sourcePath)) {
                Path root = sourcePath.toAbsolutePath().normalize();
                updateString(digest, "dir|");
                List<Path> files;
                try (Stream<Path> walk = Files.walk(root)) {
                    files = walk.filter(Files::isRegularFile)
                            .sorted(Comparator.comparing(p -> root.relativize(p).toString().replace('\\', '/')))
                            .toList();
                }
                for (Path file : files) {
                    String rel = root.relativize(file).toString().replace('\\', '/');
                    if (rel.endsWith(".DS_Store") || rel.endsWith("Thumbs.db")) {
                        continue;
                    }
                    BasicFileAttributes attrs = Files.readAttributes(file, BasicFileAttributes.class);
                    updateString(digest, rel + ":" + attrs.size() + ":" + attrs.lastModifiedTime().toMillis() + ";");
                }
            } else {
                updateString(digest, "file|" + Files.size(sourcePath) + "|");
                byte[] buf = new byte[65536];
                try (InputStream in = Files.newInputStream(sourcePath)) {
                    int read;
                    while ((read = in.read(buf)) > 0) {
                        digest.update(buf, 0, read);
                    }
                }
            }
            byte[] hash = digest.digest();
            StringBuilder hex = new StringBuilder(hash.length * 2);
            for (byte b : hash) {
                hex.append(Character.forDigit((b >>> 4) & 0xF, 16));
                hex.append(Character.forDigit(b & 0xF, 16));
            }
            return hex.toString();
        } catch (Exception ignored) {
            return null;
        }
    }

    private static void updateString(MessageDigest digest, String value) {
        digest.update(value.getBytes(StandardCharsets.UTF_8));
    }

    private static void touchLru(Path file) {
        try {
            long now = System.currentTimeMillis();
            long mtime = Files.getLastModifiedTime(file).toMillis();
            if (now - mtime >= TOUCH_INTERVAL_MILLIS) {
                Files.setLastModifiedTime(file, FileTime.fromMillis(now));
            }
        } catch (IOException ignored) {
        }
    }
}
