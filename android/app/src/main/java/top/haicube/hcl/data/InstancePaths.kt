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

    fun directory(context: Context, instance: GameInstance): File {
        return File(root(context), instance.id)
    }

    fun ensure(context: Context, instance: GameInstance): File {
        val directory = directory(context, instance)
        directory.mkdirs()
        SUB_DIRECTORIES.forEach { name ->
            File(directory, name).mkdirs()
        }
        return directory
    }

    fun installDirectory(context: Context, instance: GameInstance, projectType: String): File? {
        val folder = when (projectType) {
            "mod" -> "mods"
            "resourcepack" -> "resourcepacks"
            "shader" -> "shaderpacks"
            else -> return null
        }
        return File(directory(context, instance), folder)
    }
}
