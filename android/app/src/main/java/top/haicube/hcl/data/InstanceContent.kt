package top.haicube.hcl.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.security.MessageDigest
import java.util.UUID
import java.util.zip.ZipFile
import kotlin.math.roundToInt

enum class InstanceContentKind(
    val label: String,
    val folder: String,
    val canImport: Boolean,
    val canToggle: Boolean,
    val acceptedExtensions: List<String>,
) {
    MOD("模组", "mods", canImport = true, canToggle = true, acceptedExtensions = listOf("jar", "zip")),
    SHADER("光影", "shaderpacks", canImport = true, canToggle = true, acceptedExtensions = listOf("zip")),
    RESOURCEPACK("资源包", "resourcepacks", canImport = true, canToggle = true, acceptedExtensions = listOf("zip")),
    SAVE("存档", "saves", canImport = false, canToggle = false, acceptedExtensions = emptyList()),
}

data class InstanceContentItem(
    val name: String,
    val enabled: Boolean,
    val isDirectory: Boolean,
    val size: Long,
    val modifiedAt: Long,
    /** Locally cached icon file (for example extracted from a mod jar), or null to use a placeholder. */
    val iconFile: File? = null,
) {
    val displayName: String
        get() = if (!enabled && name.endsWith(InstanceContentManager.DISABLED_SUFFIX)) {
            name.removeSuffix(InstanceContentManager.DISABLED_SUFFIX)
        } else {
            name
        }
}

class InstanceContentManager(private val context: Context) {
    fun list(
        instance: GameInstance,
        kind: InstanceContentKind,
        isolated: Boolean,
    ): List<InstanceContentItem> {
        val directory = directory(instance, kind, isolated)
        val entries = directory.listFiles() ?: return emptyList()
        return entries.asSequence()
            .filterNot { it.name.startsWith(".") }
            .filter { file ->
                when (kind) {
                    InstanceContentKind.MOD -> file.isFile
                    InstanceContentKind.SAVE -> file.isDirectory
                    InstanceContentKind.SHADER, InstanceContentKind.RESOURCEPACK -> true
                }
            }
            .map { file ->
                InstanceContentItem(
                    name = file.name,
                    enabled = !file.name.endsWith(DISABLED_SUFFIX),
                    isDirectory = file.isDirectory,
                    size = if (file.isFile) file.length() else -1L,
                    modifiedAt = file.lastModified(),
                    iconFile = iconFor(file, kind),
                )
            }
            .sortedBy { it.name.lowercase() }
            .toList()
    }

    /**
     * Resolves a small cached icon for a content entry. Extraction reads zip entries and decodes
     * images, so it must stay on the IO dispatcher (as [list] is called via withContext(IO)).
     * Every failure degrades to null so the UI can show its placeholder.
     */
    private fun iconFor(file: File, kind: InstanceContentKind): File? {
        // Minecraft writes each world's map image next to level.dat. Showing it
        // directly avoids re-encoding a 64x64 icon on every listing.
        if (kind == InstanceContentKind.SAVE) {
            return File(file, "icon.png").takeIf { it.isFile && it.length() > 0L }
        }
        return runCatching {
            val cacheDirectory = iconCacheDirectory()
            val logicalName = file.name.removeSuffix(DISABLED_SUFFIX)
            val target = File(cacheDirectory, "${iconCacheKey(file, logicalName)}.png")
            // A disabled/renamed file keeps its logical name, so toggling reuses the cached icon.
            if (target.isFile && target.length() > 0L) return@runCatching target
            val bitmap = when (kind) {
                InstanceContentKind.MOD -> loadModIcon(file, logicalName)
                InstanceContentKind.SHADER, InstanceContentKind.RESOURCEPACK ->
                    loadPackIcon(file, logicalName)
                InstanceContentKind.SAVE -> null
            } ?: return@runCatching null
            try {
                saveIcon(bitmap, target, cacheDirectory)
            } finally {
                bitmap.recycle()
            }
        }.getOrNull()
    }

    private fun iconCacheDirectory(): File {
        return File(context.cacheDir, ICON_CACHE_FOLDER).apply { mkdirs() }
    }

