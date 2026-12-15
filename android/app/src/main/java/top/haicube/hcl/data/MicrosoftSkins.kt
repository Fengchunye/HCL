package top.haicube.hcl.data

import android.content.Context
import android.util.Base64
import java.net.URI
import kotlinx.coroutines.CancellationException
import net.millida.launcher.core.http.Downloader
import org.json.JSONObject

/**
 * Resolves the official skin of a Microsoft/Minecraft profile and imports it as
 * a local avatar, using the same PNG validation and face cropping as a manual
 * skin import. The Minecraft profile endpoint is tried with the fresh login
 * token; the public session endpoint is the fallback used when there is no
 * token (background sync after an app restart).
 */
object MicrosoftSkins {
    private const val PROFILE_URL = "https://api.minecraftservices.com/minecraft/profile"
    private const val SESSION_URL = "https://sessionserver.mojang.com/session/minecraft/profile/"
    private const val TEXTURE_HOST = "textures.minecraft.net"
    private const val MAX_SKIN_BYTES = 4 * 1024 * 1024

    /** Returns the new app-private skin file name, or null when the profile has no usable skin. */
    suspend fun fetch(
        context: Context,
        accountId: String,
        uuid: String,
        accessToken: String?,
    ): String? {
        val downloader = Downloader()
        if (!accessToken.isNullOrBlank()) {
            val profileUrl = attempt { profileSkinUrl(downloader, accessToken) }
            if (profileUrl != null) {
                importSkin(downloader, context, accountId, profileUrl)?.let { return it }
            }
        }
        val sessionUrl = attempt { sessionSkinUrl(downloader, uuid) }
        if (sessionUrl != null) {
            importSkin(downloader, context, accountId, sessionUrl)?.let { return it }
        }
        return null
    }

    private suspend fun <T> attempt(block: suspend () -> T): T? = try {
        block()
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        null
    }

    private suspend fun profileSkinUrl(downloader: Downloader, accessToken: String): String? {
        val body = downloader.text(
            PROFILE_URL,
            mapOf("Authorization" to "Bearer $accessToken"),
        )
        val skins = JSONObject(body).optJSONArray("skins") ?: return null
        var fallback: String? = null
        for (index in 0 until skins.length()) {
            val skin = skins.optJSONObject(index) ?: continue
            val url = skin.optString("url").trim()
            if (url.isEmpty()) continue
            if (fallback == null) fallback = url
            if (skin.optString("state").equals("ACTIVE", ignoreCase = true)) return url
        }
        return fallback
    }

    private suspend fun sessionSkinUrl(downloader: Downloader, uuid: String): String? {
        // The session endpoint now rejects a bare 32-digit UUID with HTTP 400;
        // it wants the canonical dashed form.
        val bare = uuid.replace("-", "").trim()
        if (bare.length != 32) return null
        val profileId = "${bare.substring(0, 8)}-${bare.substring(8, 12)}" +
            "-${bare.substring(12, 16)}-${bare.substring(16, 20)}-${bare.substring(20, 32)}"
        val body = downloader.text(SESSION_URL + profileId)
        val properties = JSONObject(body).optJSONArray("properties") ?: return null
        var encoded: String? = null
        for (index in 0 until properties.length()) {
            val property = properties.optJSONObject(index) ?: continue
            if (property.optString("name") == "textures") {
                encoded = property.optString("value").takeIf { it.isNotBlank() }
                break
            }
        }
        if (encoded.isNullOrBlank()) return null
        val decoded = String(Base64.decode(encoded, Base64.DEFAULT), Charsets.UTF_8)
        val textures = JSONObject(decoded).optJSONObject("textures") ?: return null
        return textures.optJSONObject("SKIN")?.optString("url")?.trim()?.takeIf { it.isNotEmpty() }
    }

    private suspend fun importSkin(
        downloader: Downloader,
        context: Context,
        accountId: String,
        rawUrl: String,
    ): String? = attempt {
        val url = secureSkinUrl(rawUrl) ?: return@attempt null
        val bytes = downloader.bytes(url, limit = MAX_SKIN_BYTES)
        AccountSkins.importSkinBytes(context, accountId, bytes)
    }

    /** The profile must never turn into a download from an arbitrary host. */
    private fun secureSkinUrl(raw: String): String? {
        return try {
            val uri = URI(raw.trim())
            if (uri.scheme?.lowercase() !in setOf("http", "https")) return null
            if (!uri.host.equals(TEXTURE_HOST, ignoreCase = true)) return null
            URI("https", null, TEXTURE_HOST, -1, uri.path, uri.query, null).toString()
        } catch (_: Exception) {
            null
        }
    }
}
