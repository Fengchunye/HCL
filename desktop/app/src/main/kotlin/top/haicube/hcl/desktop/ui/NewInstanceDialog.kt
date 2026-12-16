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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import net.millida.launcher.core.loader.LoaderVersion
import net.millida.launcher.core.mojang.VersionManifest
import top.haicube.hcl.desktop.LauncherController

private const val PICKER_GAME = "game"
private const val PICKER_LOADER = "loader"

@Composable
fun NewInstanceDialog(
    controller: LauncherController,
    initialVersion: VersionManifest.ManifestEntry? = null,
    onDismiss: () -> Unit,
    onCreated: () -> Unit = {},
) {
    var name by remember { mutableStateOf("") }
    var autoName by remember { mutableStateOf("") }
    var versionEntry by remember { mutableStateOf(initialVersion) }
    var loader by remember { mutableStateOf("Vanilla") }
    var loaderVersion by remember { mutableStateOf("") }
    var versions by remember { mutableStateOf<List<VersionManifest.ManifestEntry>?>(null) }
    var versionsLoading by remember { mutableStateOf(true) }
    var versionsError by remember { mutableStateOf<String?>(null) }
    var versionReload by remember { mutableIntStateOf(0) }
    var loaderVersions by remember { mutableStateOf<List<LoaderVersion>?>(null) }
    var loaderLoading by remember { mutableStateOf(false) }
    var loaderError by remember { mutableStateOf<String?>(null) }
    var loaderReload by remember { mutableIntStateOf(0) }
    var picker by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(versionReload) {
        versionsLoading = true
        versionsError = null
        runCatching { controller.listVersions() }
            .onSuccess {
                versions = it
                if (versionEntry == null) {
                    versionEntry = it.firstOrNull { entry -> entry.type == "release" } ?: it.firstOrNull()
                }
                versionsLoading = false
            }
            .onFailure {
                versionsError = it.message ?: "无法获取版本列表"
                versionsLoading = false
            }
    }

    LaunchedEffect(versionEntry?.id, loader, loaderReload) {
        loaderError = null
        if (versionEntry == null || loader == "Vanilla") {
            loaderVersions = emptyList()
            loaderLoading = false
            loaderVersion = ""
            return@LaunchedEffect
        }
        loaderLoading = true
        loaderVersions = null
        runCatching { controller.listLoaderVersions(versionEntry!!.id, loader) }
            .onSuccess { found ->
                loaderVersions = found
                loaderVersion = (found.firstOrNull { it.stable } ?: found.firstOrNull())?.version.orEmpty()
                loaderLoading = false
            }
            .onFailure {
                loaderError = it.message ?: "无法获取 $loader 版本列表"
                loaderLoading = false
            }
    }

    LaunchedEffect(versionEntry?.id, loader) {
        val version = versionEntry ?: return@LaunchedEffect
        val suggested = "${version.id} ${if (loader == "Vanilla") "原版" else loader}"
        if (name.isBlank() || name == autoName) {
            name = suggested
            autoName = suggested
        }
    }

    val canCreate = loaderVersion.isNotEmptyIfNeeded(loader) &&
        !loaderLoading &&
        name.isNotBlank() &&
        versionEntry != null

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("新建实例", fontWeight = FontWeight.ExtraBold) },
        text = {
            Column(
                modifier = Modifier.width(520.dp).heightIn(max = 520.dp).verticalScroll(rememberScrollState()),
            ) {
                Text("实例名称", style = MaterialTheme.typography.labelLarge)
                Spacer(Modifier.height(5.dp))
                OutlinedTextField(
                    value = name,
                    onValueChange = {
                        name = it.take(48)
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("例如：生存服 1.20.1") },
                )
                Spacer(Modifier.height(16.dp))
                Text("Minecraft 版本", style = MaterialTheme.typography.labelLarge)
                Spacer(Modifier.height(5.dp))
                OutlinedButton(
                    onClick = { picker = PICKER_GAME },
                    enabled = !versionsLoading && versionsError == null,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = when {
                            versionsLoading -> "正在读取版本列表…"
                            versionsError != null -> "版本列表获取失败"
                            versionEntry != null -> "${versionEntry!!.id}  (${versionEntry!!.type})"
                            else -> "选择版本"
                        },
                        modifier = Modifier.weight(1f),
                    )
                }
                if (versionsError != null) {
                    Spacer(Modifier.height(5.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = versionsError.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = { versionReload += 1 }) { Text("重试") }
                    }
                }
                Spacer(Modifier.height(16.dp))
                Text("加载器", style = MaterialTheme.typography.labelLarge)
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    listOf("Vanilla", "Fabric", "Forge", "NeoForge").forEach { candidate ->
                        LoaderChoice(
                            label = candidate,
                            selected = loader == candidate,
                            onClick = {
                                if (loader != candidate) {
                                    loader = candidate
                                    loaderVersion = ""
                                }
                            },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                if (loader != "Vanilla") {
                    Spacer(Modifier.height(12.dp))
                    OutlinedButton(
                        onClick = { picker = PICKER_LOADER },
                        enabled = !loaderLoading && loaderError == null,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = when {
                                loaderLoading -> "正在读取 $loader 版本…"
                                loaderError != null -> "$loader 版本获取失败"
                                loaderVersion.isNotEmpty() -> "$loader $loaderVersion"
                                else -> "选择 $loader 版本"
                            },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    if (loaderError != null) {
                        Spacer(Modifier.height(5.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = loaderError.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                                modifier = Modifier.weight(1f),
                            )
                            TextButton(onClick = { loaderReload += 1 }) { Text("重试") }
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                Text(
                    text = "创建后可在首页安装并启动；首次启动会补齐游戏文件、依赖和资源。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val version = versionEntry ?: return@Button
                    if (controller.createInstance(
                            rawName = name,
                            minecraftVersion = version.id,
                            versionType = version.type,
                            loader = loader,
                            loaderVersion = loaderVersion,
                        )
                    ) {
                        onDismiss()
                        onCreated()
                    }
                },
                enabled = canCreate,
            ) {
                Text("创建")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        },
    )

    if (picker == PICKER_GAME) {
        PickerDialog(
            title = "选择 Minecraft 版本",
            entries = versions.orEmpty().map { entry ->
                PickerEntry(
                    value = entry.id,
                    label = entry.id,
                    detail = if (entry.type == "release") "正式版" else entry.type,
                )
            },
            loading = versionsLoading,
            error = versionsError,
            onRetry = { versionReload += 1 },
            onDismiss = { picker = null },
            onSelect = { selected ->
                versionEntry = versions.orEmpty().firstOrNull { it.id == selected.value }
                picker = null
            },
        )
    }
    if (picker == PICKER_LOADER) {
        PickerDialog(
            title = "选择 $loader 版本",
            entries = loaderVersions.orEmpty().map { entry ->
                PickerEntry(
                    value = entry.version,
                    label = entry.version,
                    detail = if (entry.stable) "稳定" else "测试",
                )
            },
            loading = loaderLoading,
            error = loaderError,
            onRetry = { loaderReload += 1 },
            onDismiss = { picker = null },
            onSelect = { selected ->
                loaderVersion = selected.value
                picker = null
            },
        )
    }
}

@Composable
private fun LoaderChoice(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
        border = if (selected) BorderStroke(1.dp, MaterialTheme.colorScheme.primary) else null,
        modifier = modifier,
    ) {
        Text(
            text = label,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
        )
    }
}

private fun String.isNotEmptyIfNeeded(loader: String): Boolean =
    loader == "Vanilla" || isNotBlank()
