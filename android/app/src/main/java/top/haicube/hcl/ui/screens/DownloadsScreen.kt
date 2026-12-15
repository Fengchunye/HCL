package top.haicube.hcl.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import top.haicube.hcl.HclViewModel
import top.haicube.hcl.R
import top.haicube.hcl.data.GameInstance
import top.haicube.hcl.data.LoaderVersion
import top.haicube.hcl.data.MinecraftVersion
import top.haicube.hcl.data.ModrinthInstallRules
import top.haicube.hcl.data.ModrinthProject
import top.haicube.hcl.ui.DownloadsUiState
import top.haicube.hcl.ui.components.HclCard
import top.haicube.hcl.ui.components.ScreenHeading
import top.haicube.hcl.ui.components.TagChip
import top.haicube.hcl.ui.components.loaderIconRes

private enum class DownloadCategory(
    val label: String,
    val icon: ImageVector? = null,
    val placeholderText: String? = null,
    val modrinthType: String? = null,
    val iconRes: Int? = null,
) {
    GAME("游戏", iconRes = R.drawable.ic_game_grass),
    LOADER(
        "加载器",
        Icons.Filled.Build,
        "Fabric、Forge、NeoForge 的版本列表与安装；创建实例后会自动下载游戏核心。",
    ),
    MOD("模组", Icons.Filled.Extension, modrinthType = "mod"),
    RESOURCEPACK("材质", Icons.Filled.Palette, modrinthType = "resourcepack"),
    SHADER("光影", Icons.Filled.AutoAwesome, modrinthType = "shader"),
    MODPACK("整合包", Icons.Filled.Inventory2, modrinthType = "modpack"),
}

