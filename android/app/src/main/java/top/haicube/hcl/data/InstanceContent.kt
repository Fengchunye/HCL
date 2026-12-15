package top.haicube.hcl.data

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import java.io.File
import java.io.IOException
import java.util.UUID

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
) {
    val displayName: String
        get() = if (!enabled && name.endsWith(InstanceContentManager.DISABLED_SUFFIX)) {
            name.removeSuffix(InstanceContentManager.DISABLED_SUFFIX)
        } else {
            name
        }
}

class InstanceContentManager(private val context: Context) {
    fun list(instance: GameInstance, kind: InstanceContentKind): List<InstanceContentItem> {
        val directory = directory(instance, kind)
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
                )
            }
            .sortedBy { it.name.lowercase() }
            .toList()
    }

    fun setEnabled(
        instance: GameInstance,
        kind: InstanceContentKind,
        name: String,
        enabled: Boolean,
    ): String {
        if (!kind.canToggle) throw IOException("${kind.label}不支持启用或禁用")
        val directory = directory(instance, kind)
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

    fun delete(instance: GameInstance, kind: InstanceContentKind, name: String) {
        val directory = directory(instance, kind)
        val target = child(directory, name) ?: throw IOException("文件名无效")
        if (!target.exists()) throw IOException("文件不存在：$name")
        val removed = if (target.isDirectory) target.deleteRecursively() else target.delete()
        if (!removed) throw IOException("无法删除：$name")
    }

    fun import(instance: GameInstance, kind: InstanceContentKind, uri: Uri): String {
        if (!kind.canImport) throw IOException("${kind.label}不支持从文件导入")
        val rawName = queryDisplayName(uri)
        val name = sanitizeName(rawName)
        val extension = name.substringAfterLast('.', "").lowercase()
        if (extension !in kind.acceptedExtensions) {
            throw IOException(
                "请选择 ${kind.acceptedExtensions.joinToString(" / ") { ".$it" }} 文件",
            )
        }
        val directory = directory(instance, kind)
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

    fun directory(instance: GameInstance, kind: InstanceContentKind): File {
        return File(InstancePaths.directory(context, instance), kind.folder).apply { mkdirs() }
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
    }
}