    private fun iconCacheKey(file: File, logicalName: String): String {
        val seed = buildString {
            append(file.parentFile?.absolutePath.orEmpty())
            append('|')
            append(logicalName)
            append('|')
            append(file.length())
            append('|')
            append(file.lastModified())
        }
        val digest = MessageDigest.getInstance("SHA-256").digest(seed.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { (it.toInt() and 0xFF).toString(16).padStart(2, '0') }
    }

    private fun saveIcon(bitmap: Bitmap, target: File, cacheDirectory: File): File? {
        if (target.isFile && target.length() > 0L) return target
        val temp = File(cacheDirectory, "${target.nameWithoutExtension}-${UUID.randomUUID()}.tmp")
        try {
            val written = FileOutputStream(temp).use { output ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, output)
            }
            if (!written) return null
            if (target.isFile && target.length() > 0L) return target
            target.delete()
            if (!temp.renameTo(target)) {
                return if (target.isFile && target.length() > 0L) target else null
            }
            return target
        } finally {
            temp.delete()
        }
    }

    private fun loadModIcon(file: File, logicalName: String): Bitmap? {
        if (!file.isFile) return null
        val extension = logicalName.substringAfterLast('.', "").lowercase()
        if (extension !in ARCHIVE_EXTENSIONS) return null
        ZipFile(file).use { zip ->
            for (candidate in modIconCandidates(zip)) {
                val path = normalizeEntryPath(candidate) ?: continue
                val bytes = readZipEntry(zip, path, MAX_ICON_BYTES) ?: continue
                val bitmap = decodeIcon(bytes) ?: continue
                return bitmap
            }
        }
        return null
    }

    /**
     * Collects icon entry candidates in priority order from the common mod metadata formats:
     * Fabric (`fabric.mod.json`), Quilt (`quilt.mod.json`), Forge/NeoForge (`mods.toml`) and
     * legacy Forge (`mcmod.info`), followed by conventional icon paths.
     */
    private fun modIconCandidates(zip: ZipFile): List<String> {
        val candidates = mutableListOf<String>()
        val modIds = mutableListOf<String>()

        readZipText(zip, "fabric.mod.json")?.let { text ->
            val root = runCatching { JSONObject(text) }.getOrNull()
            if (root != null) {
                root.optString("id").takeIf { it.isNotBlank() }?.let(modIds::add)
                iconFromJsonValue(root.opt("icon"))?.let(candidates::add)
            }
        }

        readZipText(zip, "quilt.mod.json")?.let { text ->
            val root = runCatching { JSONObject(text) }.getOrNull()
            if (root != null) {
                val loader = root.optJSONObject("quilt_loader")
                loader?.optString("id")?.takeIf { it.isNotBlank() }?.let(modIds::add)
                iconFromJsonValue(loader?.opt("icon"))?.let(candidates::add)
                iconFromJsonValue(loader?.optJSONObject("metadata")?.opt("icon"))?.let(candidates::add)
                iconFromJsonValue(root.opt("icon"))?.let(candidates::add)
            }
        }

        for (tomlName in FORGE_TOML_ENTRIES) {
            readZipText(zip, tomlName)?.let { text ->
                TOML_MOD_ID.findAll(text)
                    .map { it.groupValues[1] }
                    .firstOrNull { it.isNotBlank() }
                    ?.let(modIds::add)
                TOML_LOGO_FILE.findAll(text)
                    .map { it.groupValues[1] }
                    .firstOrNull { it.isNotBlank() }
                    ?.let(candidates::add)
            }
        }

        readZipText(zip, "mcmod.info")?.let { text ->
            val entries = runCatching { JSONArray(text) }.getOrNull()
                ?: runCatching { JSONObject(text).optJSONArray("modList") }.getOrNull()
            if (entries != null) {
                for (index in 0 until entries.length()) {
                    val entry = entries.optJSONObject(index) ?: continue
                    entry.optString("modid").takeIf { it.isNotBlank() }?.let(modIds::add)
                    entry.optString("logoFile").takeIf { it.isNotBlank() }?.let(candidates::add)
                }
            }
        }

        candidates += COMMON_MOD_ICON_ENTRIES
        modIds.distinct().take(MAX_MOD_IDS).forEach { id ->
            if (MOD_ID_PATTERN.matches(id)) {
                candidates += "assets/$id/icon.png"
                candidates += "assets/$id/logo.png"
            }
        }
        return candidates.distinct()
    }

    private fun iconFromJsonValue(value: Any?): String? {
        return when (value) {
            is String -> value.trim().takeIf { it.isNotEmpty() }
            is JSONObject -> {
                val entries = value.keys().asSequence().mapNotNull { key ->
                    val path = value.optString(key, "").trim()
                    if (path.isEmpty()) null else key to path
                }.toList()
                if (entries.isEmpty()) {
                    null
                } else {
                    val sized = entries.mapNotNull { (key, path) ->
                        val size = key.toIntOrNull()
                            ?: key.substringBefore('x').toIntOrNull()
                            ?: return@mapNotNull null
                        size to path
                    }
                    (sized.filter { it.first in 1..PREFERRED_ICON_SIZE }.maxByOrNull { it.first }
                        ?: sized.minByOrNull { it.first }
                        ?: entries.first()).second
                }
            }
            else -> null
        }
    }

