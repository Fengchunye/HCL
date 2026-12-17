package top.haicube.hcl.data

import java.io.File
import net.millida.launcher.core.http.Downloader
import net.millida.launcher.core.packs.PackContent
import net.millida.launcher.core.packs.PackDirectoryInstaller
import net.millida.launcher.core.packs.PackFormat
import net.millida.launcher.core.packs.PackReader

data class ParsedModpack(
    val format: PackFormat,
    val content: PackContent,
)

/**
 * Reads every supported modpack shape through the shared core: Modrinth
 * `.mrpack`, CurseForge manifests, MultiMC/Prism instances and plain zips.
 */
class ModpackArchiveReader(private val downloader: Downloader = Downloader()) {
    private val reader = PackReader(downloader)

    fun format(unpacked: File): PackFormat = reader.format(unpacked)

    suspend fun read(unpacked: File, nameHint: String): ParsedModpack {
        val format = reader.format(unpacked)
        val content = if (format == PackFormat.GENERIC) {
            reader.readGeneric(unpacked, nameHint)
        } else {
            reader.read(unpacked, nameHint)
        }
        return ParsedModpack(format, content)
    }
}

fun packFormatLabel(format: PackFormat): String = when (format) {
    PackFormat.MODRINTH -> "Modrinth .mrpack"
    PackFormat.CURSEFORGE -> "CurseForge 整合包"
    PackFormat.MULTIMC -> "MultiMC / Prism 整合包"
    PackFormat.MILLIDA -> "Millida 整合包"
    PackFormat.GENERIC -> "通用 ZIP（无版本/加载器信息）"
}

/** Downloads a parsed plan's files and copies its override trees into an instance directory. */
class ModpackContentInstaller(private val downloader: Downloader = Downloader()) {
    suspend fun install(
        content: PackContent,
        root: File,
        onProgress: (stage: String, current: Int, total: Int) -> Unit,
    ) {
        val total = content.plan.files.size
        onProgress("下载整合包文件", 0, total)
        PackDirectoryInstaller.downloadFiles(content, root, downloader) { done, all ->
            onProgress("下载整合包文件", done, all)
        }
        onProgress("应用覆盖文件", 0, 0)
        PackDirectoryInstaller.copyTrees(content, root)
    }
}
