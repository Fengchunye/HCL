# 启动引擎移植方案（调研与分阶段计划）

目标：保留 HCM 当前的自有界面（首页实例、账号、下载、设置），在此基础上接入真正能启动 Minecraft Java 版的开源引擎。许可证已切换为 GPL-3.0-only。

## 现状核查（2026-12）

### mc-launcher-core

仓库：<https://github.com/wenjinglabs/mc-launcher-core>（GPL-3.0，从 ZalithLauncher2 2.7.2 抽取）

- 2026-10 的最新提交仍处于 M0/M1；`io.launchcore.core.LaunchCore.create()` 会直接抛出 `NotImplementedError`，说明实现层尚未接上。
- 核心 API（`Installer` / `Auth` / `RuntimePacks` / `LaunchConfig`）只有接口草案；安装包尚未发布到 JitPack/Maven Central。
- 结论：**暂不能作为依赖直接使用**，但接口设计和包边界可以作为后续接入的参考。

### ZalithLauncher2

仓库：<https://github.com/ZalithLauncher/ZalithLauncher2>（GPL-3.0）

- 当前真正可用的实现仍在 app 模块中：`game/launch`（GameLauncher、JvmLauncher、Launcher 等）依赖 `ZLApplication`、桥接层、渲染与运行时组件。
- 资源规模：`src/main/assets` 约 182 MB（JRE 8/17/21/25、组件等）、`src/main/jniLibs` 约 218 MB；需要打包或改成按需下载。
- 启动链路还需要 `game/version`、`game/download`、`game/account`、`components/jre`、`bridge`、JNI 原生库以及若干 Gradle 依赖。
- 结论：可行路线是从 ZalithLauncher2 的 app 模块逐步抽取引擎到 HCM，或自行实现 `LaunchCore` 的适配层；不可能在单轮里完成。

### PojavLauncher

仓库：<https://github.com/PojavLauncherTeam/PojavLauncher>（LGPL-3.0）

- ZalithLauncher2 的引擎血统来源，提供了 Android 上的 JVM/LWJGL/渲染与原生桥接方案。
- 后续抽取引擎时需要保留其版权与许可证声明。

### Pojlib

仓库：<https://github.com/QuestCraftPlusPlus/Pojlib>（LGPL-3.0，默认分支 `QuestCraft-6.0.0`）

- 是面向 QuestCraft（Meta Quest VR）的 Android 启动器库，Java + JNI，约 48 个 Java 文件，minSdk 29、arm64-v8a。
- 宿主 Activity 直接继承/嵌入 Unity（`UnityPlayerActivity`、`UnityPlayer`），渲染环境变量固定为 `POJLIB_RENDERER=LightThinWrapper`，并依赖 QuestCraft 的 Unity 场景与 LightThinWrapper 渲染器（PolyForm Shield 许可）。
- 虽然提供 `API.launchInstance`、微软登录、实例与 Modrinth 安装接口，但无法直接嵌入普通 Android Compose 应用；剥离 Unity 与 LightThinWrapper 的成本不低于移植 ZalithLauncher2 引擎。
- 结论：暂不采用，保留作为渲染层/启动 API 的参考。

## 分阶段计划

1. **许可与声明**（已完成）
   - 仓库切换为 GPL-3.0-only；新增 `NOTICE`，记录 ZalithLauncher2、PojavLauncher、Fusion Pixel 等来源。
2. **引擎模块边界**
   - 引入 ZalithLauncher2 的启动/版本/账户/JRE 相关源码，放进 HCM 的独立 Gradle 模块（例如 `:engine`），避免与现有 Compose UI 代码交织。
   - 移除 Zalith 的 UI、ViewModel、Hilt 注入入口与业务无关插件，改写为纯数据 + 回调接口。
3. **最小离线启动**
   - 先支持离线账号、原版实例、JRE 准备和启动；提供游戏画面 Surface 与日志界面。
   - 先锁定 arm64-v8a（参考 Zalith / launchcore 的 ABI 策略），真实设备验证。
4. **安装与加载器**
   - 接入版本文件/资源/库下载，Fabric/Forge/NeoForge 安装，把 HCM 下载页与引擎安装器合并。
   - Modrinth 的模组/材质/光影安装到实例目录。
5. **微软登录与发布**
   - 注入 Azure OAuth Client ID，打通设备码/网页登录。
   - 构建签名 release APK，更新 VPS 清单与 GitHub Release。

## 风险

- 引擎代码依赖 app 级别的单例、Activity 和原生桥接，抽取工作量远大于普通模块拆分。
- 运行时与原生库体积大（数百 MB），需要评估 APK 分 ABI、按需下载和国内镜像。
- 当前模拟器是 x86_64；Zalith 的 arm64 原生库路径无法在它上面做真实启动验收，需要一台 arm64 真机或构建 x86_64 变体。
- 在引擎导入前，许可证已切换为 GPL-3.0；后续合并上游代码时必须保留完整对应的源码与通知。
