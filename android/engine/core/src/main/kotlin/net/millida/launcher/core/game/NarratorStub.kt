package net.millida.launcher.core.game

import java.io.File

/**
 * The phone has no flite library, and the game's narrator (the text2speech
 * library) ends the game at start without it. From text2speech 1.17.9 on
 * (Minecraft 1.20.5 and newer) that is what happens, so only a launch whose
 * libraries carry such a version gets the silent stand-in in front of it;
 * older libraries and games without one are left exactly as they are.
 */
object NarratorStub {
    private const val FIRST_BROKEN = "1.17.9"
    private val jarName = Regex("""^text2speech-(\d+(?:\.\d+)*)(?:[-.].*)?\.jar$""")

    /** The text2speech version among the class path entries, or null when there is none. */
    fun libraryVersion(classpath: List<File>): String? =
        classpath.firstNotNullOfOrNull { jarName.matchEntire(it.name)?.groupValues?.get(1) }

    fun needed(classpath: List<File>): Boolean =
        libraryVersion(classpath)?.let { compare(it, FIRST_BROKEN) >= 0 } ?: false

    internal fun compare(a: String, b: String): Int {
        val x = a.split('.').map { it.toIntOrNull() ?: 0 }
        val y = b.split('.').map { it.toIntOrNull() ?: 0 }
        for (i in 0 until maxOf(x.size, y.size)) {
            val c = (x.getOrElse(i) { 0 }).compareTo(y.getOrElse(i) { 0 })
            if (c != 0) return c
        }
        return 0
    }
}
