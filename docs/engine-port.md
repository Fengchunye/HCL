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
- app 已依赖 `:runtime`，并新增独立 `:game` 进程的 `GameActivity`：
  - 直接使用 HCM 现有实例目录作为游戏文件 `GameLayout`（因此无需迁移实例文件布局）；
  - JRE、bridge 和渲染器另存在应用内部共享目录 `files/engine` 中。Android 链接器禁止 Java 进程从 `/storage/emulated/0/Android/data/...` dlopen 原生库，因此运行时不能在实例外部目录里；
  - 启动时用 `GameInstaller` 补齐版本/客户端/依赖库/资源，用 `RuntimeInstaller` 下载 JRE、bridge 和渲染器；
  - Fabric 实例通过 Millida `MetaLoaderInstaller` 安装 profile（版本 ID 形如 `1.18.2-fabric-0.20.1`）和加载器依赖，再走同一条启动链路；Forge/NeoForge 尚未接入；
  - 用 `OfflineAuth` 构造离线 session，`LaunchSpecBuilder` 生成参数，在 `GameSurfaceView` 上调用 `GameRunner.start`；
  - 目前只允许原版（Vanilla）实例，且拒绝需要 SDL3 窗口层的版本；加载器实例暂时提示未接入；
  - 通过 `nativeLibraryDir` 判断应用实际加载的 ABI，仅允许 arm64-v8a 启动；Java 8 版本（一般为 1.16.5 及更早）会明确提示需要尚未接入的原生窗口层，当前只放行 Java 17+ 且非 SDL3 的版本；
  - 错误时显示原因；返回/结束后结束 `:game` 进程，避免重复创建 JVM；
  - 启动器的保活前台服务已通过 manifest 覆盖到 `:game` 进程（否则 Android 15 会因服务未及时确认前台而杀死启动器进程）。
- JDK 25 下 app 依赖 runtime 的 debug APK 已构建成功。

验证进展：

- 在带 ARM 原生转译（libndk_translation）的 x86_64 Android 15 模拟器上，把 debug APK 限制为仅 arm64 原生库后，应用以 arm64 进程运行；`GameActivity`、游戏文件安装、运行时组件下载、Surface 绑定与 `GameRunner` 启动链路均已执行，JVM 从内部存储加载成功，并实际调用了旧版游戏的主类；
- 该旧版实例随后暴露出自家窗口层/Java 8 的不兼容（Java 17 编译的 GLFW bridge、旧版原生窗口库依赖等），因此 alpha.8 起明确阻止 Java 8 版本启动，待移植 Millida 原生窗口层后再支持；
- alpha.7 的运行时存放在外置应用目录会导致链接器拒绝加载；本轮已迁移到内部共享目录并验证 JVM 可从那里加载。
- 对 Minecraft 1.18.2（Java 17）与 Fabric 0.20.1 继续验证：引擎成功下载游戏文件、写入 Fabric profile（`versions/1.18.2-fabric-0.20.1/`）与 Fabric 库，并加载了 JRE 21 的 `libjvm.so`。随后在 **ARM 转译环境**下，JVM 初始化原生 stub 时崩溃（`MacroAssembler::zero_dcache_blocks`，`guarantee(val < (1ULL << nbits))`），发生在 Java 主类执行之前；这属于本机 ARM-on-x86 转译的限制，需要在真实 arm64 设备上确认。

**Java 17+ 原版版本在 arm64 真机上的实际游戏启动仍待验证。**

构建验证环境：NDK `27.0.12077973`、CMake `3.22.1`、JDK 25、SDK platform 37。当前 Windows 工作区路径含中文时 CMake 会在 C++ 编译器检测阶段崩溃，因此引擎模块需在纯 ASCII 路径下构建；这是 Windows/CMake 的路径限制，不是源码问题。

## 下一步

1. 在 arm64 真机上验收原版离线启动并收集日志；修复真机上的渲染/JVM/窗口问题。
2. 添加游戏内触摸控制与按键布局。当前 `GameSurfaceView` 只有键盘、鼠标和手柄输入，手机触摸还不能控制游戏。
3. 支持 SDL3 窗口层（Minecraft 26.3+ 必需）并让新版实例可启动。
4. 接入 Fabric/Forge/NeoForge 启动与加载器安装（复用 `core` 的加载器和 `processors`）。
5. 把 runtime manifest 改为 HCM 自建或明确授权的组件源，保持 SHA-256 校验和上游声明。
6. Microsoft 正版登录（等待 Azure Client ID）。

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

- 当前 APK 已接通 Java 17+ 原版与 Fabric 启动链路，但尚未在 arm64 真机上验收；对外只能标注为实验功能。
- 运行时组件只有 arm64（JRE/渲染器）；本机通过 ARM 原生转译验证了 JVM 与主类加载，但仍需要 arm64 真机做图形/输入在内的最终验收。
- 运行时组件来自上游存储，正式发布前需要解决自建镜像、下载校验和许可证合规。
- 触摸控制、SDL3 版本、Java 8 旧版和加载器启动尚未接入；Java 8 需要移植 Millida 的原生窗口层（`PackRuntime` 一类的实现）。
- 在本工作区（非 ASCII 路径）构建引擎原生模块会触发 Windows/CMake 崩溃；需要 ASCII 路径构建或在 CI/真机环境验证。
