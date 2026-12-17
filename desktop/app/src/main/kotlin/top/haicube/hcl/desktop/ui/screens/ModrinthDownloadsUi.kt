package top.haicube.hcl.desktop.ui.screens

import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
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
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import net.millida.launcher.core.http.Downloader
import okhttp3.Request
import org.jetbrains.skia.Image as SkiaImage
import top.haicube.hcl.desktop.data.DesktopInstance
import top.haicube.hcl.desktop.data.DesktopModrinthFilters
import top.haicube.hcl.desktop.data.DesktopModrinthProject
import top.haicube.hcl.desktop.data.DesktopModrinthVersion
import top.haicube.hcl.desktop.data.ProjectSource
import top.haicube.hcl.desktop.data.modrinthLoaders
import top.haicube.hcl.desktop.ui.Badge
import top.haicube.hcl.desktop.ui.HclCard
import top.haicube.hcl.desktop.ui.TaskCloseButton

private val projectIconCache = ConcurrentHashMap<String, ImageBitmap>()

@Composable
private fun rememberModrinthIcon(url: String?): ImageBitmap? {
    val state = produceState<ImageBitmap?>(
        initialValue = url?.let(projectIconCache::get),
        key1 = url,
    ) {
        if (url.isNullOrBlank() || projectIconCache[url] != null) return@produceState
        value = withContext(Dispatchers.IO) {
            runCatching {
                val request = Request.Builder()
                    .url(url)
                    .header("User-Agent", "HCL (https://github.com/Fengchunye/HCL)")
                    .build()
                val bytes = Downloader.shared().newCall(request).execute().use { response ->
                    if (!response.isSuccessful) return@use null
                    response.body.bytes()
                } ?: return@runCatching null
                SkiaImage.makeFromEncoded(bytes).toComposeImageBitmap()
            }.getOrNull()?.also { projectIconCache[url] = it }
        }
    }
    return state.value
}

