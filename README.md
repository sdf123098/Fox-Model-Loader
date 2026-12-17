# Fox Model Loader: Revival

<img src="common/src/main/resources/foxmodelloader.png" alt="Fox Model Loader: Revival" width="160">

Fox Model Loader: Revival follows the Sparkle Morpher **1.2.9** lineage. Its Mod ID and resource namespace are `foxmodelloader`. It retains the traditional Minecraft server synchronization architecture; multiplayer model sharing requires the mod on both server and clients. Individual model IDs and the `.ysm` / `.mxc` formats are preserved.

Official Chinese name: **绯绯狐的模型加载器：复兴**.  
Current release: **2.2.0** — unified multi-loader architecture powered by **SPM Core 1.4.0**, **zero external third-party library dependencies**, **Blaze3D GPU skinning (`26.x`)**, and full coverage from **Minecraft 1.20.1 to 26.4** (`Fabric`, `Forge`, and `NeoForge`).

> **English** | [中文](README_zh.md) | [日本語](README_ja.md) | [한국어](README_ko.md)

**QQ:** 1104823534 | **Discord:** [Join Discord](https://discord.gg/3KqK7USF39) | **Patreon:** [cw/Soid211](https://www.patreon.com/cw/Soid211) | **Afdian:** [Micaftic](https://afdian.com/a/Micaftic)

A comprehensive Minecraft custom model loader that lets players mount custom models, animations, and sound effects onto players (and select entities, vehicles, and projectiles) — say goodbye to the default blocky character.

---

## What's New in 2.2.0 (December 2026)

### Platform Coverage & Zero Third-Party Dependencies
- **Minecraft 1.20.1 Port (`Fabric 1.20.1` + `MinecraftForge 47.3.0`)**: Added full Java 17 port of Fox Model Loader: Revival 2.2.0 with Forge `Capability` sync, `SimpleChannel` networking, and HUD preview lighting normal fixes.
- **Minecraft 26.4 Adaptation**: Full compatibility for Minecraft 26.4 (`Fabric` & `NeoForge`), including server command suggestion serialization fixes, PIP preview centering, native desktop file picker fallback, and GPU buffer cleanup before shutdown.
- **Zero External Library Mods**: Completely removed external **Architectury API** and **Forge Config API Port** dependencies across all six Minecraft versions via internal platform shims and built-in NightConfig TOML config (`YsmTomlConfigSpec`). Fabric variants now only require **Fabric API** (`Cardinal Components` is bundled); Forge and NeoForge require no extra library mods.
- **Mutual Exclusion**: Declared bidirectional incompatibility between `foxmodelloader` and `sparkle_morpher` within the same game instance (`breaks` / `incompatible`). Separate game directories with independent mod folders remain isolated.

### SPM Core 1.4.0 & Format Support
- **Embedded `spm-core 1.4.0` (17 modules)**: Verified by SHA-256 build manifest and isolated under `com.micaftic.morpher.spmcore`.
- **YSM 3.0 `.mxc` Support**: Full container reading, directory scanning, import, caching, server distribution, and browser filtering for `.mxc` packs alongside `.ysm` (including crypto-v3 routing), folder packs, `.bbmodel`, Figura `.zip`, Bedrock (`.geo.json`), glTF/GLB, and `.v3d`.
- **Blaze3D Texel GPU Skinning (`26.1.2 – 26.4`)**: Unified 26.x rendering paths on Blaze3D multi-page `TEXEL_BUFFER` GPU skinning (exceeding single-page bone limits without CPU fallback) and retired the legacy raw GL model path on 26.4.

### Local Model Performance & Preview Fixes
- **Isolated Card Previews**: Fixed offscreen `PictureInPictureRenderer` texture overwrites that caused cards of identical size in the model browser to render another model's figure (`CardPreviewTexturePool` multi-slot pool on 26.4; `GuiEntityPreviewCache` on 26.1.2–26.3), with per-frame refresh budget (`3 ms`) and read-only passive lookup (`residentAssemblyOrNull`).
- **Priority Selection Loading**: Replaced FIFO queue with `PriorityBlockingQueue` (`CRITICAL_SELECTED` for clicked/equipped models > 250 ms hover-gated `INTERACTIVE_HOVER` > `VISIBLE_PAGE_WARMUP` > `BACKGROUND_PRELOAD`), plus single-flight request leases, exponential reload backoff, and scan revision guards.
- **Two-Stage Preloading & Encrypted Local Disk Cache**: Startup scans switch the catalog atomically, prioritize selected/equipped models first, prewarm remaining entries in the background, and persist compiled local model binaries into an encrypted LRU-bounded disk cache under `cache/local/` (2 GiB / 512 files cap, SHA-256 content-addressed invalidation).

### UI & Builtin Model Polish
- **Builtin Default Model**: Updated builtin `default` pack to **Feiying (`绯英`)** with restored `:lance` spear animation bridges and `im.animation.json` preset compatibility while preserving the selectable default entry.
- **Fox UI Refinements**: Added `SHOW_NATIVE_MODEL_CARD` setting ("Show Native Model Card"), `object-fit: cover` card art framing without lazy-load layout jitter, opaque secondary overlay pages (`IMPORT` / `CATEGORIES`), single-column rounded classic list, detail header ellipsis scaling fix, and unified `/fmlr` + `/ysm` commands.
- **Rendering & Equipment Fixes**: Fixed `BladeLocator` anchor misdetection hiding held swords, fixed held-item `outlineColor` tinting on `26.3+`, and added first-person static arm fallback (`renderStaticArm`) while animations finish loading.

---

## Release Policy

The project follows a **quarterly LTS-style release cycle**: one planned feature release each quarter, with targeted maintenance updates for critical bugs, compatibility issues, or security fixes.

See [Releases](https://github.com/sdf123098/Fox-Model-Loader/releases) for published versions, release notes, and SHA-256 checksums.

## Project History

Fox Model Loader originally evolved into Sparkle Morpher. Development paths diverged after Sparkle Morpher **1.2.9**. Beginning with **2.0**, Fox Model Loader resumed maintenance under the **Revival** identity, continuing the traditional Minecraft server synchronization architecture.

## Supported Targets

Current **2.2.0** builds cover **6 Minecraft versions × 2 loaders (12 platform targets)** in both **native** (bundled 6-platform SIMD natives) and **CurseForge** (pure-Java fallback without natives) distributions:

| Minecraft | Fabric | Forge / NeoForge | Java |
| --- | --- | --- | --- |
| 1.20.1 | Fabric 1.20.1 | MinecraftForge 47.3.0 | 17 |
| 1.21.1 | Fabric 1.21.1 | NeoForge 21.1.x | 21 |
| 26.1.2 | Fabric 26.1.2 | NeoForge 26.1.x | 25 |
| 26.2 | Fabric 26.2 | NeoForge 26.2 | 25 |
| 26.3 | Fabric 26.3 | NeoForge 26.3 | 25 |
| 26.4 | Fabric 26.4 | NeoForge 26.4 | 25 |

- **Modrinth / GitHub (`*.jar`)**: Standard native distribution bundling the 6 rebuilt native SIMD libraries (`windows-x64`, `linux-x64`, `linux-arm64`, `macos-x64`, `macos-arm64`, `android-arm64`).
- **CurseForge (`*-curseforge.jar`)**: Pure-Java distribution excluding native binaries to satisfy CurseForge packaging rules.

## Features

### Model Format Support
- **`.ysm` & `.mxc` containers** — Native `.ysm` archives/folders (OpenYSM / YSMParser) and YSM 3.0 `.mxc` containers powered by `spm-core 1.4.0`.
- **`.bbmodel` / Figura `.zip` / Bedrock / glTF / `.v3d`** — Intelligent archive sniffing (`ZipModelSniffer`), mesh triangulation, UV normalization, base64/external PNG texture resolution, and unified runtime projection.

### Animation, Controllers & Sound
- **Animation Carousel (`Z`)**, state-machine **Animation Controllers** (`loop`, `once`, `hold`), **Molang Expressions**, and first-person static arm fallback.
- **Opus Model Sounds** decoded through the bundled Java Concentus decoder.
- **Commands**: Both `/fmlr` and `/ysm` root commands are registered.

### Multi-Model Management & Server Sync
- Prioritized local model loading, background warmup, encrypted local disk cache (`cache/local/`), directory auto-scanning, URL downloads, favorites, and grouping.
- **Server-based Multiplayer Synchronization**: Servers distribute manifests and models to clients, enforce `config/foxmodelloader/blacklist.txt`, and configure global bandwidth throttling in `config/foxmodelloader-server.toml`:

```toml
[server_scheduler]
EnableGlobalBandwidthLimit = false
BandwidthLimit = 5
```

### Mod Compatibility

Compatibility varies by Minecraft version, loader, and external mod version. Summary of included integration bridges (see [MOD_ID_COMPATIBILITY.md](MOD_ID_COMPATIBILITY.md)):

| Mod | Notes |
| --- | --- |
| Carpet / fake players | Class-based fake-player detection and server-authoritative model selection. |
| Sodium | Standard Minecraft rendering paths without Sodium-specific mixins. |
| Iris / Oculus | Optional shader-pack & shadow-pass detection via reflective bridge on Fabric 26.x. |
| ParCool / CarryOn / Simple Voice Chat / TaCZ / Touhou Little Maid | Version- and loader-specific optional adapters (availability depends on upstream MC version). |

## Architecture & Dependencies

- **`common`** — Shared model formats, domain lifecycle, priority scheduler, encrypted disk cache, UI (`FoxModelGrid` / `ModernPlayerModelScreen`), animation controllers, audio, Molang, and `spm-core 1.4.0` adaptation (`com.micaftic.morpher.spmcore`).
- **`fabric`** / **`neoforge`** / **`forge`** — Platform entrypoints, networking (`YSMChannel`), entity state attachments (`Cardinal Components` bundled on Fabric; `AttachmentType` on NeoForge; `Capability` on Forge 1.20.1), and rendering hooks.
- **Dependencies**:
  - **Fabric**: `Fabric Loader`, `Fabric API`, Java 17/21/25. Zero third-party library mods required.
  - **Forge (1.20.1) / NeoForge (1.21.1+)**: Matching loader only; no extra library mods required.

## Building

Java 17 is required for `1.20.1`, Java 21 for `1.21.1`, and Java 25 for `26.x`. Run `./gradlew buildAll` for standard native JARs or `./gradlew :fabric:build :neoforge:build -Pdist=curseforge` (use `:forge:build` on `1.20.1`) for pure-Java distributions. To rebuild all six native libraries: `python scripts/rebuild-natives.py --zig <zig.exe> --ndk <Android NDK root>` (see [NATIVE_SOURCES.md](NATIVE_SOURCES.md)).

From the workspace root, build and verify all 6 repositories at once:

```powershell
python scripts/build_all.py
python scripts/verify_core_rollout.py full --build
```

## Credits & License

- Built upon [OpenYSM](https://github.com/OpenYSM) (MIT License).
- Uses [OpenYSMDev/YSMParser](https://github.com/OpenYSMDev/YSMParser) (MIT) and bundled `spm-core 1.4.0`.
- Default model library: [sdf123098/YSM-Model](https://github.com/sdf123098/YSM-Model).
- Blockbench format by [JannisX11/Blockbench](https://github.com/JannisX11/blockbench).

**License:** MIT
