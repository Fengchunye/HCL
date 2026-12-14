package top.haicube.hcm.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import top.haicube.hcm.BuildConfig
import top.haicube.hcm.HcmViewModel
import top.haicube.hcm.data.AppMeta
import top.haicube.hcm.data.AppSettings
import top.haicube.hcm.data.HCM_REFRESH_VALUES
import top.haicube.hcm.data.isValidServerUrl
import top.haicube.hcm.data.normalizePlayerName
import top.haicube.hcm.data.normalizeServerUrl
import top.haicube.hcm.ui.UpdateUiState
import top.haicube.hcm.ui.components.HcmCard
import top.haicube.hcm.ui.components.HcmLogo
import top.haicube.hcm.ui.components.ScreenHeading
import top.haicube.hcm.ui.components.SectionTitle
import top.haicube.hcm.ui.theme.HCM_ACCENTS
import top.haicube.hcm.ui.theme.accentSpec
import top.haicube.hcm.util.copyToClipboard
import top.haicube.hcm.util.formatRelativeTime
import top.haicube.hcm.util.openUrl

@Composable
fun SettingsScreen(
    viewModel: HcmViewModel,
    settings: AppSettings,
    update: UpdateUiState,
    meta: AppMeta,
    onOpenHelp: () -> Unit,
) {
    val context = LocalContext.current
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            viewModel.setUpdateNotifications(true)
        } else {
            viewModel.notifyUser("需要通知权限才能接收更新提醒")
        }
    }
    val toggleNotifications: (Boolean) -> Unit = { checked ->
        when {
            !checked -> viewModel.setUpdateNotifications(false)
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                && ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS,
                ) != PackageManager.PERMISSION_GRANTED -> permissionLauncher.launch(
                Manifest.permission.POST_NOTIFICATIONS,
            )
            else -> viewModel.setUpdateNotifications(true)
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .imePadding(),
        contentPadding = PaddingValues(bottom = 28.dp),
    ) {
        item {
            ScreenHeading(
                eyebrow = "HCM · 个性化",
                title = "设置",
            )
        }
        item {
            AppearanceCard(
                viewModel = viewModel,
                settings = settings,
            )
        }
        item { CardGap() }
        item {
            ServerCard(
                viewModel = viewModel,
                settings = settings,
            )
        }
        item { CardGap() }
        item {
            ChatSettingsCard(
                viewModel = viewModel,
                settings = settings,
            )
        }
        item { CardGap() }
        item {
            UpdatesCard(
                viewModel = viewModel,
                settings = settings,
                update = update,
                toggleNotifications = toggleNotifications,
            )
        }
        item { CardGap() }
        item {
            AboutCard(
                viewModel = viewModel,
                meta = meta,
                context = context,
                onOpenHelp = onOpenHelp,
            )
        }
    }
}

@Composable
private fun CardGap() {
    Spacer(Modifier.height(14.dp))
}

