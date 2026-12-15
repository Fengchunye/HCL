package top.haicube.hcl.data

import android.util.Log
import java.io.File
import java.io.IOException
import java.net.URLEncoder
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import net.millida.launcher.core.http.DownloadRoutes
import net.millida.launcher.core.http.DownloadSource
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import org.json.JSONArray
import org.json.JSONObject
import top.haicube.hcl.BuildConfig

class ApiException(
    val status: Int,
    val code: String,
    message: String,
) : Exception(message)

class HclApi {
    private val userAgent = "HCL/${BuildConfig.VERSION_NAME} (https://github.com/Fengchunye/HCL)"

    /**
     * Source for Minecraft's own files only. HclViewModel keeps it in sync with the saved
     * setting; Modrinth, server status and app updates never go through this source.
     */
    @Volatile
    var downloadSource: DownloadSource = DownloadSource.OFFICIAL

    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .callTimeout(45, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    private val downloadClient: OkHttpClient = client.newBuilder()
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .callTimeout(0, TimeUnit.MILLISECONDS)
        .build()

    /**
     * Used for app updates. A bounded connect/read timeout lets the caller fall back to the
     * update server when GitHub Releases is unreachable or stalls, without imposing a total
     * deadline on large but progressing downloads.
     */
    private val updateDownloadClient: OkHttpClient = client.newBuilder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .callTimeout(0, TimeUnit.MILLISECONDS)
        .build()

    fun buildUrl(baseUrl: String, path: String): String {
        if (path.startsWith("http://") || path.startsWith("https://")) return path
        return baseUrl.trimEnd('/') + "/" + path.trimStart('/')
    }

    fun resolveUrl(baseUrl: String, path: String?): String? {
        if (path.isNullOrBlank()) return null
        return buildUrl(baseUrl, path)
    }

    private fun parseError(response: Response): ApiException {
        val text = response.body?.string().orEmpty()
        val parsed = runCatching { JSONObject(text) }.getOrNull()
        val error = parsed?.optJSONObject("error")
        val message = error?.optString("message")?.takeIf { it.isNotBlank() }
            ?: "请求失败（HTTP ${response.code}）"
        val code = error?.optString("code")?.takeIf { it.isNotBlank() } ?: "HTTP_ERROR"
        return ApiException(response.code, code, message)
    }

    private suspend fun fetchText(url: String, accept: String = "application/json"): String =
        withContext(Dispatchers.IO) {
            val request = Request.Builder()
                .url(url)
                .header("Accept", accept)
                .header("User-Agent", userAgent)
                .build()
            try {
                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) throw parseError(response)
                    response.body?.string().orEmpty()
                }
            } catch (error: ApiException) {
                throw error
            } catch (error: IOException) {
                Log.w("HclApi", "GET $url failed: ${error.javaClass.simpleName}: ${error.message}")
                throw ApiException(
                    0,
                    "NETWORK",
                    if (error.message?.contains("timeout", ignoreCase = true) == true) {
                        "请求超时，请稍后再试"
                    } else {
                        "无法连接服务，请检查网络"
                    },
                )
            }
        }

    suspend fun getText(url: String, accept: String = "application/json"): String {
        return fetchText(url, accept)
    }

    suspend fun getAndroidRelease(baseUrl: String): AndroidRelease? {
        val url = buildUrl(baseUrl, "/api/app/android")
        return try {
            val text = fetchText(url)
            if (text.isBlank()) null else HclJson.parseAndroidRelease(JSONObject(text))
        } catch (error: ApiException) {
            if (error.status == 404) null else throw error
        } catch (error: Exception) {
            throw ApiException(0, "INVALID_RESPONSE", "服务返回了异常响应")
        }
    }

    suspend fun getStatus(baseUrl: String, force: Boolean = false): StatusSnapshot {
        val url = buildUrl(baseUrl, if (force) "/api/status?refresh=1" else "/api/status")
        return try {
            val text = fetchText(url)
            HclJson.parseStatus(JSONObject(text))
        } catch (error: ApiException) {
            throw error
        } catch (error: Exception) {
            throw ApiException(0, "INVALID_RESPONSE", "服务器状态解析失败")
        }
    }

    /**
     * Tries the selected source first and the official address if it fails; with OFFICIAL
     * both are the same URL and the request is made once.
     */
    private suspend fun <T> gameWithFallback(
        primary: String,
        official: String,
        block: suspend (String) -> T,
    ): T {
        if (primary == official) return block(official)
        return try {
            block(primary)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            try {
                block(official)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (fallbackError: Exception) {
                error.addSuppressed(fallbackError)
                throw error
            }
        }
    }

    suspend fun getMinecraftVersions(): List<MinecraftVersion> {
        val primary = DownloadRoutes.manifestUrl(downloadSource)
        val official = DownloadRoutes.OFFICIAL_MANIFEST_URL
        val text = gameWithFallback(primary, official) { fetchText(it) }
        return runCatching {
            HclJson.parseMinecraftVersions(JSONObject(text))
        }.getOrElse {
            throw ApiException(0, "INVALID_RESPONSE", "Minecraft 版本列表解析失败")
        }
    }

    /** Version description JSON: BMCLAPI's /version/<id>/json when mirroring, official URL otherwise. */
    suspend fun getGameVersionJson(versionId: String, officialUrl: String): String {
        val primary = DownloadRoutes.versionJsonUrl(officialUrl, versionId, downloadSource)
        return gameWithFallback(primary, officialUrl) { fetchText(it) }
    }

    /** Any Minecraft/loader text file (asset index, Fabric profile) through the selected source. */
    suspend fun getGameText(officialUrl: String): String {
        val primary = DownloadRoutes.route(officialUrl, downloadSource)
        return gameWithFallback(primary, officialUrl) { fetchText(it) }
    }

    /** A game file (library or asset) through the selected source, official URL on failure. */
    suspend fun downloadGameFile(
        officialUrl: String,
        destination: File,
        onProgress: (downloaded: Long, total: Long?) -> Unit,
    ) {
        val primary = DownloadRoutes.route(officialUrl, downloadSource)
        gameWithFallback(primary, officialUrl) { downloadFile(it, destination, onProgress) }
    }

    /** The client jar: BMCLAPI's /version/<id>/client when mirroring, official URL otherwise. */
    suspend fun downloadGameClient(
        versionId: String,
        officialUrl: String,
        destination: File,
        onProgress: (downloaded: Long, total: Long?) -> Unit,
    ) {
        val primary = DownloadRoutes.clientJarUrl(officialUrl, versionId, downloadSource)
        gameWithFallback(primary, officialUrl) { downloadFile(it, destination, onProgress) }
    }

    suspend fun searchModrinth(
        projectType: String,
        query: String,
        filters: ModrinthSearchFilters = ModrinthSearchFilters(),
    ): List<ModrinthProject> {
        val facetArray = JSONArray()
        facetArray.put(JSONArray().put("project_type:$projectType"))
        filters.gameVersion.trim().takeIf { it.isNotEmpty() }?.let {
            facetArray.put(JSONArray().put("versions:$it"))
        }
        filters.loader.trim().takeIf { loader ->
            loader.isNotEmpty() && loader in modrinthLoaders(projectType)
        }?.let {
            facetArray.put(JSONArray().put("categories:$it"))
        }
        filters.category.trim().takeIf { it.isNotEmpty() }?.let {
            facetArray.put(JSONArray().put("categories:$it"))
        }
        val facets = URLEncoder.encode(facetArray.toString(), "UTF-8")
        val encodedQuery = URLEncoder.encode(query.trim(), "UTF-8")
        val sort = filters.sort.takeIf { it in MODRINTH_SORTS } ?: "relevance"
        val text = fetchText(
            "https://api.modrinth.com/v2/search?limit=20&index=$sort&query=$encodedQuery&facets=$facets",
        )
        return runCatching {
            val hits = JSONObject(text).optJSONArray("hits") ?: return@runCatching emptyList()
            val result = ArrayList<ModrinthProject>(hits.length())
            for (index in 0 until hits.length()) {
                val hit = hits.optJSONObject(index) ?: continue
                val id = hit.optString("project_id")
                val title = hit.optString("title")
                if (id.isBlank() || title.isBlank()) continue
                val icon = if (hit.isNull("icon_url")) {
                    null
                } else {
                    hit.optString("icon_url").takeIf { it.isNotBlank() }
                }
                result.add(
                    ModrinthProject(
                        id = id,
                        slug = hit.optString("slug"),
                        title = title,
                        description = hit.optString("description"),
                        projectType = hit.optString("project_type").ifBlank { projectType },
                        author = hit.optString("author"),
                        downloads = hit.optLong("downloads"),
                        iconUrl = icon,
                    ),
                )
            }
            result
        }.getOrElse {
            throw ApiException(0, "INVALID_RESPONSE", "Modrinth 搜索结果解析失败")
        }
    }

    suspend fun getModrinthCategories(projectType: String): List<String> {
        modrinthCategoryCache[projectType]?.let { return it }
        val text = fetchText("https://api.modrinth.com/v2/tag/category")
        val categories = runCatching {
            val array = JSONArray(text)
            val names = LinkedHashSet<String>()
            for (index in 0 until array.length()) {
                val item = array.optJSONObject(index) ?: continue
                if (item.optString("project_type") != projectType) continue
                val name = item.optString("name")
                if (name.isNotBlank()) names.add(name)
            }
            names.toList()
        }.getOrElse {
            throw ApiException(0, "INVALID_RESPONSE", "Modrinth 分类列表解析失败")
        }
        modrinthCategoryCache[projectType] = categories
        return categories
    }

    private fun modrinthLoaders(projectType: String): Set<String> = when (projectType) {
        "mod", "modpack" -> setOf("fabric", "forge", "neoforge", "quilt")
        "shader" -> setOf("iris", "optifine")
        else -> emptySet()
    }

    private val modrinthCategoryCache =
        java.util.concurrent.ConcurrentHashMap<String, List<String>>()

    companion object {
        private val MODRINTH_SORTS = setOf("relevance", "downloads", "updated", "newest", "follows")
    }

    suspend fun latestModrinthFile(
        projectId: String,
        gameVersion: String? = null,
        loader: String? = null,
        projectType: String? = null,
    ): ModrinthFile? {
        val text = fetchText(
            "https://api.modrinth.com/v2/project/${URLEncoder.encode(projectId, "UTF-8")}/version",
        )
        return runCatching {
            val versions = JSONArray(text)
            for (index in 0 until versions.length()) {
                val version = versions.optJSONObject(index) ?: continue
                if (gameVersion != null && !jsonArrayContains(version.optJSONArray("game_versions"), gameVersion)) {
                    continue
                }
                if (projectType == "mod" && loader != null) {
                    if (!jsonArrayContains(version.optJSONArray("loaders"), loader, ignoreCase = true)) {
                        continue
                    }
                }
                val files = version.optJSONArray("files") ?: continue
                if (files.length() == 0) continue
                var chosen: JSONObject? = null
                for (fileIndex in 0 until files.length()) {
                    val file = files.optJSONObject(fileIndex) ?: continue
                    if (file.optBoolean("primary", false)) {
                        chosen = file
                        break
                    }
                }
                val file = chosen ?: files.optJSONObject(0) ?: continue
                val url = file.optString("url")
                val filename = file.optString("filename").ifBlank { "download.bin" }
                if (url.isBlank()) continue
                return@runCatching ModrinthFile(
                    filename = filename,
                    url = url,
                    size = file.optLong("size"),
                )
            }
            null
        }.getOrElse {
            throw ApiException(0, "INVALID_RESPONSE", "Modrinth 文件信息解析失败")
        }
    }

    suspend fun getModrinthVersions(projectId: String): List<ModrinthVersion> {
        val text = fetchText(
            "https://api.modrinth.com/v2/project/${URLEncoder.encode(projectId, "UTF-8")}/version",
        )
        return runCatching {
            val versions = JSONArray(text)
            val result = ArrayList<ModrinthVersion>(versions.length())
            for (index in 0 until versions.length()) {
                val version = versions.optJSONObject(index) ?: continue
                val id = version.optString("id")
                if (id.isBlank()) continue
                var chosen: JSONObject? = null
                val files = version.optJSONArray("files")
                if (files != null) {
                    for (fileIndex in 0 until files.length()) {
                        val file = files.optJSONObject(fileIndex) ?: continue
                        if (file.optBoolean("primary", false)) {
                            chosen = file
                            break
                        }
                        if (chosen == null) chosen = file
                    }
                }
                val file = chosen?.let { chosenFile ->
                    val url = chosenFile.optString("url")
                    if (url.isBlank()) {
                        null
                    } else {
                        ModrinthFile(
                            filename = chosenFile.optString("filename").ifBlank { "download.bin" },
                            url = url,
                            size = chosenFile.optLong("size"),
                        )
                    }
                }
                result.add(
                    ModrinthVersion(
                        id = id,
                        projectId = projectId,
                        name = version.optString("name").ifBlank { version.optString("version_number") },
                        versionNumber = version.optString("version_number"),
                        versionType = version.optString("version_type").ifBlank { "release" },
                        gameVersions = jsonStringList(version.optJSONArray("game_versions")),
                        loaders = jsonStringList(version.optJSONArray("loaders")),
                        datePublished = version.optString("date_published"),
                        downloads = version.optLong("downloads"),
                        file = file,
                    ),
                )
            }
            result.sortedByDescending { it.datePublished }
        }.getOrElse {
            throw ApiException(0, "INVALID_RESPONSE", "Modrinth 版本列表解析失败")
        }
    }

    private fun jsonStringList(array: JSONArray?): List<String> {
        if (array == null) return emptyList()
        val result = ArrayList<String>(array.length())
        for (index in 0 until array.length()) {
            val value = array.optString(index).trim()
            if (value.isNotEmpty()) result.add(value)
        }
        return result
    }

    private fun jsonArrayContains(
        array: JSONArray?,
        value: String,
        ignoreCase: Boolean = false,
    ): Boolean {
        if (array == null) return false
        for (index in 0 until array.length()) {
            val item = array.optString(index)
            if (if (ignoreCase) item.equals(value, ignoreCase = true) else item == value) {
                return true
            }
        }
        return false
    }

    suspend fun getLoaderVersions(loader: String, gameVersion: String): List<LoaderVersion> {
        return when (loader) {
            "Fabric" -> getFabricLoaderVersions(gameVersion)
            "Forge" -> getForgeLoaderVersions(gameVersion)
            "NeoForge" -> getNeoForgeLoaderVersions(gameVersion)
            else -> emptyList()
        }
    }

    private suspend fun getFabricLoaderVersions(gameVersion: String): List<LoaderVersion> {
        val official = "https://meta.fabricmc.net/v2/versions/loader/" +
            URLEncoder.encode(gameVersion, "UTF-8")
        val text = try {
            val primary = DownloadRoutes.route(official, downloadSource)
            gameWithFallback(primary, official) { fetchText(it) }
        } catch (error: ApiException) {
            if (error.status == 400 || error.status == 404) return emptyList()
            throw error
        }
        return runCatching {
            val array = JSONArray(text)
            val result = ArrayList<LoaderVersion>(array.length())
            for (index in 0 until array.length()) {
                val item = array.optJSONObject(index) ?: continue
                val loader = item.optJSONObject("loader") ?: continue
                val version = loader.optString("version")
                if (version.isBlank()) continue
                result.add(
                    LoaderVersion(
                        loader = "Fabric",
                        gameVersion = gameVersion,
                        version = version,
                        stable = loader.optBoolean("stable", true),
                    ),
                )
            }
            result.sortedByDescending { versionSortKey(it.version) }.take(20)
        }.getOrElse {
            throw ApiException(0, "INVALID_RESPONSE", "Fabric 加载器版本解析失败")
        }
    }

    private suspend fun getForgeLoaderVersions(gameVersion: String): List<LoaderVersion> {
        val prefix = "$gameVersion-"
        val official = "https://maven.minecraftforge.net/net/minecraftforge/forge/maven-metadata.xml"
        val primary = DownloadRoutes.route(official, downloadSource)
        return gameWithFallback(primary, official) { getMavenVersions(it) }
            .filter { it.startsWith(prefix) }
            .map { LoaderVersion("Forge", gameVersion, it.removePrefix(prefix), true) }
            .sortedByDescending { versionSortKey(it.version) }
            .take(20)
    }

    private suspend fun getNeoForgeLoaderVersions(gameVersion: String): List<LoaderVersion> {
        val prefix = neoforgePrefix(gameVersion)
        if (prefix.isEmpty()) return emptyList()
        val metadataUrls = listOf(
            "https://bmclapi2.bangbang93.com/maven/net/neoforged/neoforge/maven-metadata.xml",
            "https://maven.neoforged.net/releases/net/neoforged/neoforge/maven-metadata.xml",
        )
        var versions: List<String>? = null
        var lastError: Exception? = null
        for (url in metadataUrls) {
            try {
                versions = getMavenVersions(url)
                break
            } catch (error: Exception) {
                lastError = error
            }
        }
        val rawVersions = versions ?: throw lastError
            ?: ApiException(0, "NETWORK", "NeoForge 版本列表加载失败")
        return rawVersions
            .filter { it.startsWith("$prefix.") }
            .map { version ->
                LoaderVersion(
                    loader = "NeoForge",
                    gameVersion = gameVersion,
                    version = version,
                    stable = !Regex("(?i)(alpha|beta|snapshot|pre)").containsMatchIn(version),
                )
            }
            .sortedByDescending { versionSortKey(it.version) }
            .take(20)
    }

    private suspend fun getMavenVersions(url: String): List<String> {
        val text = fetchText(url, "application/xml")
        return Regex("<version>([^<]+)</version>")
            .findAll(text)
            .map { it.groupValues[1].trim() }
            .filter { it.isNotEmpty() }
            .toList()
    }

    private fun neoforgePrefix(gameVersion: String): String {
        val parts = gameVersion.split(".")
        if (parts.firstOrNull() == "1") {
            val rest = parts.drop(1).take(2)
            return when (rest.size) {
                0 -> ""
                1 -> "${rest[0]}.0"
                else -> rest.joinToString(".")
            }
        }
        return parts.take(2).joinToString(".")
    }

    private fun versionSortKey(value: String): String {
        return Regex("\\d+").findAll(value).joinToString(".") { match ->
            (match.value.toLongOrNull() ?: 0L).toString().padStart(10, '0')
        }
    }

    private suspend fun downloadWithClient(
        client: OkHttpClient,
        url: String,
        destination: File,
        onProgress: (downloaded: Long, total: Long?) -> Unit,
    ) = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url(url)
            .header("Accept", "application/octet-stream")
            .header("User-Agent", userAgent)
            .build()
        try {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) throw parseError(response)
                val body = response.body ?: throw ApiException(
                    0,
                    "DOWNLOAD_FAILED",
                    "下载响应为空",
                )
                val total = body.contentLength().takeIf { it > 0 }
                destination.parentFile?.mkdirs()
                var downloaded = 0L
                body.byteStream().use { input ->
                    destination.outputStream().use { output ->
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            val read = input.read(buffer)
                            if (read < 0) break
                            output.write(buffer, 0, read)
                            downloaded += read
                            onProgress(downloaded, total)
                        }
                    }
                }
            }
        } catch (error: ApiException) {
            throw error
        } catch (error: IOException) {
            throw ApiException(0, "NETWORK", "下载失败，请检查网络后重试")
        }
    }

    suspend fun downloadFile(
        url: String,
        destination: File,
        onProgress: (downloaded: Long, total: Long?) -> Unit,
    ) = downloadWithClient(downloadClient, url, destination, onProgress)

    suspend fun downloadApk(
        url: String,
        destination: File,
        onProgress: (downloaded: Long, total: Long?) -> Unit,
    ) = downloadWithClient(updateDownloadClient, url, destination, onProgress)
}
