package top.haicube.hcm.data

import android.content.Context
import java.io.File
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
)

/**
 * Downloads the vanilla game description, client jar and library jars for an
 * instance. Resource files (assets) and loader installation are handled in
 * later stages of the launcher work.
 */
class MinecraftCoreInstaller(
    private val context: Context,
    private val api: HcmApi,
) {
    suspend fun installCore(
        instance: GameInstance,
        onProgress: (CoreInstallProgress) -> Unit,
    ): CoreInstallResult = withContext(Dispatchers.IO) {
        val root = InstancePaths.ensure(context, instance)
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
        val clientSize = client.optLong("size", -1L)
        if (!isCompleteFile(clientFile, clientSize)) {
            onProgress(CoreInstallProgress("下载客户端"))
            api.downloadFile(clientUrl, clientFile) { _, _ -> }
        }

        val librariesDir = File(root, "libraries")
        val artifacts = LinkedHashMap<String, JSONObject>()
        val libraries = versionJson.optJSONArray("libraries") ?: JSONArray()
        for (index in 0 until libraries.length()) {
            val library = libraries.optJSONObject(index) ?: continue
            if (!rulesAllow(library)) continue
            val artifact = library.optJSONObject("downloads")?.optJSONObject("artifact") ?: continue
            val url = artifact.optString("url")
            val path = artifact.optString("path")
            if (url.isBlank() || path.isBlank()) continue
            artifacts[path] = artifact
        }

        val total = artifacts.size
        val processed = AtomicInteger(0)
        val downloaded = AtomicInteger(0)
        onProgress(CoreInstallProgress("下载依赖库", 0, total))
        coroutineScope {
            val semaphore = Semaphore(6)
            artifacts.entries.map { (path, artifact) ->
                async {
                    semaphore.withPermit {
                        val destination = safeResolve(librariesDir, path)
                        if (!isCompleteFile(destination, artifact.optLong("size", -1L))) {
                            destination.parentFile?.mkdirs()
                            api.downloadFile(artifact.optString("url"), destination) { _, _ -> }
                            downloaded.incrementAndGet()
                        }
                        onProgress(
                            CoreInstallProgress(
                                stage = "下载依赖库",
                                current = processed.incrementAndGet(),
                                total = total,
                            ),
                        )
                    }
                }
            }.awaitAll()
        }

        CoreInstallResult(
            versionId = versionId,
            libraryCount = total,
            downloadedLibraries = downloaded.get(),
        )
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

    private fun isCompleteFile(file: File, expectedSize: Long): Boolean {
        return file.isFile && (expectedSize <= 0L || file.length() == expectedSize)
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
}