@Composable
private fun AppearanceCard(
    viewModel: HcmViewModel,
    settings: AppSettings,
) {
    val themeOptions = listOf(
        Triple("light", "浅色", Icons.Filled.LightMode),
        Triple("dark", "深色", Icons.Filled.DarkMode),
        Triple("system", "跟随系统", Icons.Filled.PhoneAndroid),
    )
    val currentAccent = accentSpec(settings.accent)
    var refreshMenuExpanded by remember { mutableStateOf(false) }

    HcmCard(modifier = Modifier.padding(horizontal = 20.dp)) {
        SectionTitle(
            icon = Icons.Filled.Palette,
            title = "外观",
            subtitle = "主题、强调色与状态刷新",
        )
        Spacer(Modifier.height(16.dp))
        FieldLabel("主题模式", "选择 HCM 的明暗外观")
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp),
            shape = RoundedCornerShape(50),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
        ) {
            Row(modifier = Modifier.padding(4.dp)) {
                themeOptions.forEach { (id, label, icon) ->
                    val selected = settings.theme == id
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(50))
                            .clickable { viewModel.setTheme(id) },
                        shape = RoundedCornerShape(50),
                        color = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
                    ) {
                        Row(
                            modifier = Modifier.padding(vertical = 9.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = icon,
                                contentDescription = null,
                                tint = if (selected) {
                                    MaterialTheme.colorScheme.onPrimary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.size(15.dp),
                            )
                            Text(
                                text = label,
                                modifier = Modifier.padding(start = 4.dp),
                                color = if (selected) {
                                    MaterialTheme.colorScheme.onPrimary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(16.dp))
        FieldLabel("主题色", "当前：${currentAccent.name}")
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(top = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            HCM_ACCENTS.forEach { accent ->
                val selected = accent.id == settings.accent
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Surface(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(CircleShape)
                            .clickable { viewModel.setAccent(accent.id) },
                        shape = CircleShape,
                        color = accent.color,
                        border = if (selected) {
                            BorderStroke(2.dp, MaterialTheme.colorScheme.onSurface)
                        } else {
                            null
                        },
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            if (selected) {
                                Icon(
                                    imageVector = Icons.Filled.Check,
                                    contentDescription = null,
                                    tint = if (accent.color.luminance() > 0.56f) Color.Black else Color.White,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                    }
                    Text(
                        text = accent.name,
                        modifier = Modifier.padding(top = 4.dp),
                        fontSize = 10.5.sp,
                        color = if (selected) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                }
            }
        }

        Spacer(Modifier.height(14.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "自动刷新状态",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                )
                Text(
                    text = "停留在状态页时自动更新",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Box {
                Surface(
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { refreshMenuExpanded = true },
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(
                        1.dp,
                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f),
                    ),
                ) {
                    Row(
                        modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 7.dp, bottom = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = if (settings.refreshSeconds <= 0) {
                                "不自动"
                            } else {
                                "${settings.refreshSeconds} 秒"
                            },
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Icon(
                            imageVector = Icons.Filled.ArrowDropDown,
                            contentDescription = "选择刷新间隔",
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
                DropdownMenu(
                    expanded = refreshMenuExpanded,
                    onDismissRequest = { refreshMenuExpanded = false },
                ) {
                    HCM_REFRESH_VALUES.forEach { value ->
                        DropdownMenuItem(
                            text = {
                                Text(if (value <= 0) "不自动刷新" else "每 $value 秒")
                            },
                            onClick = {
                                refreshMenuExpanded = false
                                viewModel.setRefreshSeconds(value)
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ServerCard(
    viewModel: HcmViewModel,
    settings: AppSettings,
) {
    var input by remember(settings.serverUrl) { mutableStateOf(settings.serverUrl) }
    var error by remember { mutableStateOf<String?>(null) }
    val normalizedCurrent = normalizeServerUrl(settings.serverUrl)
    val normalizedInput = normalizeServerUrl(input)
    val changed = normalizedInput != normalizedCurrent
    val valid = isValidServerUrl(input)

    HcmCard(modifier = Modifier.padding(horizontal = 20.dp)) {
        SectionTitle(
            icon = Icons.Filled.Dns,
            title = "HCM 服务",
            subtitle = "服务器状态、聊天与更新的数据来源",
        )
        Spacer(Modifier.height(14.dp))
        OutlinedTextField(
            value = input,
            onValueChange = {
                input = it
                error = null
            },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            label = { Text("服务器地址") },
            placeholder = { Text("http://192.168.1.10:8787") },
            supportingText = {
                Text(
                    if (changed && !valid && input.isNotBlank()) {
                        "请输入有效的 http(s) 地址"
                    } else {
                        "模拟器可填 http://10.0.2.2:8787；真机请填写手机可访问的地址"
                    },
                )
            },
            isError = error != null || (changed && input.isNotBlank() && !valid),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
            shape = RoundedCornerShape(14.dp),
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "当前连接：${settings.serverUrl}",
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            OutlinedButton(
                onClick = {
                    if (!valid) {
                        error = "请输入有效的 http(s) 地址"
                    } else {
                        error = null
                        viewModel.saveServerUrl(normalizeServerUrl(input))
                        viewModel.notifyUser("服务地址已保存，正在重新连接…")
                    }
                },
                enabled = changed && valid,
                shape = RoundedCornerShape(14.dp),
            ) {
                Text("保存并重连")
            }
        }
        if (error != null) {
            Text(
                text = error ?: "",
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

@Composable
private fun ChatSettingsCard(
    viewModel: HcmViewModel,
    settings: AppSettings,
) {
    var playerName by remember(settings.playerName) { mutableStateOf(settings.playerName) }
    var clientToken by remember(settings.clientToken) { mutableStateOf(settings.clientToken) }

    HcmCard(modifier = Modifier.padding(horizontal = 20.dp)) {
        SectionTitle(
            icon = Icons.Filled.Forum,
            title = "聊天与身份",
            subtitle = "游戏 ID 与聊天栏显示偏好",
        )
        Spacer(Modifier.height(14.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "游戏 ID",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.weight(1f))
            if (normalizePlayerName(playerName) != settings.playerName) {
                TextButton(
                    onClick = {
                        viewModel.setPlayerName(normalizePlayerName(playerName))
                    },
                ) { Text("保存 ID") }
            }
        }
        OutlinedTextField(
            value = playerName,
            onValueChange = { playerName = it.take(24) },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            placeholder = { Text("例如 Misaka") },
            supportingText = { Text("在聊天中显示的名字，建议与游戏内 ID 保持一致。") },
            shape = RoundedCornerShape(14.dp),
        )
        Spacer(Modifier.height(4.dp))
        ToggleRow(
            title = "显示时间戳",
            subtitle = "在每条消息前显示 HH:mm",
            checked = settings.chatTimestamps,
            onCheckedChange = viewModel::setChatTimestamps,
        )
        ToggleRow(
            title = "像素字体",
            subtitle = "用 Minecraft 风格字体显示聊天栏",
            checked = settings.pixelFont,
            onCheckedChange = viewModel::setPixelFont,
        )
        Spacer(Modifier.height(10.dp))
        OutlinedTextField(
            value = clientToken,
            onValueChange = { clientToken = it.take(200) },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            label = { Text("服务访问令牌（可选）") },
            supportingText = { Text("HCM 服务启用 HCM_CLIENT_TOKEN 后，发送聊天需要此令牌。") },
            visualTransformation = PasswordVisualTransformation(),
            shape = RoundedCornerShape(14.dp),
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
        ) {
            TextButton(
                onClick = { viewModel.setClientToken(clientToken) },
                enabled = clientToken.trim() != settings.clientToken,
            ) {
                Text("保存令牌")
            }
        }
    }
}

@Composable
private fun UpdatesCard(
    viewModel: HcmViewModel,
    settings: AppSettings,
    update: UpdateUiState,
    toggleNotifications: (Boolean) -> Unit,
) {
    val latest = update.latest
    HcmCard(modifier = Modifier.padding(horizontal = 20.dp)) {
        SectionTitle(
            icon = Icons.Filled.SystemUpdate,
            title = "更新与通知",
            subtitle = "版本更新与后台提醒",
        )
        Spacer(Modifier.height(14.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "当前版本",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = "v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            OutlinedButton(
                onClick = { viewModel.checkForUpdate(manual = true) },
                enabled = !update.checking,
                shape = RoundedCornerShape(14.dp),
            ) {
                if (update.checking) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                    )
                    Spacer(Modifier.width(8.dp))
                } else {
                    Icon(
                        imageVector = Icons.Filled.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(17.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                }
                Text(if (update.checking) "检查中…" else "检查更新")
            }
        }
        Spacer(Modifier.height(8.dp))
        val statusText = when {
            update.checking -> "正在检查更新…"
            update.error != null -> "检查失败：${update.error}"
            update.downloading -> "正在下载更新包…"
            update.downloadedFile != null && latest != null -> "新版本 v${latest.versionName} 已下载，可以安装。"
            latest != null -> "发现新版本 v${latest.versionName}"
            update.lastCheckedAt > 0 -> "已是最新 · 上次检查 ${formatRelativeTime(update.lastCheckedAt)}"
            else -> "尚未检查更新"
        }
        Text(
            text = statusText,
            style = MaterialTheme.typography.bodySmall,
            color = if (update.error != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (update.downloading) {
            Spacer(Modifier.height(8.dp))
            if (update.progress > 0f) {
                LinearProgressIndicator(
                    progress = { update.progress },
                    modifier = Modifier.fillMaxWidth(),
                )
            } else {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
        }
        if (latest != null) {
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (update.downloadedFile != null && !update.downloading) {
                    Button(
                        onClick = { viewModel.installDownloadedUpdate() },
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Text("安装更新")
                    }
                } else if (!update.downloading) {
                    Button(
                        onClick = { viewModel.downloadUpdate() },
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Text("下载更新")
                    }
                }
                TextButton(onClick = { viewModel.showUpdateDialog() }) {
                    Text("查看更新说明")
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        ToggleRow(
            title = "后台检查更新",
            subtitle = "大约每 6 小时检查一次，有新版本时发送系统通知（系统可能延迟）",
            checked = settings.updateNotifications,
            onCheckedChange = toggleNotifications,
        )
        Text(
            text = "安装更新需要允许 HCM 安装未知应用；更新包会校验 SHA-256。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun AboutCard(
    viewModel: HcmViewModel,
    meta: AppMeta,
    context: android.content.Context,
    onOpenHelp: () -> Unit,
) {
    HcmCard(modifier = Modifier.padding(horizontal = 20.dp)) {
        SectionTitle(
            icon = Icons.Filled.Info,
            title = "关于",
            subtitle = "海立方 Minecraft 社 · 移动端助手",
        )
        Spacer(Modifier.height(16.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            HcmLogo(54.dp)
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 14.dp),
            ) {
                Text(
                    text = "HaiCubeMobile",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.ExtraBold,
                )
                Text(
                    text = "简称 HCM · v${BuildConfig.VERSION_NAME}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Text(
            text = "为海立方 Minecraft 社打造的移动端助手：随时查看服务器状态、和游戏内玩家聊天、翻阅内置帮助。",
            modifier = Modifier.padding(top = 14.dp),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(10.dp))
        LinkRow(
            title = "官方网站",
            value = meta.links.website,
            onClick = {
                if (!openUrl(context, meta.links.website)) {
                    viewModel.notifyUser("无法打开浏览器")
                }
            },
        )
        LinkRow(
            title = "帮助中心",
            value = "应用内离线帮助 · 无需联网",
            onClick = onOpenHelp,
            icon = Icons.AutoMirrored.Filled.MenuBook,
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp)
                .clip(RoundedCornerShape(12.dp))
                .clickable {
                    val copied = copyToClipboard(context, "QQ群", meta.links.qqGroup)
                    viewModel.notifyUser(if (copied) "已复制 QQ 群号" else "复制失败")
                }
                .padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "QQ 群",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                )
                Text(
                    text = meta.links.qqGroup,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Icon(
                imageVector = Icons.Filled.ContentCopy,
                contentDescription = "复制 QQ 群号",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp),
            )
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = "第三方组件：Fusion Pixel Font（SIL OFL 1.1）、ProxyChat（MIT）、web-push（MIT）。Minecraft 是其各自权利人的商标，本应用为非官方粉丝作品。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun LinkRow(
    title: String,
    value: String,
    onClick: () -> Unit,
    icon: ImageVector = Icons.Filled.OpenInNew,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
            )
            Text(
                text = value,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(17.dp),
        )
    }
}

@Composable
private fun FieldLabel(title: String, subtitle: String) {
    Column {
        Text(
            text = title,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
        )
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun ToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.width(12.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
        )
    }
}
