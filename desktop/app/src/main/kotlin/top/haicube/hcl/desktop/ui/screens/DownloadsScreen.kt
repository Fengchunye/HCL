package top.haicube.hcl.desktop.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.VideogameAsset
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.io.File
import java.io.IOException
import javax.swing.JFileChooser
import javax.swing.filechooser.FileNameExtensionFilter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import net.millida.launcher.core.http.HttpError
import net.millida.launcher.core.loader.LoaderVersion
import net.millida.launcher.core.mojang.VersionManifest
import top.haicube.hcl.desktop.LauncherController
import top.haicube.hcl.desktop.data.CurseForgeDesktopClient
import top.haicube.hcl.desktop.data.DesktopInstance
import top.haicube.hcl.desktop.data.DesktopModrinthFilters
import top.haicube.hcl.desktop.data.DesktopModrinthProject
import top.haicube.hcl.desktop.data.DesktopModrinthVersion
import top.haicube.hcl.desktop.data.ModrinthDesktopClient
import top.haicube.hcl.desktop.data.ProjectSource
import top.haicube.hcl.desktop.data.normalizeModrinthFilters
import top.haicube.hcl.desktop.ui.Badge
import top.haicube.hcl.desktop.ui.HclCard
import top.haicube.hcl.desktop.ui.NewInstanceDialog
import top.haicube.hcl.desktop.ui.PageHeader
import top.haicube.hcl.desktop.ui.PickerDialog
import top.haicube.hcl.desktop.ui.PickerEntry
import top.haicube.hcl.desktop.ui.TaskCloseButton

private enum class DownloadCategory(
    val label: String,
    val icon: ImageVector?,
    val modrinthType: String? = null,
) {
    GAME("游戏", Icons.Filled.VideogameAsset),
    LOADER("加载器", Icons.Filled.Build),
    MOD("模组", Icons.Filled.Extension, "mod"),
    RESOURCEPACK("材质", Icons.Filled.Palette, "resourcepack"),
    SHADER("光影", Icons.Filled.AutoAwesome, "shader"),
    MODPACK("整合包", Icons.Filled.Inventory2, "modpack"),
}

private data class PendingContentInstall(
    val project: DesktopModrinthProject,
    val version: DesktopModrinthVersion,
)

