package top.haicube.hcl.desktop.game

import java.lang.management.ManagementFactory
import java.util.Locale

/**
 * Picks a conservative default game heap from the machine's physical memory.
 * The launcher does not expose a manual heap slider, matching HCL on Android.
 */
object AutoMemory {
    private const val FALLBACK_MB = 4096

    private val systemTotalMb: Long? by lazy {
        runCatching {
            val bean = ManagementFactory.getOperatingSystemMXBean() as? com.sun.management.OperatingSystemMXBean
            bean?.totalMemorySize?.takeIf { it > 0 }?.let { it / (1024L * 1024L) }
        }.getOrNull()
    }

    fun systemMemoryMb(): Long? = systemTotalMb

    fun recommendedMb(totalMb: Long? = systemTotalMb): Int {
        val total = totalMb?.takeIf { it > 0 } ?: return FALLBACK_MB
        val quarter = total / 4
        val rounded = ((quarter + 256) / 512) * 512
        return rounded.coerceIn(1024, 8192).toInt()
    }

    fun formatMb(mb: Int): String {
        val gb = mb / 1024f
        return if (mb % 1024 == 0) {
            "${mb / 1024} GB"
        } else {
            String.format(Locale.US, "%.1f GB", gb)
        }
    }
}
