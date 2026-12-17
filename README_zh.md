# 绯绯狐的模型加载器：复兴（Fox Model Loader: Revival）

<img src="common/src/main/resources/foxmodelloader.png" alt="绯绯狐的模型加载器：复兴" width="160">

绯绯狐的模型加载器：复兴（Fox Model Loader: Revival）沿袭 Sparkle Morpher **1.2.9** 路线。模组 ID 与资源命名空间为 `foxmodelloader`，保留传统 Minecraft 服务端同步架构；联机共享模型需要服务端与客户端均安装本模组。各模型自身 ID 与 `.ysm` / `.mxc` 格式保持兼容。

当前版本：**2.2.0** —— 全面整合 **SPM Core 1.4.0**、实现全版本**零三方前置**、`26.x` 统一 **Blaze3D GPU 蒙皮**，并完整覆盖 **Minecraft 1.20.1 – 26.4**（`Fabric` / `Forge` / `NeoForge`）。

> [English](README.md) | **中文** | [日本語](README_ja.md) | [한국어](README_ko.md)

**QQ 群:** 1104823534 | **Discord:** [点此加入](https://discord.gg/3KqK7USF39) | **Patreon:** [cw/Soid211](https://www.patreon.com/cw/Soid211) | **爱发电:** [Micaftic](https://afdian.com/a/Micaftic)

Minecraft 综合自定义模型加载器，支持为玩家及部分实体、载具、投射物挂载自定义 3D 模型、动画控制器与音效，告别千篇一律的原版方块角色。

---

## 2.2.0 版本更新亮点（2026 年 12 月整合总览）

### 跨版本扩展与全版本零三方前置
- **新增 Minecraft 1.20.1 移植版（Fabric 1.20.1 + Forge 47.3.0）**：完整支持 Java 17 工具链、Forge 原生 `Capability` 与 `SimpleChannel` 网络同步，修复 Forge `pack.mcmeta`、重锤标签与 HUD 预览模型法线光照偏暗问题。
- **适配 Minecraft 26.4**：完成 26.4 双端迁移，修复命令树序列化导致进存档卡住、`/fmlr` 与 `/ysm` 命令补全及 PIP 预览居中等问题，并加入原生桌面文件选择器回退与退出前 GPU 资源释放。
- **全系列零三方前置依赖**：彻底剥离外部 **Architectury API** 与 **Forge Config API Port**，改用内置轻量化 `core.architectury` 垫片与基于 NightConfig TOML 的 `YsmTomlConfigSpec`（完整兼容既有配置文件）。Fabric 端仅需标准 **Fabric API**（Cardinal Components 已内置）；Forge / NeoForge 端**无需任何前置库模组**。
- **与 Sparkle Morpher 互斥声明**：在 `fabric.mod.json`、`neoforge.mods.toml` 与 `mods.toml` 中声明 `foxmodelloader` 与 `sparkle_morpher` 同实例双向互斥，防止误共装冲突（独立游戏目录实例互不干扰）。

### SPM Core 1.4.0 内核整合与 YSM 3.0（`.mxc`）
- **内嵌 `spm-core 1.4.0`（17 模块）**：通过固定 SHA-256 清单校验，并隔离于 `com.micaftic.morpher.spmcore` 边界包下。
- **支持 YSM 3.0 `.mxc` 容器与全格式统一路由**：支持 `.mxc` 扫描、导入、缓存、联机分发与列表筛选，统一覆盖 `.ysm`（含 crypto-v3 原生路由与空材质防护）、目录包、`.bbmodel`、Figura `.zip`、Bedrock 几何（`.geo.json`）、glTF/GLB 与 `.v3d`。
- **`26.1.2 – 26.4` 全线迁移至 Blaze3D Texel GPU 蒙皮**：使用官方 `TEXEL_BUFFER` 多页 GPU 蒙皮渲染路径（高骨数模型不回落 CPU），在 26.4 彻底退役旧版 Raw GL 模型绘制路径。

### 本地模型加载性能飞跃与卡片预览串模修复
- **修复模型库卡片预览串模**：解决原生 `PictureInPictureRenderer` 在同尺寸卡片间复用并覆盖离屏纹理导致的"卡片背景对但 3D 模型错位成另一张卡"问题（`26.4` 启用独立 `CardPreviewTexturePool` 多槽位；`26.1.2–26.3` 通过 `GuiEntityPreviewCache` 实现按卡纹理隔离与单帧 3ms 刷新预算），并将面板被动渲染改为纯只读 `residentAssemblyOrNull`。
- **模型优先选择加载**：由 FIFO 改为 `PriorityBlockingQueue` 优先级调度（点击选中/已装备模型 `CRITICAL_SELECTED` > 250ms 悬停门控 `INTERACTIVE_HOVER` > 当前页预热 `VISIBLE_PAGE_WARMUP` > 后台预加载 `BACKGROUND_PRELOAD`），配合单飞租约去重、失败指数退避与扫描代际校验。
- **模型提前加载与加密硬盘缓存**：本地重载改为"先切换目录并恢复选择 → 优先加载已选/身上模型 → 后台分级预加载与磁盘预暖"；解析后的模型会写入 `cache/local/` 加密有界硬盘缓存（SHA-256 内容寻址，2 GiB / 512 文件 LRU 上限）。

### 界面打磨与内置默认模型替换
- **内置默认模型更换为「绯英」**：整体替换内置 `default` 包，保留可选默认条目，并补回 `:lance` 长矛动作桥接动画与 `im.animation.json` 预设兼容。
- **Fox UI 细节收口**：模型卡片采用 `object-fit: cover` 贴合与 `CARD_ART` 记忆防跳变；新增 **「显示原生动画卡片」**（`SHOW_NATIVE_MODEL_CARD`）开关；修复二级页（导入/分类）网格透出重影、设置页双箭头、经典列表圆角与详情栏长名字溢出，并同时注册 `/fmlr` 与 `/ysm` 命令。
- **第一人称与武器渲染修复**：修复 `BladeLocator` 挂点被误判导致所有剑隐藏的问题、`26.3+` 手持物描边染色 bug，并新增第一人称手臂静态姿态兜底渲染（`renderStaticArm`）。

---

## 发布政策与项目历史

- **季度 LTS 风格节奏**：每个季度规划一次功能更新，并在必要时发布维护版本以修复关键漏洞或兼容性问题。
- **项目历史**：Fox Model Loader 曾演进为 Sparkle Morpher，并在 **1.2.9** 后分叉发展；**2.0（Revival）** 起恢复独立维护并坚持传统的 Minecraft 服务端同步路线。历代发布与更新日志见 [Releases](https://github.com/sdf123098/Fox-Model-Loader/releases)。

## 支持版本与下载矩阵

**2.2.0** 目前同时支持 **6 个 Minecraft 版本 × 2 种加载器（共 12 个平台目标）**，每个目标均提供含原生库的标准包与纯 Java 的 CurseForge 包：

| Minecraft 版本 | Fabric | Forge / NeoForge | Java 要求 |
| --- | --- | --- | --- |
| 1.20.1 | Fabric 1.20.1 | MinecraftForge 47.3.0 | Java 17 |
| 1.21.1 | Fabric 1.21.1 | NeoForge 21.1.x | Java 21 |
| 26.1.2 | Fabric 26.1.2 | NeoForge 26.1.x | Java 25 |
| 26.2 | Fabric 26.2 | NeoForge 26.2 | Java 25 |
| 26.3 | Fabric 26.3 | NeoForge 26.3 | Java 25 |
| 26.4 | Fabric 26.4 | NeoForge 26.4 | Java 25 |

- **标准版（`*.jar`）**：GitHub / Modrinth 默认推荐分发，内含重新构建的 6 平台 SIMD 原生库（Windows x64、Linux x64/arm64、macOS x64/arm64、Android arm64）。
- **CurseForge 版（`*-curseforge.jar`）**：不含原生二进制文件的纯 Java 回退包。

## 核心功能与联动

- **全格式导入**：`.ysm` / `.mxc`（YSM 3.0）/ `.ysm` 文件夹 / `.bbmodel`（Blockbench 5 "free"、三角化、内嵌贴图）/ Figura `.zip` / Bedrock 几何 / glTF / `.v3d`。
- **动画与音效**：状态机控制器（`loop` / `once` / `hold`）、动画转盘（默认 `Z` 键）、Molang 表达式、内置 Concentus Opus 语音解码。
- **服务端联机与限速**：黑名单（`config/foxmodelloader/blacklist.txt`）、清单下发与上传同步，可在 `config/foxmodelloader-server.toml` 中设置全局带宽上限（`EnableGlobalBandwidthLimit` / `BandwidthLimit`）。
- **第三方模组适配**：Carpet / 假人识别、Sodium、Iris / Oculus 光影检测，以及各版本对应的 ParCool / TaCZ / Touhou Little Maid 等可选兼容桥（详见 [MOD_ID_COMPATIBILITY.md](MOD_ID_COMPATIBILITY.md)）。

## 依赖要求

- **Fabric**：仅需 `Fabric Loader` + `Fabric API` + 对应版本 Java，**无需安装 Architectury API 或 Forge Config API Port**（Cardinal Components 已通过 Jar-in-Jar 内置）。
- **Forge (1.20.1) / NeoForge (1.21.1+)**：仅需对应加载器本身，开箱即用。

## 源码构建

- 单版本构建：`1.20.1` 使用 Java 17，`1.21.1` 使用 Java 21，`26.x` 使用 Java 25，在对应版本目录执行 `./gradlew buildAll`（标准包）或 `./gradlew :fabric:build :neoforge:build -Pdist=curseforge`（1.20.1 为 `:forge:build`）。
- 原生库构建说明见 [NATIVE_SOURCES.md](NATIVE_SOURCES.md)；工作区全量构建与核验：`python scripts/build_all.py` 与 `python scripts/verify_core_rollout.py full --build`。

## 致谢与许可

- 基于 [OpenYSM](https://github.com/OpenYSM)（MIT 许可证）开发，集成了 [OpenYSMDev/YSMParser](https://github.com/OpenYSMDev/YSMParser)（MIT）与 `spm-core 1.4.0`。
- 默认模型来源：[sdf123098/YSM-Model](https://github.com/sdf123098/YSM-Model)。
- Blockbench 格式由 [JannisX11/Blockbench](https://github.com/JannisX11/blockbench) 开发。

**许可证：** MIT
