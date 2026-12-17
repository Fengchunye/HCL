package net.millida.launcher.core.packs

import net.millida.launcher.core.Hashing
import net.millida.launcher.core.SafePath
import net.millida.launcher.core.http.Downloader
import net.millida.launcher.core.http.RemoteFile
import net.millida.launcher.core.i18n.tr
import java.io.File
import java.io.IOException

/**
 * Writes a parsed pack into a game directory the caller owns. It keeps the
 * pack's file list, SafePath checks, allowed hosts and digest checks in one
 * place for screens whose instances live outside the core profile store.
 */
object PackDirectoryInstaller {

    @Throws(IOException::class)
    suspend fun downloadFiles(
        content: PackContent,
        targetDir: File,
        downloader: Downloader = Downloader(),
        hosts: PackHostPolicy = PackHostPolicy(),
        onProgress: (done: Int, total: Int) -> Unit = { _, _ -> },
    ) {
        val files = content.plan.files
        // Refuse the whole plan before the first byte is written if any path escapes.
        files.forEach { entry -> SafePath.join(targetDir, entry.path) }
        targetDir.mkdirs()
        onProgress(0, files.size)
        var done = 0
        for (entry in files) {
            val target = SafePath.join(targetDir, entry.path)
            if (!isReady(target, entry)) {
                var lastError: IOException? = null
                var landed = false
                for (url in entry.urls) {
                    try {
                        hosts.check(url)
                        downloader.fetch(
                            RemoteFile(
                                url = url,
                                target = target,
                                sha1 = entry.sha1,
                                size = entry.size,
                            ),
                        )
                        landed = true
                        break
                    } catch (cancelled: kotlinx.coroutines.CancellationException) {
                        throw cancelled
                    } catch (error: IOException) {
                        lastError = error
                    }
                }
                if (!landed) {
                    target.delete()
                    if (entry.required) {
                        throw IOException(
                            tr(
                                "не скачался файл сборки {path}: {0} — проверь сеть и попробуй ещё раз",
                                entry.path,
                                lastError?.message ?: tr("нет ответа"),
                            ),
                            lastError,
                        )
                    }
                }
            }
            done += 1
            onProgress(done, files.size)
        }
    }

    fun copyTrees(content: PackContent, targetDir: File) {
        targetDir.mkdirs()
        content.trees.forEach { tree -> PackArchive.copyTree(tree, targetDir) }
    }

    private fun isReady(target: File, entry: PackFileEntry): Boolean {
        if (!target.isFile) return false
        if (!entry.sha1.isNullOrBlank()) return Hashing.matches(target, entry.sha1)
        return entry.size > 0 && target.length() == entry.size
    }
}
