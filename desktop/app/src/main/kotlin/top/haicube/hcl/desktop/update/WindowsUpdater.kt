package top.haicube.hcl.desktop.update

import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.security.MessageDigest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import net.millida.launcher.core.http.Downloader
import net.millida.launcher.core.http.HttpError
import okhttp3.Protocol
import okhttp3.Request
import top.haicube.hcl.desktop.data.DesktopStore
import top.haicube.hcl.desktop.data.DesktopWindowsRelease

/** Update lookup, download and installation for the Windows MSI release channel. */
class WindowsUpdater(private val store: DesktopStore) {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    suspend fun fetchLatest(serverUrl: String): DesktopWindowsRelease? {
        val url = "${serverUrl.trimEnd('/')}/api/app/windows"
        val body = try {
            Downloader().text(url)
        } catch (error: HttpError) {
            if (error.code == 404) return null
            throw error
        }
        val release = json.decodeFromString(DesktopWindowsRelease.serializer(), body)
        if (!release.available || release.versionCode <= 0) return null
        return release
    }

    suspend fun download(
        release: DesktopWindowsRelease,
        serverUrl: String,
        onProgress: (Float) -> Unit,
    ): File = withContext(Dispatchers.IO) {
        val directory = File(store.cacheDir, "updates").also { it.mkdirs() }
        val target = File(directory, "hcl-${release.versionCode}.msi")
        if (target.isFile && matchesHash(target, release.sha256)) return@withContext target
        val urls = listOfNotNull(release.githubMsiUrl, release.msiUrl)
            .mapNotNull { resolveUrl(serverUrl, it) }
            .distinct()
        if (urls.isEmpty()) throw IOException("更新地址无效")
        val temporary = File(directory, target.name + ".part")
        val client = Downloader.shared().newBuilder()
            .protocols(listOf(Protocol.HTTP_1_1))
            .build()
        var lastError: Throwable? = null
        for (url in urls) {
            temporary.delete()
            try {
                val request = Request.Builder().url(url).build()
                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) throw IOException("更新服务器返回 HTTP ${response.code}")
                    val body = response.body
                    val total = body.contentLength().takeIf { it > 0 }
                    var written = 0L
                    var lastReported = 0f
                    body.byteStream().use { input ->
                        FileOutputStream(temporary).use { output ->
                            val buffer = ByteArray(64 * 1024)
                            while (true) {
                                currentCoroutineContext().ensureActive()
                                val read = input.read(buffer)
                                if (read <= 0) break
                                output.write(buffer, 0, read)
                                written += read
                                if (total != null) {
                                    val fraction = (written.toFloat() / total).coerceIn(0f, 1f)
                                    if (fraction - lastReported >= 0.005f || fraction >= 1f) {
                                        lastReported = fraction
                                        onProgress(fraction)
                                    }
                                }
                            }
                        }
                    }
                }
                if (release.size != null && release.size > 0 && temporary.length() != release.size) {
                    throw IOException("更新包大小不匹配")
                }
                if (!matchesHash(temporary, release.sha256)) {
                    throw IOException("更新包校验失败")
                }
                if (target.exists()) target.delete()
                if (!temporary.renameTo(target)) {
                    temporary.copyTo(target, overwrite = true)
                    temporary.delete()
                }
                onProgress(1f)
                lastError = null
                break
            } catch (cancelled: CancellationException) {
                temporary.delete()
                throw cancelled
            } catch (error: Exception) {
                lastError = error
                temporary.delete()
            }
        }
        if (lastError != null || !target.isFile) {
            throw IOException("下载更新失败：${lastError?.message ?: "网络连接失败"}", lastError)
        }
        target
    }

    fun launchInstaller(file: File) {
        if (!file.isFile) throw IOException("更新包不存在，请重新下载")
        try {
            ProcessBuilder("msiexec.exe", "/i", file.absolutePath).start()
        } catch (error: IOException) {
            throw IOException("无法启动安装程序：${error.message ?: "未知错误"}", error)
        }
    }

    private fun resolveUrl(serverUrl: String, raw: String?): String? {
        val value = raw?.trim().orEmpty()
        if (value.isEmpty()) return null
        return when {
            value.startsWith("https://") || value.startsWith("http://") -> value
            value.startsWith("/") -> serverUrl.trimEnd('/') + value
            else -> null
        }
    }

    private fun matchesHash(file: File, expected: String?): Boolean {
        if (expected.isNullOrBlank()) return file.isFile
        if (!file.isFile) return false
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
            .equals(expected.trim(), ignoreCase = true)
    }
}
