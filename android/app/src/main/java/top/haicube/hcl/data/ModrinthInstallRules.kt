package top.haicube.hcl.data

object ModrinthInstallRules {
    private val MODDED_LOADERS = setOf("Fabric", "Forge", "NeoForge")

    fun canInstall(projectType: String, instance: GameInstance): Boolean {
        return when (projectType) {
            "mod" -> instance.loader in MODDED_LOADERS
            "resourcepack" -> true
            "shader" -> instance.loader in MODDED_LOADERS
            else -> false
        }
    }

    fun canInstallVersion(
        projectType: String,
        instance: GameInstance,
        version: ModrinthVersion,
    ): Boolean {
        if (!canInstall(projectType, instance)) return false
        if (version.gameVersions.isNotEmpty() && instance.minecraftVersion !in version.gameVersions) {
            return false
        }
        if (projectType == "mod") {
            val loader = loaderTag(instance.loader) ?: return false
            if (version.loaders.isNotEmpty() && version.loaders.none { it.equals(loader, ignoreCase = true) }) {
                return false
            }
        }
        return true
    }

    fun loaderTag(loader: String): String? {
        return when (loader) {
            "Fabric" -> "fabric"
            "Forge" -> "forge"
            "NeoForge" -> "neoforge"
            else -> null
        }
    }
}
