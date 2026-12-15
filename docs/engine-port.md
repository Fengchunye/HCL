# 启动引擎移植方案（当前采用 Millida core/runtime）

目标：保留 HCM 当前的自有界面（首页实例、账号、下载、设置），在此基础上接入真正能启动 Minecraft Java 版的开源引擎。许可证已切换为 GPL-3.0-only。

## 当前采用的引擎

仓库：<https://github.com/millida/launcher-mobile>（GPL-3.0-only）

选择原因：它没有把启动逻辑耦合在 Compose 界面里，而是拆成了适合复用的模块：

- `core/`：纯 Kotlin/JVM 逻辑，负责版本解析、文件/资源安装、账户（含离线账户）、启动参数、运行时清单与校验。
- `runtime/`：Android Library + C/C++，负责 JVM 原生宿主、EGL/GL 桥接、输入队列、保持运行的前台服务；提供 `GameRunner`、`GameSurfaceView` 等入口。
- `bridge/`、`processors/`：LWJGL/GLFW 桥接 jar、Forge/NeoForge 安装处理器驱动。
- `app/`：上游自己的 Compose 界面，本项目不使用；HCM 保留自己的三个页面。

上游的 Java 运行时、渲染器和桥接组件不随源码提交，而是通过 runtime manifest 下载并按 SHA-256 校验。当前上游清单地址为 `https://launcher-storage.millida.net/mobile/runtime/manifest.json`；在 HCM 正式发布前必须改为 HCM 自建的运行时清单/文件源（或明确评估后保留上游地址），并保留上游的 THIRD-PARTY 与 runtime_sources.json 声明。

## 已完成

- 引入 `engine/core` 与 `engine/runtime` 两个 Gradle 模块（`:core`、`:runtime`）。
- `:core` 以 Kotlin 2.4.21 编译通过。
- `:runtime` 的 Kotlin 与 NDK C++（arm64-v8a）编译通过，生成 AAR。
- 保留上游许可证、THIRD-PARTY、TRADEMARK 和 runtime_sources.json 到 `docs/upstream/millida/`，并更新 `NOTICE`。

构建验证环境：NDK `27.0.12077973`、CMake `3.22.1`、JDK 25、SDK platform 37。当前 Windows 工作区路径含中文时 CMake 会在 C++ 编译器检测阶段崩溃，因此引擎模块需在纯 ASCII 路径下构建；这是 Windows/CMake 的路径限制，不是源码问题。

## 下一步

1. 在 HCM 中接入引擎：让 app 依赖 `:runtime`，增加启动页/游戏画面宿主与必要的前台服务，并处理现有场景（离线账号、实例目录、资源目录）。
2. 处理目录模型差异：当前 HCM 实例目录里包含 `versions/libraries/assets`，Millida 使用统一的 `GameLayout`（含 `profiles`）。需要决定是迁移到共享游戏根目录，还是先让单个实例目录作为独立 `GameLayout`；同时处理运行时组件（JRE/渲染器）的共享。
3. 运行时组件下载与镜像：把 runtime manifest 改为 HCM 可控制且可校验的来源，下载 JRE、bridge、renderer 等组件；需要真实 arm64 设备验收（当前 x86_64 模拟器无法运行 arm64 runtime pack）。
4. 离线启动（原版）跑通后，再接 Fabric/Forge/NeoForge 安装（复用 `core` 的加载器与 `processors`）、游戏画面/输入，以及 Microsoft 登录。

## 此前评估过的候选（仅供参考）

### mc-launcher-core

仓库：<https://github.com/wenjinglabs/mc-launcher-core>（GPL-3.0，从 ZalithLauncher2 2.7.2 抽取）

- 2026-10 的最新提交仍处于 M0/M1；`io.launchcore.core.LaunchCore.create()` 会直接抛出 `NotImplementedError`。
- 没有可用的 Maven/JitPack 发布；不能作为依赖直接使用。

### ZalithLauncher2

仓库：<https://github.com/ZalithLauncher/ZalithLauncher2>（GPL-3.0）

- 真正可用的实现仍在 app 模块中，依赖 `ZLApplication`、UI、桥接层和渲染组件；抽取它相当于拆整个应用。
- 资源规模大（assets 与 jniLibs 均超过 180 MB），需要按需下载。
- 结论：不直接从 Zalith 抽取；Millida 的 runtime 包也包含来自该生态的运行时组件，按其 THIRD-PARTY 声明保留归属。

### PojavLauncher

仓库：<https://github.com/PojavLauncherTeam/PojavLauncher>（LGPL-3.0，已归档）

- 提供了 Android 上的 JVM/LWJGL/渲染与原生桥接方案，是 ZalithLauncher2 引擎血统的来源。

### Pojlib

仓库：<https://github.com/QuestCraftPlusPlus/Pojlib>（LGPL-3.0，默认分支 `QuestCraft-6.0.0`）

- 面向 QuestCraft（Meta Quest VR）的 Android 启动器库，Java + JNI，约 48 个 Java 文件。
- 宿主 Activity 直接嵌入 Unity（`UnityPlayerActivity`、`UnityPlayer`），渲染环境固定为 `POJLIB_RENDERER=LightThinWrapper`，还依赖 QuestCraft 的 Unity 场景与渲染器；无法直接嵌入普通 Android Compose 应用。

## 当前风险

- 引擎模块已编译，但尚未接入 HCM 应用；当前 APK 仍不能启动游戏，不能对用户宣称“可启动”。
- 运行时组件只有 arm64（JRE/渲染器），当前 x86_64 模拟器不能做真实启动验收；需要 arm64 真机。
- 运行时组件来自上游存储，正式发布前需要解决自建镜像、下载校验和许可证合规。
- 现有 HCM 实例目录模型与 Millida `GameLayout` 有差异，接入时需要明确迁移或共存策略。
- 在本工作区（非 ASCII 路径）构建引擎原生模块会触发 Windows/CMake 崩溃；需要 ASCII 路径构建或在 CI/真机环境验证。
