package top.haicube.hcl.desktop.data

import com.sun.jna.platform.win32.Crypt32Util
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import net.millida.launcher.core.account.SecretVault

/**
 * Keeps Microsoft refresh tokens and Minecraft access tokens in Windows DPAPI
 * blobs for the current user. Copying the files to another PC does not expose
 * the tokens: the key stays in Windows.
 */
class DesktopVault(private val directory: File) : SecretVault {
    init {
        directory.mkdirs()
    }

    @Synchronized
    override fun read(key: String): String? {
        val file = fileFor(key)
        if (!file.isFile) return null
        return try {
            String(Crypt32Util.cryptUnprotectData(file.readBytes()), Charsets.UTF_8)
        } catch (_: Exception) {
            null
        }
    }

    @Synchronized
    override fun write(key: String, value: String) {
        val encrypted = try {
            Crypt32Util.cryptProtectData(value.toByteArray(Charsets.UTF_8))
        } catch (error: Exception) {
            throw IOException("无法用 Windows 凭据保护保存登录令牌：${error.message ?: "DPAPI 不可用"}", error)
        }
        val file = fileFor(key)
        file.parentFile?.mkdirs()
        val temporary = File(file.parentFile, file.name + ".part")
        temporary.writeBytes(encrypted)
        if (!temporary.renameTo(file)) {
            temporary.copyTo(file, overwrite = true)
            temporary.delete()
        }
    }

    @Synchronized
    override fun remove(key: String) {
        runCatching { fileFor(key).delete() }
    }

    private fun fileFor(key: String): File {
        val name = MessageDigest.getInstance("SHA-256").digest(key.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
        return File(directory, "$name.bin")
    }
}
