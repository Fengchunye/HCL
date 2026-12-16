package top.haicube.hcl.desktop.game

import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.zip.ZipFile
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import net.millida.launcher.core.http.Downloader
import net.millida.launcher.core.runtime.JavaRequirement
import okhttp3.Request
import okhttp3.Protocol
import top.haicube.hcl.desktop.data.DesktopStore

data class JavaRuntime(
    val home: File,
    val executable: File,
    val major: Int,
    val manual: Boolean = false,
) {
    /** GUI processes use javaw so no console window flashes behind the game. */
    val launchExecutable: File
        get() = File(executable.parentFile, "javaw.exe").takeIf { it.isFile } ?: executable
}

/**
 * Finds an installed Java and, when the game asks for a major no installed JVM
 * provides, downloads the matching Eclipse Temurin JRE and verifies the
 * published SHA-256 before unpacking it.
 */
class JavaRuntimeManager(private val store: DesktopStore) {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    fun available(manualPath: String): List<JavaRuntime> {
        val seen = HashSet<String>()
        val result = ArrayList<JavaRuntime>()
        candidateHomes(manualPath).forEach { home ->
            val runtime = runtimeAt(home) ?: return@forEach
            val key = runCatching { runtime.executable.canonicalPath }.getOrElse { runtime.executable.absolutePath }
            if (seen.add(key)) {
                result += runtime.copy(manual = manualPathMatches(manualPath, runtime.executable))
            }
        }
        return result.sortedBy { it.major }
    }

    suspend fun ensure(
        requirement: JavaRequirement,
        manualPath: String,
        onStatus: (String) -> Unit,
    ): JavaRuntime {
        val installed = available(manualPath)
        installed.firstOrNull { it.manual && requirement.accepts(it.major) }?.let { return it }
        installed.firstOrNull { it.major == requirement.minimum }?.let { return it }
        val accepted = installed.filter { requirement.accepts(it.major) }.minByOrNull { it.major }
        onStatus("没有找到 Java ${requirement.minimum}，准备下载运行时…")
        return try {
            download(requirement.minimum) { stage, fraction ->
                val percent = fraction?.let { " ${(it * 100).toInt()}%" }.orEmpty()
                onStatus("$stage$percent")
            }
        } catch (error: Exception) {
            if (accepted != null) {
                onStatus("Java ${requirement.minimum} 下载失败，使用已安装的 Java ${accepted.major}")
                accepted
            } else {
                throw error
            }
        }
    }

    private fun candidateHomes(manualPath: String): List<File> {
        val paths = LinkedHashSet<File>()
        if (manualPath.isNotBlank()) {
            val manual = File(manualPath.trim())
            if (manual.isFile && manual.name.equals("java.exe", ignoreCase = true)) {
                manual.parentFile?.parentFile?.let { paths += it }
            } else if (manual.isDirectory) {
                paths += manual
                paths += File(manual, "bin")
            }
        }
        envValue("JAVA_HOME").trim().takeIf { it.isNotEmpty() }?.let { paths += File(it) }
        val javaHome = System.getProperty("java.home")?.trim().orEmpty()
        if (javaHome.isNotEmpty()) paths += File(javaHome)
        envValue("PATH").split(File.pathSeparatorChar).forEach { entry ->
            if (entry.isNotBlank()) {
                paths += File(entry)
            }
        }
        val localAppData = envValue("LOCALAPPDATA")
        val programFiles = envValue("ProgramFiles")
        val programFilesX86 = envValue("ProgramFiles(x86)")
        val userProfile = envValue("USERPROFILE")
        val parents = listOfNotNull(
            programFiles.takeIf { it.isNotEmpty() }?.let { File(it, "Java") },
            programFiles.takeIf { it.isNotEmpty() }?.let { File(it, "Eclipse Adoptium") },
            programFiles.takeIf { it.isNotEmpty() }?.let { File(it, "AdoptOpenJDK") },
            programFiles.takeIf { it.isNotEmpty() }?.let { File(it, "Microsoft") },
            programFiles.takeIf { it.isNotEmpty() }?.let { File(it, "Zulu") },
            programFiles.takeIf { it.isNotEmpty() }?.let { File(it, "BellSoft") },
            programFiles.takeIf { it.isNotEmpty() }?.let { File(it, "Amazon Corretto") },
            programFilesX86.takeIf { it.isNotEmpty() }?.let { File(it, "Java") },
            localAppData.takeIf { it.isNotEmpty() }?.let { File(it, "Programs") },
            userProfile.takeIf { it.isNotEmpty() }?.let { File(it, ".jdks") },
        )
        parents.forEach { parent ->
            parent.listFiles()?.filter { it.isDirectory }?.forEach { child ->
                paths += child
                if (child.name.startsWith("jdk", ignoreCase = true) || child.name.startsWith("jre", ignoreCase = true)) {
                    paths += child
                }
            }
        }
        store.javaDir.walkTopDown().maxDepth(5)
            .filter { it.isDirectory && it.name.equals("bin", ignoreCase = true) }
            .forEach { bin -> paths += bin.parentFile ?: return@forEach }
        return paths.toList()
    }

