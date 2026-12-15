package top.haicube.hcl.util

import android.app.Activity
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.time.Instant
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import net.millida.launcher.core.support.ReportRedaction
import top.haicube.hcl.BuildConfig

/**
 * Collects HCL and game logs into a shareable zip. The game log directory
 * lives under Android/data, which modern file managers hide, so sharing the zip
 * from inside HCL is the reliable way to retrieve a launch failure.
 */
object DiagnosticExporter {
    private const val MAX_FILE_BYTES = 16L * 1024L * 1024L
    private const val MAX_TOTAL_BYTES = 120L * 1024L * 1024L

    fun createArchive(
        context: Context,
        instanceDirs: List<File>,
        errorMessage: String? = null,
    ): File {
        val directory = File(context.cacheDir, "diagnostics").also { it.mkdirs() }
        val archive = File(directory, "hcl-diagnostics-${System.currentTimeMillis()}.zip")
        val report = StringBuilder()
        report.appendLine("HCL diagnostics")
        report.appendLine("generated: ${Instant.now()}")
        report.appendLine("version: ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
        report.appendLine("package: ${context.packageName}")
        report.appendLine("device: ${Build.MANUFACTURER} ${Build.MODEL}")
        report.appendLine("android: ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})")
        report.appendLine("abis: ${Build.SUPPORTED_ABIS.joinToString()}")
        report.appendLine("nativeLibraryDir: ${context.applicationInfo.nativeLibraryDir}")
        if (!errorMessage.isNullOrBlank()) {
            report.appendLine()
            report.appendLine("== last launch message ==")
            report.appendLine(errorMessage)
        }
        val engineDir = File(context.filesDir, "engine")
        val runtimeDir = File(engineDir, "runtimes")
        report.appendLine()
        report.appendLine("== runtime components ==")
        val runtimes = runtimeDir.listFiles()?.filter { it.isDirectory }?.sortedBy { it.name }.orEmpty()
        if (runtimes.isEmpty()) {
            report.appendLine("(none)")
        } else {
            runtimes.forEach { runtime ->
                report.appendLine("${runtime.name}: ${runtime.walkTopDown().count { it.isFile }} files")
            }
        }

        val included = ArrayList<String>()
        var totalBytes = 0L
        ZipOutputStream(FileOutputStream(archive)).use { zip ->
            fun putText(path: String, text: String) {
                zip.putNextEntry(ZipEntry(path))
                zip.write(text.toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }

            /** Text logs leave the phone like a report: strip tokens, sessions and host user names first. */
            fun redactedText(file: File): ByteArray? {
                if (file.extension.lowercase() !in setOf("log", "txt", "json", "properties", "xml", "yml", "yaml")) {
                    return null
                }
                return runCatching {
                    ReportRedaction.redact(file.readText()).toByteArray(Charsets.UTF_8)
                }.getOrNull()
            }

            fun putFile(file: File, entryName: String) {
                val redacted = redactedText(file)
                zip.putNextEntry(ZipEntry(entryName))
                if (redacted != null) {
                    zip.write(redacted)
                } else {
                    FileInputStream(file).use { input -> input.copyTo(zip) }
                }
                zip.closeEntry()
            }

            val seen = HashSet<String>()
            instanceDirs.forEach { instanceDir ->
                val logs = if (instanceDir.name == "logs") instanceDir else File(instanceDir, "logs")
                if (!logs.isDirectory) return@forEach
                val root = instanceDir.name
                logs.walkTopDown().filter { it.isFile && it.length() > 0 }.forEach { file ->
                    val relative = file.relativeTo(logs).path.replace('\\', '/')
                    val entryName = "instances/$root/logs/$relative"
                    if (!seen.add(entryName)) return@forEach
                    if (file.length() > MAX_FILE_BYTES) {
                        included.add("$entryName (skipped: ${file.length()} bytes)")
                        return@forEach
                    }
                    if (totalBytes + file.length() > MAX_TOTAL_BYTES) {
                        included.add("$entryName (skipped: total limit reached)")
                        return@forEach
                    }
                    putFile(file, entryName)
                    totalBytes += file.length()
                    included.add(entryName)
                }
            }
            val crashDirectory = File(context.filesDir, "crash")
            crashDirectory.listFiles()
                ?.filter { it.isFile && it.length() > 0 }
                ?.sortedBy { it.name }
                ?.forEach { file ->
                    val entryName = "app/crash/${file.name}"
                    if (file.length() > MAX_FILE_BYTES) {
                        included.add("$entryName (skipped: ${file.length()} bytes)")
                        return@forEach
                    }
                    if (totalBytes + file.length() > MAX_TOTAL_BYTES) {
                        included.add("$entryName (skipped: total limit reached)")
                        return@forEach
                    }
                    putFile(file, entryName)
                    totalBytes += file.length()
                    included.add(entryName)
                }
            report.appendLine()
            report.appendLine("== included files ==")
            if (included.isEmpty()) report.appendLine("(no log files found)")
            else included.forEach { report.appendLine(it) }
            putText("diagnostics.txt", report.toString())
        }
        return archive
    }

    fun shareArchive(context: Context, archive: File): Boolean {
        if (!archive.isFile) return false
        val uri: Uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            archive,
        )
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "application/zip"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "HCL 运行日志")
            clipData = ClipData.newUri(context.contentResolver, "HCL 运行日志", uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(send, "分享 HCL 运行日志")
        if (context !is Activity) {
            chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(chooser)
            true
        }.getOrDefault(false)
    }
}
