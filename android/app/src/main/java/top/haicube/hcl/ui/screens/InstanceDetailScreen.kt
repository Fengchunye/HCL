package top.haicube.hcl.ui.screens

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import top.haicube.hcl.HclViewModel
import top.haicube.hcl.data.GameInstance
import top.haicube.hcl.data.InstanceContentItem
import top.haicube.hcl.data.InstanceContentKind
import top.haicube.hcl.ui.GameInstallState
import top.haicube.hcl.ui.components.HclCard
import top.haicube.hcl.ui.components.TagChip
import top.haicube.hcl.ui.components.loaderIconRes

@Composable
internal fun InstanceDetailScreen(
    viewModel: HclViewModel,
    instance: GameInstance,
    install: GameInstallState?,
    onBack: () -> Unit,
) {
    BackHandler(onBack = onBack)
    var kind by remember(instance.id) { mutableStateOf(InstanceContentKind.MOD) }
    var files by remember { mutableStateOf<List<InstanceContentItem>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var pendingImportKind by remember { mutableStateOf<InstanceContentKind?>(null) }
    var pendingDelete by remember { mutableStateOf<InstanceContentItem?>(null) }
    val contentRevision by viewModel.contentRevision.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val installState = install?.takeIf { it.instanceId == instance.id }
    var entered by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { entered = true }
    val panelAlpha by animateFloatAsState(
        targetValue = if (entered) 1f else 0f,
        animationSpec = tween(220),
        label = "instance-detail-alpha",
    )
    val panelOffset by animateFloatAsState(
        targetValue = if (entered) 0f else 36f,
        animationSpec = tween(260),
        label = "instance-detail-slide",
    )

    val picker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        val target = pendingImportKind
        pendingImportKind = null
        if (uri != null && target != null) {
            viewModel.importInstanceContent(instance, target, uri)
        }
    }

    LaunchedEffect(instance.id, kind, contentRevision) {
        loading = true
        files = viewModel.listInstanceContent(instance, kind)
        loading = false
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .graphicsLayer {
                alpha = panelAlpha
                translationY = panelOffset
            },
        contentPadding = PaddingValues(bottom = 26.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.Filled.ArrowBack, contentDescription = "返回首页")
                }
                Text(
                    text = "实例设置",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.ExtraBold,
                )
            }
        }

        item {
            InstanceSummary(
                viewModel = viewModel,
                instance = instance,
                installState = installState,
            )
        }

        item {
            VersionIsolationCard(
                instance = instance,
                globalDefault = settings.versionIsolationDefault,
                onSelect = { isolated -> viewModel.setInstanceIsolation(instance.id, isolated) },
            )
        }

        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                InstanceContentKind.entries.forEach { entry ->
                    ContentKindChip(
                        label = entry.label,
                        selected = entry == kind,
                        onClick = { kind = entry },
                    )
                }
            }
        }

        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${kind.label} · ${files.size} 项",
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
                            pendingImportKind = kind
                            picker.launch(arrayOf("*/*"))
                        },
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Add,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                        Text("添加")
                    }
                }
            }
        }

        if (loading) {
            item {
                DetailCardMessage("正在读取${kind.label}列表…", loading = true)
            }
        } else if (files.isEmpty()) {
            item {
                DetailCardMessage("还没有${kind.label}。")
            }
        } else {
            items(files, key = { it.name }) { item ->
                InstanceContentRow(
                    item = item,
                    kind = kind,
                    canToggle = kind.canToggle,
                    onToggle = { enabled ->
                        viewModel.setInstanceContentEnabled(instance, kind, item.name, enabled)
                    },
                    onDelete = { pendingDelete = item },
                )
            }
        }
    }

    pendingDelete?.let { item ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("删除${kind.label}") },
            text = { Text("确定删除“${item.displayName}”吗？") },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.deleteInstanceContent(instance, kind, item.name)
                        pendingDelete = null
                    },
                ) {
                    Text("删除")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) {
                    Text("取消")
                }
            },
        )
    }
}