    private fun manualPathMatches(manualPath: String, executable: File): Boolean {
        if (manualPath.isBlank()) return false
        val wanted = File(manualPath.trim())
        val wantedFile = if (wanted.isDirectory) {
            if (wanted.name.equals("bin", ignoreCase = true)) File(wanted, "java.exe") else File(wanted, "bin/java.exe")
        } else {
            wanted
        }
        return runCatching {
            wantedFile.canonicalPath == executable.canonicalPath
        }.getOrDefault(false)
    }

    private fun runtimeAt(home: File): JavaRuntime? {
        val realHome = if (home.name.equals("bin", ignoreCase = true) && File(home, "java.exe").isFile) {
            home.parentFile
        } else {
            home
        }
        val exe = File(realHome, "bin/java.exe")
        if (!exe.isFile) return null
        val major = majorOf(realHome, exe) ?: return null
        return JavaRuntime(realHome, exe, major)
    }

    private fun majorOf(home: File, exe: File): Int? {
        val release = File(home, "release")
        if (release.isFile) {
            val match = Regex("JAVA_VERSION=\"?([^\"\\r\\n]+)\"?").find(release.readText())
            if (match != null) parseMajor(match.groupValues[1])?.let { return it }
        }
        return try {
            val process = ProcessBuilder(exe.absolutePath, "-version")
                .redirectErrorStream(true)
                .start()
            val output = process.inputStream.bufferedReader().use { it.readText() }
            process.waitFor()
            val line = output.lineSequence().firstOrNull { it.contains("version") } ?: output.lineSequence().firstOrNull()
            val version = line?.substringAfter('"', "")?.substringBefore('"', "")
            version?.takeIf { it.isNotBlank() }?.let(::parseMajor)
        } catch (_: Exception) {
            null
        }
    }

    private fun parseMajor(version: String): Int? {
        val clean = version.trim().removePrefix("1.")
        return clean.takeWhile { it.isDigit() }.toIntOrNull()
    }

    /**
     * Windows environment names are case-insensitive, but the map returned by
     * System.getenv() keeps the case it was created with (MSYS shells often set
     * PROGRAMFILES in upper case). Use the case-insensitive lookup path.
     */
    private fun envValue(name: String): String =
        System.getenv(name) ?: System.getenv().entries
            .firstOrNull { it.key.equals(name, ignoreCase = true) }
            ?.value
            .orEmpty()

