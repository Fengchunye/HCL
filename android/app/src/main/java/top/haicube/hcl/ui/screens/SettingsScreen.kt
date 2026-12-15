package top.haicube.hcl.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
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
import androidx.compose.runtime.rememberCoroutineScope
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import top.haicube.hcl.BuildConfig
import top.haicube.hcl.HclViewModel
import top.haicube.hcl.data.AppSettings
import top.haicube.hcl.data.InstancePaths
import top.haicube.hcl.data.isValidServerUrl
import top.haicube.hcl.data.normalizeServerUrl
import top.haicube.hcl.ui.UpdateUiState
import top.haicube.hcl.ui.components.HclCard
import top.haicube.hcl.ui.components.HclLogo
import top.haicube.hcl.ui.components.ScreenHeading
import top.haicube.hcl.ui.components.SectionTitle
import top.haicube.hcl.ui.theme.HCL_ACCENTS
import top.haicube.hcl.ui.theme.accentSpec
import top.haicube.hcl.util.copyToClipboard
import top.haicube.hcl.util.DiagnosticExporter
import top.haicube.hcl.util.openUrl
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun SettingsScreen(
    viewModel: HclViewModel,
    settings: AppSettings,
    update: UpdateUiState,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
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
                eyebrow = "HCL",
                title = "设置",
                subtitle = "外观、更新、诊断与关于",
            )
        }
        item {
            AppearanceCard(viewModel, settings)
        }
        item { CardGap() }
        item {
            ServerCard(viewModel, settings)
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
            DiagnosticsCard(viewModel = viewModel, scope = scope)
        }
        item { CardGap() }
        item {
            AboutCard(context = context, viewModel = viewModel)
        }
    }
}

@Composable
private fun CardGap() {
    Spacer(Modifier.height(14.dp))
}