    private fun normalizeEntryPath(raw: String): String? {
        var path = raw.trim().replace('\\', '/')
        while (path.startsWith("./")) path = path.substring(2)
        path = path.trimStart('/')
        if (path.isEmpty() || path.contains('\u0000')) return null
        val segments = path.split('/')
        if (segments.any { it.isEmpty() || it == "." || it == ".." }) return null
        return path
    }

    private fun readZipEntry(zip: ZipFile, name: String, maxBytes: Int): ByteArray? {
        return runCatching {
            val entry = zip.getEntry(name) ?: return@runCatching null
            if (entry.isDirectory || entry.size > maxBytes) return@runCatching null
            zip.getInputStream(entry).use { input ->
                val output = ByteArrayOutputStream()
                val buffer = ByteArray(8 * 1024)
                var total = 0
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    total += read
                    if (total > maxBytes) return@use null
                    output.write(buffer, 0, read)
                }
                output.toByteArray()
            }
        }.getOrNull()
    }

    private fun readZipText(zip: ZipFile, name: String): String? {
        val bytes = readZipEntry(zip, name, MAX_METADATA_BYTES) ?: return null
        return runCatching {
            String(bytes, Charsets.UTF_8).removePrefix("\uFEFF")
        }.getOrNull()
    }

    private fun loadPackIcon(file: File, logicalName: String): Bitmap? {
        if (file.isDirectory) {
            val packIcon = File(file, "pack.png")
            if (!packIcon.isFile || packIcon.length() > MAX_ICON_BYTES) return null
            return decodeIcon(readFileBytes(packIcon, MAX_ICON_BYTES))
        }
        if (!file.isFile) return null
        val extension = logicalName.substringAfterLast('.', "").lowercase()
        if (extension !in ARCHIVE_EXTENSIONS) return null
        return ZipFile(file).use { zip ->
            decodeIcon(readZipEntry(zip, "pack.png", MAX_ICON_BYTES))
        }
    }

    private fun readFileBytes(file: File, maxBytes: Int): ByteArray? {
        return runCatching {
            FileInputStream(file).use { input ->
                val output = ByteArrayOutputStream()
                val buffer = ByteArray(8 * 1024)
                var total = 0
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    total += read
                    if (total > maxBytes) return@use null
                    output.write(buffer, 0, read)
                }
                output.toByteArray()
            }
        }.getOrNull()
    }

    /** Validates the bytes as an image and downsamples it to a small bitmap safe for list rows. */
    private fun decodeIcon(bytes: ByteArray?): Bitmap? {
        if (bytes == null || bytes.isEmpty()) return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        runCatching { BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds) }
        val width = bounds.outWidth
        val height = bounds.outHeight
        if (width <= 0 || height <= 0) return null
        if (width > MAX_ICON_SIDE_PX || height > MAX_ICON_SIDE_PX) return null
        var sampleSize = 1
        while (maxOf(width, height) / (sampleSize * 2) >= ICON_TARGET_SIZE) sampleSize *= 2
        val options = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = runCatching {
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
        }.getOrNull() ?: return null
        val longest = maxOf(decoded.width, decoded.height)
        if (longest <= ICON_TARGET_SIZE) return decoded
        val ratio = ICON_TARGET_SIZE.toFloat() / longest
        val targetWidth = maxOf(1, (decoded.width * ratio).roundToInt())
        val targetHeight = maxOf(1, (decoded.height * ratio).roundToInt())
        val scaled = runCatching {
            Bitmap.createScaledBitmap(decoded, targetWidth, targetHeight, true)
        }.getOrNull()
        if (scaled == null || scaled === decoded) return decoded
        decoded.recycle()
        return scaled
    }

    fun setEnabled(
        instance: GameInstance,
        kind: InstanceContentKind,
        name: String,
        enabled: Boolean,
        isolated: Boolean,
    ): String {
        if (!kind.canToggle) throw IOException("${kind.label}不支持启用或禁用")
        val directory = directory(instance, kind, isolated)
        val source = child(directory, name) ?: throw IOException("文件名无效")
        if (!source.exists()) throw IOException("文件不存在：$name")
        val wasEnabled = !name.endsWith(DISABLED_SUFFIX)
        if (wasEnabled == enabled) return name
        val targetName = if (enabled) {
            name.removeSuffix(DISABLED_SUFFIX)
        } else {
            name + DISABLED_SUFFIX
        }
        if (targetName.isBlank()) throw IOException("文件名无效")
        val target = child(directory, targetName) ?: throw IOException("文件名无效")
        if (target.exists()) throw IOException("同名文件已存在：$targetName")
        if (!source.renameTo(target)) throw IOException("无法重命名：$name")
        return targetName
    }

    fun delete(
        instance: GameInstance,
        kind: InstanceContentKind,
        name: String,
        isolated: Boolean,
    ) {
        val directory = directory(instance, kind, isolated)
        val target = child(directory, name) ?: throw IOException("文件名无效")
        if (!target.exists()) throw IOException("文件不存在：$name")
        val removed = if (target.isDirectory) target.deleteRecursively() else target.delete()
        if (!removed) throw IOException("无法删除：$name")
    }

    fun import(
        instance: GameInstance,
        kind: InstanceContentKind,
        uri: Uri,
        isolated: Boolean,
    ): String {
        if (!kind.canImport) throw IOException("${kind.label}不支持从文件导入")
        val rawName = queryDisplayName(uri)
        val name = sanitizeName(rawName)
        val extension = name.substringAfterLast('.', "").lowercase()
        if (extension !in kind.acceptedExtensions) {
            throw IOException(
                "请选择 ${kind.acceptedExtensions.joinToString(" / ") { ".$it" }} 文件",
            )
        }
        val directory = directory(instance, kind, isolated)
        val destination = child(directory, name) ?: throw IOException("文件名无效")
        val temp = File(directory, ".hcl-import-${UUID.randomUUID()}.part")
        try {
            val input = context.contentResolver.openInputStream(uri)
                ?: throw IOException("无法读取所选文件")
            input.use { source ->
                temp.outputStream().use { output -> source.copyTo(output) }
            }
            if (destination.exists() && !destination.delete()) {
                throw IOException("无法替换已有文件：$name")
            }
            if (!temp.renameTo(destination)) throw IOException("无法保存文件：$name")
        } finally {
            temp.delete()
        }
        return name
    }

    fun directory(
        instance: GameInstance,
        kind: InstanceContentKind,
        isolated: Boolean,
    ): File {
        return File(
            InstancePaths.gameDirectory(context, instance, isolated),
            kind.folder,
        ).apply { mkdirs() }
    }

    private fun child(directory: File, name: String): File? {
        if (name.isBlank() || name.contains('/') || name.contains('\\') || name == "." || name == "..") {
            return null
        }
        val file = File(directory, name)
        return if (file.parentFile?.canonicalFile == directory.canonicalFile) file else null
    }

    private fun queryDisplayName(uri: Uri): String {
        val queried = runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME),
                null,
                null,
                null,
            )?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
        }.getOrNull()
        return queried?.takeIf { it.isNotBlank() }
            ?: uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() }
            ?: "file"
    }

    private fun sanitizeName(raw: String): String {
        val base = raw.substringAfterLast('/').substringAfterLast('\\')
        val cleaned = base.replace(Regex("[^A-Za-z0-9. _()\\-\\u4e00-\\u9fff]"), "_")
            .trim()
            .trim('.')
        val name = cleaned.ifBlank { "file" }
        if (name.length <= 150) return name
        val extension = name.substringAfterLast('.', "")
        return if (extension.isNotEmpty() && extension.length <= 10) {
            name.take(150 - extension.length - 1) + "." + extension
        } else {
            name.take(150)
        }
    }

    companion object {
        const val DISABLED_SUFFIX = ".disabled"

        private const val ICON_CACHE_FOLDER = "instance-content-icons"
        private const val ICON_TARGET_SIZE = 128
        private const val MAX_ICON_SIDE_PX = 4096
        private const val MAX_ICON_BYTES = 2 * 1024 * 1024
        private const val MAX_METADATA_BYTES = 1024 * 1024
        private const val MAX_MOD_IDS = 8
        private const val PREFERRED_ICON_SIZE = 128
        private val ARCHIVE_EXTENSIONS = setOf("jar", "zip")
        private val FORGE_TOML_ENTRIES = listOf("META-INF/mods.toml", "META-INF/neoforge.mods.toml")
        private val COMMON_MOD_ICON_ENTRIES = listOf("pack.png", "icon.png", "logo.png")
        private val MOD_ID_PATTERN = Regex("[A-Za-z0-9_.-]{1,64}")
        private val TOML_MOD_ID = Regex("""(?m)^\s*modId\s*=\s*["']([^"']+)["']""")
        private val TOML_LOGO_FILE = Regex("""(?m)^\s*logoFile\s*=\s*["']([^"']*)["']""")
    }
}