    internal suspend fun download(
        feature: Int,
        onStatus: (String, Float?) -> Unit,
    ): JavaRuntime = withContext(Dispatchers.IO) {
        onStatus("查询 Java $feature 运行时", null)
        val api = "https://api.adoptium.net/v3/assets/latest/$feature/hotspot" +
            "?architecture=x64&image_type=jre&os=windows&vendor=eclipse"
        val body = Downloader().text(api)
        val release = try {
            json.parseToJsonElement(body).jsonArray.firstOrNull()?.jsonObject
        } catch (error: Exception) {
            throw IllegalStateException("Adoptium 返回了无法识别的 Java 列表", error)
        } ?: throw IllegalStateException("Adoptium 没有 Java $feature 的 Windows x64 JRE")
        val binary = release["binary"]?.jsonObject ?: throw IllegalStateException("Adoptium 响应缺少 binary")
        val pkg = binary["package"]?.jsonObject ?: throw IllegalStateException("Adoptium 响应缺少 package")
        val link = pkg["link"]?.jsonPrimitive?.content.orEmpty()
        val name = pkg["name"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("Adoptium 响应缺少文件名")
        val checksum = pkg["checksum"]?.jsonPrimitive?.content.orEmpty()
        val archive = File(File(store.cacheDir, "java"), name)
        archive.parentFile?.mkdirs()
        if (!archive.isFile || !sha256Matches(archive, checksum)) {
            archive.delete()
            val temporary = File(archive.parentFile, name + ".part")
            // GitHub's release CDN occasionally resets HTTP/2 connections mid-download.
            // HTTP/1.1 plus a few retries keeps runtime installation reliable.
            val downloadClient = Downloader.shared().newBuilder()
                .protocols(listOf(Protocol.HTTP_1_1))
                .build()
            var lastError: Throwable? = null
            for (attempt in 1..4) {
                temporary.delete()
                try {
                    val request = Request.Builder().url(link).build()
                    downloadClient.newCall(request).execute().use { response ->
                        if (!response.isSuccessful) {
                            throw IllegalStateException("下载 Java $feature 运行时失败：HTTP ${response.code}")
                        }
                        val bodyBytes = response.body ?: throw IllegalStateException("下载 Java $feature 运行时失败：响应为空")
                        val length = bodyBytes.contentLength().takeIf { it > 0 }
                        var written = 0L
                        bodyBytes.byteStream().use { input ->
                            FileOutputStream(temporary).use { output ->
                                val buffer = ByteArray(64 * 1024)
                                while (true) {
                                    val read = input.read(buffer)
                                    if (read <= 0) break
                                    output.write(buffer, 0, read)
                                    written += read
                                    onStatus("下载 Java $feature 运行时", length?.let { (written.toFloat() / it).coerceIn(0f, 1f) })
                                }
                            }
                        }
                        if (length != null && written != length) {
                            throw IllegalStateException("下载 Java $feature 运行时失败：文件不完整")
                        }
                    }
                    lastError = null
                    break
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (error: Exception) {
                    lastError = error
                    temporary.delete()
                    if (attempt < 4) {
                        onStatus("下载 Java $feature 运行时失败，重试 ($attempt/4)…", null)
                        delay(1_000L shl (attempt - 1))
                    }
                }
            }
            if (lastError != null) {
                throw IllegalStateException(
                    "下载 Java $feature 运行时失败：${lastError.message ?: "网络连接被重置"}",
                    lastError,
                )
            }
            if (!temporary.renameTo(archive)) {
                temporary.copyTo(archive, overwrite = true)
                temporary.delete()
            }
        }
        if (checksum.isNotBlank() && !sha256Matches(archive, checksum)) {
            archive.delete()
            throw IllegalStateException("Java $feature 运行时校验失败，已删除安装包")
        }
        onStatus("解压 Java $feature 运行时", null)
        val target = File(store.javaDir, name.removeSuffix(".zip"))
        target.deleteRecursively()
        target.mkdirs()
        extractZip(archive, target)
        archive.delete()
        target.walkTopDown().maxDepth(6)
            .firstOrNull { it.isFile && it.name.equals("java.exe", ignoreCase = true) && it.parentFile?.name == "bin" }
            ?.let { exe ->
                val home = exe.parentFile.parentFile
                val major = majorOf(home, exe) ?: feature
                return@withContext JavaRuntime(home, exe, major)
            }
        throw IllegalStateException("Java $feature 运行时解压后没有找到 bin/java.exe")
    }

    private fun extractZip(archive: File, target: File) {
        val root = target.canonicalFile
        ZipFile(archive).use { zip ->
            for (entry in zip.entries()) {
                if (entry.isDirectory) continue
                val output = File(target, entry.name)
                if (!output.canonicalPath.startsWith(root.path + File.separator)) {
                    throw IllegalStateException("Java 运行时压缩包包含不安全路径")
                }
                output.parentFile?.mkdirs()
                zip.getInputStream(entry).use { input ->
                    FileOutputStream(output).use { outputStream -> input.copyTo(outputStream) }
                }
            }
        }
    }

    private fun sha256Matches(file: File, expected: String): Boolean {
        if (expected.isBlank()) return true
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }.equals(expected, ignoreCase = true)
    }
}
