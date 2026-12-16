package top.haicube.hcl.desktop.data

import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.UUID
import java.util.zip.ZipFile
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import net.millida.launcher.core.http.Downloader
import net.millida.launcher.core.http.RemoteFile

data class DesktopModpackFile(
    val path: String,
    val urls: List<String>,
    val sha1: String?,
    val sha512: String?,
    val size: Long,
)

data class DesktopModpackInfo(
    val name: String,
    val versionId: String,
    val minecraftVersion: String,
    val loader: String,
    val loaderVersion: String,
    val files: List<DesktopModpackFile>,
)

@Serializable
private data class PackIndex(
    val formatVersion: Int = 0,
    val game: String = "",
    val name: String = "",
    val versionId: String = "",
    val dependencies: Map<String, String> = emptyMap(),
    val files: List<PackFileEntry> = emptyList(),
)

@Serializable
private data class PackFileEntry(
    val path: String = "",
    val downloads: List<String> = emptyList(),
    val fileSize: Long = -1,
    val hashes: Map<String, String> = emptyMap(),
    val env: Map<String, String> = emptyMap(),
)

/** Reads the client side of a Modrinth `.mrpack` without Android's JSON library. */
object DesktopModpackReader {
    private const val INDEX = "modrinth.index.json"
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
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

    fun read(packageFile: File): DesktopModpackInfo {
        ZipFile(packageFile).use { zip ->
            val indexEntry = zip.getEntry(INDEX) ?: run {
                if (zip.getEntry("manifest.json") != null) {
                    throw IOException("暂不支持 CurseForge 整合包，目前仅支持 Modrinth .mrpack")
                }
                throw IOException("不是受支持的整合包：缺少 $INDEX（目前支持 Modrinth .mrpack）")
            }
            val text = zip.getInputStream(indexEntry)
                .bufferedReader(Charsets.UTF_8)
                .use { it.readText() }
                .removePrefix("\uFEFF")
            val root = runCatching { json.decodeFromString(PackIndex.serializer(), text) }
                .getOrElse { throw IOException("整合包索引无法解析：${it.message ?: "JSON 格式错误"}") }

            if (root.formatVersion != 1) {
                throw IOException("不支持的整合包格式版本：${root.formatVersion}")
            }
            if (root.game != "minecraft") throw IOException("该整合包不是 Minecraft 整合包")
            if (root.dependencies["quilt-loader"].orEmpty().isNotBlank()) {
                throw IOException("暂不支持 Quilt 整合包")
            }
            val unknown = root.dependencies.keys.filter {
                it !in knownDependencies && root.dependencies[it].orEmpty().isNotBlank()
            }
            if (unknown.isNotEmpty()) {
                throw IOException("整合包包含暂不支持的依赖：${unknown.joinToString("、")}")
            }
            val minecraftVersion = root.dependencies["minecraft"].orEmpty().trim()
            if (minecraftVersion.isEmpty()) throw IOException("整合包没有声明 Minecraft 版本")

            val loaders = loaderDependencies.filter {
                root.dependencies[it.first].orEmpty().isNotBlank()
            }
            if (loaders.isEmpty()) {
                throw IOException("整合包没有声明受支持的加载器（Fabric、Forge 或 NeoForge）")
            }
            if (loaders.size > 1) throw IOException("整合包同时声明了多个加载器")
            val loader = loaders.single().second
            var loaderVersion = root.dependencies[loaders.single().first].orEmpty().trim()
            if (loader == "Forge" || loader == "NeoForge") {
                loaderVersion = loaderVersion.removePrefix("$minecraftVersion-")
            }
            if (loaderVersion.isBlank()) throw IOException("整合包没有声明 $loader 版本")

            val files = LinkedHashMap<String, DesktopModpackFile>()
            root.files.forEach { item ->
                if (item.env["client"].equals("unsupported", ignoreCase = true)) return@forEach
                val rawPath = item.path.trim()
                if (rawPath.isEmpty()) throw IOException("整合包的文件列表包含空路径")
                val path = normalizePath(rawPath)
                    ?: throw IOException("整合包包含不安全的文件路径：$rawPath")
                val urls = item.downloads
                    .map { it.trim() }
                    .filter { it.startsWith("https://") || it.startsWith("http://") }
                if (urls.isEmpty()) throw IOException("整合包文件 $path 缺少下载地址")
                files[path] = DesktopModpackFile(
                    path = path,
                    urls = urls,
                    sha1 = item.hashes["sha1"]?.takeIf { it.isNotBlank() }?.lowercase(),
                    sha512 = item.hashes["sha512"]?.takeIf { it.isNotBlank() }?.lowercase(),
                    size = item.fileSize,
                )
            }
            return DesktopModpackInfo(
                name = cleanName(root.name),
                versionId = root.versionId,
                minecraftVersion = minecraftVersion,
                loader = loader,
                loaderVersion = loaderVersion,
                files = files.values.toList(),
            )
        }
    }

