package net.millida.launcher.core.runtime

import kotlinx.serialization.Serializable
import net.millida.launcher.core.mojang.VersionManifest

/**
 * The server's say on which game versions a phone should be offered, read from the runtime
 * manifest as `"phoneVersions": {"default": "26.2", "risky": ["26.3", "26.4*"]}`. Both keys are optional.
 * [risky] present (even empty) replaces the built-in rule (RenderPearl), so the server can both
 * mark a version and clear one; a trailing `*` matches a prefix.
 */
@Serializable
data class PhoneVersionRules(
    val default: String = "",
    /** The version a phone under 4.5 GB starts with; the built-in [PhoneVersions.LOW_RAM_DEFAULT] when empty. */
    val lowRamDefault: String = "",
    val risky: List<String>? = null,
)

/**
 * Which version a new build on a phone starts with. The newest release is not always playable:
 * RenderPearl versions (26.3+) show a black screen on most phones, so they stay in the list
 * but are never the preselected one.
 */
class PhoneVersions(private val rules: PhoneVersionRules? = null, private val lowRam: Boolean = false) {

    fun isRisky(id: String, releaseTime: String = ""): Boolean {
        val listed = rules?.risky ?: return GamePipeline.isRenderPearl(id, releaseTime)
        val version = id.trim()
        return listed.any { entry ->
            val pattern = entry.trim()
            when {
                pattern.isEmpty() -> false
                pattern.endsWith("*") -> version.startsWith(pattern.dropLast(1))
                else -> version == pattern
            }
        }
    }

    /** Newest release that is not risky; the server's default wins when that version exists. */
    fun recommended(versions: List<VersionManifest.ManifestEntry>): VersionManifest.ManifestEntry? {
        val releases = versions.filter { it.type == "release" }
        lowRamWanted()?.let { low -> releases.firstOrNull { it.id == low }?.let { return it } }
        val wanted = rules?.default?.trim().orEmpty()
        if (wanted.isNotEmpty()) releases.firstOrNull { it.id == wanted }?.let { return it }
        return releases.firstOrNull { !isRisky(it.id, it.releaseTime.ifEmpty { it.time }) } ?: releases.firstOrNull()
    }

    /** The same for bare ids (a catalogue item's versions), newest number first. */
    fun recommendedId(ids: List<String>, newest: Comparator<String>): String? {
        val sorted = ids.map { it.trim() }.sortedWith(newest.reversed())
        lowRamWanted()?.takeIf { it in sorted }?.let { return it }
        val wanted = rules?.default?.trim().orEmpty()
        if (wanted.isNotEmpty() && wanted in sorted) return wanted
        return sorted.firstOrNull { !isRisky(it) } ?: sorted.firstOrNull()
    }

    private fun lowRamWanted(): String? =
        if (!lowRam) null else rules?.lowRamDefault?.trim()?.takeIf { it.isNotEmpty() } ?: LOW_RAM_DEFAULT

    companion object {
        val DEFAULT = PhoneVersions()

        /**
         * 06-12.12.2026, phones up to 4 GB, 600 installs: a run of 10+ minutes on 1.21.11 in 29-34% of
         * launches with 10% (vanilla) and 16% (Fabric) crashes, against 16-21% and 23-24% on 26.2,
         * the default of everyone else, and 14-20% crashes on 26.3. 1.21.11 vanilla crashes least.
         */
        const val LOW_RAM_DEFAULT = "1.21.11"
    }
}
