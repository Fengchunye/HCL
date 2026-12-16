# 正版登录（Microsoft OAuth）

HCL 的启动内核包含 Minecraft 正版登录所需的 Microsoft 设备代码流程
（`MicrosoftAuth`）。HCL 当前已接入该流程：Entra 应用名为 `HaiCubeLauncher`，
Client ID 为 `b9255dfc-01d9-45a9-8f57-d6d37d9aa58e`，目录（租户）ID 为
`0524f079-ee78-4d2c-b3c3-21ffd42d5a24`，支持的账户类型为个人 Microsoft 账户；
Minecraft Java Edition Game Service API 审批已经通过。Client ID 不是密码，可以公开。

第三方 Minecraft Java 版启动器需要两样东西：

1. 在 **Microsoft Entra ID** 注册自己的应用，获得 **Application (client) ID**；
2. 向 **Minecraft / Mojang** 提交该 Client ID，加入 Java Edition Game Service API 的白名单。

只完成第 1 步时，Microsoft / Xbox Live / XSTS 登录可以走通，但在调用
`api.minecraftservices.com/authentication/login_with_xbox` 时会收到
**HTTP 403 `Invalid app registration`**。这不是 Azure 配置错误，需要第 2 步审批。
审批可能被拒绝或等待较长时间；不要借用其他启动器的 Client ID。

## 1. 注册 Microsoft Entra 应用

1. 使用拥有 Minecraft Java Edition 的 Microsoft 个人账号登录
   [Microsoft Azure 门户](https://portal.azure.com) 或
   Microsoft Entra 管理中心。
2. 搜索并进入 **应用注册（App registrations）**，点击 **新注册（New registration）**。
3. 名称填写自己的启动器名称，例如 `HCL Launcher`。建议不要直接使用
   Mojang、Minecraft、Microsoft、Xbox 等官方名称作为应用名。
4. 支持的账户类型选择 **仅个人 Microsoft 账户（Personal Microsoft accounts only）**。
   Minecraft 正版账户是 Microsoft 消费者账户；HCL 使用 `/consumers` 登录端点。
5. 重定向 URI：HCL 使用**设备代码流程（Device Code Flow）**，登录由用户在浏览器输入
   代码完成，不需要重定向 URI。若门户或后续客户端要求填写，可选“移动和桌面应用”，
   并勾选 `https://login.microsoftonline.com/common/oauth2/nativeclient`。
6. 点击注册。在应用“概述”页复制并保存 **应用程序（客户端）ID**；
   同时记下 **目录（租户）ID**，审批表单会用到。
7. 在应用的 **身份验证（Authentication）** 页面找到
   **允许公共客户端流（Allow public client flows）**，设为 **是** 并保存。
   这是设备代码流程的关键设置；不开启会遇到 `AADSTS70002`。
8. 不需要创建客户端密码（Client secret）。移动端启动器是公共客户端，
   Client ID 本身可以公开，不能把 secret 打进 APK。

参考：

- [Microsoft Entra app registration](https://entra.microsoft.com/)
- [Microsoft 身份平台设备代码流程](https://learn.microsoft.com/entra/identity-platform/v2-oauth2-device-code)
- [Minecraft Wiki：Microsoft authentication](https://minecraft.wiki/w/Microsoft_authentication)

## 2. 提交 Minecraft App ID 审批

Minecraft Java Edition 的新第三方应用需要经过官方 allow list 审核。
唯一官方入口是：

- 说明页：[Java Edition Game Service API Review or Application Process](https://help.minecraft.net/hc/en-us/articles/16254801392141)
- 审批表单：[https://aka.ms/mce-reviewappid](https://aka.ms/mce-reviewappid)

提交时准备：

- 第 1 步得到的 Application (client) ID；
- 目录（租户）ID；
- 与 Azure 账户一致的常用联系邮箱；
- 项目地址（例如 `https://github.com/Fengchunye/HaiCubeLauncher`）；
- 简短说明：这是一个开源的 Minecraft Java Edition Android 启动器，
  玩家使用自己的 Microsoft 账户登录并启动自己拥有的游戏，不提供盗版或共享账号。

审批流程、可接受的用途和等待时间由 Minecraft / Mojang 决定，HCL 无法加速或保证通过。
通过后会收到允许名单确认邮件；在没有通过前，正版登录若接入仍会在 Minecraft 登录阶段返回
`Invalid app registration`。

## 3. HCL 中的配置与验证

HCL 已在 [账号管理](../README.md) 中接入设备代码登录，客户端 ID 的默认值配置在
`android/app/build.gradle.kts` 的 `MICROSOFT_CLIENT_ID`，也可以在构建时用
`-PhclMicrosoftClientId=<id>` 覆盖。Microsoft 刷新令牌与 Minecraft 访问令牌保存在
Android Keystore 加密的本地存储中，启动时自动检查并续期；启动参数使用正版账号的
UUID、XUID 和 Minecraft 访问令牌，而不是离线身份。

登录后需要验证完整链路：“Microsoft 设备代码 → Xbox Live → XSTS → Minecraft 档案 → 启动”。
设备代码流程需要应用的“允许公共客户端流”保持开启；HCL 的 Client ID 已验证能从
`/consumers/oauth2/v2.0/devicecode` 取得设备代码。

设备代码出现后，HCL 会自动复制代码并打开 Microsoft 登录页。登录成功后，HCL 会从
Minecraft 档案 API（需要新令牌）或公开的 session profile 端点读取官方皮肤，经 PNG 校验和
头像裁切后保存到头像缓存；应用启动时，未关闭自动同步且缺少头像的微软账号会在后台补齐。
用户手动选择本地皮肤或默认头像后，该账号不再被自动覆盖，重新登录会恢复自动同步。

HCL 是独立应用，不能直接把其他启动器的 Client ID 当作自己的凭据发布。

## 常见错误

| 现象 | 原因与处理 |
| --- | --- |
| `AADSTS70002` | 未开启“允许公共客户端流”；到应用的“身份验证”页面开启。 |
| `Invalid app registration`（Minecraft 阶段 HTTP 403） | 尚未通过 Minecraft App ID 审批，或使用了未获批准的 Client ID。 |
| Xbox / XSTS 身份错误 | 账号没有 Minecraft Java Edition、Xbox 档案不可用，或所在地区不支持 Xbox Live。 |
| 页面提示应用注册必须位于目录中 | 登录的 Microsoft 账号还没有可用 Entra 目录；按门户提示创建/切换免费目录后再注册应用。 |

官方背景可参考 [Microsoft Q&A：Minecraft Services HTTP 403 “Invalid app registration”](https://learn.microsoft.com/en-us/answers/questions/5984225/minecraft-services-http-403-invalid-app-registrati)。
