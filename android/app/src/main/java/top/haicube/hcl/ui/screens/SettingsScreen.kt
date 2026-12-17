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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import top.haicube.hcl.BuildConfig
import top.haicube.hcl.HclViewModel
import top.haicube.hcl.data.AppSettings
import top.haicube.hcl.data.DOWNLOAD_SOURCE_BMCLAPI
import top.haicube.hcl.data.DOWNLOAD_SOURCE_OFFICIAL
import top.haicube.hcl.data.InstancePaths
import top.haicube.hcl.data.UPDATE_CHECK_DAILY
import top.haicube.hcl.data.UPDATE_CHECK_LAUNCH
import top.haicube.hcl.data.UPDATE_CHECK_MONTHLY
import top.haicube.hcl.data.UPDATE_CHECK_WEEKLY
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
    val scope = rememberCoroutineScope()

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
                eyebrow = "HaiCubeLauncher",
                title = "设置",
                subtitle = "游戏、外观、更新、诊断与关于",
            )
        }
        item {
            AppearanceCard(viewModel, settings)
        }
        item { CardGap() }
        item {
            DownloadCard(viewModel = viewModel, settings = settings)
        }
        item { CardGap() }
        item {
            GameCard(viewModel, settings)
        }
        item { CardGap() }
        item {
            UpdatesCard(
                viewModel = viewModel,
                settings = settings,
                update = update,
            )
        }
        item { CardGap() }
        item {
            DiagnosticsCard(viewModel = viewModel, scope = scope)
        }
        item { CardGap() }
        item {
            AboutCard(context = LocalContext.current, viewModel = viewModel)
        }
    }
}

