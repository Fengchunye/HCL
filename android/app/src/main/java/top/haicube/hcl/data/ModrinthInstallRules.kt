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

    fun loaderTag(loader: String): String? {
        return when (loader) {
            "Fabric" -> "fabric"
            "Forge" -> "forge"
            "NeoForge" -> "neoforge"
            else -> null
        }
    }
}
