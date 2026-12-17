package top.haicube.hcl.desktop.game

import java.io.File
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.net.URI
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.Base64
import javax.imageio.ImageIO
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
import net.millida.launcher.core.skins.MsCape
import net.millida.launcher.core.skins.TextureKind
import net.millida.launcher.core.skins.TexturePng
import top.haicube.hcl.desktop.data.DesktopStore

data class MicrosoftSkinSyncResult(
    val fetched: Boolean,
    val slim: Boolean? = null,
)

/** Fetches the official profile skin and stores it as the local avatar texture. */
class MicrosoftSkinService(private val store: DesktopStore) {
    private val profileClient = MinecraftServicesClient()
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    suspend fun sync(accountId: String, uuid: String, accessToken: String?): MicrosoftSkinSyncResult =
        withContext(Dispatchers.IO) {
            val profile = if (!accessToken.isNullOrBlank()) {
                attempt { profileClient.profile(accessToken) }
            } else {
                null
            }
            val profileUrl = profile?.skinUrl?.takeIf { it.isNotBlank() }
            val session = if (profileUrl == null) attempt { sessionSkin(uuid) } else null
            val url = profileUrl ?: session?.url ?: return@withContext MicrosoftSkinSyncResult(false, profile?.slim ?: session?.slim)
            val slim = profile?.takeIf { profileUrl != null }?.slim ?: session?.slim
            val bytes = attempt { Downloader().bytes(secureSkinUrl(url), limit = MAX_BYTES) }
                ?: return@withContext MicrosoftSkinSyncResult(false, slim)
            if (!validSkin(bytes)) return@withContext MicrosoftSkinSyncResult(false, slim)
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
            MicrosoftSkinSyncResult(true, slim)
        }

    /** Uploads an imported PNG as the licensed account's current skin, downscaling HD skins. */
    suspend fun upload(accessToken: String, png: ByteArray, slim: Boolean): Unit =
        withContext(Dispatchers.IO) {
            profileClient.uploadSkin(accessToken, normalizeForUpload(png), slim)
        }

    /**
     * Reads the account's owned capes and which one is active, caching every
     * texture. Only the authenticated profile endpoint lists unowned capes.
     */
    suspend fun ownedCapes(accountId: String, accessToken: String): List<MsCape> =
        withContext(Dispatchers.IO) {
            val capes = profileClient.profile(accessToken).capes
            capes.forEach { cape -> cacheCapeTexture(accountId, cape) }
            capes
        }

    /** Makes an owned cape active for every game the account joins. */
    suspend fun equipCape(accessToken: String, capeId: String): Unit =
        withContext(Dispatchers.IO) {
            profileClient.setCape(accessToken, capeId)
        }

    /** The core client treats an empty id as "remove the active cape". */
    suspend fun clearCape(accessToken: String): Unit =
        withContext(Dispatchers.IO) {
            profileClient.setCape(accessToken, "")
        }

    private suspend fun cacheCapeTexture(accountId: String, cape: MsCape) {
        val target = store.capeFile(accountId, cape.id)
        if (target.isFile) {
            val cached = runCatching { target.readBytes() }.getOrNull()
            if (cached != null && validCape(cached)) return
        }
        val bytes = attempt {
            Downloader().bytes(secureCapeUrl(cape.url), limit = TexturePng.MAX_BYTES)
        } ?: return
        if (!validCape(bytes)) return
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
    }

    private fun validCape(bytes: ByteArray): Boolean =
        bytes.isNotEmpty() &&
            bytes.size <= TexturePng.MAX_BYTES &&
            runCatching { TexturePng.validate(TextureKind.CAPE, bytes) }.isSuccess

    private fun secureCapeUrl(raw: String): String {
        val uri = URI(raw.trim())
        require(uri.scheme?.lowercase() in setOf("http", "https")) { "不支持的披风地址" }
        require(uri.host.equals(TEXTURE_HOST, ignoreCase = true)) { "披风地址不来自 Minecraft 官方纹理站" }
        return URI("https", null, TEXTURE_HOST, -1, uri.path, uri.query, null).toString()
    }

    private suspend fun <T> attempt(block: suspend () -> T): T? = try {
        block()
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        null
    }

    private data class SessionSkin(
        val url: String,
        val slim: Boolean,
    )

    private suspend fun sessionSkin(uuid: String): SessionSkin? {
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
                ?.jsonObject?.get("SKIN")?.jsonObject
            val url = skin?.get("url")?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                ?: return@runCatching null
            val model = skin["metadata"]?.jsonObject?.get("model")?.jsonPrimitive?.contentOrNull
            SessionSkin(url, model.equals("slim", ignoreCase = true))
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

    private fun normalizeForUpload(bytes: ByteArray): ByteArray {
        val image = ImageIO.read(ByteArrayInputStream(bytes))
            ?: throw IllegalArgumentException("无法读取皮肤图片")
        val scale = image.width / 64
        if (scale !in 1..4 || image.width % 64 != 0) {
            throw IllegalArgumentException("不支持的皮肤尺寸")
        }
        if (image.height != 64 * scale && image.height != 32 * scale) {
            throw IllegalArgumentException("不支持的皮肤尺寸")
        }
        if (scale == 1) return bytes
        val targetHeight = image.height / scale
        val target = BufferedImage(64, targetHeight, BufferedImage.TYPE_INT_ARGB)
        target.createGraphics().apply {
            setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR)
            drawImage(image, 0, 0, 64, targetHeight, null)
            dispose()
        }
        return ByteArrayOutputStream().use { output ->
            if (!ImageIO.write(target, "png", output)) {
                throw IllegalArgumentException("无法转换皮肤图片")
            }
            output.toByteArray()
        }
    }

    private companion object {
        const val SESSION_URL = "https://sessionserver.mojang.com/session/minecraft/profile/"
        const val TEXTURE_HOST = "textures.minecraft.net"
        const val MAX_BYTES = 4 * 1024 * 1024
    }
}
