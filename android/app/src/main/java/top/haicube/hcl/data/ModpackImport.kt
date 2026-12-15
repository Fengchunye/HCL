package top.haicube.hcl.data

import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.UUID
import java.util.zip.ZipFile
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

data class ModpackFile(
    val path: String,
    val urls: List<String>,
    val sha1: String?,
    val sha512: String?,
    val size: Long,
)

data class ModpackInfo(
    val name: String,
    val versionId: String,
    val minecraftVersion: String,
    val loader: String,
    val loaderVersion: String,
    val files: List<ModpackFile>,
)

/**
 * Reads the Modrinth modpack format (`modrinth.index.json` inside a `.mrpack`
 * or a `.zip`). The importer handles the client side of the pack only.
 */
object ModpackReader {
    private const val INDEX = "modrinth.index.json"
    private val loaderDependencies = listOf(
        "fabric-loader" to "Fabric",
        "forge" to "Forge",
        "neoforge" to "NeoForge",
    )
    private val knownDependencies = setOf(
        "minecraft",
        "fabric-loader",
        "forge",
        "neoforge",
        "quilt-loader",
    )

    fun read(packageFile: File): ModpackInfo {
        ZipFile(packageFile).use { zip ->
            val indexEntry = zip.getEntry(INDEX) ?: run {
                if (zip.getEntry("manifest.json") != null) {
                    throw IOException("暂不支持 CurseForge 整合包，目前仅支持 Modrinth .mrpack")
                }
                throw IOException("不是受支持的整合包：缺少 $INDEX（目前支持 Modrinth .mrpack）")
            }
            val root = runCatching {
                JSONObject(
                    zip.getInputStream(indexEntry)
                        .bufferedReader(Charsets.UTF_8)
                        .use { it.readText().removePrefix("\uFEFF") },
                )
            }.getOrElse { throw IOException("整合包索引无法解析：${it.message ?: "JSON 格式错误"}") }

            if (root.optInt("formatVersion", 0) != 1) {
                throw IOException("不支持的整合包格式版本：${root.optInt("formatVersion", 0)}")
            }
            if (root.optString("game") != "minecraft") {
                throw IOException("该整合包不是 Minecraft 整合包")
            }

            val dependencies = root.optJSONObject("dependencies")
                ?: throw IOException("整合包缺少 dependencies")
            if (dependencies.optString("quilt-loader").isNotBlank()) {
                throw IOException("暂不支持 Quilt 整合包")
            }
            val unknown = dependencies.keys().asSequence()
                .filter { it !in knownDependencies && dependencies.optString(it).isNotBlank() }
                .toList()
            if (unknown.isNotEmpty()) {
                throw IOException("整合包包含暂不支持的依赖：${unknown.joinToString("、")}")
            }
            val minecraftVersion = dependencies.optString("minecraft").trim()
            if (minecraftVersion.isEmpty()) {
                throw IOException("整合包没有声明 Minecraft 版本")
            }
            val loaders = loaderDependencies.filter { dependencies.optString(it.first).isNotBlank() }
            if (loaders.isEmpty()) {
                throw IOException("整合包没有声明受支持的加载器（Fabric、Forge 或 NeoForge）")
            }
            if (loaders.size > 1) {
                throw IOException("整合包同时声明了多个加载器")
            }
            val loader = loaders.single().second
            var loaderVersion = dependencies.optString(loaders.single().first).trim()
            if (loader == "Forge" || loader == "NeoForge") {
                loaderVersion = loaderVersion.removePrefix("$minecraftVersion-")
            }
            if (loaderVersion.isBlank()) {
                throw IOException("整合包没有声明 $loader 版本")
            }

            val files = LinkedHashMap<String, ModpackFile>()
            val array = root.optJSONArray("files")
            if (array != null) {
                for (index in 0 until array.length()) {
                    val item = array.optJSONObject(index) ?: continue
                    val env = item.optJSONObject("env")
                    if (env?.optString("client")?.equals("unsupported", ignoreCase = true) == true) {
                        continue
                    }
                    val rawPath = item.optString("path").trim()
                    if (rawPath.isEmpty()) {
                        throw IOException("整合包的文件列表包含空路径")
                    }
                    val path = normalizePath(rawPath)
                        ?: throw IOException("整合包包含不安全的文件路径：$rawPath")
                    val downloads = item.optJSONArray("downloads")
                    val urls = buildList {
                        if (downloads != null) {
                            for (urlIndex in 0 until downloads.length()) {
                                val url = downloads.optString(urlIndex).trim()
                                if (url.startsWith("https://") || url.startsWith("http://")) add(url)
                            }
                        }
                    }
                    if (urls.isEmpty()) {
                        throw IOException("整合包文件 $path 缺少下载地址")
                    }
                    val hashes = item.optJSONObject("hashes")
                    val sha1 = hashes?.optString("sha1")?.takeIf { it.isNotBlank() }?.lowercase()
                    val sha512 = hashes?.optString("sha512")?.takeIf { it.isNotBlank() }?.lowercase()
                    files[path] = ModpackFile(
                        path = path,
                        urls = urls,
                        sha1 = sha1,
                        sha512 = sha512,
                        size = item.optLong("fileSize", -1L),
                    )
                }
            }

            return ModpackInfo(
                name = cleanName(root.optString("name")),
                versionId = root.optString("versionId"),
                minecraftVersion = minecraftVersion,
                loader = loader,
                loaderVersion = loaderVersion,
                files = files.values.toList(),
            )
        }
    }

