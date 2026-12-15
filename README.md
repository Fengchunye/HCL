# HaiCubeLauncher

> 海立方 Minecraft 社的 Minecraft Java 版 Android 启动器。Kotlin + Jetpack Compose + Material 3。

<img src="https://raw.githubusercontent.com/Fengchunye/HCL/main/branding/emblem-white-circle.png?v=20261216" width="112" alt="HCL 社徽（白底）">

- **GitHub**：[Fengchunye/HCL](https://github.com/Fengchunye/HCL)
- **GitHub Releases**：[Releases](https://github.com/Fengchunye/HCL/releases)
- **APK（2.0 正式版）**：[releases/HCL-2.0.10-android.apk](releases/HCL-2.0.10-android.apk)
- **包名 / 版本**：`top.haicube.hcl`，`2.0.10`（versionCode `44`）
- **许可证**：[GPL-3.0](LICENSE)
- **系统要求**：Android 8.0+（minSdk 26），compileSdk / targetSdk 37

## 简介

HCL 基于 Millida Launcher 的开源 Android 启动内核，提供 Minecraft Java 版的实例管理、资源下载、Microsoft/离线账号与启动。当前正式版支持 Java 8/17/21/25 的原版、Fabric、Forge 与 NeoForge 实例（旧版本兼容性随版本而异）；旧版 1.x（HCM）的数据不会迁移。

开发与移植记录见 [docs/engine-port.md](docs/engine-port.md)，微软登录接入说明见 [docs/microsoft-login.md](docs/microsoft-login.md)。

## 功能

- **页面**：首页、下载、状态、设置四页，可点击底栏或左右滑动切换；应用存活期间保留各页状态，直到彻底退出。
- **首页**：账号入口、单行实例列表、悬浮启动胶囊（右侧选择版本）和实例设置；实例中可启用/禁用、删除、添加模组、光影、资源包和存档，并显示文件图标。
- **账号**：账号管理页支持添加、切换、重命名、删除多个离线账号，以及通过 Microsoft 官方设备代码流程登录、切换和删除多个微软账号；游戏使用当前选中的账号启动。设备代码流程会自动复制一次性代码并打开 Microsoft 登录页。微软账号的 Minecraft 访问令牌和刷新令牌保存在 Android Keystore 加密存储中，启动时自动续期。登录后自动从 Minecraft 官方档案同步皮肤作为头像，已有账号缺少头像时也会在启动时补齐；手动选择皮肤或默认头像后不再自动覆盖，重新登录可恢复同步。账号头像为无圆角的方形皮肤头像，支持内层和外层（帽子）双层皮肤；外层头发仅向外延伸半格并按轮廓保留透明镂空，背景可见；无自定义皮肤的账号可选择史蒂夫或艾利克斯默认脸，并支持从皮肤文件截取头像和导出裁剪后的头像。
- **下载**：Mojang 版本清单、Fabric/Forge/NeoForge 加载器版本，以及 Modrinth 模组、材质、光影和整合包。搜索支持按游戏版本、加载器、分类与排序筛选；点击项目进入详情，按 Minecraft 版本折叠展示；点击版本后选择兼容实例或仅下载，整合包版本会自动下载并导入。
- **下载源**：设置中可选“官方源”或“BMCLAPI 镜像”；镜像覆盖 Minecraft 版本清单、版本 JSON、客户端、依赖库、资源和 Fabric 元数据，失败时回退官方源。
- **启动与触控**：支持运行时准备、游戏核心下载和缺失文件补齐；游戏内使用 MBE 风格的十字方向键、右侧动作十字格、键盘按钮、左右功能面板、自由光标/绝对/相对鼠标与自定义布局。F3/Tab 在世界内常驻、背包/暂停菜单中隐藏；Shift/Ctrl 与左右鼠标键等大；自由光标使用 Windows 风格箭头指针；视角模式下顶部栏、方向键、动作十字键、物品栏键、Tab/F3 和功能面板键按住时都可以用同一根手指拖动视角；背包/合成等光标模式下，按住左/右键并拖动同一根手指可移动光标。屏幕短按放置/使用、长按破坏（对实体短按攻击）。游戏结束后直接返回 HCL 首页。
- **提示消息**：操作反馈在底部显示，位于首页启动胶囊上方，使用黑底白字。
- **更新**：自动检查更新频率可选每次打开、每天、每周或每月；安装包优先从 GitHub Releases 下载，连接或读取超时后自动回退到更新服务器；支持手动检查、SHA-256 校验和安装器，“更新说明”仅在检测到新版本后显示。
- **状态**：服务器状态页展示在线状态、人数、延迟、版本和线路，支持单列/双列切换；列表由服务端热更新。
- **诊断**：异常日志落盘在应用内部 `crash/`；游戏错误画面和设置页可导出日志压缩包。

## 当前限制

- Java 8 旧版本（一般为 1.16.5 及更早）使用旧窗口兼容层，部分早期的原版/Forge 版本仍可能无法启动；区分短按实体需要游戏写入准星目标数据，旧版本通常需要相应的目标模组。游戏运行时与启动路径仍需 arm64 真机验收。
- Minecraft 26.3+ 的 SDL3 路径仍属实验功能；26.4 的 MobileGlues 渲染器选择仍需真机复测。
- 整合包导入目前仅支持 Modrinth `.mrpack`；CurseForge 与 Quilt 尚未支持。
- 当前 APK 使用 debug 签名侧载测试，正式签名发布前需要固定 release keystore。

## 构建 Android

要求：JDK 25（含 jmods）、Android SDK platform `android-37.0`、build-tools `37.0.0`。构建引擎运行时模块还需要 NDK `27.0.12077973` 与 CMake `3.22.1`。

在 `android/local.properties` 中配置 SDK：

```properties
sdk.dir=C:/path/to/android-sdk
```

```bash
cd android
./gradlew assembleDebug          # Windows: gradlew.bat assembleDebug
./gradlew assembleRelease        # 当前使用 debug 签名
./gradlew :runtime:assembleDebug # 引擎原生运行时模块
```

产物位于 `android/app/build/outputs/apk/`。当前版本为 `2.0.10`（versionCode `44`）。

注意：Windows 下项目路径包含非 ASCII 字符会导致 NDK/CMake 编译失败，构建引擎模块时请使用纯 ASCII 路径。

默认更新服务地址为 `https://hcl.fengchunye.top`，可通过 `-PhclDefaultServerUrl=https://hcl.example.com` 覆盖。

## 服务端

要求 Node.js 22+，无第三方 npm 依赖。

```bash
npm install
npm start
npm test
```

| 方法 | 路径 | 说明 |
| --- | --- | --- |
| `GET` | `/` | API 信息 |
| `GET` | `/api/health` | 健康检查 |
| `GET` | `/api/app/android` | Android 更新清单 |
| `GET` | `/api/status` | 服务器状态 |
| `GET`/`HEAD` | `/downloads/<file>` | APK 下载 |

线上地址：`https://hcl.fengchunye.top`。部署说明见 [deploy/README.md](deploy/README.md)。

服务器状态列表由 `data/status-servers.json` 提供；每次 `GET /api/status` 都会按内容重新读取，保存后无需重启服务。线上文件位于 `/opt/hcm/data/status-servers.json`，格式为 `{ "servers": [...] }`，字段说明见 `src/config.mjs` 和 `deploy/README.md`。

发布 Android 更新：

```bash
npm run publish:android -- \
  --apk releases/HCL-2.0.10-android.apk \
  --version-code 44 --version-name 2.0.10 \
  --notes "更新内容"
```

## 目录结构

```
android/       Android 客户端、启动内核（core/runtime）与原生模块
src/           更新清单解析、服务器状态查询与热更新配置
data/          status-servers.json
public/        android-release.json 与 APK 下载目录
deploy/        systemd、Nginx/Caddy 配置与部署文档
tests/         Node 测试
```

## 第三方组件与致谢

- 字体：Fusion Pixel（SIL OFL 1.1）。
- 数据来源：Mojang、Fabric、Forge、NeoForge、Modrinth API。
- 图片加载：[Coil 3](https://coil-kt.github.io/coil/)（Apache-2.0）。
- 加载器图标：Fabric、Forge、NeoForge 官方素材，仅用于标识对应加载器；草方块与默认史蒂夫/艾利克斯皮肤纹理来自 [PCL](https://github.com/Meloong-Git/PCL)。
- 游戏内按键布局参照 FCL 的 MBE 键位（[FCL-Controllers](https://github.com/FCL-Team/FCL-Controllers) 控制器 `a90a5e03`，versionCode 24）。
- 启动内核：[Millida Launcher](https://github.com/millida/launcher-mobile) 的 `core`/`runtime`（GPL-3.0-only）；SDL3 胶水代码来自 SDL（zlib）。上游声明和组件来源见 [docs/upstream/millida/](docs/upstream/millida/) 与 [NOTICE](NOTICE)。

Minecraft 是其各自权利人的商标，本项目为非官方粉丝作品。

## 许可证

本项目代码采用 [GPL-3.0](LICENSE)，上游项目、字体和数据来源见 [NOTICE](NOTICE)。
