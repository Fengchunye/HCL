package top.haicube.hcl.desktop.data

import java.io.IOException
import java.net.URLEncoder
import kotlinx.coroutines.CancellationException
import net.millida.launcher.core.account.MILLIDA_API
import net.millida.launcher.core.catalog.CatalogItem
import net.millida.launcher.core.catalog.CatalogVersion
import net.millida.launcher.core.catalog.ContentKind
import net.millida.launcher.core.catalog.CurseForgeCatalog
import net.millida.launcher.core.http.Downloader
import net.millida.launcher.core.loader.LoaderKind
import net.millida.launcher.core.packs.ForgeCdn

/** CurseForge mods through the shared proxy; the API key stays on the server. */
class CurseForgeDesktopClient {
    private val catalog = CurseForgeCatalog(Downloader())

    suspend fun search(
        query: String,
        filters: DesktopModrinthFilters,
    ): List<DesktopModrinthProject> {
        val selected = normalizeModrinthFilters("mod", filters)
        val loader = LoaderKind.entries.firstOrNull { it.id == selected.loader } ?: LoaderKind.VANILLA
        return try {
            catalog.search(
                query = query.trim(),
                kind = ContentKind.MOD,
                gameVersion = selected.gameVersion.takeIf { it.isNotEmpty() },
                loader = loader,
            ).map { it.toDesktopProject() }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            throw IOException("CurseForge 搜索失败，请检查网络后重试", error)
        }
    }

    suspend fun versions(projectId: String): List<DesktopModrinthVersion> {
        return try {
            catalog.versions(projectId, "", LoaderKind.VANILLA)
                .map { it.toDesktopVersion() }
                .sortedByDescending { it.datePublished }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            throw IOException("CurseForge 版本列表加载失败，请检查网络后重试", error)
        }
    }

    suspend fun description(projectId: String): String {
        return try {
            htmlToText(catalog.project(projectId).body)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            ""
        }
    }

    /**
     * Direct files are tried first. Hidden links come from the proxy or the
     * ForgeCDN path, the latter only when a sha1 proves the downloaded bytes.
     */
    suspend fun downloadFiles(
        projectId: String,
        version: DesktopModrinthVersion,
    ): List<DesktopModrinthFile> {
        val file = version.file ?: return emptyList()
        val result = LinkedHashMap<String, DesktopModrinthFile>()
        fun add(url: String?) {
            if (!url.isNullOrBlank() && url != "null") {
                result.putIfAbsent(url, file.copy(url = url))
            }
        }
        if (file.url.isNotBlank()) add(file.url)
        if (file.url.isBlank()) {
            val direct = try {
                catalog.downloadUrl(projectId, version.id)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                null
            }
            add(direct)
        }
        if (!file.sha1.isNullOrBlank()) {
            ForgeCdn.urls(version.id.toLongOrNull() ?: 0L, file.filename).forEach(::add)
        }
        result.values.toList().forEach { candidate ->
            val mirrored = mirrorUrl(candidate.url)
            if (mirrored != candidate.url) result.putIfAbsent(mirrored, candidate.copy(url = mirrored))
        }
        return result.values.toList()
    }

    private fun CatalogItem.toDesktopProject(): DesktopModrinthProject = DesktopModrinthProject(
        id = projectId,
        slug = slug,
        title = title,
        description = description,
        projectType = "mod",
        author = author,
        downloads = downloads,
        iconUrl = iconUrl,
        source = ProjectSource.CURSEFORGE,
    )

    private fun CatalogVersion.toDesktopVersion(): DesktopModrinthVersion {
        val primary = primaryFile()
        return DesktopModrinthVersion(
            id = id,
            projectId = projectId,
            name = name.ifBlank { versionNumber },
            versionNumber = versionNumber.ifBlank { name },
            versionType = versionType.ifBlank { "release" },
            gameVersions = gameVersions,
            loaders = loaders,
            datePublished = datePublished,
            downloads = downloads,
            file = primary?.let { file ->
                DesktopModrinthFile(
                    filename = file.filename,
                    url = file.url,
                    size = file.size,
                    sha1 = file.hashes["sha1"],
                )
            },
            source = ProjectSource.CURSEFORGE,
        )
    }

    private fun mirrorUrl(url: String): String =
        if (url.startsWith("$MILLIDA_API/launcher/dl")) {
            url
        } else {
            "$MILLIDA_API/launcher/dl?url=" + URLEncoder.encode(url, "UTF-8")
        }
}

private fun htmlToText(raw: String): String {
    val text = raw
        .replace(Regex("(?i)<br\\s*/?>"), "\n")
        .replace(Regex("(?i)</(p|div|li|h[1-6]|tr)>"), "\n")
        .replace(Regex("(?i)<li[^>]*>"), "• ")
        .replace(Regex("<[^>]+>"), "")
        .replace("&nbsp;", " ")
        .replace("&amp;", "&")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")
        .replace("&#39;", "'")
        .replace("&apos;", "'")
    return text.lines()
        .joinToString("\n") { it.trimEnd() }
        .replace(Regex("\\n{3,}"), "\n\n")
        .trim()
        .take(4000)
}
