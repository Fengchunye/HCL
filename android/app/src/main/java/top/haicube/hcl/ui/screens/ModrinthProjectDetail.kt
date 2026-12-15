package top.haicube.hcl.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Download
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import top.haicube.hcl.HclViewModel
import top.haicube.hcl.data.GameInstance
import top.haicube.hcl.data.ModrinthInstallRules
import top.haicube.hcl.data.ModrinthProject
import top.haicube.hcl.data.ModrinthVersion
import top.haicube.hcl.ui.DownloadsUiState
import top.haicube.hcl.ui.components.HclCard
import top.haicube.hcl.ui.components.TagChip

@Composable
internal fun ModrinthProjectDetailPage(
    viewModel: HclViewModel,
    downloads: DownloadsUiState,
    project: ModrinthProject,
    instances: List<GameInstance>,
    onBack: () -> Unit,
    onOpenInstances: () -> Unit,
) {
    BackHandler(onBack = onBack)
    var pendingVersion by remember { mutableStateOf<ModrinthVersion?>(null) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding(),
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
                    Icon(Icons.Filled.ArrowBack, contentDescription = "返回下载页")
                }
                Text(
                    text = "项目详情",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.ExtraBold,
                )
            }
        }
        item {
            ProjectHeader(project)
        }
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "版本列表",
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.ExtraBold,
                )
                if (!downloads.detailLoading && downloads.detailError == null) {
                    Text(
                        text = "${downloads.detailVersions.size} 个版本",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        when {
            downloads.detailLoading -> {
                item { DetailMessageCard("正在获取版本列表…", loading = true) }
            }
            downloads.detailError != null -> {
                item {
                    DetailErrorCard(
                        message = downloads.detailError ?: "加载失败",
                        onRetry = { viewModel.retryModrinthProject() },
                    )
                }
            }
            downloads.detailVersions.isEmpty() -> {
                item { DetailMessageCard("没有可用的版本。") }
            }
            else -> {
                items(downloads.detailVersions, key = { it.id }) { version ->
                    ModrinthVersionCard(
                        project = project,
                        version = version,
                        busy = downloads.downloadingVersionId == version.id,
                        downloadingAny = downloads.downloadingVersionId != null,
                        progress = downloads.downloadProgress,
                        onDownload = {
                            if (project.projectType == "modpack") {
                                viewModel.downloadModpackVersion(project, version)
                            } else {
                                pendingVersion = version
                            }
                        },
                    )
                }
            }
        }
    }

    pendingVersion?.let { version ->
        val targets = instances.filter {
            ModrinthInstallRules.canInstallVersion(project.projectType, it, version)
        }
        InstallVersionDialog(
            project = project,
            version = version,
            targets = targets,
            onDismiss = { pendingVersion = null },
            onSelect = { instance ->
                viewModel.downloadModrinthVersion(project, version, instance)
                pendingVersion = null
            },
            onDownloadOnly = {
                viewModel.downloadModrinthVersion(project, version, null)
                pendingVersion = null
            },
            onOpenInstances = {
                pendingVersion = null
                onOpenInstances()
            },
        )
    }
}

