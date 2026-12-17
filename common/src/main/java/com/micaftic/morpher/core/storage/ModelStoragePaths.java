package com.micaftic.morpher.core.storage;

import java.nio.file.Path;

/**
 * R3.1 模型存储路径集中点（从 ServerModelManager 搬出）。
 *
 * 磁盘布局（相对 mod 配置目录）：
 * <pre>
 *   foxmodelloader/
 *     built/   模型站内置模型（只读副本）
 *     custom/  用户导入模型（.ysm/.zip/.bbmodel）
 *     auth/    授权（付费）模型
 *     export/  导出目录
 *     cache/
 *       server_index         服务器模型索引文件
 *       server/              服务器模型缓存
 *       client/              客户端模型缓存
 *       .bbmodel_import_cache_identity   bbmodel 导入缓存标识
 * </pre>
 *
 * 平台差异：Fabric/26.x 用 Platform.getConfigFolder()，NeoForge 1.21.1 用 FMLPaths.CONFIGDIR——
 * 因此本类不静态引用任何平台类，由各分支的生产入口在 mod 初始化时调用 {@link #init(Path)} 注入根目录；
 * 未初始化即访问会抛 {@link IllegalStateException}（初始化顺序违规）。
 * 测试可注入临时根目录（{@link #withRoot(Path)}）。
 */
public final class ModelStoragePaths {

    /** 生产根目录（mod 初始化时经 {@link #init} 注入）。 */
    private static volatile Path root;

    /** 测试专用覆盖（优先于 root；null 表示未覆盖）。 */
    private static volatile Path testRootOverride;

    private ModelStoragePaths() {
    }

    /** 生产初始化：注入配置根目录（config 目录下的 foxmodelloader 文件夹）。 */
    public static void init(Path rootFolder) {
        root = rootFolder;
        if (rootFolder != null) {
            com.micaftic.morpher.core.model.ModelFormatRouter.registerCorePort(
                    com.micaftic.morpher.spmcore.SpmCoreHostRuntime.importPort());
            checkCoreCompiledCacheVersionAndReset();
        }
    }

    /** 根目录（config/foxmodelloader）。测试可用 {@link #withRoot(Path)} 覆盖。 */
    public static Path folder() {
        Path override = testRootOverride;
        if (override != null) {
            return override;
        }
        Path r = root;
        if (r == null) {
            throw new IllegalStateException("ModelStoragePaths not initialized — call init() in mod entrypoint");
        }
        return r;
    }

    // ---- 模型仓库 ----
    public static Path built() {
        return folder().resolve("built");
    }

    public static Path custom() {
        return folder().resolve("custom");
    }

    public static Path auth() {
        return folder().resolve("auth");
    }

    public static Path export() {
        return folder().resolve("export");
    }

    // ---- 缓存 ----
    public static Path cache() {
        return folder().resolve("cache");
    }

    public static Path cacheServerIndexFile() {
        return cache().resolve("server_index");
    }

    public static Path cacheServer() {
        return cache().resolve("server");
    }

    public static Path cacheClient() {
        return cache().resolve("client");
    }

    public static Path cacheLocal() {
        return cache().resolve("local");
    }

    public static Path cacheLocalKeyFile() {
        return cache().resolve("local_index");
    }

    public static Path cacheBbmodelImportIdentityFile() {
        return cache().resolve(".bbmodel_import_cache_identity");
    }

    /** Core 1.4+ compiled artifact cache directory, kept distinct from legacy server/client sync caches. */
    public static Path cacheCoreCompiled() {
        return cache().resolve("core_compiled");
    }

    public static Path cacheCoreIdentityFile() {
        return cache().resolve(".core_compiled_cache_identity");
    }

    /** 缓存版本标记文件（mod 版本变化时据此清空缓存重建）。 */
    public static Path cacheVersionFile() {
        return cache().resolve("version.txt");
    }

    /**
     * 版本升级时清空并重建缓存：缓存文件按 modVersion 派生的 identity 加密/校验，
     * 升级后旧缓存验证失败路径可能产生模糊异常（如第一人称手部回退原版）。
     * 以缓存身份标记为唯一标准：标记变化即整体清空重建（哈希校验仍保留为内容校验）。
     */
    public static void checkCacheVersionAndReset() {
        Path cacheRoot = cache();
        Path versionFile = cacheVersionFile();
        try {
            String expected = com.micaftic.morpher.core.security.YsmCrypt.getModelCacheIdentity();
            boolean mismatch = !java.nio.file.Files.exists(versionFile)
                    || !expected.equals(java.nio.file.Files.readString(versionFile));
            if (!mismatch) {
                return;
            }
            if (java.nio.file.Files.exists(cacheRoot)) {
                try (java.util.stream.Stream<Path> walk = java.nio.file.Files.walk(cacheRoot)) {
                    walk.sorted(java.util.Comparator.reverseOrder()).forEach(p -> {
                        try {
                            java.nio.file.Files.deleteIfExists(p);
                        } catch (java.io.IOException ignored) {
                        }
                    });
                }
            }
            java.nio.file.Files.createDirectories(cacheRoot);
            java.nio.file.Files.writeString(versionFile, expected, java.nio.charset.StandardCharsets.UTF_8);
            com.micaftic.morpher.YesSteveModel.LOGGER.info("[SM] Cache reset on mod version change: {}", expected);
        } catch (java.io.IOException e) {
            com.micaftic.morpher.YesSteveModel.LOGGER.warn("[SM] Failed to reset cache on version change", e);
        }
    }

    /** Invalidates only the Core compiled cache when Core/adapter versions change, keeping wire caches intact. */
    public static void checkCoreCompiledCacheVersionAndReset() {
        Path compiledDir = cacheCoreCompiled();
        Path identityFile = cacheCoreIdentityFile();
        try {
            String expected = com.micaftic.morpher.core.model.CompiledModelCacheKey.cacheNamespace();
            boolean mismatch = !java.nio.file.Files.exists(identityFile)
                    || !expected.equals(java.nio.file.Files.readString(identityFile, java.nio.charset.StandardCharsets.UTF_8));
            if (!mismatch) {
                return;
            }
            if (java.nio.file.Files.exists(compiledDir)) {
                try (java.util.stream.Stream<Path> walk = java.nio.file.Files.walk(compiledDir)) {
                    walk.sorted(java.util.Comparator.reverseOrder()).forEach(p -> {
                        try {
                            java.nio.file.Files.deleteIfExists(p);
                        } catch (java.io.IOException ignored) {
                        }
                    });
                }
            }
            java.nio.file.Files.createDirectories(compiledDir);
            java.nio.file.Files.writeString(identityFile, expected, java.nio.charset.StandardCharsets.UTF_8);
        } catch (java.io.IOException e) {
            com.micaftic.morpher.YesSteveModel.LOGGER.warn("[SM] Failed to reset Core compiled cache on version change", e);
        }
    }

    // ---- classpath 内置模型资源 ----
    public static String builtinResourceRoot() {
        return "/assets/" + com.micaftic.morpher.YesSteveModel.MOD_ID + "/builtin/";
    }

    public static String builtinResourceIndex() {
        return builtinResourceRoot() + "index.txt";
    }

    /** 测试专用：把根目录覆盖为临时目录（传 null 恢复默认）。 */
    public static void withRoot(Path rootDir) {
        testRootOverride = rootDir;
    }
}
