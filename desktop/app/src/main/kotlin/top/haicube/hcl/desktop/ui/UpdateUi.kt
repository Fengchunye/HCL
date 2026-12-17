package top.haicube.hcl.desktop.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import top.haicube.hcl.desktop.DesktopBuildInfo
import top.haicube.hcl.desktop.DesktopUpdateState
import top.haicube.hcl.desktop.LauncherController
import top.haicube.hcl.desktop.data.DesktopWindowsRelease
import top.haicube.hcl.desktop.data.UPDATE_CHECK_DAILY
import top.haicube.hcl.desktop.data.UPDATE_CHECK_LAUNCH
import top.haicube.hcl.desktop.data.UPDATE_CHECK_MONTHLY
import top.haicube.hcl.desktop.data.UPDATE_CHECK_WEEKLY

private val UPDATE_CHECK_OPTIONS = listOf(
    UPDATE_CHECK_LAUNCH to "每次打开",
    UPDATE_CHECK_DAILY to "每天",
    UPDATE_CHECK_WEEKLY to "每周",
    UPDATE_CHECK_MONTHLY to "每月",
)

private val UPDATE_CHECK_HINTS = mapOf(
    UPDATE_CHECK_LAUNCH to "每次打开 HCL 时自动检查；发现新版本会在应用内提示。",
    UPDATE_CHECK_DAILY to "HCL 运行期间每 24 小时自动检查一次；发现新版本会在应用内提示。",
    UPDATE_CHECK_WEEKLY to "HCL 运行期间每 7 天自动检查一次；发现新版本会在应用内提示。",
    UPDATE_CHECK_MONTHLY to "HCL 运行期间每 30 天自动检查一次；发现新版本会在应用内提示。",
)

