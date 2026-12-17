package top.haicube.hcl.desktop.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import net.millida.launcher.core.loader.LoaderVersion
import net.millida.launcher.core.mojang.VersionManifest
import top.haicube.hcl.desktop.DesktopModpackProgress
import top.haicube.hcl.desktop.DesktopModpackPrompt
import top.haicube.hcl.desktop.LauncherController
import top.haicube.hcl.desktop.data.DesktopInstance

private val LOADERS = listOf("Vanilla", "Fabric", "Forge", "NeoForge")

@Composable
internal fun ModpackPromptDialog(
    controller: LauncherController,
    prompt: DesktopModpackPrompt,
    instances: List<DesktopInstance>,
) {
    var name by remember(prompt.id) { mutableStateOf(prompt.defaultName) }
    var useExisting by remember(prompt.id) { mutableStateOf(prompt.isGeneric && instances.isNotEmpty()) }
    var targetId by remember(prompt.id) { mutableStateOf<String?>(null) }
    var gameVersion by remember(prompt.id) { mutableStateOf("") }
    var loader by remember(prompt.id) { mutableStateOf("") }
    var loaderVersion by remember(prompt.id) { mutableStateOf("") }
    var versions by remember(prompt.id) { mutableStateOf<List<VersionManifest.ManifestEntry>?>(null) }
    var versionsLoading by remember(prompt.id) { mutableStateOf(false) }
    var versionsError by remember(prompt.id) { mutableStateOf<String?>(null) }
    var versionsReload by remember(prompt.id) { mutableIntStateOf(0) }
    var loaderVersions by remember(prompt.id) { mutableStateOf<List<LoaderVersion>>(emptyList()) }
    var loaderLoading by remember(prompt.id) { mutableStateOf(false) }
    var loaderError by remember(prompt.id) { mutableStateOf<String?>(null) }
    var loaderReload by remember(prompt.id) { mutableIntStateOf(0) }
    var picker by remember(prompt.id) { mutableStateOf<String?>(null) }

    LaunchedEffect(prompt.id, versionsReload) {
        if (!prompt.isGeneric) return@LaunchedEffect
        versionsLoading = true
        versionsError = null
        runCatching { controller.listVersions() }
            .onSuccess {
                versions = it
                versionsLoading = false
            }
            .onFailure {
                versionsError = it.message ?: "无法获取版本列表"
                versionsLoading = false
            }
    }

    LaunchedEffect(prompt.id, useExisting, gameVersion, loader, loaderReload) {
        if (!prompt.isGeneric || useExisting) return@LaunchedEffect
        if (gameVersion.isBlank() || loader !in setOf("Fabric", "Forge", "NeoForge")) {
            loaderVersions = emptyList()
            loaderLoading = false
            loaderError = null
            return@LaunchedEffect
        }
        loaderLoading = true
        loaderError = null
        runCatching { controller.listLoaderVersions(gameVersion, loader) }
            .onSuccess {
                loaderVersions = it
                loaderLoading = false
            }
            .onFailure {
                loaderVersions = emptyList()
                loaderError = it.message ?: "无法获取 $loader 版本列表"
                loaderLoading = false
            }
    }

    val trimmedName = name.trim()
    val duplicateName = trimmedName.isNotEmpty() &&
        instances.any { it.name.equals(trimmedName, ignoreCase = true) }
    val needsName = !prompt.isGeneric || !useExisting
    val needsNew = prompt.isGeneric && !useExisting
    val canConfirm = (!needsName || trimmedName.isNotEmpty()) &&
        (!prompt.isGeneric || !useExisting || targetId != null) &&
        (!needsNew || (gameVersion.isNotBlank() && loader.isNotBlank() &&
            (loader == "Vanilla" || loaderVersion.isNotBlank())))

    AlertDialog(
        onDismissRequest = { controller.cancelModpackPrompt() },
        title = { Text(prompt.title, fontWeight = FontWeight.ExtraBold) },
        text = {
            Column(
                modifier = Modifier
                    .width(520.dp)
                    .heightIn(max = 560.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                Text(
                    text = prompt.fileName,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = prompt.formatLabel,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(10.dp))
                if (prompt.isGeneric) {
                    Text(
                        text = "这个 ZIP 没有可用的版本/加载器信息。请选择现有实例，或选择 Minecraft 版本和加载器新建实例。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = useExisting,
                            onClick = { useExisting = true },
                            label = { Text("安装到现有实例") },
                        )
                        FilterChip(
                            selected = !useExisting,
                            onClick = { useExisting = false },
                            label = { Text("新建实例") },
                        )
                    }
                }
                if (needsName) {
                    Spacer(Modifier.height(10.dp))
                    Text("实例名称", style = MaterialTheme.typography.labelLarge)
                    Spacer(Modifier.height(5.dp))
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it.take(48) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        placeholder = { Text("输入实例名称") },
                    )
                    if (duplicateName) {
                        Text(
                            text = "已有同名实例，确认后会使用这个名称（不会自动改名）。",
                            modifier = Modifier.padding(top = 4.dp),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
                if (prompt.isGeneric && useExisting) {
                    Spacer(Modifier.height(10.dp))
                    Text("选择目标实例", style = MaterialTheme.typography.labelLarge)
                    Spacer(Modifier.height(5.dp))
                    if (instances.isEmpty()) {
                        Text(
                            text = "还没有实例，请切换到“新建实例”。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            instances.forEach { instance ->
                                val selected = targetId == instance.id
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (selected) {
                                        MaterialTheme.colorScheme.primaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.surfaceContainerHigh
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { targetId = instance.id },
                                ) {
                                    Column(modifier = Modifier.padding(10.dp)) {
                                        Text(
                                            text = instance.name,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = "Minecraft ${instance.minecraftVersion} · " +
                                                if (instance.loaderVersion.isBlank()) {
                                                    instance.loader
                                                } else {
                                                    "${instance.loader} ${instance.loaderVersion}"
                                                },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                if (needsNew) {
                    Spacer(Modifier.height(10.dp))
                    Text("Minecraft 版本", style = MaterialTheme.typography.labelLarge)
                    Spacer(Modifier.height(5.dp))
                    OutlinedButton(
                        onClick = {
                            if (versions == null && !versionsLoading) versionsReload += 1
                            picker = "game"
                        },
                        enabled = !versionsLoading && versionsError == null,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = when {
                                versionsLoading && versions == null -> "正在读取版本列表…"
                                versionsError != null -> "版本列表获取失败"
                                gameVersion.isNotBlank() -> gameVersion
                                else -> "选择 Minecraft 版本"
                            },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    if (versionsError != null) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = versionsError.orEmpty(),
                                modifier = Modifier.weight(1f),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                            )
                            TextButton(onClick = { versionsReload += 1 }) { Text("重试") }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text("加载器", style = MaterialTheme.typography.labelLarge)
                    Spacer(Modifier.height(5.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        LOADERS.forEach { candidate ->
                            FilterChip(
                                selected = loader == candidate,
                                onClick = {
                                    if (loader != candidate) {
                                        loader = candidate
                                        loaderVersion = ""
                                    }
                                },
                                label = { Text(candidate) },
                            )
                        }
                    }
                    if (loader in setOf("Fabric", "Forge", "NeoForge")) {
                        Spacer(Modifier.height(8.dp))
                        Text("$loader 版本", style = MaterialTheme.typography.labelLarge)
                        Spacer(Modifier.height(5.dp))
                        OutlinedButton(
                            onClick = { picker = "loader" },
                            enabled = !loaderLoading && loaderError == null && gameVersion.isNotBlank(),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = when {
                                    gameVersion.isBlank() -> "请先选择 Minecraft 版本"
                                    loaderLoading -> "正在读取 $loader 版本…"
                                    loaderError != null -> "$loader 版本获取失败"
                                    loaderVersion.isNotBlank() -> loaderVersion
                                    else -> "选择 $loader 版本"
                                },
                                modifier = Modifier.weight(1f),
                            )
                        }
                        if (loaderError != null) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = loaderError.orEmpty(),
                                    modifier = Modifier.weight(1f),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error,
                                )
                                TextButton(onClick = { loaderReload += 1 }) { Text("重试") }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    controller.confirmModpackPrompt(
                        name = name.trim(),
                        targetInstanceId = if (prompt.isGeneric && useExisting) targetId else null,
                        gameVersion = if (needsNew) gameVersion else null,
                        loader = if (needsNew) loader else null,
                        loaderVersion = if (needsNew && loader != "Vanilla") loaderVersion else null,
                    )
                },
                enabled = canConfirm,
            ) {
                Text("确认")
            }
        },
        dismissButton = {
            TextButton(onClick = { controller.cancelModpackPrompt() }) { Text("取消") }
        },
    )

    if (picker == "game") {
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
            onRetry = { versionsReload += 1 },
            onDismiss = { picker = null },
            onSelect = { selected ->
                gameVersion = selected.value
                loaderVersion = ""
                picker = null
            },
        )
    }
    if (picker == "loader") {
        PickerDialog(
            title = "选择 $loader 版本",
            entries = loaderVersions.map { entry ->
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
internal fun ModpackProgressDialog(
    progress: DesktopModpackProgress,
    onCancel: () -> Unit,
) {
    val fraction = when {
        progress.total > 0 -> (progress.current.toFloat() / progress.total).coerceIn(0f, 1f)
        else -> progress.progress
    }
    AlertDialog(
        onDismissRequest = {},
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "整合包",
                    modifier = Modifier.weight(1f),
                    fontWeight = FontWeight.ExtraBold,
                )
                TaskCloseButton(
                    onClick = onCancel,
                    contentDescription = "取消整合包任务",
                )
            }
        },
        text = {
            Column(Modifier.width(380.dp)) {
                Text(
                    text = progress.stage.ifBlank { "正在处理整合包…" },
                    style = MaterialTheme.typography.bodyMedium,
                )
                Spacer(Modifier.height(12.dp))
                if (fraction != null) {
                    LinearProgressIndicator(
                        progress = { fraction.coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onCancel) { Text("取消") }
        },
    )
}