    private fun cleanName(raw: String): String {
        val cleaned = raw.replace(Regex("[\\u0000-\\u001f<>:\"/\\\\|?*]"), "").trim().take(80)
        return cleaned.ifBlank { "整合包" }
    }

    internal fun normalizePath(raw: String): String? {
        val path = raw.replace('\\', '/')
        if (path.isBlank() || path.startsWith("/")) return null
        val parts = path.split('/')
        if (parts.any { it.isEmpty() || it == "." || it == ".." }) return null
        return path
    }

    internal fun safeChild(root: File, relativePath: String): File? {
        val normalized = normalizePath(relativePath) ?: return null
        val rootPath = root.canonicalFile
        val target = File(rootPath, normalized).canonicalFile
        if (!target.path.startsWith(rootPath.path + File.separator)) return null
        return target
    }
}

/**
 * Downloads the files of a Modrinth modpack and writes its overrides. The
 * caller creates the instance directory and owns rollback on failure.
 */
class ModpackInstaller(
    private val api: HclApi,
    private val packageFile: File,
) {
    suspend fun install(
        pack: ModpackInfo,
        root: File,
        onProgress: (stage: String, current: Int, total: Int) -> Unit,
    ) = withContext(Dispatchers.IO) {
        root.mkdirs()
        val total = pack.files.size
        onProgress("下载整合包文件", 0, total)
        pack.files.forEachIndexed { index, file ->
            val target = ModpackReader.safeChild(root, file.path)
                ?: throw IOException("整合包包含不安全的文件路径：${file.path}")
            if (!isComplete(target, file)) {
                downloadFile(file, target)
            }
            onProgress("下载整合包文件", index + 1, total)
        }

        val overridePaths = overridePaths()
        onProgress("应用覆盖文件", 0, overridePaths.size)
        ZipFile(packageFile).use { zip ->
            overridePaths.forEachIndexed { index, (entryName, relativePath) ->
                val target = ModpackReader.safeChild(root, relativePath)
                    ?: throw IOException("整合包覆盖文件路径不安全：$relativePath")
                val entry = zip.getEntry(entryName)
                    ?: throw IOException("无法读取覆盖文件：$relativePath")
                target.parentFile?.mkdirs()
                zip.getInputStream(entry).use { input ->
                    target.outputStream().use { output -> input.copyTo(output) }
                }
                onProgress("应用覆盖文件", index + 1, overridePaths.size)
            }
        }
    }

    private fun overridePaths(): List<Pair<String, String>> {
        val result = ArrayList<Pair<String, String>>()
        ZipFile(packageFile).use { zip ->
            for (prefix in listOf("overrides/", "client-overrides/")) {
                val entries = zip.entries()
                while (entries.hasMoreElements()) {
                    val entry = entries.nextElement()
                    if (!entry.name.startsWith(prefix) || entry.isDirectory) continue
                    val relative = entry.name.removePrefix(prefix)
                    val normalized = ModpackReader.normalizePath(relative) ?: continue
                    result.add(entry.name to normalized)
                }
            }
        }
        return result
    }

    private suspend fun downloadFile(file: ModpackFile, target: File) {
        var lastFailure: Exception? = null
        for (url in file.urls) {
            val temp = File(target.parentFile, "${target.name}.${UUID.randomUUID()}.part")
            temp.parentFile?.mkdirs()
            try {
                api.downloadFile(url, temp) { _, _ -> }
                verify(temp, file)
                if (target.exists()) target.delete()
                if (!temp.renameTo(target)) {
                    temp.copyTo(target, overwrite = true)
                    temp.delete()
                }
                return
            } catch (error: CancellationException) {
                temp.delete()
                throw error
            } catch (error: Exception) {
                temp.delete()
                lastFailure = error
            }
        }
        throw IOException(
            "无法下载整合包文件 ${file.path}：${lastFailure?.message ?: "没有可用的下载地址"}",
        )
    }

    private fun isComplete(file: File, spec: ModpackFile): Boolean {
        if (!file.isFile) return false
        if (spec.size > 0 && file.length() != spec.size) return false
        return runCatching { verify(file, spec) }.isSuccess
    }

    private fun verify(file: File, spec: ModpackFile) {
        if (spec.size > 0 && file.length() != spec.size) {
            throw IOException("${spec.path} 大小不匹配")
        }
        val expected = spec.sha1 ?: spec.sha512 ?: return
        val algorithm = if (spec.sha1 != null) "SHA-1" else "SHA-512"
        val actual = digest(file, algorithm)
        if (!actual.equals(expected, ignoreCase = true)) {
            throw IOException("${spec.path} 校验失败")
        }
    }

    private fun digest(file: File, algorithm: String): String {
        val digest = MessageDigest.getInstance(algorithm)
        file.inputStream().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it.toInt() and 0xFF) }
    }
}
