# HaiCubeMobile（HCM）

> 海立方 Minecraft 社的 Minecraft Java 版启动器（Android 原生）。原生 Kotlin + Jetpack Compose + Material 3。采用 GPL-3.0。

<img src="branding/emblem.png" width="96" alt="HaiCubeMobile">

- **GitHub**：[Fengchunye/HaiCubeMobile](https://github.com/Fengchunye/HaiCubeMobile)
- **GitHub Releases**：[Releases](https://github.com/Fengchunye/HaiCubeMobile/releases)
- **APK（2.0 alpha）**：[releases/HaiCubeMobile-2.0.0-alpha.6-android.apk](releases/HaiCubeMobile-2.0.0-alpha.6-android.apk)
- **包名 / 版本**：`top.haicube.hcm`，`2.0.0-alpha.6`（versionCode `12`）
- **许可证**：[GPL-3.0](LICENSE)
- **系统要求**：Android 8.0+（minSdk 26），compileSdk / targetSdk 37

## 当前状态（2.0.0-alpha.6）

项目正在从“社区助手”重做为完整的 Minecraft Java 版启动器。当前是第一个可安装的界面/下载阶段，**尚未接入启动内核**，还不是能直接启动游戏的完整启动器。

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

**进行中**

- 接入 GPL-3.0 开源启动内核（来源：ZalithLauncher2 / 其启动核心）并改造为 HCM 的界面和实例目录结构。
- Forge/NeoForge 加载器安装、Android 运行时/渲染组件、让实例目录中的资源随启动生效，以及真正的“启动游戏”。
- Microsoft OAuth 登录（需要你提供一个注册在 Azure 的公开客户端 Client ID）。

> 项目已切换到 **GPL-3.0** 并保留上游版权声明。当前仓库尚未包含上游启动引擎代码；独立的 mc-launcher-core 抽取版 `LaunchCore.create()` 仍未实现，QuestCraft 的 Pojlib 则深度绑定 Unity/Quest 渲染，不能直接嵌入；后续仍需从 ZalithLauncher2 / PojavLauncher 生态抽取引擎，并保留其版权与许可声明。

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

> 截图来自 Android 15 模拟器上的 2.0.0-alpha.6 开发构建。

## 构建 Android

要求：JDK 25（带完整 jmods）、Android SDK platform `android-37.0`、build-tools `37.0.0`。在 `android/local.properties` 配置 SDK：

```properties
sdk.dir=C:/path/to/android-sdk
```

```bash
cd android
./gradlew assembleDebug          # Windows: gradlew.bat assembleDebug
./gradlew assembleRelease        # 当前使用 debug 签名，用于侧载测试
```

产物在 `android/app/build/outputs/apk/`。当前源码版本号是 `2.0.0-alpha.6`（versionCode 12）。正式发布前需要配置固定 release keystore。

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
  --apk releases/HaiCubeMobile-2.0.0-alpha.6-android.apk \
  --version-code 12 --version-name 2.0.0-alpha.6 \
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
server.mjs               更新发布服务端
src/                     release 清单解析
public/                  android-release.json 与 downloads/
deploy/                  systemd、Nginx/Caddy 配置与部署文档
tests/                   Node 测试
```

## 第三方组件与致谢

- 字体：Fusion Pixel（SIL OFL 1.1）。
- 数据来源：Mojang 版本清单、Modrinth API。
- 后续启动内核将基于 [ZalithLauncher2](https://github.com/ZalithLauncher/ZalithLauncher2)（GPL-3.0）及其上游 [PojavLauncher](https://github.com/PojavLauncherTeam/PojavLauncher) 生态，并保留所有上游版权与许可声明。

Minecraft 是其各自权利人的商标，本项目为非官方粉丝作品。

## 许可证

本项目代码采用 [GPL-3.0](LICENSE)。上游项目、字体和数据来源见 [NOTICE](NOTICE)。更早的 1.x 版本采用 MIT，历史版本不受影响。
