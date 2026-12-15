package net.millida.launcher.core.http

import java.net.URI
import java.net.URLEncoder

/**
 * Where Minecraft's own files come from: the version manifest and descriptions, the client
 * jar, libraries, assets and loader metadata. OFFICIAL asks Mojang and the loader project's
 * hosts directly; BMCLAPI rewrites those addresses to the BMCLAPI mirror. Modrinth, server
 * status, runtime packs and app updates are not Minecraft files and are never routed here.
 */
enum class DownloadSource(val id: String) {
    OFFICIAL("official"),
    BMCLAPI("bmclapi");

    companion object {
        fun fromId(id: String?): DownloadSource = entries.firstOrNull { it.id == id } ?: OFFICIAL
    }
}

/**
 * Single place for Minecraft/loader download addresses. Both the initial game-core install
 * (through the app's API wrappers) and the missing-file downloads at launch (through
 * [Downloader]) use these helpers, so one setting controls the whole game download path.
 * OFFICIAL always returns the original address untouched.
 */
object DownloadRoutes {
    const val BMCLAPI_BASE = "https://bmclapi2.bangbang93.com"
    const val OFFICIAL_MANIFEST_URL = "https://piston-meta.mojang.com/mc/game/version_manifest_v2.json"

    private val MOJANG_HOSTS = setOf(
        "piston-meta.mojang.com",
        "launchermeta.mojang.com",
        "piston-data.mojang.com",
        "launcher.mojang.com",
    )

    fun manifestUrl(source: DownloadSource): String =
        if (source == DownloadSource.BMCLAPI) {
            "$BMCLAPI_BASE/mc/game/version_manifest_v2.json"
        } else {
            OFFICIAL_MANIFEST_URL
        }

    /**
     * Version description JSON. BMCLAPI serves it as `/version/<id>/json`; any other address
     * (including one already on the mirror) is left to the host-based [route].
     */
    fun versionJsonUrl(officialUrl: String, versionId: String, source: DownloadSource): String {
        if (source != DownloadSource.BMCLAPI || !isMojangHost(officialUrl)) return route(officialUrl, source)
        return "$BMCLAPI_BASE/version/${encode(versionId)}/json"
    }

    /** Client jar. BMCLAPI serves it as `/version/<id>/client`. */
    fun clientJarUrl(officialUrl: String, versionId: String, source: DownloadSource): String {
        if (source != DownloadSource.BMCLAPI || !isMojangHost(officialUrl)) return route(officialUrl, source)
        return "$BMCLAPI_BASE/version/${encode(versionId)}/client"
    }

    /**
     * Host-based rewrite used for every other game file:
     * libraries.minecraft.net -> /maven, resources.download.minecraft.net -> /assets,
     * Fabric meta -> /fabric-meta, loader Maven hosts -> /maven, and Mojang's
     * piston/launcher hosts -> the same path on BMCLAPI.
     */
    fun route(url: String, source: DownloadSource): String {
        if (source != DownloadSource.BMCLAPI) return url
        if (!url.startsWith("https://")) return url
        val uri = runCatching { URI(url) }.getOrNull() ?: return url
        val host = uri.host?.lowercase() ?: return url
        val path = uri.rawPath ?: return url
        val query = uri.rawQuery?.let { "?$it" }.orEmpty()
        val rewritten = when (host) {
            in MOJANG_HOSTS -> BMCLAPI_BASE + path
            "libraries.minecraft.net" -> "$BMCLAPI_BASE/maven$path"
            "resources.download.minecraft.net" -> "$BMCLAPI_BASE/assets$path"
            "maven.fabricmc.net", "maven.minecraftforge.net" -> "$BMCLAPI_BASE/maven$path"
            "maven.neoforged.net" -> "$BMCLAPI_BASE/maven" + path.removePrefix("/releases")
            "meta.fabricmc.net" -> "$BMCLAPI_BASE/fabric-meta$path"
            else -> return url
        }
        return rewritten + query
    }

    private fun isMojangHost(url: String): Boolean {
        val host = runCatching { URI(url).host?.lowercase() }.getOrNull() ?: return false
        return host in MOJANG_HOSTS
    }

    private fun encode(value: String): String =
        URLEncoder.encode(value, "UTF-8").replace("+", "%20")
}
