# HaiCubeMobile（HCM）

> 海立方 Minecraft 社的移动端助手：原生 Android 客户端 + HCM 服务端 + PWA 网页版。服务器状态、跨服聊天、内置帮助中心、个性化设置。

![HaiCubeMobile](public/assets/icon-512.png)

## Android 原生应用（主客户端）

主客户端是 **原生 Android 应用**（Kotlin + Jetpack Compose + Material 3），不是 WebView 套壳，也不是“网页安装到桌面”。

- **GitHub**：[Fengchunye/HaiCubeMobile](https://github.com/Fengchunye/HaiCubeMobile)
- **GitHub Releases**：[Fengchunye/HaiCubeMobile releases](https://github.com/Fengchunye/HaiCubeMobile/releases)
- **许可证**：[MIT](LICENSE)
- **APK**：[releases/HaiCubeMobile-1.1.4-android.apk](releases/HaiCubeMobile-1.1.4-android.apk)
- **包名 / 版本**：`top.haicube.hcm`，版本 `1.1.4`（versionCode `6`）
- **系统要求**：Android 8.0+（minSdk 26），compileSdk / targetSdk 37
- **原生界面**：四个底部页面——服务器状态、跨服聊天、帮助中心（完全内置的原生 Compose 页面，离线可读）、设置；支持浅色/深色/跟随系统、六套强调色、像素字体与时间戳。
- **品牌统一**：启动图标（自适应图标、圆形/旧版图标）、通知小图标、页面 Logo 和状态页主视觉均使用海立方 Minecraft 社社徽；默认强调色改为“社徽蓝”，页面、聊天面板和背景统一为蓝白/深海蓝配色。
- **原生聊天**：通过 OkHttp SSE 连接 HCM 服务的 `/api/chat/stream`，仍由 ProxyChat-HCM 桥接真实群服聊天；支持断线重连、未读角标、聊天身份与发送失败提示。当前 VPS 上的 HCM 服务端使用 `demo` 聊天模式，接入真实群服仍需在 Velocity 上配置 ProxyChat-HCM（见下文）。
- **原生更新**：`设置 → 更新与通知` 可手动检查 `/api/app/android`；新版本在应用内下载 APK，校验 SHA-256 后调起系统安装器。也可以开启“后台检查更新”，由 WorkManager 约每 6 小时检查一次并发送系统通知。
- **内置服务器**：默认连接 `https://hcm.fengchunye.top`，首次安装无需填写服务器地址；仍可在“设置 → HCM 服务”里改成其他地址。

> 当前 VPS 的 HCM 服务通过宝塔现有 Nginx 的 `hcm.fengchunye.top` 站点对外提供 HTTPS；证书用 certbot webroot 方式申请（与 `dsh.fengchunye.top` 等域名相同），Node 只监听 `127.0.0.1:8787`。`HCM_CHAT_MODE` 仍是 `demo`，接入真实群服聊天还需要配置 ProxyChat 桥。

原生界面预览（Android 15 模拟器实拍，深色主题）：

| 服务器状态 | 跨服聊天（原生 SSE） |
| --- | --- |
| ![原生状态页](docs/screenshots/android/android-status-dark.png) | ![原生聊天页](docs/screenshots/android/android-chat-dark.png) |
| **帮助中心（原生）** | **设置 · 更新与通知** |
| ![原生帮助中心](docs/screenshots/android/android-help-dark.png) | ![原生更新设置](docs/screenshots/android/android-updates-dark.png) |

浅色主题的原生状态页：`docs/screenshots/android/android-status-light.png`。

安装到 Android 手机：

```bash
adb install releases/HaiCubeMobile-1.1.4-android.apk
```

也可以把 APK 发送到手机后手动允许“安装未知应用”并安装。

> Android 原生端使用 **后台定时检查 + 系统通知**，不是实时 FCM 推送。真正的即时推送需要接入 Firebase Cloud Messaging；目前 Web Push 只用于 PWA 网页版。

### 构建 Android APK

要求：Android SDK platform `android-37.0`、build-tools `37.0.0`，以及带完整 jmods 的 JDK 25（本仓库使用完整 JDK 25 构建）。在 `android/local.properties`（或 `ANDROID_HOME`）配置 SDK：

```properties
sdk.dir=C:/path/to/android-sdk
```

```bash
cd android
./gradlew assembleDebug          # Windows: gradlew.bat assembleDebug
./gradlew assembleRelease        # 生成可安装的 app-release.apk
```

产物：

- `android/app/build/outputs/apk/debug/app-debug.apk`
- `android/app/build/outputs/apk/release/app-release.apk`

默认服务器地址由 `android/app/build.gradle.kts` 的 `hcmDefaultServerUrl` 提供，当前默认是 `https://hcm.fengchunye.top`。以后换域名时可以：

```bash
./gradlew assembleRelease -PhcmDefaultServerUrl=https://hcm.example.com
```

当前 release 构建沿用 debug 签名以便直接侧载。正式分发前请在 `android/app/build.gradle.kts` 配置自己的 release keystore。

### 发布 Android 更新

先在 `android/app/build.gradle.kts` 递增 `versionCode` 与 `versionName` 并构建 APK，然后执行：

```bash
npm run publish:android -- \
  --apk releases/HaiCubeMobile-1.2.0-android.apk \
  --version-code 7 --version-name 1.2.0 \
  --notes "更新内容一" --notes "更新内容二"
```

脚本会把 APK 复制到 `public/downloads/`，计算 SHA-256，并写入 `public/android-release.json`；客户端通过 `GET /api/app/android` 读取。APK 也可直接从 `/downloads/<文件名>` 下载。

## PWA 网页版界面预览

以下截图是网页版界面；Android 原生版沿用同一套 Material 3 视觉风格，但使用原生组件。

| 服务器状态 | 跨服聊天 |
| --- | --- |
| ![服务器状态（深色）](docs/screenshots/status-dark.png) | ![跨服聊天](docs/screenshots/chat-dark.png) |
| **帮助文档** | **设置** |
| ![帮助文档](docs/screenshots/docs-dark.png) | ![设置](docs/screenshots/settings-dark.png) |

浅色主题下的状态页：`docs/screenshots/status-light.png`。

更新与推送：

| 更新与通知 | 应用内更新对话框 |
| --- | --- |
| ![更新与通知](docs/screenshots/settings-updates.png) | ![更新对话框](docs/screenshots/update-dialog.png) |

## PWA 网页版功能

- **服务器状态**：用 Minecraft 服务器列表协议直连探测原版服、模组服、哈皮列车与小游戏合集服；直连失败时自动回退到 mcstatus.io / mcsrvstat.us。卡片展示在线状态、玩家数、版本、直连延迟、MOTD、服务器图标与全部线路，可一键复制地址，状态每 15/30/60 秒自动刷新，离线时显示上次缓存。
- **跨服聊天**：还原 Minecraft 聊天栏的观感与交互，支持玩家名着色、进服/退服/系统消息、像素字体、可选时间戳、发送中状态、发送失败重试提示、断线自动重连、未读数角标与回到底部按钮。默认是本地演示对话，可以通过聊天桥接入真实游戏聊天。
- **帮助文档**：内嵌 [docs.haicube.top](https://docs.haicube.top/)，带“下载游戏、服务器地址、登录教程、跨服聊天、服务器菜单、传送系统、领地系统”快捷入口、刷新、外部打开和加载失败兜底。
- **设置**：浅色/深色/跟随系统；海盐、草绿、钻石、紫晶、熔岩、樱花六套 Material 风格主题色；自动刷新间隔；游戏 ID；聊天时间戳与像素字体开关；可选的服务访问令牌；安装到桌面；开源许可；恢复默认设置。
- **PWA**：可安装到 Android / iOS / 桌面，带应用图标、Maskable 图标、快捷方式和离线应用外壳。底部 Dock 栏在四个界面之间切换并保留各页状态。
- **更新与推送**：应用内检查更新、更新说明对话框、Service Worker 热更新；可选的 Web Push 更新通知、测试通知和带管理员令牌的发布推送。

## PWA 与 HCM 服务端

要求 **Node.js 22 或更高版本**。先安装依赖（Web Push 使用 `web-push`），再启动：

```bash
cd HaiCubeMobile
npm install
npm start
```

打开 <http://127.0.0.1:8787>。

```bash
# 可选：换端口
PORT=9000 npm start

# 让同一局域网内的手机访问（Windows PowerShell 用 $env:HOST='0.0.0.0'）
HOST=0.0.0.0 npm start
```

> 在手机上安装为 PWA、启用 Service Worker 离线缓存，需要通过 **HTTPS** 或 `localhost` 访问。局域网 `http://192.168.x.x:8787` 可以正常使用网页版，但浏览器不会启用完整的安装/离线能力。正式部署建议放在 Caddy、Nginx 等 HTTPS 反向代理后面。

### 部署到 VPS

Android 原生客户端和 PWA 都需要一个手机可访问的 HCM 服务。VPS 部署清单、Caddy HTTPS、systemd、ProxyChat 同机/异机配置、APK 更新发布和安全事项见 [deploy/README.md](deploy/README.md)。标准结构是反向代理监听 80/443 → 转发到 `127.0.0.1:8787` 的 Node 进程，`8787` 和 ProxyChat 的 `3214` 都不对公网开放。当前 VPS 的 80/443 被现有 Nginx/宝塔站点占用，所以新增了域名 `hcm.fengchunye.top` 的 Nginx vhost（文件也已收录在 [deploy/nginx-hcm.fengchunye.top.conf](deploy/nginx-hcm.fengchunye.top.conf)），并用 certbot webroot 申请证书；临时也可以直接公开 `8787`，但那是明文 HTTP，不推荐。

运行测试：

```bash
npm test
```

## 聊天：演示模式与 ProxyChat 适配

首次启动时 `HCM_CHAT_MODE=demo`，聊天栏中的 Alex、方块君等消息来自本地模拟，界面上会明确标注“演示模式”。这样不用先搭服务器就能体验完整界面和实时链路。

真实聊天已针对群服互通插件 [Railgun19457/ProxyChat](https://github.com/Railgun19457/ProxyChat) 做了适配。仓库内的 `bridge/proxychat-hcm/` 是基于上游 `0.1.1` 的兼容分支，预编译 JAR 位于 [bridge/dist/ProxyChat-0.1.1-hcm.1.jar](bridge/dist/ProxyChat-0.1.1-hcm.1.jar)。链路如下：

```
玩家聊天 / 进出服 ──► ProxyChat-HCM（Velocity）──POST /api/chat/ingest──► HCM 服务 ──SSE──► 手机
手机 ──POST /api/chat/messages──► HCM 服务 ──POST /hcm/outbound──► ProxyChat-HCM ──► 所有在线玩家
```

桥接分支只新增 `[hcm]` 配置段和本地监听端口，ProxyChat 自己的过滤、路由、MiniMessage 格式、`/at` 逻辑都不变。

### 安装 ProxyChat-HCM

1. 停止 Velocity，删除旧的 `plugins/ProxyChat-*.jar`，把 [ProxyChat-0.1.1-hcm.1.jar](bridge/dist/ProxyChat-0.1.1-hcm.1.jar) 放进 `plugins/`。插件 ID 仍为 `proxychat`，**不要同时保留旧 JAR**。
2. 编辑 `plugins/proxychat/config.toml`，在文件末尾加入（或修改）：

   ```toml
   [hcm]
   enabled = true
   base-url = "http://127.0.0.1:8787"
   token = "换成一串足够长的随机字符串"
   listen-host = "127.0.0.1"
   listen-port = 3214
   heartbeat-seconds = 20
   timeout-ms = 3000
   forward-chat = true
   forward-join-leave = true
   format = "<gray>[HCM]</gray> <white><{player}></white> <white>{message}</white>"
   ```

3. 在 HCM 的 `.env` 中开启桥接，令牌与 `[hcm] token` 保持一致：

   ```dotenv
   HCM_CHAT_MODE=bridge
   HCM_CHAT_OUTBOUND_URL=http://127.0.0.1:3214/hcm/outbound
   HCM_CHAT_BRIDGE_TOKEN=换成一串足够长的随机字符串
   ```

4. 重启 HCM 服务和 Velocity。聊天页顶部应显示“已连接”，ProxyChat 日志中会出现 `HCM bridge listening on 127.0.0.1:3214`。用游戏或 `curl` 验证：

   ```bash
   curl -X POST http://127.0.0.1:3214/hcm/outbound \
     -H "Authorization: Bearer <token>" -H "Content-Type: application/json" \
     -d '{"type":"hcm.chat.outbound","message":{"id":"test-1","player":"Misaka","text":"hello"}}'
   ```

说明：

- `listen-host` / `listen-port` 只在 Velocity 启动时读取；其余 `[hcm]` 字段可通过 `/proxychat reload` 重载。首次把 `enabled` 从 `false` 改为 `true` 后需要重启代理。
- HCM 与 Velocity 不在同一台机器时，`base-url` 要改成 Velocity 能访问到的 HCM 地址，`HCM_CHAT_OUTBOUND_URL` 要改成 HCM 能访问到的 Velocity 地址；跨公网时建议使用 HTTPS/内网隧道。
- 实际转发到 HCM 的是 ProxyChat 规则**已经允许转发**的消息（`chat.enabled=true`、发送路由允许、未命中聊天过滤、`chat.format` 非空）。`forward-join-leave` 只同步首次进服和离服；子服切换通知暂不同步到 HCM。
- `format` 决定 HCM 消息进入游戏时的显示格式，支持 MiniMessage；`{player}` 和 `{message}` 会自动做防注入转义。HCM 消息会广播给所有在线玩家，不经过 ProxyChat 的子服发送/接收路由。
- 如果使用其他游戏侧桥（Paper、Fabric、自研脚本等），仍可按下文的通用 HTTP 协议接入。

### 构建 ProxyChat-HCM

需要 JDK 17+。预编译 JAR 已随仓库提供，通常不需要重新构建：

```bash
cd bridge/proxychat-hcm
./gradlew clean build        # Windows: gradlew.bat clean build
# 产物：build/libs/ProxyChat-0.1.1-hcm.1.jar
```

## 配置

复制 `.env.example` 为 `.env` 后修改。

| 变量 | 默认值 | 说明 |
| --- | --- | --- |
| `HOST` | `127.0.0.1` | 监听地址。局域网/公网访问设为 `0.0.0.0`。 |
| `PORT` | `8787` | HTTP 端口。 |
| `HCM_STATUS_TTL_MS` | `25000` | 服务端状态缓存时间。 |
| `HCM_CHAT_MODE` | `demo` | `demo` 或 `bridge`。 |
| `HCM_CHAT_OUTBOUND_URL` | 空 | `bridge` 模式必填：HCM 把消息 POST 到游戏侧桥的地址。 |
| `HCM_CHAT_BRIDGE_TOKEN` | 空 | `bridge` 模式必填：HCM 与游戏侧桥共用的共享令牌。 |
| `HCM_CLIENT_TOKEN` | 空 | 可选：客户端发送聊天前必须提供的访问令牌。公开部署时强烈建议设置。 |
| `HCM_ADMIN_TOKEN` | 空 | 可选：设置后允许调用 `POST /api/admin/announce` 广播更新推送；`npm run publish:update` 也用它发送通知。 |
| `HCM_VAPID_PUBLIC_KEY` / `HCM_VAPID_PRIVATE_KEY` | 空 | 可选：自定义 Web Push VAPID 密钥；留空时首次启动会自动生成并保存到 `data/vapid.json`。 |
| `HCM_VAPID_SUBJECT` | `mailto:admin@haicube.top` | 可选：VAPID 联系邮箱。 |
| `HCM_DATA_DIR` | `./data` | 保存聊天历史（bridge 模式）、Web Push 订阅与 VAPID 密钥的目录。 |
| `HCM_RATE_LIMIT` | 开启 | 设为 `off` 可关闭单 IP 发消息限流（仅建议本地/内网使用）。 |

### 自定义桥接协议（其他游戏侧桥）

开启桥接模式：

```dotenv
HCM_CHAT_MODE=bridge
HCM_CHAT_OUTBOUND_URL=http://127.0.0.1:9000/hcm/outbound
HCM_CHAT_BRIDGE_TOKEN=换成一串足够长的随机字符串

# 可选：客户端发送聊天时需要填写的令牌
HCM_CLIENT_TOKEN=另一串随机字符串
```

ProxyChat-HCM 就是按下面的协议实现的。如果使用自己的游戏侧桥，需要实现以下三个动作：

**1. 接收 HCM 发出的游戏内消息**

HCM 会向 `HCM_CHAT_OUTBOUND_URL` 发送：

```http
POST /hcm/outbound HTTP/1.1
Authorization: Bearer <HCM_CHAT_BRIDGE_TOKEN>
Content-Type: application/json

{
  "type": "hcm.chat.outbound",
  "message": {
    "id": "ff19404ef777:12",
    "player": "Misaka",
    "text": "大家好",
    "ts": 1797273000000
  }
}
```

桥接端把 `message.text` 以 `message.player` 的身份送进游戏聊天（例如 Velocity `PlayerChatEvent` 广播、Paper 的 `AsyncChatEvent` 广播，或经过校验后使用 RCON `tellraw`）。返回任意 2xx 表示成功；HCM 收到非 2xx 或超时会告知客户端“消息没有发送”，不会把消息伪造成已发送。

**2. 把游戏内消息发给 HCM**

桥接端调用 HCM 的 `POST /api/chat/ingest`（同样带 `Authorization: Bearer <HCM_CHAT_BRIDGE_TOKEN>`，也支持 `x-bridge-token` 请求头）：

```http
POST /api/chat/ingest HTTP/1.1
Authorization: Bearer <HCM_CHAT_BRIDGE_TOKEN>
Content-Type: application/json

{
  "kind": "chat",
  "player": "Alex",
  "text": "有人一起去下界吗？",
  "server": "可选：生存服",
  "id": "可选：桥接端自己生成的消息唯一 ID"
}
```

`kind` 可为 `chat`、`join`、`leave`、`system`。`join` / `leave` 的 `text` 可省略，HCM 会自动显示为“加入了游戏”/“离开了游戏”；`system` 不需要 `player`。`server` 是可选的服务器别名，聊天栏会显示为 `[生存服] <Alex> ...`。`id` 是可选的去重键：如果桥接端把 HCM 自己发出的消息回显回来，请原样带回 HCM 出站请求里的 `message.id`，HCM 会自动去重，不会重复显示。推荐直接把 HCM 出站的消息排除在回传之外。

**3. 心跳（推荐，每 20–30 秒一次）**

```http
POST /api/chat/heartbeat HTTP/1.1
Authorization: Bearer <HCM_CHAT_BRIDGE_TOKEN>
```

HCM 在最近 75 秒内收到过心跳、入站消息或成功出站时，聊天页会显示“已连接”；否则显示“等待聊天桥”。不在线时仍允许尝试发送，便于观察出站失败提示。

聊天历史最多保留 250 条，并写入 `data/chat-history.json`（`bridge` 模式）。SSE 使用 `Last-Event-ID` 和实例游标，服务重启后客户端会自动重置并补发当前历史。

### 反向代理示例（Nginx）

```nginx
location /api/chat/stream {
    proxy_pass http://127.0.0.1:8787;
    proxy_http_version 1.1;
    proxy_set_header Connection "";
    proxy_set_header Host $host;
    proxy_buffering off;
    proxy_cache off;
    proxy_read_timeout 1h;
}

location / {
    proxy_pass http://127.0.0.1:8787;
    proxy_set_header Host $host;
    proxy_set_header X-Forwarded-For $proxy_add_x_forwarded_for;
}
```

聊天是 Server-Sent Events 长连接，务必关闭该路径的代理缓冲，并给足读超时。

## PWA 热更新与 Web Push

> Android 原生客户端的应用内 APK 更新与后台更新通知见上文“Android 原生应用”和“发布 Android 更新”。下面的内容适用于 PWA 网页版。

HCM 把前端资源（HTML/CSS/JS/图标/字体）当作可热更新的 PWA 应用外壳，修改版本后无需重新安装：

1. 运行发布脚本，写入新的版本清单、客户端版本标记并更新 Service Worker 缓存版本：

   ```bash
   npm run publish:update -- --version 1.0.1 \
     --notes "新增 xxx" --notes "修复 xxx"
   ```

   脚本会更新：

   - `public/app-release.json`：`/api/app/version` 的返回值（version、build、发布时间、更新说明）。
   - `public/version.js`：当前客户端加载的版本标记 `window.__HCM_RELEASE__`。
   - `public/sw.js`：`CACHE_NAME` 自动变为 `hcm-shell-v<version>-<build>`，浏览器因此安装新的 Service Worker。
   - `package.json`：版本号保持一致。

2. 已打开的 HCM 会在启动、每 15 分钟以及回到前台时请求 `/api/app/version`。发现新版本后会弹出更新对话框，展示更新说明；用户点击“立即更新”时，页面会触发新的 Service Worker 安装、发送 `SKIP_WAITING` 并刷新到新版本。也可以在“设置 → 更新与通知”里手动检查更新。
3. 更新对话框可以“稍后”关闭；同一个 build 不会反复打扰，新的 build 会再次提示。

其他参数：`--notes-file <文件>` 从文本文件逐行读取更新说明；`--title` 自定义标题；`--no-notify` 只发布不推送；`--url` 添加发布链接。对于只修改代理/服务端代码的发布，仍需重启对应进程；前端热更新不需要重启 Node 服务。

### Web Push 更新通知

1. 在 `.env` 里设置管理员令牌（以及可选的 VAPID 覆盖密钥）：

   ```dotenv
   HCM_ADMIN_TOKEN=一串足够长的随机字符串
   HCM_VAPID_SUBJECT=mailto:you@example.com
   ```

   如果不提供 VAPID 密钥，HCM 首次启动时自动生成一对并写入 `data/vapid.json`。

2. 在 HCM 的“设置 → 更新与通知”里打开“更新推送”，浏览器会请求通知权限；开启后可以点击“发送测试通知”验证。订阅信息保存在 `data/push-subscriptions.json`，失效订阅（HTTP 404/410）会自动清理。
3. 之后运行 `npm run publish:update -- --version 1.1.0 --notes "..."`。如果 `.env` 中设置了 `HCM_ADMIN_TOKEN`，脚本会自动调用 `POST /api/admin/announce` 推送更新通知；没有管理员令牌时默认只发布、不推送，也可以显式加 `--notify`（仍需要令牌）。
4. 不经过发布脚本时，也可以手动触发：

   ```bash
   curl -X POST http://127.0.0.1:8787/api/admin/announce \
     -H "Authorization: Bearer $HCM_ADMIN_TOKEN" \
     -H "Content-Type: application/json" \
     -d '{}'
   ```

   请求体可选 `{ "title": "…", "body": "…" }` 覆盖通知标题/正文。发布脚本使用的服务地址默认为 `http://127.0.0.1:8787`，可以通过环境变量 `HCM_URL` 或 `PORT` 调整。

5. 点击系统通知会打开或聚焦 HCM，并触发一次更新检查（`/?update=1#/status`）。Service Worker 已实现 `push`、`notificationclick` 和 `SKIP_WAITING` 消息。

> Web Push 需要 **HTTPS**（`localhost` 除外）、用户允许通知、浏览器可访问其推送服务（Chrome/Edge 使用 FCM、Firefox 使用 Mozilla Push、Safari 使用 Apple Push）。iOS Safari 需要先把 HCM“添加到主屏幕”后才支持 Web Push。当前实现的是 PWA 的 Web Push；如果以后用 Capacitor 等封装成原生安装包并希望走 APNs/FCM，需要再增加原生推送通道。

## API 一览

| 方法 | 路径 | 说明 |
| --- | --- | --- |
| `GET` | `/api/health` | 健康检查。 |
| `GET` | `/api/meta` | 应用信息、链接、聊天模式与令牌要求。 |
| `GET` | `/api/app/version` | 最新 PWA 发布清单（version、build、发布时间、更新说明），用于网页版检查更新。 |
| `GET` | `/api/app/android` | 最新 Android APK 发布清单（versionCode、versionName、apkUrl、sha256、size、更新说明），没有发布时返回 404。 |
| `GET` | `/api/push/config` | 获取 VAPID 公钥与订阅状态。 |
| `POST` | `/api/push/subscribe` | 保存浏览器 `PushSubscription`（endpoint、keys、expirationTime）。 |
| `POST` | `/api/push/unsubscribe` | 取消订阅，参数 `{ id }` 或 `{ endpoint }`。 |
| `POST` | `/api/push/test` | 向指定订阅发送一条测试通知，参数 `{ id }`。 |
| `POST` | `/api/admin/announce` | 需要 `HCM_ADMIN_TOKEN`；向全部订阅广播更新通知，可选 `{ title, body }`。 |
| `GET` | `/api/status` | 服务器状态。`?refresh=1` 强制刷新。 |
| `GET` | `/api/chat/messages` | 当前聊天快照（实例 ID、游标、消息、桥状态）。 |
| `GET` | `/api/chat/stream` | SSE 事件流；参数 `after`、`instance`，也支持 `Last-Event-ID`。 |
| `GET` | `/api/chat/status` | 聊天模式与桥在线状态。 |
| `POST` | `/api/chat/messages` | 发送聊天 `{ player, text, clientId? }`；若设置了 `HCM_CLIENT_TOKEN` 需要 `Authorization: Bearer …`。 |
| `POST` | `/api/chat/ingest` | 游戏侧桥写入消息。仅 `bridge` 模式，需桥令牌。 |
| `POST` | `/api/chat/heartbeat` | 游戏侧桥心跳。仅 `bridge` 模式，需桥令牌。 |

聊天校验：消息最多 500 字符；游戏 ID 最多 24 字符，不允许 `<`、`>`、`/`、`\`；客户端聊天不允许以 `/` 或 `／` 开头（避免把移动端聊天当作服务器指令通道）。单个 IP 默认 10 秒最多 20 条且间隔不少于 350ms。

## 安全说明

- 默认只监听 `127.0.0.1`，不向局域网/公网暴露。
- 默认未设置 `HCM_CLIENT_TOKEN`，任何能访问服务的人都能发送聊天；**公开部署前务必设置**，并放在 HTTPS 之后。
- 默认未设置 `HCM_ADMIN_TOKEN`，`/api/admin/announce` 会返回 503；公开部署时请把它与 `HCM_CLIENT_TOKEN` 分开设置，并只通过 HTTPS 调用。
- 聊天桥令牌只保存在服务端环境变量中，不会出现在前端页面或 API 响应里。PWA 的“服务访问令牌”保存在本机浏览器，Android 原生版本的令牌保存在应用私有 DataStore 中，均指 `HCM_CLIENT_TOKEN`。
- VAPID 私钥保存在 `data/vapid.json`（可通过环境变量覆盖）；该文件与 `data/push-subscriptions.json`、`.env` 一样属于敏感数据，已被 `.gitignore` 忽略，不要提交到版本库，并注意备份/文件权限。
- Push 订阅 ID 由 endpoint 的 SHA-256 前缀生成，`/api/push/test` 只允许向已保存的订阅发送，不能指定任意 URL。
- 聊天内容在写入 DOM 时全部使用 `textContent`，服务器返回的状态文本、MOTD、服务器名也经过转义。
- 页面带有 CSP、`X-Content-Type-Options`、`Referrer-Policy` 等安全响应头；`frame-ancestors 'none'` 禁止被其他站点嵌入。
- Android 更新包会校验发布清单中的 SHA-256 后再交给系统安装器；系统仍会要求用户允许 HCM 安装未知应用。APK 下载与更新清单走 HTTP(S)，正式部署建议全程 HTTPS。
- 本文档不包含任何真实服务器凭据，`.env` 与 `data/` 已加入 `.gitignore`。

## 项目结构

```
HaiCubeMobile/
├── server.mjs              # Node HTTP 服务：静态资源、API、SSE、桥接端点
├── src/
│   ├── config.mjs          # 应用、链接与服务器分组配置
│   ├── status.mjs          # Minecraft 协议 ping、公共接口回退、状态缓存
│   ├── chat.mjs            # 聊天状态机：演示模式、桥接模式、校验、去重、历史
│   ├── release.mjs         # 读取 PWA / Android 发布清单，提供最新版本信息
│   └── push.mjs            # Web Push 订阅、VAPID 密钥、测试通知与广播
├── android/                # 原生 Android 客户端（Kotlin + Jetpack Compose）
│   ├── app/src/main/java/top/haicube/hcm/
│   │   ├── data/           # 设置、API 客户端、JSON 解析与模型
│   │   ├── ui/             # HcmApp、主题、四个原生页面与更新对话框
│   │   ├── work/           # WorkManager 后台更新检查与系统通知
│   │   └── util/           # 时间格式化、剪切板、APK 安装辅助
│   ├── app/src/main/res/   # 图标、Fusion Pixel 字体、主题资源
│   └── gradlew / gradlew.bat
├── public/
│   ├── index.html          # 单页应用外壳
│   ├── app.css             # Material 3 风格设计系统与响应式样式
│   ├── boot.js             # CSP 友好的首屏主题引导
│   ├── app-release.json    # 最新发布元数据（由 publish-update 生成）
│   ├── version.js          # 当前客户端版本标记（由 publish-update 生成）
│   ├── android-release.json # Android APK 更新清单（由 publish-android 生成）
│   ├── downloads/          # 对外提供的 Android APK
│   ├── sw.js               # Service Worker（应用外壳离线缓存）
│   ├── manifest.webmanifest
│   ├── js/                 # 无构建步骤的原生 ES 模块
│   └── assets/             # 图标、聊天像素背景、Fusion Pixel 字体及许可
├── tests/                  # Node 内置测试运行器的单元/集成测试
├── branding/emblem.png     # 海立方 Minecraft 社社徽源文件（2048×2048）
├── scripts/make-icons.py   # 用 Pillow 从社徽生成 Android/PWA 图标
├── scripts/publish-update.mjs # 发布热更新并触发 Web Push 通知
├── scripts/publish-android.mjs # 发布 Android APK 与更新清单
├── releases/               # APK 交付副本（也作为 publish-android 的输入）
├── deploy/                 # VPS 部署：Caddyfile、systemd 单元、生产环境示例与步骤
├── bridge/
│   ├── proxychat-hcm/      # ProxyChat 0.1.1 + HCM 双向桥源码（Gradle 工程）
│   └── dist/               # 预编译的 ProxyChat-0.1.1-hcm.1.jar
└── .env.example
```

## 自定义

- **服务器分组 / 探测地址 / 文档与官网链接**：`src/config.mjs`。
- **主题色**：`public/js/store.js` 的 `ACCENTS`。前端根据选中的种子色自动推导 Material 风格的明暗色阶。
- **新增界面**：在 `public/index.html` 增加 `.view[data-view]`，在 `public/js/app.js` 的 `VIEW_NAMES` / `createView` 中注册，并在 Dock 加一个链接。
- **发布新版本**：修改前端后运行 `npm run publish:update -- --notes "…"`；如新增了静态文件，记得把它加入 `public/sw.js` 的 `SHELL_ASSETS`。
- **发布 Android 新版本**：在 `android/app/build.gradle.kts` 递增 `versionCode` / `versionName`，构建后用 `npm run publish:android -- ...` 发布；客户端通过 `/api/app/android` 获取更新。
- **Android 主题与页面**：在 `android/app/src/main/java/top/haicube/hcm/ui/theme/Theme.kt` 调整强调色；页面在 `ui/screens/`，底部 Dock 在 `ui/HcmApp.kt`。
- **重新生成图标**：`python scripts/make-icons.py`（需要 Pillow）。高分辨率社徽源文件为 `branding/emblem.png`，脚本会同时生成 PWA 图标、Android 各密度图标、自适应前景/单色图标、通知小图标和页面 Logo。

## 已知限制

- 真实聊天需要安装 ProxyChat-HCM（或自行实现通用桥接协议）；在配置之前保持演示模式。ProxyChat-HCM 当前只同步首次进服与离服，不同步子服切换通知。
- 公共状态查询接口是第三方服务，可能限流或返回空列表；直连协议探测优先。
- 状态页展示的版本、MOTD、延迟以最后一次成功探测为准；回退公共接口时不展示直连延迟（显示为 `—`），以免误导。
- PWA 的帮助文档仍通过 `iframe` 内嵌 docs.haicube.top（离线时不可用）；Android 端帮助中心已改为 APK 内置内容，离线可读，不再打开 WebView 或外部网站。
- Web Push 需要 HTTPS、浏览器通知权限和可访问的浏览器推送服务；iOS 需要先安装到主屏幕。
- Android 原生端目前使用 WorkManager 后台定时检查（约每 6 小时）+ 系统通知，不是实时 FCM 推送；真正的即时推送需要接入 Firebase Cloud Messaging。iOS 原生客户端尚未实现。
- Android 更新需要用户允许 HCM 安装未知应用；当前 release APK 使用 debug 签名，仅适合侧载测试，正式分发需改用独立 release 签名。
- `publish:update` 的“热更新”只覆盖前端资源；Node 服务端代码或环境变量变更仍需重启服务。
- 图片/表情、私聊、指令执行、聊天记录搜索暂未实现。
- HCM 是非官方粉丝作品，与 Mojang Studios / Microsoft 无关；Minecraft 是其各自权利人的商标。

## 许可证与第三方组件

- **项目代码**：MIT License，Copyright (c) 2026 Fengchunye，详见 [LICENSE](LICENSE)。

- **Fusion Pixel Font**：TakWolf，SIL Open Font License 1.1（许可全文见 `public/assets/licenses/OFL-fusion-pixel.txt`）。
- **Lucide Icons**：部分界面图标线条参考 Lucide 图标集，ISC License（见 `public/assets/licenses/ISC-lucide.txt`）。
- **ProxyChat**：Railgun19457，MIT License；HCM 适配分支源码位于 `bridge/proxychat-hcm/`，上游项目 <https://github.com/Railgun19457/ProxyChat>。
- **web-push**：MIT License，用于发送 VAPID Web Push 通知。
- 服务器状态公共回退：mcstatus.io、mcsrvstat.us。
- 帮助文档与官网内容版权归海立方 Minecraft 社及原文档作者所有。
