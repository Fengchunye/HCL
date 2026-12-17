package top.haicube.hcl.desktop.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.io.File
import javax.swing.JFileChooser
import javax.swing.filechooser.FileNameExtensionFilter
import top.haicube.hcl.desktop.LauncherController
import top.haicube.hcl.desktop.data.DesktopInstance
import top.haicube.hcl.desktop.data.DesktopInstanceContentItem
import top.haicube.hcl.desktop.data.DesktopInstanceContentKind
import top.haicube.hcl.desktop.data.GameWindowMode
import top.haicube.hcl.desktop.data.effectiveIsolation
import top.haicube.hcl.desktop.data.effectiveWindowMode
import top.haicube.hcl.desktop.ui.Badge
import top.haicube.hcl.desktop.ui.ConfirmDialog
import top.haicube.hcl.desktop.ui.HclCard

@Composable
fun InstanceSettingsScreen(
    controller: LauncherController,
    instance: DesktopInstance,
    onBack: () -> Unit,
) {
    var kind by remember(instance.id) { mutableStateOf(DesktopInstanceContentKind.MOD) }
    var items by remember { mutableStateOf<List<DesktopInstanceContentItem>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var pendingDelete by remember { mutableStateOf<DesktopInstanceContentItem?>(null) }
    val contentRevision by controller.contentRevision.collectAsState()
    val settings by controller.settings.collectAsState()
    LaunchedEffect(instance.id, kind, contentRevision) {
        loading = true
        items = controller.listInstanceContent(instance.id, kind)
        loading = false
    }
    Column(Modifier.fillMaxSize()) {
        InstanceSettingsHeader(
            instance = instance,
            onBack = onBack,
            onOpenFolder = { controller.openInstanceFolder(instance.id) },
        )
        Spacer(Modifier.height(12.dp))
        HclCard(modifier = Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = instance.name,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = instanceSummary(instance),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(8.dp))
                    Badge(
                        text = if (instance.gameInstalled) "游戏核心已就绪" else "游戏核心未完成",
                        color = if (instance.gameInstalled) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.error
                        },
                        container = if (instance.gameInstalled) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.errorContainer
                        },
                    )
                }
                Spacer(Modifier.width(16.dp))
                Button(
                    onClick = {
                        controller.selectInstance(instance.id)
                        controller.launchInstance(instance.id)
                    },
                ) {
                    Icon(Icons.Filled.PlayArrow, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text(if (instance.gameInstalled) "启动" else "安装并启动")
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        HclCard(modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.fillMaxWidth()) {
                Text(
                    text = "版本设置",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.ExtraBold,
                )
                Spacer(Modifier.height(10.dp))
                SettingDropdownRow(
                    label = "版本隔离",
                    hint = "当前：${if (instance.effectiveIsolation(settings)) "独立游戏数据目录" else "共享游戏数据目录"}",
                    value = when (instance.isolated) {
                        null -> "跟随全局"
                        true -> "开启"
                        false -> "关闭"
                    },
                    options = listOf(
                        "跟随全局" to { controller.setInstanceIsolation(instance.id, null) },
                        "开启" to { controller.setInstanceIsolation(instance.id, true) },
                        "关闭" to { controller.setInstanceIsolation(instance.id, false) },
                    ),
                )
                Spacer(Modifier.height(8.dp))
                SettingDropdownRow(
                    label = "游戏窗口",
                    hint = "当前：${instance.effectiveWindowMode(settings).label}",
                    value = instance.windowMode?.label ?: "跟随全局",
                    options = buildList {
                        add("跟随全局" to { controller.setInstanceWindowMode(instance.id, null) })
                        GameWindowMode.entries.forEach { mode ->
                            add(mode.label to { controller.setInstanceWindowMode(instance.id, mode) })
                        }
                    },
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            DesktopInstanceContentKind.entries.forEach { option ->
                ContentKindChip(
                    label = option.label,
                    selected = option == kind,
                    onClick = { kind = option },
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = "${kind.label} · ${items.size} 项",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = kindHint(kind),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (kind.canImport) {
                TextButton(
                    onClick = {
                        val source = chooseInstanceContentFile(
                            kind,
                            controller.contentDownloadDirectory(),
                        )
                        if (source != null) {
                            controller.importInstanceContent(instance.id, kind, source)
                        }
                    },
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text("添加")
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        when {
            loading -> Box(
                modifier = Modifier.fillMaxWidth().weight(1f),
                contentAlignment = Alignment.Center,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(10.dp))
                    Text(
                        "正在读取${kind.label}…",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            items.isEmpty() -> Box(
                modifier = Modifier.fillMaxWidth().weight(1f),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = emptyContentHint(kind),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            else -> LazyColumn(
                modifier = Modifier.fillMaxWidth().weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 24.dp),
            ) {
                items(items, key = { it.name }) { item ->
                    InstanceContentRow(
                        item = item,
                        kind = kind,
                        onToggle = { enabled ->
                            controller.setInstanceContentEnabled(
                                instance.id,
                                kind,
                                item.name,
                                enabled,
                            )
                        },
                        onDelete = { pendingDelete = item },
                    )
                }
            }
        }
    }
    pendingDelete?.let { item ->
        ConfirmDialog(
            title = "删除${kind.label}",
            message = "确定删除“${item.displayName}”吗？",
            confirmLabel = "删除",
            onConfirm = {
                controller.deleteInstanceContent(instance.id, kind, item.name)
                pendingDelete = null
            },
            onDismiss = { pendingDelete = null },
        )
    }
}

@Composable
private fun SettingDropdownRow(
    label: String,
    hint: String,
    value: String,
    options: List<Pair<String, () -> Unit>>,
) {
    var expanded by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = hint,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Box {
            OutlinedButton(
                onClick = { expanded = true },
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
            ) {
                Text(value)
                Icon(Icons.Filled.ArrowDropDown, contentDescription = null)
            }
            DropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false },
            ) {
                options.forEach { (option, action) ->
                    DropdownMenuItem(
                        text = { Text(option) },
                        onClick = {
                            expanded = false
                            action()
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun InstanceSettingsHeader(
    instance: DesktopInstance,
    onBack: () -> Unit,
    onOpenFolder: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onBack) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回首页")
        }
        Column(Modifier.weight(1f)) {
            Text(
                text = "实例设置",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Text(
                text = instance.name,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        OutlinedButton(onClick = onOpenFolder) {
            Icon(Icons.Filled.FolderOpen, contentDescription = null)
            Spacer(Modifier.width(6.dp))
            Text("打开文件夹")
        }
    }
}

@Composable
private fun ContentKindChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(999.dp),
        color = if (selected) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainer
        },
        border = if (selected) {
            BorderStroke(1.dp, MaterialTheme.colorScheme.primary)
        } else {
            null
        },
    ) {
        Text(
            text = label,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) {
                MaterialTheme.colorScheme.onPrimaryContainer
            } else {
                MaterialTheme.colorScheme.onSurface
            },
            modifier = Modifier.padding(horizontal = 15.dp, vertical = 8.dp),
        )
    }
}

@Composable
private fun InstanceContentRow(
    item: DesktopInstanceContentItem,
    kind: DesktopInstanceContentKind,
    onToggle: (Boolean) -> Unit,
    onDelete: () -> Unit,
) {
    HclCard(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = contentIcon(kind),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(26.dp),
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = item.displayName,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = if (item.isDirectory) "文件夹" else formatBytes(item.size),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (!item.enabled) {
                        Badge(
                            text = "已禁用",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            container = MaterialTheme.colorScheme.surfaceContainerHigh,
                        )
                    }
                }
            }
            if (kind.canToggle) {
                Spacer(Modifier.width(8.dp))
                Switch(checked = item.enabled, onCheckedChange = onToggle)
            }
            IconButton(
                onClick = onDelete,
                modifier = Modifier.size(38.dp),
            ) {
                Icon(
                    Icons.Filled.Delete,
                    contentDescription = "删除${item.displayName}",
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

private fun chooseInstanceContentFile(
    kind: DesktopInstanceContentKind,
    startDirectory: File,
): File? {
    val initial = startDirectory.takeIf { it.isDirectory }
        ?: File(System.getProperty("user.home"))
    val chooser = JFileChooser(initial).apply {
        dialogTitle = "添加${kind.label}"
        fileSelectionMode = JFileChooser.FILES_ONLY
        isAcceptAllFileFilterUsed = false
        fileFilter = FileNameExtensionFilter(
            "${kind.label} (${kind.acceptedExtensions.joinToString(" / ") { ".$it" }})",
            *kind.acceptedExtensions.toTypedArray(),
        )
    }
    return if (chooser.showOpenDialog(null) == JFileChooser.APPROVE_OPTION) {
        chooser.selectedFile
    } else {
        null
    }
}

private fun contentIcon(kind: DesktopInstanceContentKind): ImageVector = when (kind) {
    DesktopInstanceContentKind.MOD -> Icons.Filled.Extension
    DesktopInstanceContentKind.SHADER -> Icons.Filled.Brush
    DesktopInstanceContentKind.RESOURCEPACK -> Icons.Filled.Palette
    DesktopInstanceContentKind.SAVE -> Icons.Filled.Folder
}

private fun instanceSummary(instance: DesktopInstance): String {
    val loader = if (instance.loaderVersion.isBlank()) {
        instance.loader
    } else {
        "${instance.loader} ${instance.loaderVersion}"
    }
    return "Minecraft ${instance.minecraftVersion} · $loader"
}

private fun kindHint(kind: DesktopInstanceContentKind): String = when (kind) {
    DesktopInstanceContentKind.MOD -> "开关可启用或禁用模组；支持添加 .jar / .zip"
    DesktopInstanceContentKind.SHADER -> "支持添加 .zip 光影包；需要 Iris 或 OptiFine 生效"
    DesktopInstanceContentKind.RESOURCEPACK -> "支持添加 .zip 资源包"
    DesktopInstanceContentKind.SAVE -> "世界存档目录"
}

private fun emptyContentHint(kind: DesktopInstanceContentKind): String = when (kind) {
    DesktopInstanceContentKind.MOD -> "还没有模组文件，点击“添加”导入。"
    DesktopInstanceContentKind.SHADER -> "还没有光影包，点击“添加”导入。"
    DesktopInstanceContentKind.RESOURCEPACK -> "还没有资源包，点击“添加”导入。"
    DesktopInstanceContentKind.SAVE -> "还没有世界存档。"
}

private fun formatBytes(bytes: Long): String {
    if (bytes < 0) return ""
    return when {
        bytes >= 1_000_000_000L -> "${bytes / 1_000_000_000L} GB"
        bytes >= 1_000_000L -> "${bytes / 100_000 / 10.0} MB"
        bytes >= 1_000L -> "${bytes / 1_000L} KB"
        else -> "$bytes B"
    }
}