@Composable
fun DownloadsScreen(
    viewModel: HclViewModel,
    downloads: DownloadsUiState,
    instances: List<GameInstance>,
    onOpenInstances: () -> Unit,
    onImportModpack: () -> Unit,
) {
    var category by rememberSaveable { mutableStateOf(DownloadCategory.GAME) }
    var showSnapshots by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var showVersionPicker by rememberSaveable { mutableStateOf(false) }
    val modrinthType = category.modrinthType

    LaunchedEffect(category) {
        when {
            category == DownloadCategory.GAME || category == DownloadCategory.LOADER -> {
                viewModel.loadMinecraftVersions()
            }
            modrinthType != null -> viewModel.searchModrinth(modrinthType, query)
        }
    }
    LaunchedEffect(category, downloads.versionsLoaded) {
        if (category == DownloadCategory.LOADER && downloads.versionsLoaded) {
            viewModel.ensureLoaderDefaults()
        }
    }

    val versions = remember(downloads.versions, showSnapshots) {
        if (showSnapshots) downloads.versions else downloads.versions.filter { it.type == "release" }
    }
    val installTargets = if (modrinthType != null && category != DownloadCategory.MODPACK) {
        instances.filter { ModrinthInstallRules.canInstall(modrinthType, it) }
    } else {
        emptyList()
    }
    val installTarget = installTargets.firstOrNull { it.id == downloads.installTargetInstanceId }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding(),
        contentPadding = PaddingValues(bottom = 26.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            ScreenHeading(
                eyebrow = "HCL",
                title = "下载",
                subtitle = "游戏版本、加载器与扩展资源",
                trailing = {
                    if (category == DownloadCategory.GAME) {
                        IconButton(onClick = { viewModel.loadMinecraftVersions(force = true) }) {
                            Icon(Icons.Filled.Refresh, contentDescription = "刷新版本列表")
                        }
                    }
                },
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
                DownloadCategory.entries.forEach { item ->
                    CategoryChip(
                        label = item.label,
                        icon = item.icon,
                        iconRes = item.iconRes,
                        selected = item == category,
                        onClick = { category = item },
                    )
                }
            }
        }

        when {
            category == DownloadCategory.GAME -> {
                item {
                    VersionListHeader(
                        downloads = downloads,
                        versionCount = versions.size,
                        showSnapshots = showSnapshots,
                        onToggleSnapshots = { showSnapshots = !showSnapshots },
                    )
                }
                when {
                    downloads.loadingVersions && downloads.versions.isEmpty() -> {
                        item { LoadingCard("正在获取 Minecraft 版本列表…") }
                    }
                    downloads.versionsError != null && downloads.versions.isEmpty() -> {
                        item {
                            ErrorCard(
                                message = downloads.versionsError ?: "未知错误",
                                onRetry = { viewModel.loadMinecraftVersions(force = true) },
                            )
                        }
                    }
                    versions.isEmpty() -> {
                        item {
                            MessageCard("没有可显示的版本。")
                        }
                    }
                    else -> {
                        items(versions, key = { it.id }) { version ->
                            VersionCard(
                                version = version,
                                onCreate = {
                                    viewModel.createInstance(version)
                                    onOpenInstances()
                                },
                            )
                        }
                    }
                }
                item {
                    Text(
                        text = "游戏版本列表来自 Mojang；创建实例后会下载游戏核心，可在首页启动。",
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            modrinthType != null -> {
                if (category == DownloadCategory.MODPACK) {
                    item {
                        ImportModpackCard(onImport = onImportModpack)
                    }
                } else {
                    item {
                        InstallTargetCard(
                            instances = installTargets,
                            selected = installTarget,
                            onSelect = viewModel::selectInstallTarget,
                            onOpenInstances = onOpenInstances,
                        )
                    }
                }
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        OutlinedTextField(
                            value = query,
                            onValueChange = { query = it.take(80) },
                            modifier = Modifier.weight(1f),
                            singleLine = true,
                            label = { Text("搜索${category.label}") },
                            placeholder = { Text("例如 Sodium、Iris、Faithful") },
                            shape = RoundedCornerShape(14.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Button(
                            onClick = {
                                viewModel.searchModrinth(modrinthType, query)
                            },
                            shape = RoundedCornerShape(14.dp),
                            enabled = !downloads.searching,
                        ) {
                            Text("搜索")
                        }
                    }
                }
                item {
                    Text(
                        text = if (category == DownloadCategory.MODPACK) {
                            "内容来自 Modrinth · 整合包会下载为 .mrpack，可用上方“导入整合包”创建实例；目前支持 Modrinth 格式"
                        } else {
                            "内容来自 Modrinth · 在“安装目标”中选择实例后点击下载会直接安装；选择“仅下载”则保存到系统 Download/HCL" +
                                if (category == DownloadCategory.SHADER) {
                                    "；光影需要实例安装 Iris 或 OptiFine 后才会生效"
                                } else {
                                    ""
                                }
                        },
                        modifier = Modifier.padding(horizontal = 20.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                when {
                    downloads.searching -> {
                        item { LoadingCard("正在搜索 Modrinth…") }
                    }
                    downloads.searchError != null -> {
                        item {
                            ErrorCard(
                                message = downloads.searchError ?: "未知错误",
                                onRetry = { viewModel.searchModrinth(modrinthType, query) },
                            )
                        }
                    }
                    downloads.searchResults.isEmpty() -> {
                        item {
                            MessageCard("没有找到相关${category.label}，换个关键词试试。")
                        }
                    }
                    else -> {
                        items(downloads.searchResults, key = { it.id }) { project ->
                            ModrinthProjectCard(
                                project = project,
                                downloading = downloads.downloadingProjectId == project.id,
                                progress = downloads.downloadProgress,
                                actionLabel = when {
                                    installTarget != null -> "安装到所选实例"
                                    category == DownloadCategory.MODPACK -> "下载整合包文件"
                                    else -> "下载最新文件"
                                },
                                onDownload = {
                                    viewModel.downloadModrinthProject(project, installTarget)
                                },
                            )
                        }
                    }
                }
            }

            else -> {
                item {
                    HclCard(
                        modifier = Modifier.padding(horizontal = 20.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Filled.Build,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(21.dp),
                            )
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "加载器",
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.ExtraBold,
                                )
                                Text(
                                    text = if (downloads.loaderGameVersion.isBlank()) {
                                        "正在准备 Minecraft 版本…"
                                    } else {
                                        "Minecraft ${downloads.loaderGameVersion}"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            TextButton(
                                onClick = { showVersionPicker = true },
                                enabled = downloads.versions.isNotEmpty(),
                            ) {
                                Text("更改版本")
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            listOf("Fabric", "Forge", "NeoForge").forEach { loader ->
                                CategoryChip(
                                    label = loader,
                                    iconRes = loaderIconRes(loader),
                                    selected = downloads.loaderType == loader,
                                    onClick = { viewModel.selectLoaderType(loader) },
                                )
                            }
                        }
                    }
                }
                item {
                    Text(
                        text = "显示 ${downloads.loaderType} 最新 20 个版本；创建实例会保存加载器类型与版本。",
                        modifier = Modifier.padding(horizontal = 20.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                when {
                    downloads.loaderGameVersion.isBlank() -> {
                        item { LoadingCard("正在准备 Minecraft 版本列表…") }
                    }
                    downloads.loadingLoaders -> {
                        item { LoadingCard("正在获取 ${downloads.loaderType} 加载器版本…") }
                    }
                    downloads.loaderError != null -> {
                        item {
                            ErrorCard(
                                message = downloads.loaderError ?: "未知错误",
                                onRetry = { viewModel.loadLoaderVersions() },
                            )
                        }
                    }
                    downloads.loaderVersions.isEmpty() -> {
                        item {
                            MessageCard(
                                "Minecraft ${downloads.loaderGameVersion} 没有找到 ${downloads.loaderType} 版本。",
                            )
                        }
                    }
                    else -> {
                        items(
                            downloads.loaderVersions,
                            key = { "${it.loader}-${it.gameVersion}-${it.version}" },
                        ) { version ->
                            LoaderVersionCard(
                                version = version,
                                onCreate = {
                                    viewModel.createLoaderInstance(
                                        loader = downloads.loaderType,
                                        gameVersion = downloads.loaderGameVersion,
                                        loaderVersion = version.version,
                                    )
                                    onOpenInstances()
                                },
                            )
                        }
                    }
                }
                item {
                    Text(
                        text = "创建加载器实例后会自动下载游戏核心；加载器安装包、处理器和启动内核仍会在首次启动时准备。",
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }

    if (showVersionPicker) {
        val releases = downloads.versions.filter { it.type == "release" }
        AlertDialog(
            onDismissRequest = { showVersionPicker = false },
            title = { Text("选择 Minecraft 版本") },
            text = {
                if (releases.isEmpty()) {
                    Text("版本列表不可用，请先在“游戏”页刷新。")
                } else {
                    LazyColumn(modifier = Modifier.heightIn(max = 420.dp)) {
                        items(releases, key = { it.id }) { version ->
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        viewModel.selectLoaderGameVersion(version.id)
                                        showVersionPicker = false
                                    },
                            ) {
                                Row(
                                    modifier = Modifier.padding(vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Image(
                                        painter = painterResource(R.drawable.ic_game_grass),
                                        contentDescription = null,
                                        modifier = Modifier.size(22.dp),
                                        contentScale = ContentScale.Fit,
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = version.id,
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = FontWeight.Medium,
                                    )
                                    if (version.latest) {
                                        Spacer(Modifier.width(6.dp))
                                        TagChip("最新正式版")
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showVersionPicker = false }) {
                    Text("关闭")
                }
            },
        )
    }

}

@Composable
private fun ImportModpackCard(onImport: () -> Unit) {
    HclCard(
        modifier = Modifier.padding(horizontal = 20.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = Icons.Filled.FileUpload,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(24.dp),
            )
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "导入整合包",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = "从设备选择 Modrinth .mrpack 文件；导入后会创建新实例并下载模组。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        Button(
            onClick = onImport,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
        ) {
            Icon(
                imageVector = Icons.Filled.FileUpload,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(6.dp))
            Text("选择整合包文件")
        }
    }
}

@Composable
private fun InstallTargetCard(
    instances: List<GameInstance>,
    selected: GameInstance?,
    onSelect: (String?) -> Unit,
    onOpenInstances: () -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    HclCard(
        modifier = Modifier.padding(horizontal = 20.dp),
    ) {
        Text(
            text = "安装目标",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.height(8.dp))
        Box {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(
                    1.dp,
                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = true },
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = selected?.name ?: "仅下载到系统 Download/HCL",
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = if (selected == null) {
                                "不写入任何实例"
                            } else {
                                instanceSummary(selected)
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Icon(
                        imageVector = Icons.Filled.ArrowDropDown,
                        contentDescription = "选择安装目标",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            DropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false },
            ) {
                DropdownMenuItem(
                    text = {
                        Column {
                            Text("仅下载到系统 Download/HCL")
                            Text(
                                text = "不写入任何实例",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    },
                    onClick = {
                        onSelect(null)
                        expanded = false
                    },
                )
                instances.forEach { instance ->
                    DropdownMenuItem(
                        text = {
                            Column {
                                Text(instance.name)
                                Text(
                                    text = instanceSummary(instance),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        },
                        onClick = {
                            onSelect(instance.id)
                            expanded = false
                        },
                    )
                }
            }
        }
        if (instances.isEmpty()) {
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "没有可安装此资源的实例。",
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                TextButton(onClick = onOpenInstances) {
                    Text("去创建")
                }
            }
        }
    }
}

private fun instanceSummary(instance: GameInstance): String {
    return "Minecraft ${instance.minecraftVersion} · " +
        if (instance.loaderVersion.isBlank()) {
            instance.loader
        } else {
            "${instance.loader} ${instance.loaderVersion}"
        }
}

@Composable
private fun CategoryChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    icon: ImageVector? = null,
    iconRes: Int? = null,
) {
    Surface(
        shape = RoundedCornerShape(50),
        color = if (selected) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
        border = BorderStroke(
            1.dp,
            if (selected) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
            } else {
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
            },
        ),
        modifier = Modifier.clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (iconRes != null) {
                Image(
                    painter = painterResource(iconRes),
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                    contentScale = ContentScale.Fit,
                )
            } else if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                    tint = if (selected) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            }
            Text(
                text = label,
                modifier = Modifier.padding(start = 5.dp),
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
}

@Composable
private fun VersionListHeader(
    downloads: DownloadsUiState,
    versionCount: Int,
    showSnapshots: Boolean,
    onToggleSnapshots: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Image(
                    painter = painterResource(R.drawable.ic_game_grass),
                    contentDescription = null,
                    modifier = Modifier.size(22.dp),
                    contentScale = ContentScale.Fit,
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "游戏版本",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.ExtraBold,
                )
            }
            Text(
                text = if (downloads.loadingVersions) {
                    "正在刷新…"
                } else {
                    "共 $versionCount 个${if (showSnapshots) "版本" else "正式版"}"
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        TextButton(onClick = onToggleSnapshots) {
            Text(if (showSnapshots) "仅正式版" else "显示快照")
        }
    }
}

@Composable
private fun VersionCard(
    version: MinecraftVersion,
    onCreate: () -> Unit,
) {
    HclCard(
        modifier = Modifier.padding(horizontal = 20.dp),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 13.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Image(
                painter = painterResource(R.drawable.ic_game_grass),
                contentDescription = null,
                modifier = Modifier.size(42.dp),
                contentScale = ContentScale.Fit,
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = version.id,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    if (version.latest) {
                        Spacer(Modifier.width(6.dp))
                        TagChip("最新正式版")
                    }
                }
                Spacer(Modifier.height(4.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TagChip(
                        when (version.type) {
                            "release" -> "正式版"
                            "snapshot" -> "快照"
                            "old_beta" -> "旧测试版"
                            "old_alpha" -> "旧版"
                            else -> version.type
                        },
                    )
                    if (version.releaseTime.isNotBlank()) {
                        Text(
                            text = version.releaseTime.take(10),
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            Spacer(Modifier.width(6.dp))
            Button(
                onClick = onCreate,
                shape = RoundedCornerShape(14.dp),
            ) {
                Text("创建实例")
            }
        }
    }
}

@Composable
private fun LoaderVersionCard(
    version: LoaderVersion,
    onCreate: () -> Unit,
) {
    HclCard(
        modifier = Modifier.padding(horizontal = 20.dp),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 13.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(
                        MaterialTheme.colorScheme.secondaryContainer,
                        RoundedCornerShape(14.dp),
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    painter = painterResource(loaderIconRes(version.loader)),
                    contentDescription = version.loader,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = version.version,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.height(4.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TagChip(version.loader)
                    TagChip(if (version.stable) "稳定版" else "测试版")
                }
            }
            Spacer(Modifier.width(6.dp))
            Button(
                onClick = onCreate,
                shape = RoundedCornerShape(14.dp),
            ) {
                Text("创建实例")
            }
        }
    }
}

@Composable
private fun ModrinthProjectCard(
    project: ModrinthProject,
    downloading: Boolean,
    progress: Float?,
    actionLabel: String,
    onDownload: () -> Unit,
) {
    HclCard(
        modifier = Modifier.padding(horizontal = 20.dp),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
    ) {
        Row(verticalAlignment = Alignment.Top) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(
                        MaterialTheme.colorScheme.secondaryContainer,
                        CircleShape,
                    ),
                contentAlignment = Alignment.Center,
            ) {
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
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${project.author.ifBlank { "未知作者" }} · ${formatCount(project.downloads)} 次下载",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (project.description.isNotBlank()) {
                    Text(
                        text = project.description,
                        modifier = Modifier.padding(top = 4.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Button(
            onClick = onDownload,
            enabled = !downloading,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
        ) {
            if (downloading) {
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
                        "正在下载…"
                    },
                )
            } else {
                Text(actionLabel)
            }
        }
    }
}

@Composable
private fun LoadingCard(text: String) {
    HclCard(
        modifier = Modifier.padding(horizontal = 20.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            CircularProgressIndicator(
                modifier = Modifier.size(22.dp),
                strokeWidth = 2.dp,
            )
            Text(
                text = text,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun MessageCard(text: String) {
    HclCard(
        modifier = Modifier.padding(horizontal = 20.dp),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun ErrorCard(
    message: String,
    onRetry: () -> Unit,
) {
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
        Spacer(Modifier.height(10.dp))
        TextButton(onClick = onRetry) {
            Text("重试")
        }
    }
}

private fun formatCount(count: Long): String {
    return when {
        count >= 10_000_000 -> "${count / 1_000_000}M"
        count >= 1_000_000 -> "${count / 100_000 / 10.0}M"
        count >= 10_000 -> "${count / 1_000}K"
        count >= 1_000 -> "${count / 100 / 10.0}K"
        else -> count.toString()
    }
}