@Composable
private fun VersionIsolationCard(
    instance: GameInstance,
    globalDefault: Boolean,
    onSelect: (Boolean?) -> Unit,
) {
    val effective = instance.isolated ?: globalDefault
    val source = if (instance.isolated == null) "跟随全局" else "版本单独设置"
    HclCard(modifier = Modifier.padding(horizontal = 20.dp)) {
        Column {
            Text(
                text = "版本隔离",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(3.dp))
            Text(
                text = "关闭后与其他未隔离版本共用游戏数据目录。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val options = listOf<Pair<String, Boolean?>>(
                    "跟随全局" to null,
                    "开启" to true,
                    "关闭" to false,
                )
                options.forEach { (label, value) ->
                    ContentKindChip(
                        label = label,
                        selected = instance.isolated == value,
                        onClick = { onSelect(value) },
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = "当前生效：${if (effective) "隔离" else "共享"}（$source）",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun InstanceSummary(
    viewModel: HclViewModel,
    instance: GameInstance,
    installState: GameInstallState?,
) {
    val loaderLabel = if (instance.loaderVersion.isBlank()) {
        instance.loader
    } else {
        "${instance.loader} ${instance.loaderVersion}"
    }
    HclCard(
        modifier = Modifier.padding(horizontal = 20.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            androidx.compose.foundation.Image(
                painter = painterResource(loaderIconRes(instance.loader)),
                contentDescription = "${instance.loader} 实例",
                modifier = Modifier.size(52.dp),
                contentScale = ContentScale.Fit,
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 12.dp),
            ) {
                Text(
                    text = instance.name,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "Minecraft ${instance.minecraftVersion} · $loaderLabel",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TagChip(if (instance.gameInstalled) "游戏核心已就绪" else "游戏核心未完成")
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        if (installState != null) {
            Text(
                text = buildString {
                    append(installState.stage)
                    if (installState.total > 0) {
                        append(" ${installState.current}/${installState.total}")
                    }
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary,
            )
            Spacer(Modifier.height(4.dp))
            if (installState.total > 0) {
                LinearProgressIndicator(
                    progress = {
                        (installState.current.toFloat() / installState.total).coerceIn(0f, 1f)
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            } else {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
        } else if (!instance.gameInstalled) {
            OutlinedButton(
                onClick = { viewModel.installGameCore(instance) },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.Download,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(5.dp))
                Text("下载游戏核心")
            }
        } else {
            Button(
                onClick = { viewModel.launchInstance(instance) },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.PlayArrow,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(5.dp))
                Text("启动")
            }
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
        shape = RoundedCornerShape(50),
        color = if (selected) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
        modifier = Modifier.clickable(onClick = onClick),
    ) {
        Text(
            text = label,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
        )
    }
}

@Composable
private fun InstanceContentRow(
    item: InstanceContentItem,
    kind: InstanceContentKind,
    canToggle: Boolean,
    onToggle: (Boolean) -> Unit,
    onDelete: () -> Unit,
) {
    HclCard(
        modifier = Modifier.padding(horizontal = 20.dp),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ContentIcon(item = item, kind = kind)
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.displayName,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = if (item.isDirectory) "文件夹" else formatBytes(item.size),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (!item.enabled) {
                        TagChip("已禁用")
                    }
                }
            }
            if (canToggle) {
                Switch(
                    checked = item.enabled,
                    onCheckedChange = onToggle,
                )
            }
            IconButton(onClick = onDelete) {
                Icon(
                    imageVector = Icons.Filled.Delete,
                    contentDescription = "删除${item.displayName}",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun ContentIcon(
    item: InstanceContentItem,
    kind: InstanceContentKind,
) {
    val fallbackIcon = when (kind) {
        InstanceContentKind.MOD -> Icons.Filled.Extension
        InstanceContentKind.SHADER -> Icons.Filled.Brush
        InstanceContentKind.RESOURCEPACK -> Icons.Filled.Palette
        InstanceContentKind.SAVE -> Icons.Filled.Folder
    }
    val fallbackPainter = rememberVectorPainter(image = fallbackIcon)
    Box(
        modifier = Modifier.size(36.dp),
        contentAlignment = Alignment.Center,
    ) {
        val iconFile = item.iconFile
        if (iconFile != null) {
            AsyncImage(
                model = iconFile,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Fit,
                error = fallbackPainter,
            )
        } else {
            Icon(
                imageVector = fallbackIcon,
                contentDescription = null,
                modifier = Modifier.size(26.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun DetailCardMessage(text: String, loading: Boolean = false) {
    HclCard(
        modifier = Modifier.padding(horizontal = 20.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (loading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(22.dp),
                    strokeWidth = 2.dp,
                )
            }
            Text(
                text = text,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private fun kindHint(kind: InstanceContentKind): String {
    return when (kind) {
        InstanceContentKind.MOD -> "开关可启用或禁用模组；支持添加 .jar / .zip"
        InstanceContentKind.SHADER -> "支持添加 .zip 光影包；需要 Iris 或 OptiFine 生效"
        InstanceContentKind.RESOURCEPACK -> "支持添加 .zip 资源包"
        InstanceContentKind.SAVE -> "世界存档目录"
    }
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