@Composable
internal fun ModrinthProjectIcon(project: DesktopModrinthProject, size: Dp) {
    val image = rememberModrinthIcon(project.iconUrl)
    Box(
        modifier = Modifier
            .size(size)
            .clip(RoundedCornerShape(12.dp)),
        contentAlignment = Alignment.Center,
    ) {
        if (image != null) {
            Image(
                bitmap = image,
                contentDescription = project.title,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
        } else {
            Text(
                text = project.title.trim().take(1).uppercase().ifEmpty { "?" },
                fontWeight = FontWeight.ExtraBold,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
            )
        }
    }
}

@Composable
internal fun ModrinthProjectCard(
    project: DesktopModrinthProject,
    onOpen: () -> Unit,
) {
    HclCard(
        modifier = Modifier.fillMaxWidth(),
        onClick = onOpen,
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
    ) {
        Row(verticalAlignment = Alignment.Top) {
            ModrinthProjectIcon(project, 46.dp)
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 12.dp),
            ) {
                Text(
                    text = project.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${project.author.ifBlank { "未知作者" }} · ${formatModrinthCount(project.downloads)} 次下载",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (project.description.isNotBlank()) {
                    Text(
                        text = project.description,
                        modifier = Modifier.padding(top = 4.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
internal fun ModrinthProjectDetailPage(
    project: DesktopModrinthProject,
    versions: List<DesktopModrinthVersion>,
    loading: Boolean,
    error: String?,
    downloadingVersionId: String?,
    downloadProgress: Float?,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onDownload: (DesktopModrinthVersion) -> Unit,
    onCancelDownload: () -> Unit,
    description: String = "",
) {
    val groups = remember(versions) { groupModrinthVersions(versions) }
    var expanded by remember(project.id) { mutableStateOf(emptySet<String>()) }
    LaunchedEffect(project.id) { expanded = emptySet() }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(bottom = 22.dp),
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = onBack) {
                    Icon(Icons.Filled.ArrowBack, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text("返回下载页")
                }
                Spacer(Modifier.weight(1f))
                Text(
                    text = "项目详情",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.ExtraBold,
                )
            }
        }
        item { ModrinthProjectHeader(project) }
        if (description.isNotBlank()) {
            item { ModrinthDescriptionCard(description) }
        }
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "版本列表",
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.ExtraBold,
                )
                if (!loading && error == null) {
                    Text(
                        text = "${versions.size} 个版本",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        when {
            loading -> item {
                ModrinthMessageCard("正在获取版本列表…", loading = true)
            }
            error != null -> item {
                ModrinthMessageCard(error, error = true, onRetry = onRetry)
            }
            versions.isEmpty() -> item { ModrinthMessageCard("没有可用的版本。") }
            else -> {
                if (groups.size > 1) {
                    item {
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            groups.forEach { group ->
                                val active = group.gameVersion in expanded
                                FilterChip(
                                    selected = active,
                                    onClick = {
                                        expanded = if (active) {
                                            expanded - group.gameVersion
                                        } else {
                                            expanded + group.gameVersion
                                        }
                                    },
                                    label = { Text(group.gameVersion) },
                                )
                            }
                        }
                    }
                }
                groups.forEach { group ->
                    item(key = "group:${group.gameVersion}") {
                        ModrinthGroupHeader(
                            group = group,
                            expanded = group.gameVersion in expanded,
                            onToggle = {
                                expanded = if (group.gameVersion in expanded) {
                                    expanded - group.gameVersion
                                } else {
                                    expanded + group.gameVersion
                                }
                            },
                        )
                    }
                    if (group.gameVersion in expanded) {
                        items(group.versions, key = { "version:${it.source.id}:${it.id}" }) { version ->
                            ModrinthVersionCard(
                                version = version,
                                busy = downloadingVersionId == version.id,
                                downloadingAny = downloadingVersionId != null,
                                progress = downloadProgress,
                                onDownload = { onDownload(version) },
                                onCancelDownload = onCancelDownload,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ModrinthProjectHeader(project: DesktopModrinthProject) {
    HclCard(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(18.dp),
    ) {
        Row(verticalAlignment = Alignment.Top) {
            ModrinthProjectIcon(project, 58.dp)
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 14.dp),
            ) {
                Text(
                    text = project.title,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "${project.author.ifBlank { "未知作者" }} · ${formatModrinthCount(project.downloads)} 次下载",
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.width(8.dp))
                    Badge(modrinthProjectTypeLabel(project.projectType))
                    if (project.source == ProjectSource.CURSEFORGE) {
                        Spacer(Modifier.width(6.dp))
                        Badge("CurseForge")
                    }
                }
                if (project.description.isNotBlank()) {
                    Text(
                        text = project.description,
                        modifier = Modifier.padding(top = 5.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun ModrinthDescriptionCard(description: String) {
    HclCard(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(16.dp),
    ) {
        Column {
            Text(
                text = "项目介绍",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.ExtraBold,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun ModrinthGroupHeader(
    group: ModrinthVersionGroup,
    expanded: Boolean,
    onToggle: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onToggle),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Minecraft ${group.gameVersion}",
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = "${group.versions.size} 个版本",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.width(4.dp))
            Icon(
                imageVector = if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                contentDescription = if (expanded) "收起" else "展开",
            )
        }
    }
}

@Composable
private fun ModrinthVersionCard(
    version: DesktopModrinthVersion,
    busy: Boolean,
    downloadingAny: Boolean,
    progress: Float?,
    onDownload: () -> Unit,
    onCancelDownload: () -> Unit,
) {
    val canDownload = version.file != null && !downloadingAny
    HclCard(
        modifier = Modifier.fillMaxWidth(),
        onClick = if (canDownload) onDownload else null,
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Column {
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
            Spacer(Modifier.height(5.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Badge(modrinthVersionTypeLabel(version.versionType))
                Badge(version.loaders.joinToString(" / ").ifBlank { "通用" })
                if (version.file == null) {
                    Text(
                        text = "无可用文件",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
            Text(
                text = "Minecraft ${version.gameVersions.joinToString(", ").ifBlank { "未声明" }}",
                modifier = Modifier.padding(top = 4.dp),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = buildString {
                    val date = version.datePublished.take(10)
                    if (date.isNotBlank()) append(date).append(" · ")
                    append(formatModrinthCount(version.downloads)).append(" 次下载")
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (busy) {
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                    Text(
                        text = if (progress != null && progress > 0f) {
                            "下载中… ${(progress * 100).toInt()}%"
                        } else {
                            "下载中…"
                        },
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Spacer(Modifier.weight(1f))
                    TaskCloseButton(
                        onClick = onCancelDownload,
                        contentDescription = "取消下载",
                    )
                }
            }
        }
    }
}

@Composable
private fun ModrinthMessageCard(
    text: String,
    loading: Boolean = false,
    error: Boolean = false,
    onRetry: (() -> Unit)? = null,
) {
    HclCard(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(16.dp),
    ) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (loading) {
                    CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(10.dp))
                }
                Text(
                    text = if (error) "加载失败" else text,
                    fontWeight = if (error) FontWeight.Bold else FontWeight.Normal,
                    color = if (error) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (error) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = text,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (onRetry != null) {
                TextButton(onClick = onRetry) { Text("重试") }
            }
        }
    }
}

@Composable
internal fun ModrinthFilterDialog(
    projectType: String,
    categoryLabel: String,
    filters: DesktopModrinthFilters,
    categories: List<String>,
    source: ProjectSource = ProjectSource.MODRINTH,
    onDismiss: () -> Unit,
    onApply: (DesktopModrinthFilters) -> Unit,
) {
    var sort by remember(filters) { mutableStateOf(filters.sort) }
    var gameVersion by remember(filters) { mutableStateOf(filters.gameVersion) }
    var loader by remember(filters) { mutableStateOf(filters.loader) }
    var category by remember(filters) { mutableStateOf(filters.category) }
    var categoryMenuExpanded by remember { mutableStateOf(false) }
    val loaders = remember(projectType) { modrinthLoaders(projectType) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Filled.Tune,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(21.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text("筛选$categoryLabel")
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .width(460.dp)
                    .heightIn(max = 520.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                if (source == ProjectSource.MODRINTH) {
                    FilterSectionTitle("排序")
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        listOf(
                            "relevance" to "相关度",
                            "downloads" to "下载量",
                            "updated" to "最近更新",
                            "newest" to "最新发布",
                        ).forEach { (value, label) ->
                            FilterChip(
                                selected = sort == value,
                                onClick = { sort = value },
                                label = { Text(label) },
                            )
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                }
                FilterSectionTitle("游戏版本")
                OutlinedTextField(
                    value = gameVersion,
                    onValueChange = { gameVersion = it.take(40) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("游戏版本（可选）") },
                    placeholder = { Text("例如 1.20.1") },
                    shape = RoundedCornerShape(14.dp),
                )
                if (loaders.isNotEmpty()) {
                    Spacer(Modifier.height(10.dp))
                    FilterSectionTitle("加载器")
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        FilterChip(
                            selected = loader.isBlank(),
                            onClick = { loader = "" },
                            label = { Text("全部") },
                        )
                        loaders.forEach { (value, label) ->
                            FilterChip(
                                selected = loader == value,
                                onClick = { loader = value },
                                label = { Text(label) },
                            )
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                if (source == ProjectSource.MODRINTH) {
                    FilterSectionTitle("分类")
                    Box {
                        OutlinedButton(
                            onClick = { categoryMenuExpanded = true },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                        ) {
                            Text(
                                text = category.ifBlank { "全部" },
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Icon(Icons.Filled.ArrowDropDown, contentDescription = "选择分类")
                        }
                        DropdownMenu(
                            expanded = categoryMenuExpanded,
                            onDismissRequest = { categoryMenuExpanded = false },
                        ) {
                            DropdownMenuItem(
                                text = { Text("全部") },
                                onClick = {
                                    category = ""
                                    categoryMenuExpanded = false
                                },
                            )
                            if (categories.isEmpty()) {
                                DropdownMenuItem(
                                    text = { Text("分类标签加载中…") },
                                    onClick = {},
                                    enabled = false,
                                )
                            } else {
                                categories.forEach { option ->
                                    DropdownMenuItem(
                                        text = { Text(option) },
                                        onClick = {
                                            category = option
                                            categoryMenuExpanded = false
                                        },
                                    )
                                }
                            }
                        }
                    }
                } else {
                    Text(
                        text = "CurseForge 支持按游戏版本和加载器筛选。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onApply(
                        filters.copy(
                            gameVersion = gameVersion.trim(),
                            loader = loader,
                            category = if (source == ProjectSource.MODRINTH) category else "",
                            sort = if (source == ProjectSource.MODRINTH) sort else "relevance",
                        ),
                    )
                },
            ) {
                Text("应用筛选")
            }
        },
        dismissButton = {
            Row {
                TextButton(
                    onClick = {
                        sort = "relevance"
                        gameVersion = ""
                        loader = ""
                        category = ""
                    },
                ) {
                    Text("重置")
                }
                TextButton(onClick = onDismiss) { Text("取消") }
            }
        },
    )
}

@Composable
private fun FilterSectionTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.Bold,
    )
}

internal fun modrinthCompatibleInstances(
    projectType: String,
    instances: List<DesktopInstance>,
    version: DesktopModrinthVersion,
): List<DesktopInstance> {
    if (projectType == "modpack" || projectType == "datapack") return emptyList()
    val moddedLoaders = setOf("Fabric", "Forge", "NeoForge")
    val loaderTag = mapOf(
        "Fabric" to "fabric",
        "Forge" to "forge",
        "NeoForge" to "neoforge",
    )
    return instances.filter { instance ->
        val allowedType = when (projectType) {
            "mod" -> instance.loader in moddedLoaders
            "resourcepack" -> true
            "shader" -> instance.loader in moddedLoaders
            else -> false
        }
        if (!allowedType) return@filter false
        if (version.gameVersions.isNotEmpty() && instance.minecraftVersion !in version.gameVersions) {
            return@filter false
        }
        if (projectType == "mod") {
            val tag = loaderTag[instance.loader] ?: return@filter false
            if (version.loaders.isNotEmpty() && version.loaders.none { it.equals(tag, ignoreCase = true) }) {
                return@filter false
            }
        }
        true
    }
}

internal fun modrinthInstanceSummary(instance: DesktopInstance): String {
    return "Minecraft ${instance.minecraftVersion} · " +
        if (instance.loaderVersion.isBlank()) {
            instance.loader
        } else {
            "${instance.loader} ${instance.loaderVersion}"
        }
}

internal fun modrinthProjectTypeLabel(type: String): String = when (type) {
    "mod" -> "模组"
    "resourcepack" -> "资源包"
    "shader" -> "光影"
    "modpack" -> "整合包"
    else -> type
}

internal fun modrinthVersionTypeLabel(type: String): String = when (type.lowercase()) {
    "release" -> "正式版"
    "beta" -> "测试版"
    "alpha" -> "内测版"
    else -> type.ifBlank { "版本" }
}

internal fun formatModrinthCount(count: Long): String = when {
    count >= 10_000_000 -> "${count / 1_000_000}M"
    count >= 1_000_000 -> "${count / 100_000 / 10.0}M"
    count >= 10_000 -> "${count / 1_000}K"
    count >= 1_000 -> "${count / 100 / 10.0}K"
    else -> count.toString()
}

private data class ModrinthVersionGroup(
    val gameVersion: String,
    val versions: List<DesktopModrinthVersion>,
)

private fun groupModrinthVersions(versions: List<DesktopModrinthVersion>): List<ModrinthVersionGroup> {
    val groups = LinkedHashMap<String, MutableList<DesktopModrinthVersion>>()
    versions.forEach { version ->
        val key = version.gameVersions.firstOrNull { it.matches(Regex("^\\d+(\\.\\d+)*$")) }
            ?: version.gameVersions.firstOrNull()
            ?: "未指定"
        groups.getOrPut(key) { mutableListOf() }.add(version)
    }
    return groups.map { (gameVersion, list) -> ModrinthVersionGroup(gameVersion, list) }
}