@Composable
private fun ProjectHeader(project: ModrinthProject) {
    HclCard(
        modifier = Modifier.padding(horizontal = 20.dp),
    ) {
        Row(verticalAlignment = Alignment.Top) {
            Box(
                modifier = Modifier
                    .size(54.dp)
                    .clip(CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    modifier = Modifier.fillMaxSize(),
                ) {}
                Text(
                    text = project.title.take(1).uppercase(),
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                )
                if (!project.iconUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = project.iconUrl,
                        contentDescription = null,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop,
                    )
                }
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 12.dp),
            ) {
                Text(
                    text = project.title,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${project.author.ifBlank { "未知作者" }} · ${formatDetailCount(project.downloads)} 次下载",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (project.description.isNotBlank()) {
                    Text(
                        text = project.description,
                        modifier = Modifier.padding(top = 6.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 5,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            TagChip(
                when (project.projectType) {
                    "mod" -> "模组"
                    "resourcepack" -> "资源包"
                    "shader" -> "光影"
                    "modpack" -> "整合包"
                    else -> project.projectType
                },
            )
        }
    }
}

@Composable
private fun ModrinthVersionCard(
    project: ModrinthProject,
    version: ModrinthVersion,
    busy: Boolean,
    downloadingAny: Boolean,
    progress: Float?,
    onDownload: () -> Unit,
) {
    val loaders = version.loaders.joinToString(" / ").ifBlank { "通用" }
    HclCard(
        modifier = Modifier.padding(horizontal = 20.dp),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 13.dp),
    ) {
        Row(verticalAlignment = Alignment.Top) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = version.name.ifBlank { version.versionNumber },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (version.versionNumber.isNotBlank() && version.versionNumber != version.name) {
                    Text(
                        text = version.versionNumber,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.height(6.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TagChip(modrinthVersionTypeLabel(version.versionType))
                    TagChip(loaders)
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Minecraft ${version.gameVersions.joinToString(", ").ifBlank { "未声明" }}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = buildString {
                        val date = version.datePublished.take(10)
                        if (date.isNotBlank()) append(date).append(" · ")
                        append(formatDetailCount(version.downloads)).append(" 次下载")
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        Button(
            onClick = onDownload,
            enabled = version.file != null && !downloadingAny,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
        ) {
            if (busy) {
                CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.onPrimary,
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    if (progress != null && progress > 0f) {
                        "下载中… ${(progress * 100).toInt()}%"
                    } else {
                        "下载中…"
                    },
                )
            } else {
                Icon(
                    imageVector = Icons.Filled.Download,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(5.dp))
                Text(
                    when {
                        version.file == null -> "没有可下载的文件"
                        project.projectType == "modpack" -> "下载并导入整合包"
                        else -> "下载"
                    },
                )
            }
        }
    }
}

@Composable
private fun InstallVersionDialog(
    project: ModrinthProject,
    version: ModrinthVersion,
    targets: List<GameInstance>,
    onDismiss: () -> Unit,
    onSelect: (GameInstance) -> Unit,
    onDownloadOnly: () -> Unit,
    onOpenInstances: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("选择安装实例") },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 380.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                Text(
                    text = "${project.title} · ${version.name.ifBlank { version.versionNumber }}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
                if (targets.isEmpty()) {
                    Text(
                        text = "没有与该版本兼容的实例。可以先创建实例，或仅下载文件。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(8.dp))
                    TextButton(onClick = onOpenInstances) {
                        Text("去首页创建实例")
                    }
                } else {
                    targets.forEach { instance ->
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            border = BorderStroke(
                                1.dp,
                                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f),
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 8.dp)
                                .clickable { onSelect(instance) },
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(
                                    text = instance.name,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                )
                                Text(
                                    text = detailInstanceSummary(instance),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
                if (project.projectType == "shader") {
                    Text(
                        text = "光影需要实例安装 Iris 或 OptiFine 后才会生效。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(6.dp))
                }
                Text(
                    text = "选择实例后会把该版本安装到实例目录；点击“仅下载”则保存到系统 Download/HCL。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDownloadOnly) {
                Text("仅下载")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消")
            }
        },
    )
}

@Composable
private fun DetailMessageCard(text: String, loading: Boolean = false) {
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

@Composable
private fun DetailErrorCard(message: String, onRetry: () -> Unit) {
    HclCard(
        modifier = Modifier.padding(horizontal = 20.dp),
    ) {
        Text(
            text = "加载失败",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = message,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(8.dp))
        TextButton(onClick = onRetry) {
            Text("重试")
        }
    }
}

private fun modrinthVersionTypeLabel(type: String): String {
    return when (type.lowercase()) {
        "release" -> "正式版"
        "beta" -> "测试版"
        "alpha" -> "内测版"
        else -> type.ifBlank { "版本" }
    }
}

private fun detailInstanceSummary(instance: GameInstance): String {
    return "Minecraft ${instance.minecraftVersion} · " +
        if (instance.loaderVersion.isBlank()) {
            instance.loader
        } else {
            "${instance.loader} ${instance.loaderVersion}"
        }
}

private fun formatDetailCount(count: Long): String {
    return when {
        count >= 10_000_000 -> "${count / 1_000_000}M"
        count >= 1_000_000 -> "${count / 100_000 / 10.0}M"
        count >= 10_000 -> "${count / 1_000}K"
        count >= 1_000 -> "${count / 100 / 10.0}K"
        else -> count.toString()
    }
}
