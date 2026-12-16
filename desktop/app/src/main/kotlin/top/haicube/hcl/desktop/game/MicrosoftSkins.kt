package top.haicube.hcl.desktop.game

import java.io.File
import java.net.URI
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.Base64
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import net.millida.launcher.core.http.Downloader
import net.millida.launcher.core.skins.MinecraftServicesClient
import net.millida.launcher.core.skins.TexturePng
import top.haicube.hcl.desktop.data.DesktopStore

/** Fetches the official profile skin and stores it as the local avatar texture. */
class MicrosoftSkinService(private val store: DesktopStore) {
    private val profileClient = MinecraftServicesClient()
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    suspend fun sync(accountId: String, uuid: String, accessToken: String?): Boolean =
        withContext(Dispatchers.IO) {
            val url = if (!accessToken.isNullOrBlank()) {
                attempt { profileClient.profile(accessToken).skinUrl }
            } else {
                null
            }?.takeIf { it.isNotBlank() } ?: attempt { sessionSkinUrl(uuid) } ?: return@withContext false
            val bytes = attempt { Downloader().bytes(secureSkinUrl(url), limit = MAX_BYTES) } ?: return@withContext false
            if (!validSkin(bytes)) return@withContext false
            val target = store.skinFile(accountId)
            target.parentFile?.mkdirs()
            val temporary = File(target.parentFile, target.name + ".part")
            temporary.writeBytes(bytes)
            runCatching {
                Files.move(
                    temporary.toPath(),
                    target.toPath(),
                    StandardCopyOption.REPLACE_EXISTING,
                    StandardCopyOption.ATOMIC_MOVE,
                )
            }.onFailure {
                Files.move(temporary.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
            }
            true
        }

    private suspend fun <T> attempt(block: suspend () -> T): T? = try {
        block()
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        null
    }

    private suspend fun sessionSkinUrl(uuid: String): String? {
        val bare = uuid.replace("-", "").trim().lowercase()
        if (bare.length != 32) return null
        val dashed = "${bare.substring(0, 8)}-${bare.substring(8, 12)}-${bare.substring(12, 16)}" +
            "-${bare.substring(16, 20)}-${bare.substring(20, 32)}"
        val body = Downloader().text("$SESSION_URL$dashed")
        val root = json.parseToJsonElement(body).jsonObject
        val properties = root["properties"]?.jsonArray ?: return null
        val textures = properties.firstNotNullOfOrNull { element ->
            val property = element.jsonObject
            if (property["name"]?.jsonPrimitive?.contentOrNull == "textures") {
                property["value"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
            } else {
                null
            }
        } ?: return null
        val decoded = String(Base64.getDecoder().decode(textures), Charsets.UTF_8)
        return runCatching {
            val skin = json.parseToJsonElement(decoded).jsonObject["textures"]
                ?.jsonObject?.get("SKIN")?.jsonObject?.get("url")?.jsonPrimitive?.contentOrNull
            skin?.takeIf { it.isNotBlank() }
        }.getOrNull()
    }

    private fun secureSkinUrl(raw: String): String {
        val uri = URI(raw.trim())
        require(uri.scheme?.lowercase() in setOf("http", "https")) { "不支持的皮肤地址" }
        require(uri.host.equals(TEXTURE_HOST, ignoreCase = true)) { "皮肤地址不来自 Minecraft 官方纹理站" }
        return URI("https", null, TEXTURE_HOST, -1, uri.path, uri.query, null).toString()
    }

    private fun validSkin(bytes: ByteArray): Boolean {
        if (bytes.isEmpty() || bytes.size > MAX_BYTES) return false
        if (!TexturePng.isPng(bytes)) return false
        val (width, height) = TexturePng.size(bytes) ?: return false
        if (width % 64 != 0) return false
        val scale = width / 64
        if (scale !in 1..4) return false
        if (height != 64 * scale && height != 32 * scale) return false
        return true
    }

    private companion object {
        const val SESSION_URL = "https://sessionserver.mojang.com/session/minecraft/profile/"
        const val TEXTURE_HOST = "textures.minecraft.net"
        const val MAX_BYTES = 4 * 1024 * 1024
    }
}
