package top.haicube.hcm.data

data class AndroidRelease(
    val versionCode: Int,
    val versionName: String,
    val apkUrl: String,
    val sha256: String?,
    val size: Long?,
    val title: String,
    val notes: List<String>,
    val publishedAt: Long?,
    val minVersionCode: Int?,
)

data class OfflineAccount(
    val name: String,
    val uuid: String,
)

data class GameInstance(
    val id: String,
    val name: String,
    val minecraftVersion: String,
    val versionType: String = "release",
    val loader: String = "Vanilla",
    val loaderVersion: String = "",
    val createdAt: Long = System.currentTimeMillis(),
)

data class MinecraftVersion(
    val id: String,
    val type: String,
    val releaseTime: String,
    val url: String,
    val latest: Boolean = false,
)

data class ModrinthProject(
    val id: String,
    val slug: String,
    val title: String,
    val description: String,
    val projectType: String,
    val author: String,
    val downloads: Long,
    val iconUrl: String?,
)

data class ModrinthFile(
    val filename: String,
    val url: String,
    val size: Long,
)

data class LoaderVersion(
    val loader: String,
    val gameVersion: String,
    val version: String,
    val stable: Boolean = true,
)