@Composable
private fun GameCard(
    viewModel: HclViewModel,
    settings: AppSettings,
) {
    HclCard(modifier = Modifier.padding(horizontal = 20.dp)) {
        SectionTitle(
            icon = Icons.Filled.Layers,
            title = "全局设置",
            subtitle = "版本隔离与数据目录",
        )
        Spacer(Modifier.height(12.dp))
        ToggleRow(
            title = "版本隔离（默认）",
            subtitle = if (settings.versionIsolationDefault) {
                "每个版本默认使用独立的游戏数据目录；版本设置可单独覆盖。"
            } else {
                "未单独设置的版本共用同一个游戏数据目录；版本设置可单独覆盖。"
            },
            checked = settings.versionIsolationDefault,
            onCheckedChange = viewModel::setVersionIsolationDefault,
        )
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
            subtitle = "主题、纯黑背景与强调色",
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

        Spacer(Modifier.height(10.dp))
        ToggleRow(
            title = "纯黑主题",
            subtitle = "OLED 优化：深色主题下页面与卡片使用纯黑 #000000",
            checked = settings.pureBlack,
            onCheckedChange = viewModel::setPureBlack,
        )

        Spacer(Modifier.height(10.dp))
        ToggleRow(
            title = "界面切换动画",
            subtitle = "顶部页面切换与滑动时播放动画；关闭后改为即时切换",
            checked = settings.animationsEnabled,
            onCheckedChange = viewModel::setAnimationsEnabled,
        )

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
private fun DiagnosticsCard(
    viewModel: HclViewModel,
    scope: CoroutineScope,
) {
    val context = LocalContext.current
    HclCard(modifier = Modifier.padding(horizontal = 20.dp)) {
        SectionTitle(
            icon = Icons.Filled.BugReport,
            title = "诊断与日志",
            subtitle = "排查实机启动失败与无提示退出",
        )
        Spacer(Modifier.height(10.dp))
        Text(
            text = "游戏日志位于 Android/data/top.haicube.hcl/files/instances/<实例ID>/logs/；Android 11 及以上通常无法在文件管理器中直接看到。如果游戏在出现 HUD 后无提示退出，请重新打开 HCL 后从这里导出日志：压缩包会包含 hcl-game.log 与可能存在的 native-crash.txt。点击下方按钮会打包 HCL 与各实例日志，并打开系统分享面板。",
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

private val DOWNLOAD_SOURCE_OPTIONS = listOf(
    DOWNLOAD_SOURCE_OFFICIAL to "官方源",
    DOWNLOAD_SOURCE_BMCLAPI to "BMCLAPI 镜像",
)

private val UPDATE_CHECK_OPTIONS = listOf(
    UPDATE_CHECK_LAUNCH to "每次打开",
    UPDATE_CHECK_DAILY to "每天",
    UPDATE_CHECK_WEEKLY to "每周",
    UPDATE_CHECK_MONTHLY to "每月",
)

private val UPDATE_CHECK_HINTS = mapOf(
    UPDATE_CHECK_LAUNCH to "每次打开 HCL 时自动检查；发现新版本会在应用内提示。",
    UPDATE_CHECK_DAILY to "每天在后台检查一次；发现新版本时发送系统通知（需要通知权限）。",
    UPDATE_CHECK_WEEKLY to "每周在后台检查一次；发现新版本时发送系统通知（需要通知权限）。",
    UPDATE_CHECK_MONTHLY to "每月在后台检查一次；发现新版本时发送系统通知（需要通知权限）。",
)

@Composable
private fun DownloadCard(
    viewModel: HclViewModel,
    settings: AppSettings,
) {
    HclCard(modifier = Modifier.padding(horizontal = 20.dp)) {
        SectionTitle(
            icon = Icons.Filled.Download,
            title = "游戏下载",
            subtitle = "Minecraft 游戏文件与加载器依赖的下载源",
        )
        Spacer(Modifier.height(14.dp))
        FieldLabel("下载源", "影响版本清单、版本描述、客户端、依赖库、资源文件与 Fabric 元数据")
        SegmentedOptions(
            options = DOWNLOAD_SOURCE_OPTIONS,
            selected = settings.downloadSource,
            onSelect = viewModel::setDownloadSource,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = "官方源直连 Mojang 与加载器官方服务；BMCLAPI 镜像可提升国内网络下的下载速度，镜像不可用时会自动回退到官方源。修改后对之后开始的下载与游戏启动生效，已下载的文件不会重新下载；Modrinth、服务器状态与应用更新不受此设置影响。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun UpdatesCard(
    viewModel: HclViewModel,
    settings: AppSettings,
    update: UpdateUiState,
) {
    val context = LocalContext.current
    val latest = update.latest
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (!granted) {
            viewModel.notifyUser("未授予通知权限：仍会按所选频率自动检查更新，但发现新版本时不会发送系统通知")
        }
    }
    val selectInterval: (String) -> Unit = { interval ->
        viewModel.setUpdateCheckInterval(interval)
        if (interval != UPDATE_CHECK_LAUNCH
            && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
            && ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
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
            // The update notes button only exists once a newer release has actually been found.
            if (latest != null) {
                TextButton(onClick = { viewModel.showUpdateDialog() }) {
                    Text("更新说明")
                }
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
        FieldLabel("自动检查更新", "选择检查新版本的频率")
        UpdateIntervalDropdown(
            selected = settings.updateCheckInterval,
            onSelect = selectInterval,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = UPDATE_CHECK_HINTS[settings.updateCheckInterval] ?: UPDATE_CHECK_HINTS.getValue(UPDATE_CHECK_DAILY),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = "自动下载更新包",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = "检测到新版本后自动下载 APK；安装仍需你确认。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(
                checked = settings.autoDownloadUpdates,
                onCheckedChange = viewModel::setAutoDownloadUpdates,
            )
        }
        Spacer(Modifier.height(4.dp))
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
                    text = "HaiCubeLauncher",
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
            text = "Minecraft Java 版启动器：实例管理、Microsoft/离线账号、资源下载与开源启动内核。Java 8 至 25 的原版、Fabric、Forge 与 NeoForge 实例可在 arm64 环境试用启动（实验；Java 8 旧版使用兼容窗口层，GLFW 1.17–1.21.11 与 SDL3 26.3+；26.3+ 自动选择 MobileGlues；Forge/NeoForge 首次启动安装加载器，之后复用）；支持 Modrinth .mrpack、CurseForge 清单、MultiMC/Prism 与通用 ZIP 整合包导入，下载页进入详情后按版本下载；触摸控制已换成 MBE 风格布局。",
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

@Composable
private fun SegmentedOptions(
    options: List<Pair<String, String>>,
    selected: String,
    onSelect: (String) -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp),
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Row(modifier = Modifier.padding(4.dp)) {
            options.forEach { (id, label) ->
                val isSelected = selected == id
                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(50))
                        .clickable { onSelect(id) },
                    shape = RoundedCornerShape(50),
                    color = if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent,
                ) {
                    Box(
                        modifier = Modifier.padding(vertical = 9.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = label,
                            color = if (isSelected) {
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
}

@Composable
private fun UpdateIntervalDropdown(
    selected: String,
    onSelect: (String) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    val selectedLabel = UPDATE_CHECK_OPTIONS.firstOrNull { it.first == selected }?.second
        ?: UPDATE_CHECK_OPTIONS.first().second
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .clickable { expanded = true },
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = selectedLabel,
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                )
                Icon(
                    imageVector = Icons.Filled.ArrowDropDown,
                    contentDescription = "选择自动检查更新频率",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
        ) {
            UPDATE_CHECK_OPTIONS.forEach { (id, label) ->
                val isSelected = id == selected
                DropdownMenuItem(
                    text = {
                        Text(
                            text = label,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (isSelected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                        )
                    },
                    trailingIcon = if (isSelected) {
                        {
                            Icon(
                                imageVector = Icons.Filled.Check,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    } else {
                        null
                    },
                    onClick = {
                        expanded = false
                        onSelect(id)
                    },
                )
            }
        }
    }
}
