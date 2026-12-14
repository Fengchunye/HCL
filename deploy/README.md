# 部署到 VPS

目标：在一台 Ubuntu/Debian VPS 上运行 HCM 服务端，通过 Caddy 提供 HTTPS，供 Android 原生客户端和 PWA 使用。

```
Android / PWA ──HTTPS──► Caddy :443 ──► HCM Node :8787（仅本机）
                                              │
                ProxyChat-HCM ◄──HTTP POST────┘  (HCM 出站)
                ProxyChat-HCM ──HTTPS POST /api/chat/ingest──► HCM
```

HCM 本身很轻（一个 Node 进程，几百 MB 内存以内）；如果 Velocity 和游戏服务器也放在同一台 VPS，需要另外按 Velocity/后端服计算内存和 CPU。

## 当前 VPS 的实际部署

`hcm.fengchunye.top` 的 DNS 已指向 `103.97.178.176`，当前使用了与 `dsh.fengchunye.top` 相同的做法：

- 在宝塔的 Nginx vhost 目录新增 `/www/server/panel/vhost/nginx/hcm.fengchunye.top.conf`，其中 HTTP 80 负责 ACME challenge 和跳转 HTTPS，HTTPS 443 反向代理到 `127.0.0.1:8787`，SSE 路径关闭缓冲。
- 用 certbot webroot（`/www/wwwroot/acme`）申请 `hcm.fengchunye.top` 的 Let's Encrypt 证书，证书在 `/etc/letsencrypt/live/hcm.fengchunye.top/`，续期 hook 会 reload 宝塔 Nginx。
- HCM Node 通过 systemd 运行在 `/opt/hcm`，`.env` 中 `HOST=127.0.0.1`、`HCM_URL=https://hcm.fengchunye.top`；UFW 不再放行 8787。
- 对外地址：`https://hcm.fengchunye.top`。

## 需要的条件

- 一个域名，例如 `hcm.example.com`，A/AAAA 记录指向 VPS。
- VPS 安全组/防火墙放行 `80/tcp`、`443/tcp`（SSH 端口按你现有设置保留）。
- Node.js 22 或更高版本、Caddy（推荐，自动 HTTPS）。
- **不要**把 `8787` 或 ProxyChat 的 `3214` 暴露到公网。`8787` 只监听 `127.0.0.1`，`3214` 只允许 HCM 所在机器访问。
- 如果 VPS 位于中国大陆，域名通过 80/443 提供 HTTP(S) 通常需要 ICP 备案；否则请用香港/海外 VPS，或按你的实际情况选择合规线路。

## 1. 安装 Node.js 和 Caddy

以 Ubuntu/Debian 为例（使用 NodeSource 22.x 和 Caddy 官方 apt 源；如果已经安装可跳过对应步骤）：

```bash
curl -fsSL https://deb.nodesource.com/setup_22.x | sudo -E bash -
sudo apt-get install -y nodejs rsync
node -v   # 应 >= 22

sudo apt-get install -y debian-keyring debian-archive-keyring apt-transport-https curl
curl -1sLf 'https://dl.cloudsmith.io/public/caddy/stable/gpg.key' \
  | sudo gpg --dearmor -o /usr/share/keyrings/caddy-stable-archive-keyring.gpg
curl -1sLf 'https://dl.cloudsmith.io/public/caddy/stable/debian.deb.txt' \
  | sudo tee /etc/apt/sources.list.d/caddy-stable.list
sudo apt-get update
sudo apt-get install -y caddy
```

如果 Caddy 已经用别的方式安装，只需使用本仓库的 [Caddyfile](Caddyfile) 配置即可。

## 2. 创建用户和目录

```bash
sudo useradd --system --create-home --home-dir /opt/hcm --shell /usr/sbin/nologin hcm
sudo mkdir -p /opt/hcm /var/lib/hcm
sudo chown -R hcm:hcm /opt/hcm /var/lib/hcm
```

把项目上传到 VPS（在本地项目目录执行；`hcm@VPS_IP` 换成你的登录用户）：

```bash
rsync -av --delete \
  --exclude node_modules --exclude .git --exclude android/app/build --exclude android/.gradle \
  ./ hcm@VPS_IP:/opt/hcm/
```

也可以直接 `git clone` 到 `/opt/hcm`，但要确保 `.env`、`data/` 不在版本库中。接下来在 VPS 上：

```bash
cd /opt/hcm
sudo -u hcm npm ci --omit=dev
```

