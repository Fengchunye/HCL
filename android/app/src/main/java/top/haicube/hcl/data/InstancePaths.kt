package top.haicube.hcl.data

import android.content.Context
import java.io.File

object InstancePaths {
    private val SUB_DIRECTORIES = listOf(
        "mods",
        "resourcepacks",
        "shaderpacks",
        "saves",
        "config",
    )

    fun root(context: Context): File {
        val base = context.getExternalFilesDir(null) ?: context.filesDir
        return File(base, "instances")
    }

    /** Core game files (versions/libraries/assets) always stay per-instance. */
    fun directory(context: Context, instance: GameInstance): File = File(root(context), instance.id)

    /** Shared user-data directory used when version isolation is off. */
    fun sharedGameDirectory(context: Context): File = File(root(context), "_shared")

    /** Effective game-data directory (saves/mods/config/options) for [instance]. */
    fun gameDirectory(context: Context, instance: GameInstance, isolated: Boolean): File =
        if (isolated) directory(context, instance) else sharedGameDirectory(context)

    fun ensureCoreDirectory(context: Context, instance: GameInstance): File {
        return directory(context, instance).apply { mkdirs() }
    }

    fun ensureGameDirectory(context: Context, instance: GameInstance, isolated: Boolean): File {
        val directory = gameDirectory(context, instance, isolated)
        directory.mkdirs()
        SUB_DIRECTORIES.forEach { name ->
            File(directory, name).mkdirs()
        }
        return directory
    }

    fun installDirectory(
        context: Context,
        instance: GameInstance,
        projectType: String,
        isolated: Boolean,
    ): File? {
        val folder = when (projectType) {
            "mod" -> "mods"
            "resourcepack" -> "resourcepacks"
            "shader" -> "shaderpacks"
            else -> return null
        }
        return File(gameDirectory(context, instance, isolated), folder).apply { mkdirs() }
    }
}
