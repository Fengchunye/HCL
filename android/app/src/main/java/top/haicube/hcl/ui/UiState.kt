package top.haicube.hcl.ui

import top.haicube.hcl.data.AndroidRelease
import top.haicube.hcl.data.LoaderVersion
import top.haicube.hcl.data.MinecraftVersion
import top.haicube.hcl.data.ModrinthProject

enum class HclTab(
    val label: String,
    val eyebrow: String,
) {
    INSTANCES("首页", "INSTANCES"),
    DOWNLOADS("下载", "DOWNLOADS"),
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
    val downloadingProjectId: String? = null,
    val downloadProgress: Float? = null,
    val loaderType: String = "Fabric",
    val loaderGameVersion: String = "",
    val loaderVersions: List<LoaderVersion> = emptyList(),
    val loadingLoaders: Boolean = false,
    val loaderError: String? = null,
)

data class GameInstallState(
    val instanceId: String,
    val instanceName: String,
    val stage: String,
    val current: Int = 0,
    val total: Int = 0,
)