## 3. 配置 `.env`

```bash
cd /opt/hcm
sudo -u hcm cp deploy/env.production.example .env
sudo -u hcm nano .env
sudo chmod 600 .env
```

至少修改：

- `HCM_CHAT_BRIDGE_TOKEN`：与 ProxyChat 插件 `[hcm] token` 一致。
- `HCM_CHAT_OUTBOUND_URL`：先确认 ProxyChat 插件所在位置（见下文）。
- 建议设置 `HCM_CLIENT_TOKEN`，否则任何能访问网站的人都可以发送聊天。
- 设置 `HCM_ADMIN_TOKEN`，用于管理公告和 PWA 更新推送。
- `HCM_VAPID_SUBJECT` 改成你的邮箱。

> 如果还没配置好 ProxyChat，可以先把 `HCM_CHAT_MODE=demo` 启动服务，验证状态页和 Android 客户端连接，再接聊天桥。切到 `bridge` 必须提供桥令牌和出站地址。

## 4. 配置 systemd

```bash
sudo cp deploy/hcm.service /etc/systemd/system/hcm.service
sudo systemctl daemon-reload
sudo systemctl enable --now hcm
sudo systemctl status hcm --no-pager
sudo journalctl -u hcm -n 50 --no-pager
```

本机冒烟检查：

```bash
curl -fsS http://127.0.0.1:8787/api/health
```

## 5. 配置 Caddy 和 HTTPS

1. 先确认域名 A/AAAA 记录已指向 VPS，且 80/443 已放行。
2. 复制配置并替换域名：

```bash
sudo cp /opt/hcm/deploy/Caddyfile /etc/caddy/Caddyfile
sudo nano /etc/caddy/Caddyfile   # 把 hcm.example.com 改成真实域名
sudo systemctl reload caddy
```

Caddy 会自动申请证书并处理 HTTP→HTTPS。`flush_interval -1` 已用于避免 SSE 聊天流被缓冲。

如果域名使用 Cloudflare 代理，Caddy 的 HTTP-01 证书申请可能失败；最简单是把该记录设为“仅 DNS”（关闭橙色云代理），或改用 Cloudflare 源证书/ DNS 验证。Cloudflare 代理下还需确认不会缓冲 SSE。

验证：

```bash
curl -fsS https://hcm.example.com/api/health
curl -fsS https://hcm.example.com/api/app/android
curl -N https://hcm.example.com/api/chat/stream
```

最后一条会保持连接并打印 SSE 事件；按 Ctrl+C 退出。

Android 构建时可用 `-PhcmDefaultServerUrl=https://hcm.example.com` 把这个地址写进 APK；当前仓库的 APK 已内置 `https://hcm.fengchunye.top`。未内置地址的构建才需要在首次启动时手动填写。

### 如果 80/443 已被现有 Nginx / 宝塔占用

很多 VPS 已经有 Nginx 在监听 80/443；这时可以跳过 Caddy，让 Node 直接监听公网端口，并在 `.env` 中设置：

```dotenv
HOST=0.0.0.0
PORT=8787
```

同时放行防火墙 `8787/tcp`，客户端服务器地址填 `http://VPS_IP:8787`。这只适合临时验证；当前 VPS 最终采用的是在现有 Nginx 上新增 `hcm.fengchunye.top` 站点，不开放 8787。

注意：这是明文 HTTP，并非常规生产方案；Android 原生端可以工作，但 PWA 的 Service Worker、离线安装和 Web Push 在非 HTTPS 来源下不可用。建议之后为 HCM 配置独立（子）域名 + HTTPS，再通过重新构建 APK 的 `hcmDefaultServerUrl` 把默认地址换成域名。

## 6. ProxyChat-HCM 接入

把 [ProxyChat-0.1.1-hcm.1.jar](../bridge/dist/ProxyChat-0.1.1-hcm.1.jar) 放到 Velocity 的 `plugins/`，删除旧版 `ProxyChat-*.jar`，并编辑 `plugins/proxychat/config.toml`：

```toml
[hcm]
enabled = true
base-url = "https://hcm.example.com"
token = "与 HCM_CHAT_BRIDGE_TOKEN 相同"
listen-host = "127.0.0.1"
listen-port = 3214
```

### 情况 A：ProxyChat/Velocity 与 HCM 在同一台 VPS