    fun overridePaths(packageFile: File): List<Pair<String, String>> {
        val result = ArrayList<Pair<String, String>>()
        ZipFile(packageFile).use { zip ->
            for (prefix in listOf("overrides/", "client-overrides/")) {
                val entries = zip.entries()
                while (entries.hasMoreElements()) {
                    val entry = entries.nextElement()
                    if (!entry.name.startsWith(prefix) || entry.isDirectory) continue
                    val relative = entry.name.removePrefix(prefix)
                    val normalized = normalizePath(relative) ?: continue
                    result.add(entry.name to normalized)
                }
            }
        }
        return result
    }

    fun safeChild(root: File, relativePath: String): File? {
        val normalized = normalizePath(relativePath) ?: return null
        val rootPath = root.canonicalFile
        val target = File(rootPath, normalized).canonicalFile
        if (!target.path.startsWith(rootPath.path + File.separator)) return null
        return target
    }

    private fun normalizePath(raw: String): String? {
        val path = raw.replace('\\', '/')
        if (path.isBlank() || path.startsWith("/")) return null
        val parts = path.split('/')
        if (parts.any { it.isEmpty() || it == "." || it == ".." }) return null
        return path
    }

    private fun cleanName(raw: String): String {
        val cleaned = raw.replace(Regex("[\\u0000-\\u001f<>:\"/\\\\|?*]"), "").trim().take(80)
        return cleaned.ifBlank { "整合包" }
    }
}

/** Downloads the files and writes the overrides of a parsed Modrinth modpack. */
class DesktopModpackInstaller(
    private val downloader: Downloader = Downloader(),
) {
    suspend fun install(
        packageFile: File,
        pack: DesktopModpackInfo,
        root: File,
        onProgress: (stage: String, current: Int, total: Int) -> Unit,
    ) {
        root.mkdirs()
        val total = pack.files.size
        onProgress("下载整合包文件", 0, total)
        pack.files.forEachIndexed { index, file ->
            val target = DesktopModpackReader.safeChild(root, file.path)
                ?: throw IOException("整合包包含不安全的文件路径：${file.path}")
            if (!isComplete(target, file)) downloadFile(file, target)
            onProgress("下载整合包文件", index + 1, total)
        }

        val overrides = DesktopModpackReader.overridePaths(packageFile)
        onProgress("应用覆盖文件", 0, overrides.size)
        ZipFile(packageFile).use { zip ->
            overrides.forEachIndexed { index, (entryName, relativePath) ->
                val target = DesktopModpackReader.safeChild(root, relativePath)
                    ?: throw IOException("整合包覆盖文件路径不安全：$relativePath")
                val entry = zip.getEntry(entryName)
                    ?: throw IOException("无法读取覆盖文件：$relativePath")
                target.parentFile?.mkdirs()
                zip.getInputStream(entry).use { input ->
                    target.outputStream().use { output -> input.copyTo(output) }
                }
                onProgress("应用覆盖文件", index + 1, overrides.size)
            }
        }
    }

    private suspend fun downloadFile(file: DesktopModpackFile, target: File) {
        var lastFailure: Exception? = null
        for (url in file.urls) {
            val temp = File(target.parentFile, "${target.name}.${UUID.randomUUID()}.part")
            temp.parentFile?.mkdirs()
            try {
                downloader.fetch(RemoteFile(url = url, target = temp, sha1 = file.sha1, size = file.size))
                verify(temp, file)
                if (target.exists()) target.delete()
                if (!temp.renameTo(target)) {
                    temp.copyTo(target, overwrite = true)
                    temp.delete()
                }
                return
            } catch (cancelled: CancellationException) {
                temp.delete()
                throw cancelled
            } catch (error: Exception) {
                temp.delete()
                lastFailure = error
            }
        }
        throw IOException("无法下载整合包文件 ${file.path}：${lastFailure?.message ?: "没有可用的下载地址"}")
    }

    private fun isComplete(file: File, spec: DesktopModpackFile): Boolean {
        if (!file.isFile) return false
        if (spec.size > 0 && file.length() != spec.size) return false
        return runCatching { verify(file, spec) }.isSuccess
    }

    private fun verify(file: File, spec: DesktopModpackFile) {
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
