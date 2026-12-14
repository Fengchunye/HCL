# ProxyChat

> **HCM 适配分支（0.1.1-hcm.1）**
>
> 此分支基于上游 [Railgun19457/ProxyChat](https://github.com/Railgun19457/ProxyChat) 的 `0.1.1`，新增了 HaiCubeMobile 双向聊天桥：
>
> - 把 ProxyChat 规则允许的聊天、首次进服、离服事件同步到 HCM（`[hcm]` 配置）。
> - 在代理本机提供 `POST /hcm/outbound`，HCM 发出的消息按 `[hcm].format` 广播给全部在线玩家。
> - 定时向 HCM 发送心跳，ProxyChat 自身的聊天/路由/过滤/`/at` 行为保持不变。
>
> 插件 ID 仍是 `proxychat`。安装时请**删除旧版 `ProxyChat-*.jar`**，只保留本分支构建出的 JAR（`bridge/dist/ProxyChat-0.1.1-hcm.1.jar`）。
>
> 首次启用需在 `plugins/proxychat/config.toml` 的 `[hcm]` 段设置 `enabled = true`、`base-url` 和 `token`（与 HCM 的 `HCM_CHAT_BRIDGE_TOKEN` 一致）。`listen-host/listen-port` 只在代理启动时读取，其余 HCM 配置可通过 `/proxychat reload` 重载。**修改该段的 `enabled` 后需要重启代理。**
>
> 详细部署步骤和 HCM 端环境变量见仓库根目录的 README「ProxyChat 适配」一节。HCM 出站消息在游戏内的格式默认为 `<gray>[HCM]</gray> <white><{player}></white> <white>{message}</white>`，可在 `[hcm] format` 中自定义。
>
> 本地构建（JDK 17+）：
>
> ```bash
> cd bridge/proxychat-hcm
> ./gradlew clean build      # Windows: gradlew.bat clean build
> # 产物：build/libs/ProxyChat-0.1.1-hcm.1.jar
> ```
>
> 本分支沿用上游 MIT License。
>
> 兼容性说明：编译目标为上游使用的 Velocity API 3.3；已在 Velocity 4.4.1-SNAPSHOT 上启动验证插件加载、HCM 心跳与 `/hcm/outbound` 出站接口。

![:ProxyChat](https://count.getloli.com/@railgun19457_ProxyChat?name=railgun19457_ProxyChat&theme=minecraft&padding=6&offset=0&align=top&scale=1&pixelated=1&darkmode=auto)

ProxyChat 是一个运行在 Velocity 上的跨服聊天插件，提供跨子服聊天转发、进出服广播和 `/at` 提醒功能。

## 功能特性

- 跨服聊天转发（可按子服控制发送与接收）
- 聊天正则过滤（命中规则后不转发）
- 支持 MiniMessage
- 支持自定义消息格式
- 首次进服、切服、离服广播
- `/at` 玩家提醒（消息、标题、ActionBar）

## 运行环境

- Java 17+
- Velocity 3.3+

## 安装

1. 从 Release 下载插件 Jar（或本地构建）。
2. 放入 Velocity 的 `plugins` 目录。
3. 启动代理端，首次启动会自动生成配置文件：
   - `plugins/proxychat/config.toml`
   - `plugins/proxychat/message.toml`

## 命令

- `/proxychat reload` 重载配置文件
- `/pc reload` 重载配置文件
- `/at <player> [message]` 发送@消息

## 权限

- `proxychat.command.reload`：允许执行重载命令
- `proxychat.command.at`：允许使用 `/at`
- `proxychat.notify.update`：接收更新提醒

## 配置概览

`config.toml` 主要分区：

- `[update]`：更新检查与管理员通知
- `[logging]`：日志控制
  - `print-chat`：是否在控制台打印转发聊天
  - `debug`：是否启用调试日志
- `[chat]`：跨服聊天开关与格式模板
- `[chat-routing]`：按子服控制聊天发送/接收
- `[chat-filter]`：正则过滤规则
- `[server-alias]`：子服别名映射
- `[join-leave]`：进服/切服/离服广播
- `[at]`：点名提醒配置

`message.toml` 用于自定义插件提示文本。

## 本地构建

```bash
./gradlew.bat clean build
```

构建产物位于：

- `build/libs/ProxyChat-<version>.jar`