@Composable
fun DownloadsScreen(
    controller: LauncherController,
    onOpenHome: () -> Unit,
) {
    val instances by controller.instances.collectAsState()
    val scope = rememberCoroutineScope()
    val modrinth = remember { ModrinthDesktopClient() }
    val curseForge = remember { CurseForgeDesktopClient() }

    var category by remember { mutableStateOf(DownloadCategory.GAME) }
    var query by remember { mutableStateOf("") }
    var modSource by remember { mutableStateOf(ProjectSource.MODRINTH) }

    var versions by remember { mutableStateOf<List<VersionManifest.ManifestEntry>?>(null) }
    var versionsLoading by remember { mutableStateOf(true) }
    var versionsError by remember { mutableStateOf<String?>(null) }
    var versionsReload by remember { mutableStateOf(0) }
    var allTypes by remember { mutableStateOf(false) }

    var showNewInstance by remember { mutableStateOf(false) }
    var initialVersion by remember { mutableStateOf<VersionManifest.ManifestEntry?>(null) }

    var loaderGameVersion by remember { mutableStateOf("") }
    var loaderType by remember { mutableStateOf("Fabric") }
    var loaderVersions by remember { mutableStateOf<List<LoaderVersion>>(emptyList()) }
    var loaderLoading by remember { mutableStateOf(false) }
    var loaderError by remember { mutableStateOf<String?>(null) }
    var loaderReload by remember { mutableStateOf(0) }
    var showLoaderVersionPicker by remember { mutableStateOf(false) }

    var filters by remember { mutableStateOf(DesktopModrinthFilters()) }
    var searchResults by remember { mutableStateOf<List<DesktopModrinthProject>>(emptyList()) }
    var searching by remember { mutableStateOf(false) }
    var searchError by remember { mutableStateOf<String?>(null) }
    var searchCategories by remember { mutableStateOf<List<String>>(emptyList()) }
    var showFilters by remember { mutableStateOf(false) }
    var searchGeneration by remember { mutableStateOf(0) }

    var detailProject by remember { mutableStateOf<DesktopModrinthProject?>(null) }
    var detailVersions by remember { mutableStateOf<List<DesktopModrinthVersion>>(emptyList()) }
    var detailDescription by remember { mutableStateOf("") }
    var detailLoading by remember { mutableStateOf(false) }
    var detailError by remember { mutableStateOf<String?>(null) }
    var detailGeneration by remember { mutableStateOf(0) }

    var downloadingVersionId by remember { mutableStateOf<String?>(null) }
    var downloadProgress by remember { mutableStateOf<Float?>(null) }
    var pendingInstall by remember { mutableStateOf<PendingContentInstall?>(null) }
    var localImporting by remember { mutableStateOf(false) }
    var localImportStage by remember { mutableStateOf("") }
    var localImportProgress by remember { mutableStateOf<Float?>(null) }
    var contentDownloadJob by remember { mutableStateOf<Job?>(null) }
    var localImportJob by remember { mutableStateOf<Job?>(null) }

    fun sourceFor(projectType: String): ProjectSource =
        if (projectType == "mod") modSource else ProjectSource.MODRINTH

    LaunchedEffect(versionsReload) {
        versionsLoading = true
        versionsError = null
        runCatching { controller.listVersions() }
            .onSuccess {
                versions = it
                versionsLoading = false
            }
            .onFailure {
                versionsError = it.message ?: "无法读取 Minecraft 版本列表"
                versionsLoading = false
            }
    }

    LaunchedEffect(versions) {
        val loaded = versions ?: return@LaunchedEffect
        if (loaderGameVersion.isBlank()) {
            loaderGameVersion = loaded.firstOrNull { it.type == "release" }?.id.orEmpty()
        }
    }

    LaunchedEffect(category, loaderGameVersion, loaderType, loaderReload) {
        if (category != DownloadCategory.LOADER || loaderGameVersion.isBlank()) return@LaunchedEffect
        loaderLoading = true
        loaderError = null
        runCatching {
            controller.listLoaderVersions(loaderGameVersion, loaderType).take(20)
        }.onSuccess {
            loaderVersions = it
            loaderLoading = false
        }.onFailure {
            if (it is CancellationException) throw it
            loaderVersions = emptyList()
            loaderError = it.message ?: "无法获取 $loaderType 版本列表"
            loaderLoading = false
        }
    }

    fun searchModrinthNow(
        projectType: String,
        queryValue: String,
        newFilters: DesktopModrinthFilters,
    ) {
        val source = sourceFor(projectType)
        val normalized = normalizeModrinthFilters(projectType, newFilters)
        filters = normalized
        searchGeneration += 1
        val generation = searchGeneration
        searching = true
        searchError = null
        searchResults = emptyList()
        scope.launch {
            try {
                val results = if (source == ProjectSource.CURSEFORGE) {
                    curseForge.search(queryValue, normalized)
                } else {
                    modrinth.search(projectType, queryValue, normalized)
                }
                if (generation == searchGeneration) {
                    searchResults = results
                    searching = false
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                if (generation == searchGeneration) {
                    searching = false
                    searchResults = emptyList()
                    searchError = if (source == ProjectSource.CURSEFORGE) {
                        error.message ?: "CurseForge 搜索失败，请检查网络后重试"
                    } else {
                        modrinthErrorText(error, "Modrinth 搜索失败")
                    }
                }
            }
        }
    }

    fun selectModSource(source: ProjectSource) {
        if (category != DownloadCategory.MOD || modSource == source) return
        modSource = source
        detailProject = null
        detailDescription = ""
        searchCategories = emptyList()
        searchModrinthNow("mod", query, filters)
        if (source == ProjectSource.MODRINTH) {
            scope.launch {
                try {
                    searchCategories = modrinth.categories("mod")
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    // The category dropdown stays usable with the remaining filters.
                }
            }
        }
    }

    fun openProject(project: DesktopModrinthProject) {
        detailGeneration += 1
        val generation = detailGeneration
        detailProject = project
        detailVersions = emptyList()
        detailDescription = ""
        detailLoading = true
        detailError = null
        scope.launch {
            try {
                val found = if (project.source == ProjectSource.CURSEFORGE) {
                    curseForge.versions(project.id)
                } else {
                    modrinth.versions(project.id)
                }
                if (generation == detailGeneration) {
                    detailVersions = found
                    detailLoading = false
                    detailError = null
                }
                if (project.source == ProjectSource.CURSEFORGE) {
                    val description = curseForge.description(project.id)
                    if (generation == detailGeneration) detailDescription = description
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                if (generation == detailGeneration) {
                    detailLoading = false
                    detailError = if (project.source == ProjectSource.CURSEFORGE) {
                        error.message ?: "CurseForge 版本列表加载失败，请检查网络后重试"
                    } else {
                        modrinthErrorText(error, "加载版本列表失败")
                    }
                }
            }
        }
    }

    fun closeProject() {
        detailGeneration += 1
        detailProject = null
        detailVersions = emptyList()
        detailDescription = ""
        detailLoading = false
        detailError = null
    }

    fun startContentDownload(
        project: DesktopModrinthProject,
        version: DesktopModrinthVersion,
        targetInstanceId: String?,
    ) {
        if (downloadingVersionId != null ||
            localImporting ||
            contentDownloadJob?.isActive == true ||
            localImportJob?.isActive == true
        ) {
            controller.notifyUser("已有资源正在下载，请稍后再试")
            return
        }
        val file = version.file
        if (file == null) {
            controller.notifyUser("该版本没有可下载的文件")
            return
        }
        val versionId = version.id
        downloadingVersionId = versionId
        downloadProgress = 0f
        contentDownloadJob = scope.launch {
            try {
                val candidates = if (project.source == ProjectSource.CURSEFORGE) {
                    curseForge.downloadFiles(project.id, version)
                } else {
                    listOf(file)
                }
                if (candidates.isEmpty()) throw IOException("该文件没有可用的下载地址")
                var lastError: Exception? = null
                var target: File? = null
                for (candidate in candidates) {
                    try {
                        target = controller.downloadContentFile(
                            file = candidate,
                            projectType = project.projectType,
                            targetInstanceId = targetInstanceId,
                        ) { progress ->
                            scope.launch {
                                if (downloadingVersionId == versionId) downloadProgress = progress
                            }
                        }
                        break
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (error: Exception) {
                        lastError = error
                    }
                }
                val downloaded = target ?: throw lastError ?: IOException("下载失败，请稍后重试")
                if (targetInstanceId == null) {
                    controller.notifyUser("已下载到：${downloaded.absolutePath}")
                } else {
                    val instance = controller.instances.value.firstOrNull { it.id == targetInstanceId }
                    controller.notifyUser("已安装到 ${instance?.name ?: "实例"}：${downloaded.name}")
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                controller.notifyUser("下载失败：${error.message ?: "未知错误"}")
            } finally {
                if (downloadingVersionId == versionId) {
                    downloadingVersionId = null
                    downloadProgress = null
                }
                if (contentDownloadJob === coroutineContext[Job]) contentDownloadJob = null
            }
        }
    }

    fun startModpackInstall(project: DesktopModrinthProject, version: DesktopModrinthVersion) {
        if (downloadingVersionId != null ||
            localImporting ||
            contentDownloadJob?.isActive == true ||
            localImportJob?.isActive == true
        ) {
            controller.notifyUser("已有资源正在下载，请稍后再试")
            return
        }
        val file = version.file
        if (file == null) {
            controller.notifyUser("该版本没有可下载的整合包文件")
            return
        }
        val versionId = version.id
        downloadingVersionId = versionId
        downloadProgress = null
        contentDownloadJob = scope.launch {
            try {
                controller.installModrinthModpack(file) { _, current, total ->
                    scope.launch {
                        if (downloadingVersionId == versionId) {
                            downloadProgress = if (total > 0) {
                                (current.toFloat() / total).coerceIn(0f, 1f)
                            } else {
                                null
                            }
                        }
                    }
                }
                closeProject()
                onOpenHome()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                controller.notifyUser("导入整合包失败：${error.message ?: "未知错误"}")
            } finally {
                if (downloadingVersionId == versionId) {
                    downloadingVersionId = null
                    downloadProgress = null
                }
                if (contentDownloadJob === coroutineContext[Job]) contentDownloadJob = null
            }
        }
    }

    fun cancelContentDownload() {
        val job = contentDownloadJob ?: return
        if (!job.isActive) return
        job.cancel()
        downloadingVersionId = null
        downloadProgress = null
        controller.notifyUser("已取消当前下载")
    }

    fun requestContentDownload(project: DesktopModrinthProject, version: DesktopModrinthVersion) {
        if (project.projectType == "modpack") {
            startModpackInstall(project, version)
        } else {
            pendingInstall = PendingContentInstall(project, version)
        }
    }

    fun startLocalModpackImport(file: File) {
        if (downloadingVersionId != null ||
            localImporting ||
            contentDownloadJob?.isActive == true ||
            localImportJob?.isActive == true
        ) {
            controller.notifyUser("已有资源正在下载，请稍后再试")
            return
        }
        localImporting = true
        localImportStage = "读取整合包…"
        localImportProgress = null
        localImportJob = scope.launch {
            try {
                controller.installModpackArchive(file) { stage, current, total ->
                    scope.launch {
                        localImportStage = stage
                        localImportProgress = if (total > 0) {
                            (current.toFloat() / total).coerceIn(0f, 1f)
                        } else {
                            null
                        }
                    }
                }
                localImporting = false
                onOpenHome()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                controller.notifyUser("导入整合包失败：${error.message ?: "未知错误"}")
            } finally {
                localImporting = false
                localImportProgress = null
                if (localImportJob === coroutineContext[Job]) localImportJob = null
            }
        }
    }

    fun cancelLocalModpackImport() {
        val job = localImportJob ?: return
        if (!job.isActive) return
        job.cancel()
        localImporting = false
        localImportProgress = null
        controller.notifyUser("已取消导入整合包")
    }

    LaunchedEffect(category) {
        val type = category.modrinthType ?: return@LaunchedEffect
        if (detailProject != null) return@LaunchedEffect
        val resetFilters = normalizeModrinthFilters(type, filters.copy(category = ""))
        searchCategories = emptyList()
        searchModrinthNow(type, query, resetFilters)
        if (sourceFor(type) == ProjectSource.MODRINTH) {
            try {
                searchCategories = modrinth.categories(type)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                // The category dropdown stays usable with the remaining filters.
            }
        }
    }

    val selectedSource = category.modrinthType?.let { sourceFor(it) } ?: ProjectSource.MODRINTH
    val activeFilterCount = listOf(
        filters.gameVersion.isNotBlank(),
        filters.loader.isNotBlank(),
        selectedSource == ProjectSource.MODRINTH && filters.category.isNotBlank(),
        selectedSource == ProjectSource.MODRINTH && filters.sort != "relevance",
    ).count { it }

    Column(Modifier.fillMaxSize()) {
        val detail = detailProject
        if (detail != null) {
            ModrinthProjectDetailPage(
                project = detail,
                versions = detailVersions,
                loading = detailLoading,
                error = detailError,
                downloadingVersionId = downloadingVersionId,
                downloadProgress = downloadProgress,
                onBack = { closeProject() },
                onRetry = { openProject(detail) },
                onDownload = { version -> requestContentDownload(detail, version) },
                onCancelDownload = { cancelContentDownload() },
                description = detailDescription,
            )
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 22.dp),
            ) {
                item {
                    PageHeader(
                        title = "下载",
                        subtitle = "游戏版本、加载器与 Modrinth / CurseForge 扩展资源",
                        trailing = {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                TextButton(onClick = onOpenHome) { Text("返回首页") }
                                Button(onClick = {
                                    initialVersion = null
                                    showNewInstance = true
                                }) {
                                    Icon(Icons.Filled.Add, contentDescription = null)
                                    Spacer(Modifier.width(6.dp))
                                    Text("新建实例")
                                }
                            }
                        },
                    )
                }
                item {
                    Row(
                        modifier = Modifier
                            .horizontalScroll(rememberScrollState())
                            .padding(top = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        DownloadCategory.values().forEach { item ->
                            DownloadCategoryChip(
                                label = item.label,
                                icon = item.icon,
                                selected = category == item,
                                onClick = {
                                    if (category != item) {
                                        category = item
                                        detailProject = null
                                    }
                                },
                            )
                        }
                    }
                }

                if (category == DownloadCategory.MOD) {
                    item {
                        Row(
                            modifier = Modifier.padding(top = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = "来源",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            ProjectSource.entries.forEach { source ->
                                FilterChip(
                                    selected = modSource == source,
                                    onClick = { selectModSource(source) },
                                    label = { Text(source.label) },
                                )
                            }
                        }
                    }
                }

                when (category) {
                    DownloadCategory.GAME -> {
                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                OutlinedTextField(
                                    value = query,
                                        onValueChange = { query = it.take(80) },
                                        singleLine = true,
                                        placeholder = { Text("搜索版本号…") },
                                        modifier = Modifier.weight(1f).height(56.dp),
                                    )
                                    FilterChip(
                                        selected = !allTypes,
                                        onClick = { allTypes = false },
                                        label = { Text("正式版") },
                                        modifier = Modifier.height(56.dp),
                                    )
                                    FilterChip(
                                        selected = allTypes,
                                        onClick = { allTypes = true },
                                        label = { Text("全部版本") },
                                        modifier = Modifier.height(56.dp),
                                    )
                            }
                        }
                        when {
                            versionsLoading && versions == null -> item {
                                LoadingCard("正在读取 Minecraft 版本列表…")
                            }
                            versionsError != null && versions == null -> item {
                                ErrorCard(versionsError.orEmpty()) { versionsReload += 1 }
                            }
                            else -> {
                                val filtered = versions.orEmpty().filter { entry ->
                                    (allTypes || entry.type == "release") &&
                                        (query.isBlank() || entry.id.contains(query.trim(), ignoreCase = true))
                                }
                                if (filtered.isEmpty()) {
                                    item { MessageCard("没有可显示的版本。") }
                                } else {
                                    items(filtered, key = { it.id }) { entry ->
                                        GameVersionCard(entry) {
                                            initialVersion = entry
                                            showNewInstance = true
                                        }
                                    }
                                }
                                item {
                                    Text(
                                        text = "游戏版本列表来自 Mojang；创建实例后会下载游戏核心，可在首页启动。",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }

                    DownloadCategory.LOADER -> {
                        item {
                            HclCard {
                                Column {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Column(Modifier.weight(1f)) {
                                            Text(
                                                text = "加载器",
                                                style = MaterialTheme.typography.titleLarge,
                                                fontWeight = FontWeight.ExtraBold,
                                            )
                                            Text(
                                                text = if (loaderGameVersion.isBlank()) {
                                                    "正在准备 Minecraft 版本…"
                                                } else {
                                                    "Minecraft $loaderGameVersion"
                                                },
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                        TextButton(
                                            onClick = { showLoaderVersionPicker = true },
                                            enabled = versions != null && versionsError == null,
                                        ) {
                                            Text("更改版本")
                                        }
                                    }
                                    Spacer(Modifier.height(12.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        listOf("Fabric", "Forge", "NeoForge").forEach { loader ->
                                            FilterChip(
                                                selected = loaderType == loader,
                                                onClick = {
                                                    if (loaderType != loader) {
                                                        loaderType = loader
                                                        loaderVersions = emptyList()
                                                        loaderError = null
                                                    }
                                                },
                                                label = { Text(loader) },
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        item {
                            Text(
                                text = "显示 $loaderType 最新 20 个版本；创建实例会保存加载器类型与版本。",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        when {
                            loaderGameVersion.isBlank() -> item {
                                LoadingCard("正在准备 Minecraft 版本列表…")
                            }
                            loaderLoading -> item {
                                LoadingCard("正在获取 $loaderType 加载器版本…")
                            }
                            loaderError != null -> item {
                                ErrorCard(loaderError.orEmpty()) {
                                    loaderReload += 1
                                }
                            }
                            loaderVersions.isEmpty() -> item {
                                MessageCard("Minecraft $loaderGameVersion 没有找到 $loaderType 版本。")
                            }
                            else -> items(
                                loaderVersions,
                                key = { it.version },
                            ) { version ->
                                LoaderVersionCard(version, loaderType) {
                                    val baseName = "$loaderGameVersion-$loaderType"
                                    val existing = controller.instances.value.map { it.name }.toSet()
                                    var name = baseName
                                    var suffix = 2
                                    while (name in existing) name = "$baseName (${suffix++})"
                                    val versionType = versions.orEmpty()
                                        .firstOrNull { it.id == loaderGameVersion }
                                        ?.type
                                        ?: "release"
                                    if (controller.createInstance(
                                            rawName = name,
                                            minecraftVersion = loaderGameVersion,
                                            versionType = versionType,
                                            loader = loaderType,
                                            loaderVersion = version.version,
                                        )
                                    ) {
                                        onOpenHome()
                                    }
                                }
                            }
                        }
                        item {
                            Text(
                                text = "创建加载器实例后会自动下载游戏核心；加载器安装包、处理器和启动内核仍会在首次启动时准备。",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(vertical = 4.dp),
                            )
                        }
                    }

                    else -> {
                        if (category == DownloadCategory.MODPACK) {
                            item {
                                ImportModpackCard {
                                    chooseModpackArchive()?.let { file -> startLocalModpackImport(file) }
                                }
                            }
                        }
                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                OutlinedTextField(
                                    value = query,
                                    onValueChange = { query = it.take(80) },
                                    singleLine = true,
                                        label = { Text("搜索${category.label}") },
                                        placeholder = { Text("例如 Sodium、Iris、Faithful") },
                                        modifier = Modifier.weight(1f).height(56.dp),
                                    )
                                    OutlinedButton(
                                        onClick = { showFilters = true },
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier.height(56.dp),
                                    ) {
                                    Icon(Icons.Filled.Tune, contentDescription = null)
                                    Spacer(Modifier.width(4.dp))
                                    Text(if (activeFilterCount > 0) "筛选 ($activeFilterCount)" else "筛选")
                                }
                                Button(
                                    onClick = {
                                        category.modrinthType?.let { type ->
                                            searchModrinthNow(type, query, filters)
                                        }
                                    },
                                        enabled = !searching,
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier.height(56.dp),
                                    ) {
                                    Text("搜索")
                                }
                            }
                        }
                        when {
                            searching -> item { LoadingCard("正在搜索 ${selectedSource.label}…") }
                            searchError != null -> item {
                                ErrorCard(searchError.orEmpty()) {
                                    category.modrinthType?.let { type ->
                                        searchModrinthNow(type, query, filters)
                                    }
                                }
                            }
                            searchResults.isEmpty() -> item {
                                MessageCard("没有找到相关${category.label}，换个关键词或调整筛选条件试试。")
                            }
                            else -> items(
                                searchResults,
                                key = { "${it.source.id}:${it.id}" },
                            ) { project ->
                                ModrinthProjectCard(project) { openProject(project) }
                            }
                        }
                        item {
                            Text(
                                text = "搜索结果来自 ${selectedSource.label}；点击项目查看可用版本，再选择安装到实例或仅下载文件。",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 2.dp),
                            )
                        }
                    }
                }
            }
        }
    }

    if (showNewInstance) {
        NewInstanceDialog(
            controller = controller,
            initialVersion = initialVersion,
            onDismiss = { showNewInstance = false },
            onCreated = {
                showNewInstance = false
                onOpenHome()
            },
        )
    }

    if (showLoaderVersionPicker) {
        PickerDialog(
            title = "选择 Minecraft 版本",
            entries = versions.orEmpty()
                .filter { it.type == "release" }
                .map { entry -> PickerEntry(value = entry.id, label = entry.id, detail = "正式版") },
            loading = versionsLoading,
            error = versionsError,
            onRetry = { versionsReload += 1 },
            onDismiss = { showLoaderVersionPicker = false },
            onSelect = { entry ->
                loaderGameVersion = entry.value
                loaderVersions = emptyList()
                loaderError = null
                showLoaderVersionPicker = false
            },
        )
    }

    if (showFilters) {
        val type = category.modrinthType
        if (type != null) {
            ModrinthFilterDialog(
                projectType = type,
                categoryLabel = category.label,
                filters = filters,
                categories = searchCategories,
                source = selectedSource,
                onDismiss = { showFilters = false },
                onApply = { applied ->
                    showFilters = false
                    searchModrinthNow(type, query, applied)
                },
            )
        }
    }

    pendingInstall?.let { pending ->
        ModrinthInstallTargetDialog(
            project = pending.project,
            version = pending.version,
            instances = instances,
            onDismiss = { pendingInstall = null },
            onSelect = { instanceId ->
                pendingInstall = null
                startContentDownload(pending.project, pending.version, instanceId)
            },
            onDownloadOnly = {
                pendingInstall = null
                startContentDownload(pending.project, pending.version, null)
            },
            onOpenHome = {
                pendingInstall = null
                onOpenHome()
            },
        )
    }

    if (localImporting) {
        AlertDialog(
            onDismissRequest = {},
            title = {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "导入整合包",
                        modifier = Modifier.weight(1f),
                        fontWeight = FontWeight.ExtraBold,
                    )
                    TaskCloseButton(
                        onClick = { cancelLocalModpackImport() },
                        contentDescription = "取消导入整合包",
                    )
                }
            },
            text = {
                Column(Modifier.width(380.dp)) {
                    Text(
                        text = localImportStage.ifBlank { "正在导入整合包…" },
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Spacer(Modifier.height(12.dp))
                    if (localImportProgress != null) {
                        LinearProgressIndicator(
                            progress = { localImportProgress!!.coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    } else {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { cancelLocalModpackImport() }) { Text("取消导入") }
            },
        )
    }
}

@Composable
private fun DownloadCategoryChip(
    label: String,
    icon: ImageVector?,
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
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.size(17.dp),
                    tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.width(5.dp))
            }
            Text(
                text = label,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun GameVersionCard(
    version: VersionManifest.ManifestEntry,
    onCreate: () -> Unit,
) {
    HclCard(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp, vertical = 13.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = version.id,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    Spacer(Modifier.width(8.dp))
                    Badge(
                        when (version.type) {
                            "release" -> "正式版"
                            "snapshot" -> "快照"
                            "old_beta" -> "旧测试版"
                            "old_alpha" -> "旧版"
                            else -> version.type
                        },
                    )
                }
                Text(
                    text = version.releaseTime.take(10),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Button(onClick = onCreate) { Text("创建实例") }
        }
    }
}

@Composable
private fun LoaderVersionCard(
    version: LoaderVersion,
    loader: String,
    onCreate: () -> Unit,
) {
    HclCard(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp, vertical = 13.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = version.version,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Badge(loader)
                    Badge(if (version.stable) "稳定版" else "测试版")
                }
            }
            Button(onClick = onCreate) { Text("创建实例") }
        }
    }
}

@Composable
private fun LoadingCard(text: String) {
    HclCard(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
            Spacer(Modifier.width(10.dp))
            Text(
                text = text,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun ImportModpackCard(onImport: () -> Unit) {
    HclCard(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
    ) {
        Column {
            Text(
                text = "导入整合包",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(3.dp))
            Text(
                text = "从本机选择 Modrinth .mrpack 文件；导入后会创建新实例并下载模组和覆盖文件。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(10.dp))
            Button(onClick = onImport) { Text("选择整合包文件") }
        }
    }
}

private fun chooseModpackArchive(): File? {
    val initial = File(System.getProperty("user.home"), "Downloads").takeIf { it.isDirectory }
        ?: File(System.getProperty("user.home"))
    val chooser = JFileChooser(initial).apply {
        dialogTitle = "选择 Modrinth 整合包"
        fileFilter = FileNameExtensionFilter("整合包 (*.mrpack, *.zip)", "mrpack", "zip")
        isAcceptAllFileFilterUsed = false
    }
    return if (chooser.showOpenDialog(null) == JFileChooser.APPROVE_OPTION) {
        chooser.selectedFile
    } else {
        null
    }
}

@Composable
private fun MessageCard(text: String) {
    HclCard(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
    ) {
        Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun ErrorCard(message: String, onRetry: () -> Unit) {
    HclCard(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
    ) {
        Column {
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
            TextButton(onClick = onRetry) { Text("重试") }
        }
    }
}

@Composable
private fun ModrinthInstallTargetDialog(
    project: DesktopModrinthProject,
    version: DesktopModrinthVersion,
    instances: List<DesktopInstance>,
    onDismiss: () -> Unit,
    onSelect: (String) -> Unit,
    onDownloadOnly: () -> Unit,
    onOpenHome: () -> Unit,
) {
    val targets = modrinthCompatibleInstances(project.projectType, instances, version)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("选择安装实例", fontWeight = FontWeight.ExtraBold) },
        text = {
            Column(
                modifier = Modifier
                    .width(460.dp)
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                Text(
                    text = "${project.title} · ${version.name.ifBlank { version.versionNumber }}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(10.dp))
                if (targets.isEmpty()) {
                    Text(
                        text = "没有与该版本兼容的实例。可以先创建实例，或仅下载文件。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(6.dp))
                    TextButton(onClick = onOpenHome) { Text("去首页创建实例") }
                } else {
                    targets.forEach { instance ->
                        Surface(
                            onClick = { onSelect(instance.id) },
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            border = BorderStroke(
                                1.dp,
                                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f),
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 8.dp),
                        ) {
                            Column(Modifier.padding(12.dp)) {
                                Text(
                                    text = instance.name,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                )
                                Text(
                                    text = modrinthInstanceSummary(instance),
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
                    text = "选择实例后会把该版本安装到实例目录；点击“仅下载”则保存到系统下载目录 HCL。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDownloadOnly) { Text("仅下载") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        },
    )
}

private fun modrinthErrorText(error: Throwable, fallback: String): String {
    if (error is HttpError) {
        return if (error.code == 429) {
            "Modrinth 请求过于频繁，请稍后再试"
        } else {
            "Modrinth 返回 HTTP ${error.code}"
        }
    }
    val raw = error.message?.trim().orEmpty()
    return when {
        raw.isEmpty() -> fallback
        raw.contains("timeout", ignoreCase = true) -> "$fallback：请求超时"
        raw.contains("Failed to connect", ignoreCase = true) ||
            raw.contains("Unable to resolve", ignoreCase = true) -> "$fallback：无法连接 Modrinth"
        else -> "$fallback：$raw"
    }
}
