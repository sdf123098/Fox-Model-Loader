# 统一多加载器布局说明（方案 B′）

本仓库由原来的 `Fox-Model-Loader-Fa26.1.2` 与 `Fox-Model-Loader-Neo26.1.2` 两个独立仓库合并而来，
Fabric 与 NeoForge 共享同一份源码树、同一套 Gradle 构建与同一条产物流水线。

## 1. 目录结构

```text
.
├── settings.gradle          # include 'fabric' / 'neoforge' / 'caustica-compat'
├── build.gradle             # 根构建：声明两套工具链（apply false）+ Fabric 侧公共配置
├── gradle.properties        # 合并后的属性（含 mod_version / neo_version / fabric_*）
├── gradle/
│   ├── distribution.gradle      # dist=native|modrinth|curseforge
│   └── verify-native-abi.gradle # 只在根工程注册，避免两个子工程并发写同一个 manifest
├── common/
│   └── src/
│       ├── main/java            # 两端内容完全一致的类（唯一维护点）
│       ├── main/resources       # 两端一致的资源 + natives/ + native-manifest.json
│       ├── main/native/         # SIMD 原生源码（openysm.cpp）
│       ├── native/java          # native 发行变体共用源码
│       ├── curseforge/java      # CurseForge 变体共用源码
│       └── test/java            # 两端一致的单元测试
├── fabric/                  # Fabric 子工程（fabric-loom）
│   ├── build.gradle
│   └── src/{main,native,curseforge,test}/{java,resources}
└── neoforge/                # NeoForge 子工程（ModDevGradle）
    ├── build.gradle
    └── src/{main,native,curseforge,test}/{java,resources}
```

### 分类规则（源码放置的唯一依据）

| 情况 | 放置位置 |
| --- | --- |
| 两端内容逐字节一致（CRLF 归一化后 SHA-256 相同） | `common/src/main/java`（或对应的 `resources` / `test` / `native` / `curseforge`） |
| 两端同名但内容不同 | `fabric/src/...` 与 `neoforge/src/...` 各留一份 |
| 仅 Fabric 存在 | `fabric/src/...` |
| 仅 NeoForge 存在 | `neoforge/src/...` |

当前 26.1.2 的分类统计（见 `.merge-report.json`）：

| 维度 | 合计 | 共享 | 分歧 | 仅 Fabric | 仅 NeoForge |
| --- | ---: | ---: | ---: | ---: | ---: |
| 主源码 Java | 1274 | 992 | 176 | 85 | 21 |
| 测试 Java | 90 | 66 | 11 | 13 | 0 |
| native 变体 Java | 8 | 7 | 1 | 0 | 0 |
| curseforge 变体 Java | 5 | 4 | 1 | 0 | 0 |
| 资源文件 | 149 | 142 | 2 | 3 | 2 |

## 2. 构建与验证

```bash
# 原生（GitHub/Modrinth 同一份）发行版，两个加载器一起构建
./gradlew buildAll

# 单独构建某一个加载器
./gradlew :fabric:build
./gradlew :neoforge:build

# CurseForge 变体（无原生二进制）
./gradlew :fabric:build :neoforge:build -Pdist=curseforge

# 只跑测试
bash scripts/run_tests.sh all
```

产物：

- `fabric/build/libs/fox-model-loader-revival-<ver>-fa26.1.2.jar`
- `neoforge/build/libs/fox-model-loader-revival-<ver>-neo26.1.2.jar`
- CurseForge 变体分别追加 `-curseforge` 后缀。

## 3. 与合并前行为的差异（都属于修正）

1. **`common` 不再是 Gradle 子工程**：`settings.gradle` 只 include `fabric` 与 `neoforge`，
   共享源码通过 `srcDir` 挂到两个子工程，构建期不再有 `:common` 模块。
2. **`LoaderCommonSourceBoundaryTest` 恢复生效**：原 26.x 仓库里残留的 13 行
   `common/build.gradle` 会让该测试静默跳过；现已删除该文件，并对
   `net.neoforged.neoforge.common.ModConfigSpec` 单独放行——该类型在 Fabric 侧由
   `forge-config-api-port` 提供、在 NeoForge 侧原生提供，不是加载器专属 API。
3. **native manifest 单点维护**：`verify-native-abi.gradle` 只在根工程注册，
   `updateNativeManifest` 不会在 `--parallel` 下被两个子工程同时改写；
   两个子工程的 `processResources` 依赖根工程的 `verifyNativeAbi`。
4. **NeoForge 补齐内建动画资源**：此前 Neo 侧 `builtin/bbmodel/animations` 缺少
   `fp.arm.animation.json` 与 `CREDITS.md`，且 `main.animation.json` 停留在旧版本，
   导致 `fp_arm` 预设无法加载；现已与 Fabric 侧同步为同一份规范资源。
5. **测试与脚本路径适配**：架构契约测试改用仓库根相对路径解析；
   `scripts/tests/*.py` 通过 `FOX_LOADER=fabric|neoforge` 选择加载器分支。
6. **CI 改为单 checkout + 双加载器矩阵**，不再按分支名 gate。

## 4. 迁移矩阵

| 合并后目录 | 远端分支 | 原仓库 |
| --- | --- | --- |
| `Fox-Model-Loader-26.1.2` | `26.1.2` | `-Fa26.1.2` + `-Neo26.1.2` |
| `Fox-Model-Loader-26.2` | `main` | `-Fa26.2`(main) + `-Neo26.2` |
| `Fox-Model-Loader-26.1.2` | `26.1.2` | `-Fa26.1.2` + `-Neo26.1.2` |
| `Fox-Model-Loader-1.21.1` | `1.21.1` | `-Fa1.21.1` + `-Neo1.21.1` |

原 8 个分支保留在远端作为历史备份。
