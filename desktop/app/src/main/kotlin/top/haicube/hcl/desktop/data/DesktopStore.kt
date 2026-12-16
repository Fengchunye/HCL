package top.haicube.hcl.desktop.data

import java.io.File
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

/**
 * Everything the desktop launcher owns: accounts, instances, settings and the
 * encrypted credential vault. Instance folders use the same layout as HCL on
 * Android, so a game directory can be moved between the two by hand.
 */
class DesktopStore(rootOverride: File? = null) {
    val root: File = rootOverride ?: defaultRoot()
    private val config = File(root, "desktop")
    val instanceRoot: File = File(root, "instances")
    val skinsDir: File = File(config, "skins")
    val javaDir: File = File(config, "java")
    val cacheDir: File = File(config, "cache")
    val logsDir: File = File(config, "logs")
    val vaultDir: File = File(config, "secrets")
    private val settingsFile = File(config, "settings.json")
    private val accountsFile = File(config, "accounts.json")
    private val instancesFile = File(config, "instances.json")
    private val windowFile = File(config, "window.json")
    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = true
        encodeDefaults = true
    }

    init {
        listOf(root, config, instanceRoot, skinsDir, javaDir, cacheDir, logsDir, vaultDir).forEach { it.mkdirs() }
    }

    fun loadSettings(): DesktopSettings = read(settingsFile, DesktopSettings()) { text ->
        json.decodeFromString(DesktopSettings.serializer(), text)
    }

    fun saveSettings(settings: DesktopSettings) {
        write(settingsFile, json.encodeToString(DesktopSettings.serializer(), settings))
    }

    fun loadAccounts(): List<DesktopAccount> = read(accountsFile, emptyList()) { text ->
        json.decodeFromString(ListSerializer(DesktopAccount.serializer()), text)
    }

    fun saveAccounts(accounts: List<DesktopAccount>) {
        write(accountsFile, json.encodeToString(ListSerializer(DesktopAccount.serializer()), accounts))
    }

    fun loadInstances(): List<DesktopInstance> = read(instancesFile, emptyList()) { text ->
        json.decodeFromString(ListSerializer(DesktopInstance.serializer()), text)
    }

    fun saveInstances(instances: List<DesktopInstance>) {
        write(instancesFile, json.encodeToString(ListSerializer(DesktopInstance.serializer()), instances))
    }

    fun loadWindowPosition(): DesktopWindowPosition? {
        if (!windowFile.isFile) return null
        return runCatching {
            json.decodeFromString(DesktopWindowPosition.serializer(), windowFile.readText(StandardCharsets.UTF_8))
        }.getOrNull()?.takeIf { it.x.isFinite() && it.y.isFinite() }
    }

    fun saveWindowPosition(x: Float, y: Float) {
        if (!x.isFinite() || !y.isFinite()) return
        write(windowFile, json.encodeToString(DesktopWindowPosition.serializer(), DesktopWindowPosition(x, y)))
    }

    fun instanceDir(instance: DesktopInstance): File =
        instance.gameDir.takeIf { it.isNotBlank() }?.let(::File) ?: File(instanceRoot, instance.id)

    /** True when the instance directory belongs to this HCL data root and can be deleted with the instance. */
    fun ownsInstanceDir(instance: DesktopInstance): Boolean {
        if (instance.gameDir.isBlank()) return true
        return runCatching {
            instanceDir(instance).canonicalFile.startsWith(instanceRoot.canonicalFile)
        }.getOrDefault(false)
    }

    fun ensureInstanceDir(instance: DesktopInstance): File {
        val directory = instanceDir(instance)
        directory.mkdirs()
        listOf("mods", "resourcepacks", "shaderpacks", "saves", "config").forEach { name ->
            File(directory, name).mkdirs()
        }
        return directory
    }

    fun skinFile(accountId: String): File =
        File(skinsDir, sha256(accountId).take(16) + ".png")

    fun removeSkin(accountId: String) {
        runCatching { skinFile(accountId).delete() }
    }

    private fun defaultRoot(): File {
        val override = System.getenv("HCL_DESKTOP_HOME")?.trim().orEmpty()
        if (override.isNotEmpty()) return File(override)
        val appData = System.getenv("APPDATA")?.trim().orEmpty()
        if (appData.isNotEmpty()) return File(appData, "HCL")
        return File(System.getProperty("user.home"), ".hcl")
    }

    private fun <T> read(file: File, fallback: T, decode: (String) -> T): T {
        if (!file.isFile) return fallback
        return try {
            decode(file.readText(StandardCharsets.UTF_8))
        } catch (_: Exception) {
            val broken = File(file.parentFile, file.name + ".broken")
            runCatching {
                Files.move(file.toPath(), broken.toPath(), StandardCopyOption.REPLACE_EXISTING)
            }
            fallback
        }
    }

    private fun write(file: File, text: String) {
        file.parentFile?.mkdirs()
        val temporary = File(file.parentFile, file.name + ".part")
        temporary.writeText(text, StandardCharsets.UTF_8)
        try {
            Files.move(
                temporary.toPath(),
                file.toPath(),
                StandardCopyOption.REPLACE_EXISTING,
                StandardCopyOption.ATOMIC_MOVE,
            )
        } catch (_: Exception) {
            Files.move(temporary.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING)
        }
    }

    private fun sha256(text: String): String =
        MessageDigest.getInstance("SHA-256").digest(text.toByteArray(StandardCharsets.UTF_8))
            .joinToString("") { byte -> "%02x".format(byte) }
}
