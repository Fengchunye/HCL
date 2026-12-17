package top.haicube.hcl.desktop.data

import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import net.millida.launcher.core.http.Downloader

enum class ProjectSource(val id: String, val label: String) {
    MODRINTH("modrinth", "Modrinth"),
    CURSEFORGE("curseforge", "CurseForge"),
}

@Serializable
data class DesktopModrinthProject(
    @SerialName("project_id") val id: String = "",
    val slug: String = "",
    val title: String = "",
    val description: String = "",
    @SerialName("project_type") val projectType: String = "mod",
    val author: String = "",
    val downloads: Long = 0,
    @SerialName("icon_url") val iconUrl: String? = null,
    @Transient val source: ProjectSource = ProjectSource.MODRINTH,
)

@Serializable
data class DesktopModrinthFile(
    val filename: String = "",
    val url: String = "",
    val size: Long = 0,
    val sha1: String? = null,
)

data class DesktopModrinthVersion(
    val id: String,
    val projectId: String,
    val name: String,
    val versionNumber: String,
    val versionType: String,
    val gameVersions: List<String>,
    val loaders: List<String>,
    val datePublished: String,
    val downloads: Long,
    val file: DesktopModrinthFile?,
    val source: ProjectSource = ProjectSource.MODRINTH,
)

data class DesktopModrinthFilters(
    val gameVersion: String = "",
    val loader: String = "",
    val category: String = "",
    val sort: String = "relevance",
)

@Serializable
private data class ModrinthVersionResponse(
    val id: String = "",
    @SerialName("project_id") val projectId: String = "",
    val name: String = "",
    @SerialName("version_number") val versionNumber: String = "",
    @SerialName("version_type") val versionType: String = "release",
    @SerialName("game_versions") val gameVersions: List<String> = emptyList(),
    val loaders: List<String> = emptyList(),
    @SerialName("date_published") val datePublished: String = "",
    val downloads: Long = 0,
    val files: List<ModrinthFileResponse> = emptyList(),
)

@Serializable
private data class ModrinthFileResponse(
    val url: String = "",
    val filename: String = "",
    val size: Long = 0,
    val hashes: Map<String, String> = emptyMap(),
    val primary: Boolean = false,
)

@Serializable
private data class ModrinthSearchResponse(
    val hits: List<DesktopModrinthProject> = emptyList(),
)

@Serializable
private data class ModrinthCategoryTag(
    @SerialName("project_type") val projectType: String = "",
    val name: String = "",
)

private val MODRINTH_SORTS = setOf("relevance", "downloads", "updated", "newest", "follows")

fun modrinthLoaders(projectType: String): List<Pair<String, String>> = when (projectType) {
    "mod", "modpack" -> listOf(
        "fabric" to "Fabric",
        "forge" to "Forge",
        "neoforge" to "NeoForge",
        "quilt" to "Quilt",
    )
    "shader" -> listOf(
        "iris" to "Iris",
        "optifine" to "OptiFine",
    )
    else -> emptyList()
}

fun normalizeModrinthFilters(
    projectType: String,
    filters: DesktopModrinthFilters,
): DesktopModrinthFilters {
    val allowedLoaders = modrinthLoaders(projectType).map { it.first }.toSet()
    return filters.copy(
        gameVersion = filters.gameVersion.trim(),
        loader = filters.loader.trim().takeIf { it in allowedLoaders }.orEmpty(),
        category = filters.category.trim(),
        sort = filters.sort.takeIf { it in MODRINTH_SORTS } ?: "relevance",
    )
}

/** Direct Modrinth API client matching the Android downloads page. */
class ModrinthDesktopClient {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }
    private val downloader = Downloader()
    private val categoryCache = ConcurrentHashMap<String, List<String>>()
    private val headers = mapOf(
        "Accept" to "application/json",
        "User-Agent" to "HCL (https://github.com/Fengchunye/HCL)",
    )

    suspend fun search(
        projectType: String,
        query: String,
        filters: DesktopModrinthFilters,
    ): List<DesktopModrinthProject> {
        val selected = normalizeModrinthFilters(projectType, filters)
        val facets = buildJsonArray {
            add(buildJsonArray { add(JsonPrimitive("project_type:$projectType")) })
            selected.gameVersion.takeIf { it.isNotEmpty() }?.let { version ->
                add(buildJsonArray { add(JsonPrimitive("versions:$version")) })
            }
            selected.loader.takeIf { it.isNotEmpty() }?.let { loader ->
                add(buildJsonArray { add(JsonPrimitive("categories:$loader")) })
            }
            selected.category.takeIf { it.isNotEmpty() }?.let { category ->
                add(buildJsonArray { add(JsonPrimitive("categories:$category")) })
            }
        }
        val url = buildString {
            append("https://api.modrinth.com/v2/search?limit=20&index=")
            append(encode(selected.sort))
            append("&query=")
            append(encode(query.trim()))
            append("&facets=")
            append(encode(facets.toString()))
        }
        val body = downloader.text(url, headers)
        return json.decodeFromString(ModrinthSearchResponse.serializer(), body).hits
            .map { project ->
                project.copy(
                    projectType = project.projectType.ifBlank { projectType },
                    iconUrl = project.iconUrl?.takeIf { it.isNotBlank() },
                )
            }
            .filter { it.id.isNotBlank() && it.title.isNotBlank() }
    }

    suspend fun categories(projectType: String): List<String> {
        categoryCache[projectType]?.let { return it }
        val body = downloader.text("https://api.modrinth.com/v2/tag/category", headers)
        val categories = json.decodeFromString(
            kotlinx.serialization.builtins.ListSerializer(ModrinthCategoryTag.serializer()),
            body,
        )
            .filter { it.projectType == projectType && it.name.isNotBlank() }
            .map { it.name }
            .distinct()
        categoryCache[projectType] = categories
        return categories
    }

    suspend fun versions(projectId: String): List<DesktopModrinthVersion> {
        val url = "https://api.modrinth.com/v2/project/${encode(projectId)}/version"
        val body = downloader.text(url, headers)
        return json.decodeFromString(
            kotlinx.serialization.builtins.ListSerializer(ModrinthVersionResponse.serializer()),
            body,
        )
            .map { version ->
                val file = (version.files.firstOrNull { it.primary } ?: version.files.firstOrNull())
                    ?.takeIf { it.url.isNotBlank() }
                    ?.let { selected ->
                        DesktopModrinthFile(
                            filename = selected.filename.ifBlank { "download.bin" },
                            url = selected.url,
                            size = selected.size,
                            sha1 = selected.hashes["sha1"],
                        )
                    }
                DesktopModrinthVersion(
                    id = version.id,
                    projectId = version.projectId.ifBlank { projectId },
                    name = version.name.ifBlank { version.versionNumber },
                    versionNumber = version.versionNumber,
                    versionType = version.versionType.ifBlank { "release" },
                    gameVersions = version.gameVersions,
                    loaders = version.loaders,
                    datePublished = version.datePublished,
                    downloads = version.downloads,
                    file = file,
                )
            }
            .filter { it.id.isNotBlank() }
            .sortedByDescending { it.datePublished }
    }

    private fun encode(value: String): String = URLEncoder.encode(value, "UTF-8")
}
