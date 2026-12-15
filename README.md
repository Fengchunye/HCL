# HaiCubeMobile（HCM）

> 海立方 Minecraft 社的 Minecraft Java 版启动器（Android 原生）。原生 Kotlin + Jetpack Compose + Material 3。采用 GPL-3.0。

<img src="branding/emblem.png" width="96" alt="HaiCubeMobile">

- **GitHub**：[Fengchunye/HaiCubeMobile](https://github.com/Fengchunye/HaiCubeMobile)
- **GitHub Releases**：[Releases](https://github.com/Fengchunye/HaiCubeMobile/releases)
- **APK（2.0 alpha）**：[releases/HaiCubeMobile-2.0.0-alpha.14-android.apk](releases/HaiCubeMobile-2.0.0-alpha.14-android.apk)
- **包名 / 版本**：`top.haicube.hcm`，`2.0.0-alpha.14`（versionCode `20`）
- **许可证**：[GPL-3.0](LICENSE)
- **系统要求**：Android 8.0+（minSdk 26），compileSdk / targetSdk 37

## 当前状态（2.0.0-alpha.14）

项目正在从“社区助手”重做为完整的 Minecraft Java 版启动器。本轮完成了**游戏世界内触摸控制验收**：在带 ARM 原生转译的 Android 15 模拟器测试构建中，Forge 1.18.2 进入一个预先生成的测试世界；游戏抓取鼠标后，HUD 自动从光标模式切换为视角模式，显示虚拟摇杆与动作键，无需手动切换；拖动摇杆后玩家离开出生点，横滑屏幕后朝向改变，HUD 的 Esc 打开暂停菜单并切回光标模式。退出保存后读取玩家数据，位置为 `[-5.5, -60, 13.97]`（世界出生点为 `[0, -60, 0]`），水平位移约 15 格，Rotation yaw 为 `19.35`。这仍是实验版本，面向 arm64-v8a、Java 17+ 的 GLFW 版本（约 Minecraft 1.17–1.21.11）；Java 8 旧版（1.16.5 及更早）与 SDL3（26.3+）尚未接入，**arm64 真机验收、世界内跳跃/蹲下/攻击/使用按钮与文本输入（软键盘）仍待完成**。

**已完成**

- 去掉网页版、聊天、服务器状态、内置帮助文档和 ProxyChat 桥接。
- Android 改为三页：**首页（实例管理 + 顶部账号信息）**、**下载**、**设置**。
- 离线账号：本机保存玩家名和离线 UUID，首页顶部展示账号；微软正版登录入口已预留，等待配置 Azure OAuth Client ID。
- 本地实例管理：从 Mojang 版本列表选择版本创建实例，实例信息持久化到本机；每个实例会在应用外部文件目录建立 `instances/<id>/`，包含 `mods`、`resourcepacks`、`shaderpacks`、`saves`、`config`。
- 原版实例支持“下载游戏核心”：下载版本 JSON、客户端 JAR、按 Linux 规则筛选的 Mojang 依赖库、资源索引与资源对象到实例目录；下载过程中显示阶段与进度。
- Fabric 实例支持“下载游戏与Fabric”：在游戏核心基础上，下载对应的 Fabric loader profile JSON 与加载器依赖库（Maven 坐标解析）。
- 下载页已接入真实数据：
  - Mojang 版本清单（正式版 / 快照）；
  - Fabric、Forge、NeoForge 加载器版本列表（Fabric Meta、Forge/NeoForge Maven 元数据，支持更换 Minecraft 版本），可创建带加载器信息的实例；
  - Modrinth 的模组、材质包、光影和整合包搜索与文件下载；API 29+ 保存到系统 `Download/HCM/`。
  - Modrinth 资源可安装到所选实例的对应目录；会按实例的 Minecraft 版本与加载器筛选兼容文件，模组只能安装到 Fabric/Forge/NeoForge 实例，光影需要 Iris/OptiFine，整合包目前仅下载 `.mrpack`。
- 继续保留原有 APK 更新检查、SHA-256 校验、安装器和后台更新通知。
- HCM Node 服务端已缩减为**仅发布 Android 更新**：`/`、`/api/health`、`/api/app/android`、`/downloads/*`。
- 启动内核已接入 HCM：
  - 引入 Millida Launcher 的模块化 `core`（版本、离线账号、安装、运行时清单与启动参数）与 `runtime`（Android 原生宿主、JVM/EGL/输入），作为独立 Gradle 模块；
  - 新增 `:game` 进程的 `GameActivity`，原版、Fabric、Forge 与 NeoForge 实例点击“启动”后会补齐游戏文件、下载 JRE/桥接/渲染器运行时组件、生成离线启动参数并打开游戏画面；
  - 启动改用运行时包的 ready-made 窗口层：移植 Millida 的 `PackRuntime`、`PackInputSink` 及其 JNI 桥接类，通过 VMLauncher 启动 JVM、由运行时包绘制 EGL 窗口；之前的 `GameRunner` 自有 Java 17 桥接层在 Minecraft 1.18.2 上会因为 `GLFWVidMode.Buffer` 的 LWJGL API 版本不一致而失败；
  - 为 JVM 补上 `java.library.path`，让运行时包的 GLFW 桥接可以通过 `System.loadLibrary` 找到 `libpojavexec`；
  - 初版触摸控制：移植 `GameTouchArea` 处理手势/菜单指针/触屏攻击；HCM 叠加层提供虚拟摇杆、动作按钮、Esc、光标/视角切换和可见光标；JVM 首帧后自动 arm 输入队列，并在窗口尺寸变化时重新同步；系统返回键改为向游戏发送 Esc；
  - 游玩时可通过游戏真正的鼠标抓取状态自动切换光标/视角模式；也可用左上角按钮手动切换。游戏世界内摇杆/按键的完整验收尚未完成；
  - Fabric 实例启动时通过 Millida `MetaLoaderInstaller` 安装 Fabric profile（版本 ID 形如 `1.18.2-fabric-0.20.1`）和加载器依赖，再走同一套启动流程；
  - Forge/NeoForge 实例启动时使用 `ForgeFamilyInstaller` 下载加载器安装包、依赖库并运行处理器；处理器驱动（`:processors` Gradle 模块）作为 APK 资源打包，由独立的 `:installer` 前台服务进程执行，完成后 `GameActivity` 安装 Forge profile 并用 `ForgeLaunch` 启动。该路径要求 Java 17+，且继续拒绝 SDL3 版本；Forge 1.16.5 及更早的旧加载器暂不支持；
  - Forge/NeoForge 成功安装后把 profile 版本写入实例目录的 `.hcm-loader-profile.txt`；下次启动若 profile 可解析且所有处理器生成的依赖文件仍在，则跳过加载器安装并直接启动游戏，否则重新安装加载器；
  - 启动时显示下载/准备阶段；错误时显示原因和日志路径；退出游戏 Activity 时结束游戏进程，避免同一进程再次创建 JVM；游戏运行中系统返回键发送 Esc，不直接结束游戏；
  - JRE、桥接、渲染器等运行时文件改存应用**内部存储**（`files/engine`）并由实例共享：Android 链接器不允许从 `/storage/emulated/0/Android/data/...` 加载这些原生库；
  - ABI 判断使用应用实际加载的 ABI（`nativeLibraryDir`），而不是 `SUPPORTED_ABIS` 的首项；在带 ARM 转译的 x86_64 模拟器上也能正确识别纯 arm64 包；
  - Java 8 旧版会明确提示暂不支持，需继续验证现成窗口层在 Java 8 下的窗口/JRE 行为；
  - 当前仍为实验功能：运行时会按需占用较多存储和流量，初版触摸控制尚未在真机上验收；
  - 模拟器验收记录：在 Android 15 x86_64 模拟器（应用以 arm64 + `libndk_translation` 运行）上，Minecraft 1.18.2 + Fabric 0.20.1 已在测试构建中加载资源并进入标题画面。测试构建还需要仅用于 ARM 转译环境的 JVM 参数（`-XX:-UseBlockZeroing`、`-XX:-UseCompressedOops`）、跳过 `FORK` 进程创建方式，以及把 arm64 的 `libz.so` 和启动器环境变量送入转译进程的辅助补丁；这些没有提交到正式源码，真实 arm64 设备上不需要也不应依赖它们。
  - 触摸控制验收记录（同一测试构建）：在标题画面通过触摸光标点击 Singleplayer 进入 Create New World；左上角按钮可在光标/视角模式间切换，视角模式下显示虚拟摇杆和动作键；HUD 的 Esc 与系统返回键可返回标题画面；点击世界创建后已启动“Preparing for world creation”，但受 ARM 转译环境速度限制，本轮未等待世界完整生成/进入。
  - 世界内触摸验收记录（同一测试构建，alpha.14 工作）：为缩短测试时间，使用宿主 Minecraft 1.18.2 服务器预先生成的扁平测试世界，并在 Forge 1.18.2 实例上预置已安装的加载器 profile 标记后用测试构建启动。进入世界后，游戏抓取鼠标，HUD 左上方按钮自动变为“光标”（即当前为视角模式），虚拟摇杆和动作键出现；未手动切换模式。长按摇杆前进并横滑屏幕改变视角后，玩家数据保存为 `Pos=[-5.5,-60,13.968270118330127]`、`Rotation=[19.35000228881836,0]`，相对世界出生点 `[0,-60,0]` 移动约 15 格；按 HUD Esc 后游戏暂停，HUD 自动切回光标模式并显示鼠标指针。世界内跳跃/蹲下/攻击/使用按钮、软键盘输入和真机手感尚未逐项验收。
  - Forge 验收记录（同一测试构建）：在 1.18.2 实例中启动 Forge 40.2.0，加载器依赖下载到 70 项后运行 5 个处理器步骤；`install-1.18.2-forge-40.2.0.log` 以 `[millida] session end: ... returned normally` 结束，随后日志出现 `Launching target 'forgeclient'`、`Forge mod loading, version 40.2.0`、`MinecraftForge v40.2.0 Initialized`，最终进入带 `2 mods loaded` 的 Forge 标题画面。处理器进程同样需要仅用于模拟器的 JVM 参数。
  - NeoForge 冷启动与缓存验收记录（同一测试构建，alpha.13 工作）：在全新实例目录中启动 Minecraft 1.20.1 + NeoForge 47.1.106，首次启动下载基础游戏文件、NeoForge 安装包和依赖库，执行处理器；日志出现 NeoForge 初始化信息，加载屏幕底部显示 `1.20.1-47.1.106`，随后进入游戏引导/标题画面，HCM 触摸 HUD 正常显示。`install-neoforge-1.20.1-47.1.106.log` 以处理器正常返回结束；实例目录随后出现 `.hcm-loader-profile.txt`，内容为 `NeoForge / 1.20.1 / 1.20.1-47.1.106 / neoforge-1.20.1-47.1.106`。第二次启动未出现 `:installer` 进程、缓存文件 mtime 不变，约半分钟后游戏日志出现 `Launching target 'forgeclient'`（`--version neoforge-1.20.1-47.1.106`）与 `NeoForge v47.1.106 Initialized`。该次模拟器测试在测试构建中强制让加载器下载走 Millida 镜像（宿主网络直连 `maven.neoforged.net` 不稳定），正式代码仍保持“直连优先、失败后回退镜像”的策略；

**进行中**

- 在 arm64 真机上验收 Java 17+ 原版、Fabric、Forge 与 NeoForge 的启动流程（目前只在 ARM 转译模拟器上用测试补丁到达标题画面）。
- 在真实 arm64 上继续验收触摸控制；世界内跳跃/蹲下/攻击/使用按钮、软键盘输入与按键布局/自定义仍待完善。
- 验证 Forge 的二次启动缓存复用、处理器产物缺失时的重装路径，以及 NeoForge/Forge 在真实 arm64 上的首次安装与处理器执行。
- SDL3 窗口层（Minecraft 26.3+）与 Java 8 旧版的原生窗口/JRE 验证。
- 把运行时组件下载源从 Millida 上游清单改为 HCM 自建/明确授权的镜像。
- Microsoft OAuth 登录（需要你提供一个注册在 Azure 的公开客户端 Client ID）。

> 项目采用 **GPL-3.0-only** 并保留上游版权声明。启动内核使用 [Millida Launcher](https://github.com/millida/launcher-mobile)（GPL-3.0-only）的模块化 `core`/`runtime`；其 Android 运行时组件（JRE、渲染器、桥接库）目前从上游 runtime manifest 下载并按 SHA-256 校验，正式发布前需改为 HCM 自建或明确授权的镜像。上游声明、组件来源和商标说明见 [docs/upstream/millida/](docs/upstream/millida/)。

启动引擎的调研结论与分阶段移植计划见 [docs/engine-port.md](docs/engine-port.md)。

## 截图

| 首页 · 实例与离线账号 | 下载 · Mojang 版本 |
| --- | --- |
| ![首页](docs/screenshots/android/launcher-home.png) | ![下载](docs/screenshots/android/launcher-downloads.png) |

| 下载 · Modrinth 模组搜索 |
| --- |
| ![Modrinth](docs/screenshots/android/launcher-modrinth.png) |

| 下载 · 加载器版本 |
| --- |
| ![加载器](docs/screenshots/android/launcher-loaders.png) |

| 下载 · 安装到实例 |
| --- |
| ![安装到实例](docs/screenshots/android/launcher-install-target.png) |

| 首页 · 下载游戏核心 |
| --- |
| ![下载游戏核心](docs/screenshots/android/launcher-core-install.png) |

| 首页 · 下载 Fabric |
| --- |
| ![下载 Fabric](docs/screenshots/android/launcher-fabric-install.png) |

| 首页 · 下载游戏资源 |
| --- |
| ![下载游戏资源](docs/screenshots/android/launcher-assets.png) |

| 启动引擎 · 下载运行时组件 |
| --- |
| ![下载运行时组件](docs/screenshots/android/launcher-engine-runtime.png) |

> 截图来自 Android 15 模拟器上的开发构建。当前仍需要 arm64 真机验收实际游戏启动。

## 构建 Android

要求：JDK 25（带完整 jmods）、Android SDK platform `android-37.0`、build-tools `37.0.0`。构建引擎运行时模块还需要 NDK `27.0.12077973` 和 CMake `3.22.1`。在 `android/local.properties` 配置 SDK：

```properties
sdk.dir=C:/path/to/android-sdk
```

```bash
cd android
./gradlew assembleDebug          # Windows: gradlew.bat assembleDebug
./gradlew assembleRelease        # 当前使用 debug 签名，用于侧载测试
./gradlew :runtime:assembleDebug # 引擎原生运行时模块
```

产物在 `android/app/build/outputs/apk/`。当前源码版本号是 `2.0.0-alpha.14`（versionCode 20）。正式发布前需要配置固定 release keystore。

注意：在当前 Windows 环境下，Gradle 项目路径包含非 ASCII 字符会导致 NDK/CMake 编译 C++ 时崩溃；构建引擎运行时模块时请把仓库放在纯 ASCII 路径下。

默认更新服务地址是 `https://hcm.fengchunye.top`，换服务端时：

```bash
./gradlew assembleRelease -PhcmDefaultServerUrl=https://hcm.example.com
```

## HCM 服务端（仅更新发布）

要求 Node.js 22+。服务端不依赖第三方 npm 包：

```bash
npm install
npm start
npm test
```

检查：

```bash
curl http://127.0.0.1:8787/api/health
curl http://127.0.0.1:8787/api/app/android
```

接口：

| 方法 | 路径 | 说明 |
| --- | --- | --- |
| `GET` | `/` | API 信息 JSON |
| `GET` | `/api/health` | 健康检查 |
| `GET` | `/api/app/android` | Android 更新清单 |
| `GET`/`HEAD` | `/downloads/<file>` | APK 下载 |
| 其他 | `/api/meta`、`/api/status`、`/api/chat/*` 等 | 已删除，返回 JSON 404 |

部署到 VPS 的说明见 [deploy/README.md](deploy/README.md)。当前线上地址：`https://hcm.fengchunye.top`。

### 发布 Android 更新

```bash
npm run publish:android -- \
  --apk releases/HaiCubeMobile-2.0.0-alpha.14-android.apk \
  --version-code 20 --version-name 2.0.0-alpha.14 \
  --notes "更新内容"
```

脚本会计算 SHA-256 并更新 `public/android-release.json`，随后把清单和 APK 同步到 VPS。

## 目录结构

```
android/                 Android 客户端（Kotlin + Compose）
  app/src/main/java/top/haicube/hcm/
    HcmViewModel.kt      账号、实例、下载、更新状态
    data/                更新 API、Mojang/Modrinth API、本地存储
    ui/screens/          InstancesScreen / DownloadsScreen / SettingsScreen
    work/                后台更新检查与通知
  engine/core/           启动内核纯 Kotlin 逻辑（Millida core，GPL-3.0-only）
  engine/runtime/        启动内核 Android/NDK 运行时（Millida runtime，GPL-3.0-only）
server.mjs               更新发布服务端
src/                     release 清单解析
public/                  android-release.json 与 downloads/
deploy/                  systemd、Nginx/Caddy 配置与部署文档
tests/                   Node 测试
```

## 第三方组件与致谢

- 字体：Fusion Pixel（SIL OFL 1.1）。
- 数据来源：Mojang 版本清单、Modrinth API。
- 启动内核：[Millida Launcher](https://github.com/millida/launcher-mobile) 的 `core`/`runtime`（GPL-3.0-only），以及移植到 `net.millida.launcher` 的现成窗口层代码、`GameTouchArea` 和桥接包装（`CallbackBridge`、`ZLBridge`、`VMLauncher` 等，沿用其 ZalithLauncher2 / PojavLauncher 血统）；其运行时组件同时包含 [ZalithLauncher2](https://github.com/ZalithLauncher/ZalithLauncher2) 等上游的渲染/JRE 组件，详情见 [docs/upstream/millida/THIRD-PARTY.md](docs/upstream/millida/THIRD-PARTY.md)。

Minecraft 是其各自权利人的商标，本项目为非官方粉丝作品。

## 许可证

本项目代码采用 [GPL-3.0](LICENSE)。上游项目、字体和数据来源见 [NOTICE](NOTICE)。更早的 1.x 版本采用 MIT，历史版本不受影响。
