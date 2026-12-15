package top.haicube.hcm.data

import android.content.Context
import java.io.File
import java.net.URLEncoder
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

data class CoreInstallProgress(
    val stage: String,
    val current: Int = 0,
    val total: Int = 0,
)

data class CoreInstallResult(
    val versionId: String,
    val libraryCount: Int,
    val downloadedLibraries: Int,
    val loaderProfileId: String? = null,
)

/**
 * Downloads a Minecraft game core for an instance. Vanilla installs get the
 * version JSON, client jar and library jars. Fabric installs get the same
 * vanilla base plus the Fabric loader profile and its libraries. Assets and
 * loader installer processors (Forge/NeoForge) are later stages.
 */
class MinecraftCoreInstaller(
    private val context: Context,
    private val api: HcmApi,
) {
    suspend fun install(
        instance: GameInstance,
        onProgress: (CoreInstallProgress) -> Unit,
    ): CoreInstallResult = withContext(Dispatchers.IO) {
        val root = InstancePaths.ensure(context, instance)
        when (instance.loader) {
            "Vanilla" -> installVanilla(instance, root, onProgress)
            "Fabric" -> {
                val base = installVanilla(instance, root, onProgress)
                val profileId = installFabric(instance, root, onProgress)
                base.copy(loaderProfileId = profileId)
            }
            else -> throw IllegalStateException("${instance.loader} 加载器文件安装暂未接入")
        }
    }

    private suspend fun installVanilla(
        instance: GameInstance,
        root: File,
        onProgress: (CoreInstallProgress) -> Unit,
    ): CoreInstallResult {
        onProgress(CoreInstallProgress("获取版本清单"))
        val manifestVersion = api.getMinecraftVersions()
            .firstOrNull { it.id == instance.minecraftVersion }
            ?: throw IllegalStateException("找不到 Minecraft 版本 ${instance.minecraftVersion}")

        onProgress(CoreInstallProgress("获取版本描述"))
        val versionText = api.getText(manifestVersion.url)
        val versionJson = JSONObject(versionText)
        val versionId = versionJson.optString("id").ifBlank { instance.minecraftVersion }
        val versionDirectory = File(root, "versions/$versionId").also { it.mkdirs() }
        File(versionDirectory, "$versionId.json").writeText(versionText, Charsets.UTF_8)

        val client = versionJson.optJSONObject("downloads")?.optJSONObject("client")
            ?: throw IllegalStateException("该版本缺少客户端文件信息")
        val clientUrl = client.optString("url")
        if (clientUrl.isBlank()) throw IllegalStateException("该版本的客户端下载地址为空")
        val clientFile = File(versionDirectory, "$versionId.jar")
        if (!isCompleteFile(clientFile, client.optLong("size", -1L))) {
            onProgress(CoreInstallProgress("下载客户端"))
            api.downloadFile(clientUrl, clientFile) { _, _ -> }
        }

        val artifacts = LinkedHashMap<String, LibraryArtifact>()
        val libraries = versionJson.optJSONArray("libraries") ?: JSONArray()
        for (index in 0 until libraries.length()) {
            val library = libraries.optJSONObject(index) ?: continue
            if (!rulesAllow(library)) continue
            val artifact = library.optJSONObject("downloads")?.optJSONObject("artifact") ?: continue
            val url = artifact.optString("url")
            val path = artifact.optString("path")
            if (url.isBlank() || path.isBlank()) continue
            artifacts[path] = LibraryArtifact(url, artifact.optLong("size", -1L))
        }

        val result = downloadLibraries(root, artifacts, "下载依赖库", onProgress)
        return CoreInstallResult(
            versionId = versionId,
            libraryCount = result.total,
            downloadedLibraries = result.downloaded,
        )
    }

    private suspend fun installFabric(
        instance: GameInstance,
        root: File,
        onProgress: (CoreInstallProgress) -> Unit,
    ): String {
        if (instance.loaderVersion.isBlank()) {
            throw IllegalStateException("Fabric 实例缺少加载器版本")
        }
        onProgress(CoreInstallProgress("获取 Fabric 配置"))
        val gameVersion = URLEncoder.encode(instance.minecraftVersion, "UTF-8")
        val loaderVersion = URLEncoder.encode(instance.loaderVersion, "UTF-8")
        val profileText = api.getText(
            "https://meta.fabricmc.net/v2/versions/loader/$gameVersion/$loaderVersion/profile/json",
        )
        val profile = JSONObject(profileText)
        val profileId = profile.optString("id").ifBlank {
            "fabric-loader-${instance.loaderVersion}-${instance.minecraftVersion}"
        }
        val profileDirectory = File(root, "versions/$profileId").also { it.mkdirs() }
        File(profileDirectory, "$profileId.json").writeText(profileText, Charsets.UTF_8)

        val artifacts = LinkedHashMap<String, LibraryArtifact>()
        val libraries = profile.optJSONArray("libraries") ?: JSONArray()
        for (index in 0 until libraries.length()) {
            val library = libraries.optJSONObject(index) ?: continue
            if (!rulesAllow(library)) continue
            val artifact = library.optJSONObject("downloads")?.optJSONObject("artifact")
            if (artifact != null) {
                val path = artifact.optString("path")
                val url = artifact.optString("url")
                if (path.isNotBlank() && url.isNotBlank()) {
                    artifacts[path] = LibraryArtifact(url, artifact.optLong("size", -1L))
                }
                continue
            }
            val maven = parseMavenCoordinates(library.optString("name")) ?: continue
            val baseUrl = library.optString("url").ifBlank { "https://maven.fabricmc.net/" }
            val path = maven.relativePath()
            val url = baseUrl.trimEnd('/') + "/" + path
            artifacts[path] = LibraryArtifact(url, library.optLong("size", -1L))
        }
        downloadLibraries(root, artifacts, "下载 Fabric 依赖库", onProgress)
        return profileId
    }

    private suspend fun downloadLibraries(
        root: File,
        artifacts: Map<String, LibraryArtifact>,
        stage: String,
        onProgress: (CoreInstallProgress) -> Unit,
    ): LibraryDownloadResult {
        val total = artifacts.size
        val processed = AtomicInteger(0)
        val downloaded = AtomicInteger(0)
        onProgress(CoreInstallProgress(stage, 0, total))
        if (total == 0) return LibraryDownloadResult(total = 0, downloaded = 0)

        val librariesDirectory = File(root, "libraries")
        coroutineScope {
            val semaphore = Semaphore(6)
            artifacts.entries.map { (path, artifact) ->
                async {
                    semaphore.withPermit {
                        val destination = safeResolve(librariesDirectory, path)
                        if (!isCompleteFile(destination, artifact.size)) {
                            destination.parentFile?.mkdirs()
                            api.downloadFile(artifact.url, destination) { _, _ -> }
                            downloaded.incrementAndGet()
                        }
                        onProgress(
                            CoreInstallProgress(
                                stage = stage,
                                current = processed.incrementAndGet(),
                                total = total,
                            ),
                        )
                    }
                }
            }.awaitAll()
        }
        return LibraryDownloadResult(total = total, downloaded = downloaded.get())
    }

    private fun rulesAllow(library: JSONObject): Boolean {
        val rules = library.optJSONArray("rules") ?: return true
        var allowed = false
        for (index in 0 until rules.length()) {
            val rule = rules.optJSONObject(index) ?: continue
            if (ruleMatches(rule)) {
                allowed = rule.optString("action") == "allow"
            }
        }
        return allowed
    }

    private fun ruleMatches(rule: JSONObject): Boolean {
        val os = rule.optJSONObject("os")
        if (os != null) {
            val name = os.optString("name")
            if (name.isNotEmpty() && name != "linux") return false
            val arch = os.optString("arch")
            if (arch.isNotEmpty() && arch != "aarch64") return false
        }
        val features = rule.optJSONObject("features")
        if (features != null) {
            val keys = features.keys()
            while (keys.hasNext()) {
                val expected = features.optBoolean(keys.next(), false)
                // The launcher does not expose optional features such as demo
                // mode or custom resolution yet, so only "false" matches.
                if (expected) return false
            }
        }
        return true
    }

    private fun parseMavenCoordinates(raw: String): MavenCoordinates? {
        if (raw.isBlank()) return null
        val extensionSplit = raw.split('@', limit = 2)
        val extension = extensionSplit.getOrNull(1)?.takeIf { it.isNotBlank() } ?: "jar"
        val parts = extensionSplit[0].split(':')
        if (parts.size < 3) return null
        val group = parts[0].takeIf { it.isNotBlank() } ?: return null
        val artifact = parts[1].takeIf { it.isNotBlank() } ?: return null
        val version = parts[2].takeIf { it.isNotBlank() } ?: return null
        return MavenCoordinates(
            group = group,
            artifact = artifact,
            version = version,
            classifier = parts.getOrNull(3)?.takeIf { it.isNotBlank() },
            extension = extension,
        )
    }

    private fun isCompleteFile(file: File, expectedSize: Long): Boolean {
        if (!file.isFile) return false
        return if (expectedSize > 0L) {
            file.length() == expectedSize
        } else {
            file.length() > 0L
        }
    }

    private fun safeResolve(baseDirectory: File, relativePath: String): File {
        val base = baseDirectory.canonicalFile
        val target = File(base, relativePath).canonicalFile
        val basePath = base.path + File.separator
        if (!target.path.startsWith(basePath)) {
            throw IllegalStateException("文件路径越界：$relativePath")
        }
        return target
    }

    private data class LibraryArtifact(val url: String, val size: Long)

    private data class LibraryDownloadResult(val total: Int, val downloaded: Int)

    private data class MavenCoordinates(
        val group: String,
        val artifact: String,
        val version: String,
        val classifier: String?,
        val extension: String,
    ) {
        fun relativePath(): String {
            val groupPath = group.replace('.', '/')
            val fileName = buildString {
                append(artifact)
                append('-')
                append(version)
                if (!classifier.isNullOrBlank()) {
                    append('-')
                    append(classifier)
                }
                append('.')
                append(extension)
            }
            return "$groupPath/$artifact/$version/$fileName"
        }
    }
}
