package top.haicube.hcl.data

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
    val gameInstalled: Boolean = false,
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

data class ModrinthVersion(
    val id: String,
    val projectId: String,
    val name: String,
    val versionNumber: String,
    val versionType: String,
    val gameVersions: List<String>,
    val loaders: List<String>,
    val datePublished: String,
    val downloads: Long,
    val file: ModrinthFile?,
)

data class LoaderVersion(
    val loader: String,
    val gameVersion: String,
    val version: String,
    val stable: Boolean = true,
)

data class ServerAddress(
    val label: String,
    val address: String,
    val primary: Boolean = false,
    val probe: Boolean = true,
)

data class ServerPlayers(
    val online: Int = 0,
    val max: Int = 0,
    val list: List<String> = emptyList(),
)

data class ServerVersion(
    val name: String = "",
    val protocol: Int? = null,
)

data class ServerInfo(
    val id: String,
    val name: String,
    val type: String = "",
    val description: String = "",
    val versionHint: String = "",
    val tags: List<String> = emptyList(),
    val addresses: List<ServerAddress> = emptyList(),
    val mapUrl: String? = null,
    val online: Boolean = false,
    val players: ServerPlayers = ServerPlayers(),
    val version: ServerVersion = ServerVersion(),
    val motd: String = "",
    val icon: String? = null,
    val latencyMs: Int? = null,
    val provider: String? = null,
    val probedAddress: String? = null,
    val error: String? = null,
)

data class StatusSnapshot(
    val updatedAt: Long,
    val serverCount: Int,
    val onlineCount: Int,
    val totalPlayers: Int,
    val servers: List<ServerInfo>,
)
