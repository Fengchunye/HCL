package top.haicube.hcl.desktop.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import top.haicube.hcl.desktop.DesktopBuildInfo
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
                        text = "通过 HCL 更新服务检查新版 Windows 安装包",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Badge("v${DesktopBuildInfo.VERSION}")
            }
            Spacer(Modifier.height(12.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Button(
                    onClick = { controller.checkForUpdate(manual = true) },
                    enabled = !update.checking && !update.downloading,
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
                            Icons.Filled.Refresh,
                            contentDescription = null,
                            modifier = Modifier.size(17.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                    }
                    Text(if (update.checking) "检查中…" else "检查更新")
                }
                if (update.latest != null) {
                    TextButton(onClick = controller::showUpdateDialog) { Text("更新说明") }
                }
            }
            Spacer(Modifier.height(8.dp))
            val status = updateStatus(update, settings.lastUpdateCheckAt)
            Text(
                text = status,
                style = MaterialTheme.typography.bodySmall,
                color = if (update.error != null) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            )
            if (update.downloading) {
                Spacer(Modifier.height(8.dp))
                if (update.progress > 0f) {
                    LinearProgressIndicator(
                        progress = { update.progress.coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
            }
            if (update.latest != null) {
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (update.downloadedFile != null && !update.downloading) {
                        Button(onClick = controller::installDownloadedUpdate) { Text("安装更新") }
                    } else if (!update.downloading) {
                        Button(onClick = controller::downloadUpdate) { Text("下载更新") }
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
                "更新包会校验 SHA-256；安装时请按 Windows 安装程序提示完成升级并重新打开 HCL。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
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
        title = { Text("发现新版本 v${release.versionName}", fontWeight = FontWeight.ExtraBold) },
        text = {
            UpdateDetails(
                release = release,
                progress = update.progress,
                downloading = update.downloading,
                downloaded = update.downloadedFile != null,
                error = update.error,
            )
        },
        confirmButton = {
            if (!update.downloading) {
                if (update.downloadedFile != null) {
                    Button(onClick = controller::installDownloadedUpdate) { Text("安装更新") }
                } else {
                    Button(onClick = controller::downloadUpdate) { Text("下载更新") }
                }
            }
        },
        dismissButton = {
            TextButton(onClick = controller::dismissUpdateDialog) {
                Text(if (update.downloading) "后台下载" else "稍后")
            }
        },
    )
}

@Composable
private fun UpdateDetails(
    release: DesktopWindowsRelease,
    progress: Float,
    downloading: Boolean,
    downloaded: Boolean,
    error: String?,
) {
    Column(Modifier.width(500.dp)) {
        Text(
            text = "当前版本 v${DesktopBuildInfo.VERSION} → 新版本 v${release.versionName}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(10.dp))
        Column(
            modifier = Modifier.heightIn(max = 190.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            val notes = release.notes.ifEmpty { listOf("常规改进与修复") }
            notes.forEach { note ->
                Row {
                    Text("•", modifier = Modifier.width(14.dp))
                    Text(note, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
        if (downloading) {
            Spacer(Modifier.height(12.dp))
            if (progress > 0f) {
                LinearProgressIndicator(
                    progress = { progress.coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "正在下载更新包… ${(progress * 100).toInt()}%",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "正在下载更新包…",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (downloaded && !downloading) {
            Spacer(Modifier.height(8.dp))
            Text(
                text = "更新包已下载并通过校验，可以安装。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        if (error != null) {
            Spacer(Modifier.height(8.dp))
            Text(
                text = error,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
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

private fun updateStatus(
    update: top.haicube.hcl.desktop.DesktopUpdateState,
    lastUpdateCheckAt: Long,
): String = when {
    update.checking -> "正在检查更新…"
    update.error != null -> "检查失败：${update.error}"
    update.downloading -> "正在下载更新包…"
    update.downloadedFile != null && update.latest != null -> "新版本 v${update.latest.versionName} 已下载，可以安装。"
    update.latest != null -> "发现新版本 v${update.latest.versionName}"
    lastUpdateCheckAt > 0L -> "当前已是最新版本"
    else -> "尚未检查更新"
}
