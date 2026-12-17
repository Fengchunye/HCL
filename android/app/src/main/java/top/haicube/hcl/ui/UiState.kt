package top.haicube.hcl.ui

import top.haicube.hcl.data.AndroidRelease
import top.haicube.hcl.data.LoaderVersion
import top.haicube.hcl.data.MinecraftVersion
import top.haicube.hcl.data.ModrinthProject
import top.haicube.hcl.data.ModrinthSearchFilters
import top.haicube.hcl.data.ModrinthVersion
import top.haicube.hcl.data.ProjectSource
import top.haicube.hcl.data.StatusSnapshot

enum class HclTab(
    val label: String,
    val eyebrow: String,
) {
    INSTANCES("首页", "INSTANCES"),
    DOWNLOADS("下载", "DOWNLOADS"),
    STATUS("状态", "STATUS"),
    SETTINGS("设置", "SETTINGS"),
}

data class UpdateUiState(
    val checking: Boolean = false,
    val latest: AndroidRelease? = null,
    val available: Boolean = false,
    val dialogVisible: Boolean = false,
    val downloading: Boolean = false,
    val progress: Float = 0f,
    val downloadedFile: String? = null,
    val error: String? = null,
)

data class DownloadsUiState(
    val versions: List<MinecraftVersion> = emptyList(),
    val loadingVersions: Boolean = false,
    val versionsLoaded: Boolean = false,
    val versionsError: String? = null,
    val searchResults: List<ModrinthProject> = emptyList(),
    val searching: Boolean = false,
    val searchError: String? = null,
    val searchedType: String = "",
    val searchedQuery: String = "",
    val searchFilters: ModrinthSearchFilters = ModrinthSearchFilters(),
    val searchCategories: List<String> = emptyList(),
    val catalogSource: ProjectSource = ProjectSource.MODRINTH,
    val detailProject: ModrinthProject? = null,
    val detailVersions: List<ModrinthVersion> = emptyList(),
    val detailDescription: String = "",
    val detailLoading: Boolean = false,
    val detailError: String? = null,
    val downloadingVersionId: String? = null,
    val downloadProgress: Float? = null,
    val loaderType: String = "Fabric",
    val loaderGameVersion: String = "",
    val loaderVersions: List<LoaderVersion> = emptyList(),
    val loadingLoaders: Boolean = false,
    val loaderError: String? = null,
)

data class ModpackImportState(
    val fileName: String,
    val stage: String,
    val current: Int = 0,
    val total: Int = 0,
    val progress: Float? = null,
)

data class ModpackPromptState(
    val id: Long,
    val title: String,
    val fileName: String,
    val defaultName: String,
    val formatLabel: String,
    val isGeneric: Boolean,
    val loaderVersions: List<LoaderVersion> = emptyList(),
    val loadingLoaderVersions: Boolean = false,
    val loaderVersionsError: String? = null,
    val loaderVersionsKey: String = "",
)

data class GameInstallState(
    val instanceId: String,
    val instanceName: String,
    val stage: String,
    val current: Int = 0,
    val total: Int = 0,
)

data class StatusUiState(
    val snapshot: StatusSnapshot? = null,
    val refreshing: Boolean = false,
    val error: String? = null,
    val lastLoadedAt: Long = 0L,
)

enum class BootstrapTaskStatus {
    PENDING,
    RUNNING,
    DONE,
    FAILED,
}

data class BootstrapTaskState(
    val id: String,
    val title: String,
    val subtitle: String,
    val status: BootstrapTaskStatus = BootstrapTaskStatus.PENDING,
    val progress: Float? = null,
    val detail: String? = null,
)

data class BootstrapUiState(
    val tasks: List<BootstrapTaskState>,
    val running: Boolean = false,
    val error: String? = null,
)

data class MicrosoftLoginUiState(
    val starting: Boolean = false,
    val userCode: String? = null,
    val verificationUri: String = "",
    val error: String? = null,
)

fun initialBootstrapUiState(): BootstrapUiState = BootstrapUiState(
    tasks = listOf(
        BootstrapTaskState(
            id = "manifest",
            title = "运行时清单",
            subtitle = "获取最新的运行时组件信息",
        ),
        BootstrapTaskState(
            id = "graphics",
            title = "图形运行时",
            subtitle = "GLFW 桥接与默认渲染器",
        ),
        BootstrapTaskState(
            id = "java8",
            title = "Java 8 运行时",
            subtitle = "供 Minecraft 1.16.5 及更早版本使用",
        ),
        BootstrapTaskState(
            id = "java21",
            title = "Java 21 运行时",
            subtitle = "供 Minecraft 1.17–1.21.x 使用",
        ),
        BootstrapTaskState(
            id = "java25",
            title = "Java 25 运行时",
            subtitle = "供新版本 Minecraft 使用",
        ),
    ),
)