@Composable
private fun AppearanceCard(
    viewModel: HclViewModel,
    settings: AppSettings,
) {
    val themeOptions = listOf(
        Triple("light", "浅色", Icons.Filled.LightMode),
        Triple("dark", "深色", Icons.Filled.DarkMode),
        Triple("system", "跟随系统", Icons.Filled.PhoneAndroid),
    )
    val currentAccent = accentSpec(settings.accent)

    HclCard(modifier = Modifier.padding(horizontal = 20.dp)) {
        SectionTitle(
            icon = Icons.Filled.Palette,
            title = "外观",
            subtitle = "主题与强调色",
        )
        Spacer(Modifier.height(16.dp))
        FieldLabel("主题模式", "选择 HCL 的明暗外观")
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
            HCL_ACCENTS.forEach { accent ->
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
    }
}

@Composable
private fun ServerCard(
    viewModel: HclViewModel,
    settings: AppSettings,
) {
    var input by remember(settings.serverUrl) { mutableStateOf(settings.serverUrl) }
    val normalizedCurrent = normalizeServerUrl(settings.serverUrl)
    val normalizedInput = normalizeServerUrl(input)
    val changed = normalizedInput != normalizedCurrent
    val valid = isValidServerUrl(input)

    HclCard(modifier = Modifier.padding(horizontal = 20.dp)) {
        SectionTitle(
            icon = Icons.Filled.Dns,
            title = "更新与状态服务",
            subtitle = "用于 APK 更新检查与服务器状态查询",
        )
        Spacer(Modifier.height(14.dp))
        OutlinedTextField(
            value = input,
            onValueChange = { input = it },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            label = { Text("更新服务地址") },
            supportingText = {
                Text(
                    if (changed && !valid && input.isNotBlank()) {
                        "请输入有效的 http(s) 地址"
                    } else {
                        "更新与服务器状态使用同一服务地址；聊天与文档接口已移除"
                    },
                )
            },
            isError = changed && input.isNotBlank() && !valid,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
            shape = RoundedCornerShape(14.dp),
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "当前：${settings.serverUrl}",
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            OutlinedButton(
                onClick = {
                    viewModel.saveServerUrl(normalizedInput)
                },
                enabled = changed && valid,
                shape = RoundedCornerShape(14.dp),
            ) {
                Text("保存")
            }
        }
    }
}

@Composable
private fun DiagnosticsCard(
    viewModel: HclViewModel,
    scope: CoroutineScope,
) {
    val context = LocalContext.current
    HclCard(modifier = Modifier.padding(horizontal = 20.dp)) {
        SectionTitle(
            icon = Icons.Filled.BugReport,
            title = "诊断与日志",
            subtitle = "排查实机启动失败",
        )
        Spacer(Modifier.height(10.dp))
        Text(
            text = "游戏日志位于 Android/data/top.haicube.hcl/files/instances/<实例ID>/logs/；Android 11 及以上通常无法在文件管理器中直接看到。点击下方按钮会打包 HCL 与各实例日志，并打开系统分享面板。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = "压缩包可能包含玩家名和游戏日志，请仅发送给可信的对象。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
        )
        Spacer(Modifier.height(12.dp))
        Button(
            onClick = {
                scope.launch {
                    val archive = withContext(Dispatchers.IO) {
                        DiagnosticExporter.createArchive(
                            context = context,
                            instanceDirs = viewModel.instances.value.map { instance ->
                                InstancePaths.directory(context, instance)
                            },
                        )
                    }
                    if (!DiagnosticExporter.shareArchive(context, archive)) {
                        viewModel.notifyUser("没有可用的分享应用")
                    }
                }
            },
            shape = RoundedCornerShape(14.dp),
        ) {
            Icon(
                imageVector = Icons.Filled.BugReport,
                contentDescription = null,
                modifier = Modifier.size(17.dp),
            )
            Spacer(Modifier.width(6.dp))
            Text("导出诊断日志")
        }
    }
}

@Composable
private fun UpdatesCard(
    viewModel: HclViewModel,
    settings: AppSettings,
    update: UpdateUiState,
    toggleNotifications: (Boolean) -> Unit,
) {
    val latest = update.latest
    HclCard(modifier = Modifier.padding(horizontal = 20.dp)) {
        SectionTitle(
            icon = Icons.Filled.SystemUpdate,
            title = "应用更新",
            subtitle = "通过 HCL 更新服务获取新版 APK",
        )
        Spacer(Modifier.height(14.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Button(
                onClick = { viewModel.checkForUpdate(manual = true) },
                enabled = !update.checking && !update.downloading,
                shape = RoundedCornerShape(14.dp),
            ) {
                if (update.checking) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary,
                    )
                    Spacer(Modifier.width(6.dp))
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
            TextButton(onClick = { viewModel.showUpdateDialog() }, enabled = latest != null) {
                Text("更新说明")
            }
        }
        Spacer(Modifier.height(8.dp))
        val statusText = when {
            update.checking -> "正在检查更新…"
            update.error != null -> "检查失败：${update.error}"
            update.downloading -> "正在下载更新包…"
            update.downloadedFile != null && latest != null -> "新版本 v${latest.versionName} 已下载，可以安装。"
            latest != null -> "发现新版本 v${latest.versionName}"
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
            text = "安装更新需要允许 HCL 安装未知应用；更新包会校验 SHA-256。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun AboutCard(
    context: android.content.Context,
    viewModel: HclViewModel,
) {
    HclCard(modifier = Modifier.padding(horizontal = 20.dp)) {
        SectionTitle(
            icon = Icons.Filled.Info,
            title = "关于",
            subtitle = "海立方 Minecraft 社",
        )
        Spacer(Modifier.height(16.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            HclLogo(54.dp)
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 14.dp),
            ) {
                Text(
                    text = "HCL",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.ExtraBold,
                )
                Text(
                    text = "Minecraft Java 版启动器 · v${BuildConfig.VERSION_NAME}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Text(
            text = "Minecraft Java 版启动器：实例管理、离线账号、资源下载与开源启动内核。Java 17+ 的原版、Fabric、Forge 与 NeoForge 实例可在 arm64 环境试用启动（实验，GLFW/1.17–1.21.11；Forge/NeoForge 首次启动安装加载器，之后复用）；初版触摸控制（摇杆、动作键与光标/视角切换）已加入；Java 8 旧版仍在接入中。",
            modifier = Modifier.padding(top = 14.dp),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(10.dp))
        LinkRow(
            title = "官方网站",
            value = "https://www.haicube.top/",
            onClick = {
                if (!openUrl(context, "https://www.haicube.top/")) {
                    viewModel.notifyUser("无法打开浏览器")
                }
            },
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp)
                .clip(RoundedCornerShape(12.dp))
                .clickable {
                    val copied = copyToClipboard(context, "QQ群", "365828945")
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
                    text = "365828945",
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
            text = "第三方组件：Fusion Pixel Font（SIL OFL 1.1）；启动内核采用 Millida Launcher 的 core/runtime（GPL-3.0-only，含 ZalithLauncher2/PojavLauncher 生态运行时组件，详见仓库 docs/upstream/millida）。项目代码以 GPL-3.0 发布，详见仓库 LICENSE 与 NOTICE。Minecraft 是其各自权利人的商标，本应用为非官方粉丝作品。",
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