@Composable
fun UpdateSettingsCard(controller: LauncherController) {
    val update by controller.update.collectAsState()
    val settings by controller.settings.collectAsState()
    HclCard(modifier = Modifier.fillMaxWidth()) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = "应用更新",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold,
                    )
                    Text(
                        text = "下载并准备完成后重启即可，无需运行安装程序",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Badge("v${DesktopBuildInfo.VERSION}")
            }
            Spacer(Modifier.height(12.dp))
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(
                    1.dp,
                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f),
                ),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        UpdateStatusIcon(update)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = updateStatusTitle(update, settings.lastUpdateCheckAt),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                text = updateStatusDetail(update, settings.lastUpdateCheckAt),
                                style = MaterialTheme.typography.bodySmall,
                                color = if (update.error != null) {
                                    MaterialTheme.colorScheme.error
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                            )
                        }
                        when {
                            update.checking -> TextButton(onClick = controller::cancelUpdateCheck) {
                                Text("取消检查")
                            }
                            update.downloading -> TextButton(onClick = controller::cancelUpdateDownload) {
                                Text(if (update.preparing) "取消更新" else "取消下载")
                            }
                            else -> OutlinedButton(onClick = { controller.checkForUpdate(manual = true) }) {
                                Text("检查更新")
                            }
                        }
                    }
                    if (update.downloading) {
                        Spacer(Modifier.height(10.dp))
                        UpdateProgress(
                            release = update.latest,
                            progress = update.progress,
                            preparing = update.preparing,
                        )
                    }
                    if (update.latest != null) {
                        Spacer(Modifier.height(12.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (update.preparedDir != null && !update.downloading) {
                                Button(onClick = controller::installDownloadedUpdate) { Text("重启并更新") }
                            } else if (!update.downloading) {
                                Button(onClick = controller::downloadUpdate) {
                                    Text(if (update.error != null) "重试更新" else "下载更新")
                                }
                            }
                            TextButton(onClick = controller::showUpdateDialog) { Text("更新详情") }
                        }
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
            Text("自动检查更新", fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                UPDATE_CHECK_OPTIONS.forEach { (id, label) ->
                    UpdateIntervalChoice(
                        label = label,
                        selected = settings.updateCheckInterval == id,
                        onClick = { controller.updateSettings { it.copy(updateCheckInterval = id) } },
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = UPDATE_CHECK_HINTS[settings.updateCheckInterval]
                    ?: UPDATE_CHECK_HINTS.getValue(UPDATE_CHECK_DAILY),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                "更新包会校验 SHA-256 并直接替换程序文件；重启 HaiCubeLauncher 即完成更新。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("自动下载更新包", fontWeight = FontWeight.Bold)
                    Text(
                        "检测到新版本后自动下载并准备好便携更新包；不会自动重启。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = settings.autoDownloadUpdates,
                    onCheckedChange = { checked ->
                        controller.updateSettings { it.copy(autoDownloadUpdates = checked) }
                        if (checked && update.latest != null && update.preparedDir == null) {
                            controller.downloadUpdate()
                        }
                    },
                )
            }
        }
    }
}

@Composable
fun UpdateSuccessDialog(controller: LauncherController) {
    val visible by controller.updateSuccessVisible.collectAsState()
    if (!visible) return
    AlertDialog(
        onDismissRequest = controller::dismissUpdateSuccess,
        title = {
            Text(
                text = "更新成功",
                fontWeight = FontWeight.ExtraBold,
            )
        },
        text = {
            Text("已更新到 HaiCubeLauncher ${DesktopBuildInfo.VERSION}。")
        },
        confirmButton = {
            Button(onClick = controller::dismissUpdateSuccess) {
                Text("知道了")
            }
        },
    )
}

@Composable
private fun UpdateStatusIcon(update: DesktopUpdateState) {
    if (update.checking || update.downloading) {
        Box(Modifier.size(38.dp), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
        }
        return
    }
    val hasError = update.error != null
    val hasUpdate = update.latest != null
    Surface(
        shape = CircleShape,
        color = when {
            hasError -> MaterialTheme.colorScheme.errorContainer
            hasUpdate -> MaterialTheme.colorScheme.primaryContainer
            else -> MaterialTheme.colorScheme.surfaceContainerHigh
        },
        modifier = Modifier.size(38.dp),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = if (hasUpdate) Icons.Filled.Check else Icons.Filled.Refresh,
                contentDescription = null,
                tint = when {
                    hasError -> MaterialTheme.colorScheme.error
                    hasUpdate -> MaterialTheme.colorScheme.primary
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                },
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
fun UpdateDialog(controller: LauncherController) {
    val update by controller.update.collectAsState()
    val release = update.latest
    if (!update.dialogVisible || release == null) return
    AlertDialog(
        onDismissRequest = controller::dismissUpdateDialog,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                HclLogo(42.dp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = "发现新版本",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.ExtraBold,
                    )
                    Text(
                        text = "HaiCubeLauncher v${release.versionName}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                TaskCloseButton(
                    onClick = controller::dismissUpdateDialog,
                    contentDescription = "关闭更新窗口",
                )
            }
        },
        text = {
            UpdateDialogContent(
                release = release,
                update = update,
            )
        },
        confirmButton = {
            if (!update.downloading) {
                if (update.preparedDir != null) {
                    Button(onClick = controller::installDownloadedUpdate) { Text("重启并更新") }
                } else {
                    Button(onClick = controller::downloadUpdate) {
                        Text(if (update.error != null) "重试更新" else "立即更新")
                    }
                }
            }
        },
        dismissButton = {
            if (update.downloading) {
                TextButton(onClick = controller::cancelUpdateDownload) {
                    Text(if (update.preparing) "取消更新" else "取消下载")
                }
            } else {
                TextButton(onClick = controller::dismissUpdateDialog) { Text("稍后") }
            }
        },
    )
}

@Composable
private fun UpdateDialogContent(
    release: DesktopWindowsRelease,
    update: DesktopUpdateState,
) {
    val prepared = update.preparedDir != null
    Column(Modifier.width(550.dp)) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
            border = BorderStroke(
                1.dp,
                MaterialTheme.colorScheme.primary.copy(alpha = 0.22f),
            ),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 13.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = "当前版本",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = "v${DesktopBuildInfo.VERSION}",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                }
                Text(
                    text = "→",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.End,
                ) {
                    Text(
                        text = "最新版本",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = "v${release.versionName}",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }
        val metadata = buildList {
            release.publishedAt?.take(10)?.takeIf { it.isNotBlank() }?.let { add("发布于 $it") }
            (release.portableSize ?: release.size)?.takeIf { it > 0 }?.let { add("更新包 ${formatBytes(it)}") }
        }
        if (metadata.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            Text(
                text = metadata.joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(14.dp))
        if (update.downloading) {
            UpdateProgress(
                release = release,
                progress = update.progress,
                preparing = update.preparing,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = if (update.preparing) {
                    "正在校验并准备新版本，完成后重启即可生效。"
                } else {
                    "下载完成后会自动校验并准备新版本。关闭此窗口不会中断下载。"
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else if (prepared) {
            Spacer(Modifier.height(14.dp))
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Filled.Check,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "更新已准备好，重启后将自动完成更新。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = "无需安装程序，HaiCubeLauncher 会自动关闭并重启到新版本。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else if (update.error == null) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = "点击“立即更新”下载更新。下载并校验完成后，重启 HaiCubeLauncher 即可完成更新，无需运行安装程序。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                )
            }
        }
        update.error?.let { error ->
            Spacer(Modifier.height(14.dp))
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.errorContainer,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = error,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                )
            }
        }
        Spacer(Modifier.height(14.dp))
        Text(
            text = "更新内容",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.height(6.dp))
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(
                1.dp,
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
            ),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier
                    .heightIn(max = 170.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                val notes = release.notes.ifEmpty { listOf("常规改进与修复") }
                notes.forEach { note ->
                    Row {
                        Text("•", modifier = Modifier.width(14.dp))
                        Text(
                            text = note,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun UpdateProgress(
    release: DesktopWindowsRelease?,
    progress: Float,
    preparing: Boolean,
) {
    val fraction = progress.coerceIn(0f, 1f)
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = if (preparing) {
                    "正在校验并准备更新…"
                } else if (progress > 0f) {
                    "正在下载更新包 ${(fraction * 100).toInt()}%"
                } else {
                    "正在连接下载源…"
                },
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Medium,
            )
            val totalBytes = (release?.portableSize ?: release?.size)?.takeIf { it > 0 }
            if (!preparing && progress > 0f && totalBytes != null) {
                Spacer(Modifier.weight(1f))
                Text(
                    text = "${formatBytes((totalBytes * fraction).toLong())} / ${formatBytes(totalBytes)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        if (preparing) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        } else if (progress > 0f) {
            LinearProgressIndicator(
                progress = { fraction },
                modifier = Modifier.fillMaxWidth(),
            )
        } else {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun UpdateIntervalChoice(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(999.dp),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
        border = if (selected) BorderStroke(1.dp, MaterialTheme.colorScheme.primary) else null,
    ) {
        Text(
            text = label,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(horizontal = 13.dp, vertical = 8.dp),
        )
    }
}

private fun updateStatusTitle(update: DesktopUpdateState, lastUpdateCheckAt: Long): String = when {
    update.checking -> "正在检查更新"
    update.error != null -> "更新未完成"
    update.preparing -> "正在校验并准备更新"
    update.downloading -> "正在下载更新包"
    update.preparedDir != null && update.latest != null ->
        "新版本 v${update.latest.versionName} 已就绪"
    update.latest != null -> "发现新版本 v${update.latest.versionName}"
    lastUpdateCheckAt > 0L -> "应用已是最新版本"
    else -> "尚未检查更新"
}

private fun updateStatusDetail(
    update: DesktopUpdateState,
    lastUpdateCheckAt: Long,
): String = when {
    update.checking -> "正在连接 HCL 更新服务…"
    update.error != null -> update.error
    update.preparing -> "正在校验并准备新版本"
    update.downloading -> "下载完成后会自动准备新版本，无需安装程序"
    update.preparedDir != null && update.latest != null -> "重启 HaiCubeLauncher 即可完成更新"
    update.latest != null -> "当前版本 v${DesktopBuildInfo.VERSION}，可下载新版本"
    lastUpdateCheckAt > 0L -> "上次检查：${formatUpdateTime(lastUpdateCheckAt)}"
    else -> "点击“检查更新”获取最新版本"
}

private fun formatUpdateTime(timestamp: Long): String = runCatching {
    DateTimeFormatter.ofPattern("M月d日 HH:mm", Locale.CHINA)
        .format(Instant.ofEpochMilli(timestamp).atZone(ZoneId.systemDefault()))
}.getOrDefault("刚刚")

private fun formatBytes(bytes: Long): String {
    if (bytes < 0) return ""
    return when {
        bytes >= 1_000_000_000L -> String.format(Locale.ROOT, "%.1f GB", bytes / 1_000_000_000.0)
        bytes >= 1_000_000L -> String.format(Locale.ROOT, "%.1f MB", bytes / 1_000_000.0)
        bytes >= 1_000L -> String.format(Locale.ROOT, "%.0f KB", bytes / 1_000.0)
        else -> "$bytes B"
    }
}
