package top.haicube.hcl.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import top.haicube.hcl.data.GameInstance
import top.haicube.hcl.data.MinecraftVersion

private val LOADERS = listOf("Vanilla", "Fabric", "Forge", "NeoForge")

@Composable
internal fun ModpackPromptDialog(
    prompt: ModpackPromptState,
    instances: List<GameInstance>,
    versions: List<MinecraftVersion>,
    loadingVersions: Boolean,
    onLoadVersions: () -> Unit,
    onLoadLoaderVersions: (String, String) -> Unit,
    onConfirm: (String, String?, String?, String?, String?) -> Unit,
    onDismiss: () -> Unit,
) {
    var name by remember(prompt.id) { mutableStateOf(prompt.defaultName) }
    var useExisting by remember(prompt.id) { mutableStateOf(prompt.isGeneric && instances.isNotEmpty()) }
    var targetId by remember(prompt.id) { mutableStateOf<String?>(null) }
    var gameVersion by remember(prompt.id) { mutableStateOf("") }
    var loader by remember(prompt.id) { mutableStateOf("") }
    var loaderVersion by remember(prompt.id) { mutableStateOf("") }
    var showVersionPicker by remember { mutableStateOf(false) }
    var showLoaderPicker by remember { mutableStateOf(false) }

    LaunchedEffect(prompt.id, prompt.isGeneric) {
        if (prompt.isGeneric && versions.isEmpty()) onLoadVersions()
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
        onDismissRequest = onDismiss,
        title = {
            Text(prompt.title, fontWeight = FontWeight.ExtraBold)
        },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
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
                        onValueChange = { name = it.take(80) },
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
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 240.dp)
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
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
                            if (versions.isEmpty() && !loadingVersions) onLoadVersions()
                            showVersionPicker = true
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = when {
                                loadingVersions && versions.isEmpty() -> "正在读取版本列表…"
                                gameVersion.isNotBlank() -> gameVersion
                                versions.isEmpty() -> "读取版本列表"
                                else -> "选择 Minecraft 版本"
                            },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Text("加载器", style = MaterialTheme.typography.labelLarge)
                    Spacer(Modifier.height(5.dp))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        LOADERS.forEach { candidate ->
                            FilterChip(
                                selected = loader == candidate,
                                onClick = {
                                    if (loader != candidate) {
                                        loader = candidate
                                        loaderVersion = ""
                                        if (candidate != "Vanilla" && gameVersion.isNotBlank()) {
                                            onLoadLoaderVersions(gameVersion, candidate)
                                        }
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
                            onClick = { showLoaderPicker = true },
                            modifier = Modifier.fillMaxWidth(),
                            enabled = !prompt.loadingLoaderVersions && prompt.loaderVersions.isNotEmpty(),
                        ) {
                            Text(
                                text = when {
                                    prompt.loadingLoaderVersions -> "正在读取 $loader 版本…"
                                    loaderVersion.isNotBlank() -> loaderVersion
                                    prompt.loaderVersionsError != null -> "读取失败，点击重试"
                                    else -> "选择 $loader 版本"
                                },
                                modifier = Modifier.weight(1f),
                            )
                        }
                        if (prompt.loaderVersionsError != null) {
                            TextButton(
                                onClick = { onLoadLoaderVersions(gameVersion, loader) },
                            ) {
                                Text("重试加载 $loader 版本")
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onConfirm(
                        name.trim(),
                        if (prompt.isGeneric && useExisting) targetId else null,
                        if (needsNew) gameVersion else null,
                        if (needsNew) loader else null,
                        if (needsNew && loader != "Vanilla") loaderVersion else null,
                    )
                },
                enabled = canConfirm,
            ) {
                Text("确认")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消")
            }
        },
    )

    if (showVersionPicker) {
        val releases = versions.filter { it.type == "release" }.ifEmpty { versions }
        AlertDialog(
            onDismissRequest = { showVersionPicker = false },
            title = { Text("选择 Minecraft 版本") },
            text = {
                if (loadingVersions && releases.isEmpty()) {
                    Text("正在读取版本列表…")
                } else if (releases.isEmpty()) {
                    Text("版本列表不可用，请稍后重试。")
                } else {
                    LazyColumn(modifier = Modifier.heightIn(max = 380.dp)) {
                        items(releases, key = { it.id }) { version ->
                            Text(
                                text = version.id,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        gameVersion = version.id
                                        loaderVersion = ""
                                        showVersionPicker = false
                                        if (loader in setOf("Fabric", "Forge", "NeoForge")) {
                                            onLoadLoaderVersions(version.id, loader)
                                        }
                                    }
                                    .padding(vertical = 10.dp),
                                style = MaterialTheme.typography.bodyLarge,
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showVersionPicker = false }) { Text("关闭") }
            },
        )
    }

    if (showLoaderPicker) {
        AlertDialog(
            onDismissRequest = { showLoaderPicker = false },
            title = { Text("选择 $loader 版本") },
            text = {
                if (prompt.loadingLoaderVersions) {
                    Text("正在读取 $loader 版本…")
                } else if (prompt.loaderVersions.isEmpty()) {
                    Text("没有可用的 $loader 版本。")
                } else {
                    LazyColumn(modifier = Modifier.heightIn(max = 380.dp)) {
                        items(prompt.loaderVersions, key = { "${it.loader}-${it.version}" }) { version ->
                            Text(
                                text = version.version + if (version.stable) "" else "（测试版）",
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        loaderVersion = version.version
                                        showLoaderPicker = false
                                    }
                                    .padding(vertical = 10.dp),
                                style = MaterialTheme.typography.bodyLarge,
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showLoaderPicker = false }) { Text("关闭") }
            },
        )
    }
}
