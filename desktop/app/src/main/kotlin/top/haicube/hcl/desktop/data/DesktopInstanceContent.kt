package top.haicube.hcl.desktop.data

import java.io.File
import java.io.IOException
import java.util.UUID

enum class DesktopInstanceContentKind(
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

data class DesktopInstanceContentItem(
    val name: String,
    val enabled: Boolean,
    val isDirectory: Boolean,
    val size: Long,
    val modifiedAt: Long,
) {
    val displayName: String
        get() = if (!enabled && name.endsWith(DesktopInstanceContentManager.DISABLED_SUFFIX)) {
            name.removeSuffix(DesktopInstanceContentManager.DISABLED_SUFFIX)
        } else {
            name
        }
}

object DesktopInstanceContentManager {
    const val DISABLED_SUFFIX = ".disabled"

    fun list(instanceDir: File, kind: DesktopInstanceContentKind): List<DesktopInstanceContentItem> {
        val directory = directory(instanceDir, kind)
        return directory.listFiles().orEmpty().asSequence()
            .filterNot { it.name.startsWith(".") }
            .filter { file ->
                when (kind) {
                    DesktopInstanceContentKind.MOD -> file.isFile
                    DesktopInstanceContentKind.SAVE -> file.isDirectory
                    DesktopInstanceContentKind.SHADER,
                    DesktopInstanceContentKind.RESOURCEPACK -> true
                }
            }
            .map { file ->
                DesktopInstanceContentItem(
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
        instanceDir: File,
        kind: DesktopInstanceContentKind,
        name: String,
        enabled: Boolean,
    ) {
        if (!kind.canToggle) throw IOException("${kind.label}不支持启用或禁用")
        val directory = directory(instanceDir, kind)
        val source = child(directory, name) ?: throw IOException("文件名无效")
        if (!source.exists()) throw IOException("文件不存在：$name")
        val wasEnabled = !name.endsWith(DISABLED_SUFFIX)
        if (wasEnabled == enabled) return
        val targetName = if (enabled) name.removeSuffix(DISABLED_SUFFIX) else name + DISABLED_SUFFIX
        if (targetName.isBlank()) throw IOException("文件名无效")
        val target = child(directory, targetName) ?: throw IOException("文件名无效")
        if (target.exists()) throw IOException("同名文件已存在：$targetName")
        if (!source.renameTo(target)) throw IOException("无法重命名：$name")
    }

    fun delete(instanceDir: File, kind: DesktopInstanceContentKind, name: String) {
        val directory = directory(instanceDir, kind)
        val target = child(directory, name) ?: throw IOException("文件名无效")
        if (!target.exists()) throw IOException("文件不存在：$name")
        val deleted = if (target.isDirectory) target.deleteRecursively() else target.delete()
        if (!deleted) throw IOException("无法删除：$name")
    }

    fun import(
        instanceDir: File,
        kind: DesktopInstanceContentKind,
        sourceFile: File,
    ): String {
        if (!kind.canImport) throw IOException("${kind.label}不支持从文件导入")
        if (!sourceFile.isFile) throw IOException("所选文件不存在")
        val name = sanitizeName(sourceFile.name)
        val extension = name.substringAfterLast('.', "").lowercase()
        if (extension !in kind.acceptedExtensions) {
            throw IOException(
                "请选择 ${kind.acceptedExtensions.joinToString(" / ") { ".$it" }} 文件",
            )
        }
        val directory = directory(instanceDir, kind)
        val destination = child(directory, name) ?: throw IOException("文件名无效")
        val temp = File(directory, ".hcl-import-${UUID.randomUUID()}.part")
        try {
            sourceFile.inputStream().use { input ->
                temp.outputStream().use { output -> input.copyTo(output) }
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

    fun directory(instanceDir: File, kind: DesktopInstanceContentKind): File =
        File(instanceDir, kind.folder).apply { mkdirs() }

    private fun child(directory: File, name: String): File? {
        if (name.isBlank() || name.contains('/') || name.contains('\\') || name == "." || name == "..") {
            return null
        }
        val file = File(directory, name)
        return if (file.parentFile?.canonicalFile == directory.canonicalFile) file else null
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
}