- 插件 `listen-host` 保持 `127.0.0.1`。
- HCM `.env`：`HCM_CHAT_OUTBOUND_URL=http://127.0.0.1:3214/hcm/outbound`。
- 重启 HCM 和 Velocity。两者都只在本机通信，不需要开放 3214。

### 情况 B：ProxyChat/Velocity 在另一台游戏服务器

1. 插件配置改为 `listen-host = "0.0.0.0"`（或只监听游戏服务器的内网地址）。
2. HCM `.env` 改为 `HCM_CHAT_OUTBOUND_URL=http://游戏服务器IP:3214/hcm/outbound`。
3. 游戏服务器防火墙**只允许 VPS IP** 访问 `3214/tcp`；HCM 的 8787 仍然只监听本机。
4. 公网 `base-url` 使用 `https://hcm.example.com`，由插件主动连接 HCM。

ProxyChat 的出站端口是纯 HTTP（没有 TLS），所以务必用防火墙或 WireGuard/Tailscale 之类内网隧道限制访问，不要直接暴露给公网。

完整 `[hcm]` 配置和验证命令见主 [README](../README.md) 的「安装 ProxyChat-HCM」。

## 7. 发布 Android 更新

Android 更新由 VPS 上的 `public/android-release.json` 和 `public/downloads/` 提供。**不要只替换某个 APK 文件而忘记更新清单**，否则客户端不会发现新版本。

推荐流程：在本地构建新 APK → 上传到 VPS → 在 VPS 上运行发布脚本：

```bash
# 本地：改好 versionCode / versionName 并构建
# scp releases/HaiCubeMobile-1.2.0-android.apk 用户名@VPS_IP:/tmp/

# VPS：
cd /opt/hcm
sudo -u hcm npm run publish:android -- \
  --apk /tmp/HaiCubeMobile-1.2.0-android.apk \
  --version-code 7 --version-name 1.2.0 \
  --notes "更新内容一" --notes "更新内容二"
```

注意：

- 新的 APK 必须使用**同一个签名的 keystore**，并且 `versionCode` 高于当前版本，否则系统不会覆盖安装。
- 当前仓库里的 release APK 是 debug keystore 签名；正式发布前请配置固定 release keystore，并同步更新构建配置与 CI 的签名密钥。
- 也可以在本机运行 `publish:android` 后，把 `public/android-release.json` 和 `public/downloads/` 同步到 VPS。
- 命令会校验 APK 并计算 SHA-256，客户端下载后会再次校验该值。

## 8. PWA 热更新与 Web Push（可选）

```bash
cd /opt/hcm
sudo -u hcm npm run publish:update -- --version 1.2.0 --notes "更新说明"
```

如果 `.env` 配置了 `HCM_ADMIN_TOKEN`，脚本会自动调用 `POST /api/admin/announce` 给已订阅的 PWA 发送 Web Push。Android 原生端不使用 VAPID/Web Push；它通过 `/api/app/android` 检查更新，并由 WorkManager 定时检查后在后台发系统通知。

## 9. 防火墙、备份和排障

UFW 示例（如果使用 UFW）：

```bash
sudo ufw allow OpenSSH
sudo ufw allow 80/tcp
sudo ufw allow 443/tcp
sudo ufw enable
```

同时检查云厂商控制台的安全组，只开放 SSH、80、443。**不要开放 8787、3214 到公网。**

排障顺序：

```bash
sudo systemctl status hcm caddy --no-pager
sudo journalctl -u hcm -n 100 --no-pager
sudo journalctl -u caddy -n 100 --no-pager
curl -v http://127.0.0.1:8787/api/health
curl -v https://hcm.example.com/api/health
```

备份至少包括：

- `/opt/hcm/.env`
- 项目里的 `public/android-release.json`、`public/downloads/`
- `/var/lib/hcm/`（VAPID 密钥、Web Push 订阅、bridge 聊天历史）

不要把 `.env`、`data/`、VAPID 私钥提交到 Git 或发送到聊天里。

## 关于真正的即时推送

Android 原生端当前是 **WorkManager 约 6 小时一次的后台检查 + 本地系统通知**，不是服务器实时推送。若要做到“发布后马上弹通知”，需要再接入 FCM：在 Firebase 创建 Android 应用、放入 `google-services.json`、在 App 中集成 Firebase Messaging，并由 VPS 端用 FCM HTTP v1 API 发送。这部分尚未包含在当前版本里；Web Push（VAPID）只用于 PWA。
