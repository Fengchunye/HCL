# HCL

> 海立方 Minecraft 社的 Minecraft Java 版启动器（Android 原生）。原生 Kotlin + Jetpack Compose + Material 3。采用 GPL-3.0。

<img src="branding/emblem.png" width="96" alt="HCL">

- **GitHub**：[Fengchunye/HCL](https://github.com/Fengchunye/HCL)
- **GitHub Releases**：[Releases](https://github.com/Fengchunye/HCL/releases)
- **APK（2.0 正式版）**：[releases/HCL-2.0.0-android.apk](releases/HCL-2.0.0-android.apk)
- **包名 / 版本**：`top.haicube.hcl`，`2.0.0`（versionCode `34`）
- **许可证**：[GPL-3.0](LICENSE)
- **系统要求**：Android 8.0+（minSdk 26），compileSdk / targetSdk 37

## 当前状态（2.0.0 正式版）

HCL 是接入开源启动引擎的 Minecraft Java 版 Android 启动器。2.0.0-alpha.16 完成了完整的身份迁移：Android 包名与 namespace 改为 `top.haicube.hcl`，应用源码包、类名、偏好设置、资源与 HUD 组件统一为 HCL；GitHub 仓库改为 `Fengchunye/HCL`，更新服务迁至 `https://hcl.fengchunye.top`，加载器缓存标记改为 `.hcl-loader-profile.txt`，发布产物统一命名为 `HCL-...`。由于包名变化，本版本不能覆盖升级旧 HCM（`top.haicube.hcm`）；旧版设置、实例数据和加载器缓存不会迁移，需要在 HCL 中重新配置。

2.0.0-alpha.17 恢复服务器状态页并放在“下载”之后，首次进入应用时先下载运行时（运行时清单、图形运行时、Java 21、Java 25），创建实例后自动下载游戏核心；实例页与下载页补充了图标，游戏报错画面提供“分享日志”，设置页也提供“导出诊断日志”。同时修复了部分系统首次启动时 AndroidX ProfileInstaller 转码 baseline profile 崩溃导致应用退出的问题。

2.0.0-alpha.18 根据真机日志修复了 Android 17（API 37）上启动游戏失败的问题：运行时原生库在加载前现在是只读的，避免 `Attempt to load writable file`（根因是 `libpojavexec.so` 位于可写目录）。启动游戏时改为屏幕中心显示转圈，不再显示左侧状态文字；应用内社徽使用白底；下载页的游戏图标改为草方块，Fabric/Forge/NeoForge 使用各自图标；状态页移除了模组服并将“哈皮列车”更正为“哈比列车”；设置页移除了更新与状态服务地址栏。

2.0.0-alpha.19 将服务器状态页的服务器列表改为服务端热更新：可直接在服务器面板修改 `/opt/hcm/data/status-servers.json`，保存后下一次 `/api/status` 请求就会使用新配置，无需重启 Node 服务或发布新版 App；状态页新增“小卡片 / 大卡片”切换；草方块图标改用 PCL 同款图标；设置页的诊断导出说明补充了游戏出现 HUD 后静默退出的排查方式。

2.0.0-alpha.20 根据使用反馈，把状态页的卡片大小切换改为单列/双列布局切换，按钮改为纯图标；双列显示时自动使用紧凑卡片。实例卡片图标去掉额外的圆形底色，直接显示草方块或加载器图标。

2.0.0-alpha.21 根据新导出的真机日志定位并修复了 Android 17 上 HUD 出现约 1 秒后静默退出的问题：日志末尾是 `Pointer tag for ... was truncated`。嵌入式桌面 JVM 会改写 native 指针的高位，而 Android 11+ 的 tagged native heap（以及新硬件上的 MTE）会在释放时发现标签丢失并终止进程。应用现在关闭了 `allowNativeHeapPointerTagging` 和 `memtagMode`（与 Millida/Zalith 上游配置一致），不再触发该检查。

2.0.0-alpha.22 将游戏内触控层改为 FCL 的 MBE 主游戏键位（摇杆、跳跃/潜行/疾跑/攻击/使用、背包/副手/丢弃、Esc；保留 HCL 的视角/光标切换），新增“纯黑主题”开关（深色主题下页面背景使用 OLED 纯黑 `#000000`），并在启动内核中接入 SDL3 窗口层，开始支持 Minecraft 26.3+ 版本（实验，仍待真机验收）。Java 8 旧版继续暂不支持。

2.0.0-alpha.23 根据使用反馈补上下载页的“安装目标”下拉框：模组、材质和光影可以直接安装到所选实例，不再点击后才弹窗选择；“整合包”页新增从设备导入 Modrinth `.mrpack` 的功能，解析依赖、下载文件、解压覆盖文件并创建新实例。开启纯黑主题后，页面和卡片背景也一起改为纯黑 `#000000`；下载“游戏”页的版本卡片移除了草方块图标背后的色块。

2.0.0-alpha.24 根据真机诊断修复 Minecraft 26.4 启动崩溃：26.3+ 的 RenderPearl 在使用 Krypton 渲染器时缺少 GL 3.3 入口点，LWJGL 会在首次绘制时直接终止进程；HCL 之前始终使用运行时清单的第一个渲染器。现在 HCL 按运行时自带规则选择渲染器：26.3+ RenderPearl 与 Sodium 系列使用 MobileGlues，旧版本保持 Krypton。下载页改为点击项目进入详情页并按版本排列，点击下载后再弹窗选择兼容实例（移除了之前的“安装目标”下拉框）；整合包版本下载完成后自动导入安装。首页重做为单行实例列表，右下角新增带版本选择器的悬浮“启动”胶囊，点击实例进入实例设置，可管理模组、光影、资源包与存档。

2.0.0-alpha.25 补齐启动器交互与触控：主页面切换使用淡入滑动过渡，下载详情与实例设置进入时也有过渡动画；首页启动胶囊的箭头会随版本菜单翻转；实例安装游戏核心时在主页显示进度条；安装提示移到屏幕顶部并改为半透明，不再遮挡启动按钮。下载页图标移除背景与边框，项目版本按 Minecraft 版本折叠并提供快捷跳转按钮，版本条目移除独立下载按钮，点击版本直接进入安装或整合包导入流程；实例设置的模组、光影、资源包显示从文件元数据提取的图标。应用更新移除“后台检查更新”开关，改为自动检查更新频率下拉框（每次打开 / 每天 / 每周 / 每月），更新说明只在检测到新版本时显示；设置新增“游戏下载”来源（官方源 / BMCLAPI 镜像）。游戏内触控改为 FCL MBE 十字方向键，顶部增加相对/绝对鼠标切换与“布局”编辑入口，可拖动控件并保存自定义位置。

2.0.0-alpha.26 继续补全 MBE 触控：顶部中间新增常驻键盘按钮，聊天按钮会发送 T 并唤起输入法；新增 MBE 左侧快捷键面板与右侧功能面板（T/Tab/F1/F3/F4/退格/~、Shift/Ctrl/Alt、Enter/方向键/Ctrl+A/C/V/F2 截图等），并恢复顶部聊天、F5、暂停按钮。绝对/相对鼠标不再改变视角/光标模式：现在只切换光标移动方式，两者在自由光标模式下都会显示鼠标指针；继续由游戏的鼠标抓取状态自动切换视角/光标。重写的光标逻辑支持绝对点击拖动、相对滑动移动光标与轻点左键，并加入光标模式专用左键/右键按钮；软键盘唤起后 HUD 不再被输入法顶起。

2.0.0-alpha.27 按 MBE 参考图继续修正触控：自由光标模式左侧显示 Shift、Ctrl、Tab、F3 和一块可拖动移动光标的触摸板；右侧动作区改成 MBE 十字格（上跳、左攻击、中跳、右使用、下潜行），疾跑移到左侧面板作为可锁存按钮。左右功能面板移除全屏半黑遮罩并改为非模态，打开时游戏控件仍然可见可用，面板自身的点击区域不会穿透；顶部按钮、十字格、光标侧控件与触摸板都进入自定义布局。

2.0.0 正式版基于 alpha.27 继续完善：按 MBE 原设计把 Shift/Ctrl 左移并上下排列，Tab/F3 改为最左侧贴边的小方形按钮，顶部四个中间按钮收紧居中；主页面改为可左右滑动的分页，并在应用存活期间保留各页状态（下载分类、搜索和打开的详情页不会被切换标签清除）；退出游戏后直接回到首页，不再显示“游戏已退出”页。账号改为多账号存储和管理页：首页账号卡片点击进入账号管理，可添加/切换/重命名/删除多个离线账号；微软账号入口与数据模型已预留，真实 OAuth 登录未接入，待就绪后再更新。微软登录仍待 Azure OAuth Client ID 与审批，本次不伪造登录，也不把未认证账号用于启动游戏。

此前在模拟器测试构建中验证了 Forge 1.18.2 的世界内触摸控制：游戏抓取鼠标后 HUD 自动切换到视角模式，虚拟摇杆移动、触屏视角与 HUD Esc 暂停均已验证，具体记录见下方“世界内触摸验收记录”。这仍是实验版本，面向 arm64-v8a、Java 17+ 的 GLFW 版本（约 Minecraft 1.17–1.21.11）与 SDL3 版本（Minecraft 26.3+）；Java 8 旧版（1.16.5 及更早）仍待接入，**arm64 真机验收、MBE 布局动作按钮与文本输入（软键盘）仍待完成**。

**已完成**

- 去掉网页版、聊天、内置帮助文档和 ProxyChat 桥接；服务器状态页已恢复。
- Android 为四页：**首页（实例管理 + 顶部账号信息）**、**下载**、**状态**、**设置**。
- 服务器状态：恢复旧的服务器状态页，展示原版服、哈比列车小游戏服和小游戏合集服的在线状态、玩家数、延迟、版本、线路和网页地图入口。数据来自 Node 服务的 `/api/status`，状态页每 30 秒刷新一次。服务器列表默认从服务端 `data/status-servers.json` 读取，支持热更新，详见下方服务端章节。
- 离线账号：本机保存玩家名和离线 UUID，首页顶部展示账号；微软正版登录入口已预留，等待配置并审批 Azure OAuth Client ID，申请步骤见 [docs/microsoft-login.md](docs/microsoft-login.md)。
- 个性化：设置页新增“纯黑主题”开关；开启后在深色主题下把页面背景与卡片背景都改为 OLED 纯黑 `#000000`。
- 本地实例管理：从 Mojang 版本列表选择版本创建实例，实例信息持久化到本机；每个实例会在应用外部文件目录建立 `instances/<id>/`，包含 `mods`、`resourcepacks`、`shaderpacks`、`saves`、`config`。首页实例只展示单行（图标、名称、版本/加载器、删除按钮）；右下角悬浮胶囊左侧启动、右侧下拉选择版本（箭头随菜单展开旋转，与 HMCL 的版本选择类似）；点击实例进入“实例设置”，可管理模组、光影、资源包与存档：启用/禁用（`.disabled` 重命名）、删除、从设备添加文件，模组/资源包/光影从文件元数据提取图标显示。上次选中的版本保存在本机。
- 创建实例后自动开始下载游戏核心：原版下载版本 JSON、客户端 JAR、按 Linux 规则筛选的 Mojang 依赖库、资源索引与资源对象到实例目录；Fabric 额外下载对应的 Fabric loader profile JSON 与加载器依赖库；Forge/NeoForge 先下载原版基础文件，加载器安装包与处理器仍在首次启动时处理。下载过程中显示阶段与进度，首页实例卡片和实例设置中都会显示核心安装进度与“下载游戏核心”按钮；安装完成提示显示在屏幕顶部、半透明且不遮挡启动胶囊。
- 首次进入且尚未准备运行时，先显示清单式准备页面，逐项下载并显示进度：运行时清单、GLFW 桥接与默认渲染器、Java 21 运行时、Java 25 运行时；游戏客户端、资源文件和加载器仍按实例下载。
- 下载页与实例页补充了图标：游戏版本与“游戏”分类使用 PCL 同款草方块；Fabric、Forge、NeoForge 使用各自的官方图标；实例卡片和 Modrinth 项目也显示对应图标。应用内社徽统一使用白底。游戏版本卡片的草方块不再带色块底。
- 实例卡片图标去掉额外的圆形底色，直接显示草方块或各加载器图标。
- 服务器状态页支持单列/双列显示切换：使用“服务器列表”右侧的纯图标按钮；双列模式自动使用紧凑卡片（缩小图标和间距，收起标签、描述、MOTD、全部线路与网页地图入口，并用一行显示在线人数、延迟和版本），主地址复制仍可用，切回单列可查看完整信息。切换结果保存在本机设置中。
- 下载页已接入真实数据：
  - Mojang 版本清单（正式版 / 快照）；
  - Fabric、Forge、NeoForge 加载器版本列表（Fabric Meta、Forge/NeoForge Maven 元数据，支持更换 Minecraft 版本），可创建带加载器信息的实例；
  - Modrinth 的模组、材质包、光影和整合包搜索与文件下载；API 29+ 保存到系统 `Download/HCL/`。
  - 点击 Modrinth 项目进入详情页，版本按 Minecraft 版本折叠（顶部有快捷跳转按钮，点击分组展开/收起）；每个版本显示版本类型、加载器、Minecraft 版本、发布时间与下载量。版本条目不再单独放下载按钮，直接点击版本后弹窗选择兼容的实例（按 Minecraft 版本与加载器筛选；模组只能安装到 Fabric/Forge/NeoForge 实例，光影需要 Iris 或 OptiFine），也可以选择“仅下载”保存到系统 `Download/HCL`；
  - 整合包版本的“下载并导入整合包”会自动下载 `.mrpack` 并导入为新实例；“整合包”页和首页仍支持从设备导入 Modrinth `.mrpack`：读取 `modrinth.index.json` 的 Minecraft 版本、Fabric/Forge/NeoForge 版本与文件列表，下载文件并校验 SHA-1/SHA-512，写入 `overrides/`、`client-overrides/`，然后创建新实例并下载游戏核心；目前不支持 Quilt 与 CurseForge 整合包；
- 应用更新：自动检查更新频率可在设置中下拉选择“每次打开 / 每天 / 每周 / 每月”，移除了旧的“后台检查更新”开关；每天/每周/每月由 WorkManager 定时检查并发送通知，每次打开则在启动时检查；手动检查更新和 SHA-256 校验仍保留，“更新说明”只在检测到新版本后显示。
- 下载源：设置页新增“游戏下载”选项（官方源 / BMCLAPI 镜像），对 Minecraft 版本清单、版本 JSON、客户端、依赖库、资源文件及 Fabric 元数据启用镜像并支持失败回退到官方源；Modrinth、服务器状态和应用更新不受此设置影响。
- 增加了全局未捕获异常日志落盘（保存在应用内部的 `crash/`），设置页的诊断导出会一并打包；游戏启动错误画面和设置页都能生成可通过系统分享面板导出的日志压缩包。
- HCL Node 服务端提供 Android 更新发布与服务器状态：`/`、`/api/health`、`/api/app/android`、`/api/status`、`/downloads/*`。
- 启动内核已接入 HCL：
  - 引入 Millida Launcher 的模块化 `core`（版本、离线账号、安装、运行时清单与启动参数）与 `runtime`（Android 原生宿主、JVM/EGL/输入），作为独立 Gradle 模块；
  - 新增 `:game` 进程的 `GameActivity`，原版、Fabric、Forge 与 NeoForge 实例点击“启动”后会补齐游戏文件、生成离线启动参数并打开游戏画面；JRE、桥接和渲染器由首次运行准备页面预装，游戏文件则由创建实例时的自动下载预装；
  - 启动改用运行时包的 ready-made 窗口层：移植 Millida 的 `PackRuntime`、`PackInputSink` 及其 JNI 桥接类，通过 VMLauncher 启动 JVM、由运行时包绘制 EGL 窗口；之前的 `GameRunner` 自有 Java 17 桥接层在 Minecraft 1.18.2 上会因为 `GLFWVidMode.Buffer` 的 LWJGL API 版本不一致而失败；
  - 为 JVM 补上 `java.library.path`，让运行时包的 GLFW 桥接可以通过 `System.loadLibrary` 找到 `libpojavexec`；
  - 触摸控制：移植 `GameTouchArea` 处理手势/菜单指针/触屏攻击；HCL 叠加层按 FCL 的 MBE 主游戏键位布局，提供左下十字方向键（W/A/S/D，支持组合斜向，不再使用摇杆）、右侧 MBE 十字格动作区（上跳/中跳为 Space、左攻击为鼠标左键、右使用为鼠标右键、下潜行为 Left Shift）、底栏背包（E）/切换副手（F）/丢弃（Q）、左上角 Esc；疾跑（Left Ctrl 锁存）放在左侧功能面板。自由光标模式左侧提供 Shift、Ctrl、Tab、F3 和触摸板（拖动移动光标、轻点左键），右侧保留光标左键/右键按钮。顶部还原 MBE 的左侧快捷键面板与右侧功能面板、聊天（T）、F5 切换视角和暂停按钮；中间新增键盘按钮唤起系统输入法，两个面板内也有键盘按钮。鼠标模式改为 FCL 的 CLICK（绝对，触摸绝对定位并按住左键）与 SLIDE（相对，拖动按位移移动光标、轻点左键），由顶部“绝对鼠标/相对鼠标”按钮切换；两种模式在自由光标下都显示光标，视角/光标仍由游戏鼠标抓取状态自动切换。功能面板没有全屏遮罩，也不是模态，打开时游戏控件仍可使用。顶部“布局”按钮进入编辑模式，可切换编辑游戏键与光标键并保存自定义位置，支持“复位”恢复默认位置。JVM 首帧后自动 arm 输入队列，并在窗口尺寸变化时重新同步；系统返回键改为向游戏发送 Esc；
  - 游玩时可通过游戏真正的鼠标抓取状态自动切换相对鼠标/绝对鼠标模式；也可用右上角按钮手动切换。十字方向键、相对/绝对鼠标切换与自定义布局的完整真机手感验收尚未完成；
  - Fabric 实例启动时通过 Millida `MetaLoaderInstaller` 安装 Fabric profile（版本 ID 形如 `1.18.2-fabric-0.20.1`）和加载器依赖，再走同一套启动流程；
  - Forge/NeoForge 实例启动时使用 `ForgeFamilyInstaller` 下载加载器安装包、依赖库并运行处理器；处理器驱动（`:processors` Gradle 模块）作为 APK 资源打包，由独立的 `:installer` 前台服务进程执行，完成后 `GameActivity` 安装 Forge profile 并用 `ForgeLaunch` 启动。该路径要求 Java 17+；Forge 1.16.5 及更早的旧加载器暂不支持；
  - 接入 SDL3 窗口层：当版本要求 SDL 窗口时，`GameActivity` 通过运行时清单下载 SDL3 组件，把 `InstalledSdl` 传给 `PackRuntime`；新增 Millida 的 `SdlHost`/`SdlInputSink` 和 `org.libsdl.app` Java 胶水；HUD、游戏表面和返回键共用一个委托输入层，在 SDL3 与 GLFW 之间切换。SDL 原生库同样在 Android 17 的 `System.load` 前设为只读；Minecraft 26.3+ 实例可尝试启动（实验，待真机验收）；
  - 按版本自动选择渲染器：使用 Millida `RendererChoice` 规则（当前 GPU 信息取 `UNKNOWN`），Minecraft 26.3+ 的 RenderPearl 以及带 Sodium 系列模组的实例选择 MobileGlues，其余版本保持 Krypton；这修复了 26.4 日志中 Krypton 缺少 `GL33C.glVertexAttribDivisor` 导致的 `No context is current...` 崩溃。26.4 真机复测仍待完成；
  - Forge/NeoForge 成功安装后把 profile 版本写入实例目录的 `.hcl-loader-profile.txt`；下次启动若 profile 可解析且所有处理器生成的依赖文件仍在，则跳过加载器安装并直接启动游戏，否则重新安装加载器；
  - 启动游戏时屏幕中心只显示转圈，不再显示左侧状态文字；出错时才显示原因和日志路径，并提供“分享日志”按钮，将实例日志与诊断信息打包为 zip 交给系统分享面板；设置页也提供“导出诊断日志”。退出游戏 Activity 时结束游戏进程，避免同一进程再次创建 JVM；游戏运行中系统返回键发送 Esc，不直接结束游戏；
  - JRE、桥接、渲染器等运行时文件改存应用**内部存储**（`files/engine`）并由实例共享：Android 链接器不允许从 `/storage/emulated/0/Android/data/...` 加载这些原生库；
  - 为兼容 Android 17 的只读动态库加载要求，`PackRuntime` 在调用 `System.load()` 前会将下载的运行时原生库设为只读并确认不可写，避免 `Attempt to load writable file`；
  - 应用进程在 AndroidManifest 中设置 `android:allowNativeHeapPointerTagging="false"` 和 `android:memtagMode="off"`，与 Millida/Zalith 上游一致；嵌入式 JVM 会改写 native 指针高位，关闭 tagged heap pointer / MTE 后避免 Android 以 `Pointer tag ... was truncated` 直接终止游戏进程；
  - ABI 判断使用应用实际加载的 ABI（`nativeLibraryDir`），而不是 `SUPPORTED_ABIS` 的首项；在带 ARM 转译的 x86_64 模拟器上也能正确识别纯 arm64 包；
  - Java 8 旧版仍会明确提示暂不支持，需继续验证现成窗口层在 Java 8 下的窗口/JRE 行为；
  - 当前仍为实验功能：首次运行会一次性准备运行时，创建实例会下载对应版本的游戏核心，需占用较多存储和流量；MBE 风格触摸控制与新接入的 SDL3 路径尚未在真机上验收；
  - 模拟器验收记录：在 Android 15 x86_64 模拟器（应用以 arm64 + `libndk_translation` 运行）上，Minecraft 1.18.2 + Fabric 0.20.1 已在测试构建中加载资源并进入标题画面。测试构建还需要仅用于 ARM 转译环境的 JVM 参数（`-XX:-UseBlockZeroing`、`-XX:-UseCompressedOops`）、跳过 `FORK` 进程创建方式，以及把 arm64 的 `libz.so` 和启动器环境变量送入转译进程的辅助补丁；这些没有提交到正式源码，真实 arm64 设备上不需要也不应依赖它们。
  - 触摸控制验收记录（同一测试构建）：在标题画面通过触摸光标点击 Singleplayer 进入 Create New World；左上角按钮可在光标/视角模式间切换，视角模式下显示虚拟摇杆和动作键；HUD 的 Esc 与系统返回键可返回标题画面；点击世界创建后已启动“Preparing for world creation”，但受 ARM 转译环境速度限制，本轮未等待世界完整生成/进入。
  - 世界内触摸验收记录（同一测试构建，alpha.14 工作）：为缩短测试时间，使用宿主 Minecraft 1.18.2 服务器预先生成的扁平测试世界，并在 Forge 1.18.2 实例上预置已安装的加载器 profile 标记后用测试构建启动。进入世界后，游戏抓取鼠标，HUD 左上方按钮自动变为“光标”（即当前为视角模式），虚拟摇杆和动作键出现；未手动切换模式。长按摇杆前进并横滑屏幕改变视角后，玩家数据保存为 `Pos=[-5.5,-60,13.968270118330127]`、`Rotation=[19.35000228881836,0]`，相对世界出生点 `[0,-60,0]` 移动约 15 格；按 HUD Esc 后游戏暂停，HUD 自动切回光标模式并显示鼠标指针。世界内跳跃/蹲下/攻击/使用按钮、软键盘输入和真机手感尚未逐项验收。
  - Forge 验收记录（同一测试构建）：在 1.18.2 实例中启动 Forge 40.2.0，加载器依赖下载到 70 项后运行 5 个处理器步骤；`install-1.18.2-forge-40.2.0.log` 以 `[millida] session end: ... returned normally` 结束，随后日志出现 `Launching target 'forgeclient'`、`Forge mod loading, version 40.2.0`、`MinecraftForge v40.2.0 Initialized`，最终进入带 `2 mods loaded` 的 Forge 标题画面。处理器进程同样需要仅用于模拟器的 JVM 参数。
  - NeoForge 冷启动与缓存验收记录（同一测试构建，alpha.13 工作）：在全新实例目录中启动 Minecraft 1.20.1 + NeoForge 47.1.106，首次启动下载基础游戏文件、NeoForge 安装包和依赖库，执行处理器；日志出现 NeoForge 初始化信息，加载屏幕底部显示 `1.20.1-47.1.106`，随后进入游戏引导/标题画面，HCL 触摸 HUD 正常显示。`install-neoforge-1.20.1-47.1.106.log` 以处理器正常返回结束；实例目录随后出现 `.hcl-loader-profile.txt`，内容为 `NeoForge / 1.20.1 / 1.20.1-47.1.106 / neoforge-1.20.1-47.1.106`。第二次启动未出现 `:installer` 进程、缓存文件 mtime 不变，约半分钟后游戏日志出现 `Launching target 'forgeclient'`（`--version neoforge-1.20.1-47.1.106`）与 `NeoForge v47.1.106 Initialized`。该次模拟器测试在测试构建中强制让加载器下载走 Millida 镜像（宿主网络直连 `maven.neoforged.net` 不稳定），正式代码仍保持“直连优先、失败后回退镜像”的策略；

**进行中**

- 在 arm64 真机上验收 Java 17+ 原版、Fabric、Forge 与 NeoForge 的完整启动流程；alpha.18 修复原生库只读加载后，Android 17 真机日志已能越过 System.load 并出现 HUD，但后续静默退出改由 alpha.21 的指针标记修复处理，仍需确认能进入标题画面/游戏内。
- 在 Android 17 真机上复测 HUD 后静默退出的修复（alpha.21）：已根据 `hcl-game.log` 中的 `Pointer tag ... was truncated` 关闭 native heap pointer tagging 与 MTE，待真机确认。
- 在真实 arm64 上继续验收 MBE 风格触摸控制；世界内跳跃/蹲下/攻击/使用按钮、软键盘输入与自定义仍待完善。
- 验证 Forge 的二次启动缓存复用、处理器产物缺失时的重装路径，以及 NeoForge/Forge 在真实 arm64 上的首次安装与处理器执行。
- 继续支持 CurseForge 整合包和 Quilt：当前整合包导入仅支持 Modrinth `.mrpack`，Quilt 启动尚未接入。
- 在 Android 17 真机上复测 Minecraft 26.4：alpha.24 为 26.3+ 切换到 MobileGlues 渲染器，需确认能进入标题画面/游戏内；若仍失败请再次导出诊断日志。
- 在真机上验收游戏内键盘输入、MBE 左右功能面板，以及自由光标模式下绝对/相对鼠标的光标显示与移动手感。
- 在 Android 17 真机上验收新接入的 SDL3 版本（Minecraft 26.3+）以及 Java 8 旧版的原生窗口/JRE 行为；Java 8 暂未放行。
- 把运行时组件下载源从 Millida 上游清单改为 HCL 自建/明确授权的镜像。
- Microsoft OAuth 登录（需要先完成 Azure 应用注册与 Minecraft 的 App ID 白名单审批；申请步骤与限制见 [docs/microsoft-login.md](docs/microsoft-login.md)）。

> 项目采用 **GPL-3.0-only** 并保留上游版权声明。启动内核使用 [Millida Launcher](https://github.com/millida/launcher-mobile)（GPL-3.0-only）的模块化 `core`/`runtime`；其 Android 运行时组件（JRE、渲染器、桥接库）目前从上游 runtime manifest 下载并按 SHA-256 校验，正式发布前需改为 HCL 自建或明确授权的镜像。上游声明、组件来源和商标说明见 [docs/upstream/millida/](docs/upstream/millida/)。

启动引擎的调研结论与分阶段移植计划见 [docs/engine-port.md](docs/engine-port.md)。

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

产物在 `android/app/build/outputs/apk/`。当前源码版本号是 `2.0.0`（versionCode 34）。正式发布前需要配置固定 release keystore。

注意：在当前 Windows 环境下，Gradle 项目路径包含非 ASCII 字符会导致 NDK/CMake 编译 C++ 时崩溃；构建引擎运行时模块时请把仓库放在纯 ASCII 路径下。

默认更新服务地址是 `https://hcl.fengchunye.top`，换服务端时：

```bash
./gradlew assembleRelease -PhclDefaultServerUrl=https://hcl.example.com
```

## HCL 服务端（更新与服务器状态）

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
curl http://127.0.0.1:8787/api/status
```

接口：

| 方法 | 路径 | 说明 |
| --- | --- | --- |
| `GET` | `/` | API 信息 JSON |
| `GET` | `/api/health` | 健康检查 |
| `GET` | `/api/app/android` | Android 更新清单 |
| `GET` | `/api/status` | 海立方 Minecraft 服务器状态（直连 ping + 公共状态服务回退） |
| `GET`/`HEAD` | `/downloads/<file>` | APK 下载 |
| 其他 | `/api/meta`、`/api/chat/*` 等 | 已删除，返回 JSON 404 |

部署到 VPS 的说明见 [deploy/README.md](deploy/README.md)。当前线上地址：`https://hcl.fengchunye.top`。

### 状态页热更新

服务器状态页的列表和文案由 `data/status-servers.json` 提供。每次 `GET /api/status` 都会检查文件内容；服务运行期间修改文件即可生效，不需要重启 Node 服务，也不需要更新 App（客户端下一次 30 秒轮询会自动刷新）。线上文件为 `/opt/hcm/data/status-servers.json`，可直接在宝塔面板的文件编辑器中修改。

文件格式为 `{ "servers": [ ... ] }`（也兼容直接写数组）。每项服务器必须包含 `id`、`name` 和至少一个 `addresses` 地址；地址支持 `label`、`primary`、`probe`。其余文案字段与 `src/config.mjs` 中的 `SERVERS` 相同。

```json
{
  "servers": [
    {
      "id": "vanilla",
      "name": "原版服",
      "type": "Survival",
      "description": "包含 生存/创造，长期开放",
      "versionHint": "推荐 26.4",
      "tags": ["原版", "生存", "创造"],
      "addresses": [
        { "label": "主线路", "address": "mc.haicube.top", "primary": true }
      ],
      "mapUrl": "https://map.haicube.top/survival"
    }
  ]
}
```

- 修改文件后无需执行 `systemctl restart hcm`。
- 如果 JSON 格式或字段有错误，服务会记录一条 warning 并继续使用上一次有效列表；文件不存在时使用 `src/config.mjs` 的内置列表。
- 可通过环境变量 `HCL_STATUS_SERVERS` 指定其他文件路径（相对路径以项目根目录为基准）。

### 发布 Android 更新

```bash
npm run publish:android -- \
  --apk releases/HCL-2.0.0-android.apk \
  --version-code 34 --version-name 2.0.0 \
  --notes "更新内容"
```

脚本会计算 SHA-256 并更新 `public/android-release.json`，随后把清单和 APK 同步到 VPS。

## 目录结构

```
android/                 Android 客户端（Kotlin + Compose）
  app/src/main/java/top/haicube/hcl/
    HclViewModel.kt      账号、实例、下载、更新状态
    data/                更新 API、Mojang/Modrinth API、本地存储
    ui/screens/          InstancesScreen / DownloadsScreen / StatusScreen / BootstrapScreen / SettingsScreen
    work/                后台更新检查与通知
  engine/core/           启动内核纯 Kotlin 逻辑（Millida core，GPL-3.0-only）
  engine/runtime/        启动内核 Android/NDK 运行时（Millida runtime，GPL-3.0-only）
server.mjs               更新与状态服务端
src/                     release 清单解析、服务器状态查询与热更新配置
data/                    status-servers.json（状态页热更新服务器列表）
public/                  android-release.json 与 downloads/
deploy/                  systemd、Nginx/Caddy 配置与部署文档
tests/                   Node 测试
```

## 第三方组件与致谢

- 字体：Fusion Pixel（SIL OFL 1.1）。
- 数据来源：Mojang 版本清单、Modrinth API。
- 图片加载：[Coil 3](https://coil-kt.github.io/coil/)（Apache-2.0），用于显示 Modrinth 项目图标。
- 加载器图标：Fabric 图标来自 [FabricMC/fabric-loader](https://github.com/FabricMC/fabric-loader) 与 fabricmc.net；Forge 图标来自 [files.minecraftforge.net](https://files.minecraftforge.net/)；NeoForge 图标来自 [neoforged/.github art](https://github.com/neoforged/.github/tree/main/art)，© NeoForged team，由 Ridanisaurus 创作，采用 [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/)。图标仅用于标识对应加载器。
- 草方块图标：取自 [Plain Craft Launcher 2](https://github.com/Meloong-Git/PCL) 的 `Images/Blocks/Grass.png`（© PCL 开发者，按 [PCL 存储库合理使用指南](https://github.com/Meloong-Git/PCL/blob/main/LICENCE) 署名）。HCL 与 PCL 无隶属关系；该图标仅用于标识游戏版本。
- 游戏内按键布局：复刻 FCL 的 MBE 主游戏键位（作者：不想取名的阿peng），布局数据来自 [FCL-Team/FCL-Controllers](https://github.com/FCL-Team/FCL-Controllers) 的 `a90a5e03` 控制器（版本 1.9.6，1.9.6 对应 versionCode 24）。HCL 的 Compose 触控层为重新实现，未复制 MBE 的辅助面板、聊天与命令界面。
- SDL3 Java 胶水：`org.libsdl.app` 下的 SDLActivity/SDLAudioManager/SDLControllerManager/SDLInputConnection/HIDDeviceManager 类，版权归 Sam Lantinga 与 SDL 贡献者所有，zlib 许可；经 Millida Launcher 的 Android 适配移植。https://github.com/libsdl-org/SDL
- 启动内核：[Millida Launcher](https://github.com/millida/launcher-mobile) 的 `core`/`runtime`（GPL-3.0-only），以及移植到 `net.millida.launcher` 的现成窗口层代码、`GameTouchArea` 和桥接包装（`CallbackBridge`、`ZLBridge`、`VMLauncher` 等，沿用其 ZalithLauncher2 / PojavLauncher 血统）；其运行时组件同时包含 [ZalithLauncher2](https://github.com/ZalithLauncher/ZalithLauncher2) 等上游的渲染/JRE 组件，详情见 [docs/upstream/millida/THIRD-PARTY.md](docs/upstream/millida/THIRD-PARTY.md)。

Minecraft 是其各自权利人的商标，本项目为非官方粉丝作品。

## 许可证

本项目代码采用 [GPL-3.0](LICENSE)。上游项目、字体和数据来源见 [NOTICE](NOTICE)。更早的 1.x 版本采用 MIT，历史版本不受影响。
