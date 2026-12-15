package net.millida.launcher.core.telemetry

import kotlinx.serialization.json.JsonPrimitive

/** One mark of a first start: a step began, passed a quarter of its way, ended or failed. */
data class BootMark(val data: Map<String, JsonPrimitive>, val durationMs: Long?, val ok: Boolean?)

/**
 * The steps between `app_start` and a game on the screen (runtime unpacking, loader, game files,
 * first frame), told to the server as `screen_view` with `screen` = `boot` (the server drops event
 * types it does not know, so this is the one type that passes). Without it 30-35% of installs had
 * an `app_start` and nothing after it, and nobody could say where they left.
 *
 * A step is marked when it begins, at 25/50/75 percent of its progress, and when it ends (with the
 * time it took) or fails (with a short code). Entering another step ends the previous one.
 */
class BootTrace(
    private val flow: String,
    private val now: () -> Long = System::currentTimeMillis,
    private val emit: (BootMark) -> Unit,
) {
    private var step: String? = null
    private var startedAt = 0L
    private var marked = 0
    private var announced = false

    /** A step that is over in a blink says nothing; one that takes a while is told from its start. */
    private fun announce(name: String) {
        if (announced) return
        announced = true
        emit(mark(name, "start", null, null, null))
    }

    @Synchronized
    fun enter(next: String, done: Long = 0, total: Long = 0) {
        if (step != next) {
            closeLocked(ok = true, code = null)
            step = next
            startedAt = now()
            marked = 0
            announced = false
        }
        if (total > 0) {
            val percent = (done.coerceIn(0, total) * 100 / total).toInt()
            val quarter = percent / 25
            if (quarter in 1..3 && quarter > marked) {
                marked = quarter
                announce(next)
                emit(mark(next, "progress", percent / 25 * 25, now() - startedAt, null))
            }
        }
    }

    @Synchronized
    fun finish() = closeLocked(ok = true, code = null)

    @Synchronized
    fun fail(error: Throwable) = closeLocked(ok = false, code = TelemetryPrivacy.errorCode(error.message ?: error.javaClass.simpleName))

    private fun closeLocked(ok: Boolean, code: String?) {
        val name = step ?: if (ok) return else "prepare"
        val hadStep = step != null
        val took = if (hadStep) now() - startedAt else null
        val quick = ok && !announced && (took ?: 0) < QUICK_MS
        step = null
        if (quick) return
        if (hadStep) announce(name)
        emit(mark(name, if (ok) "done" else "fail", null, took, ok, code))
    }

    private fun mark(name: String, phase: String, percent: Int?, ms: Long?, ok: Boolean?, code: String? = null): BootMark =
        BootMark(
            EventData().put("screen", "boot").put("flow", flow).put("step", name).put("phase", phase)
                .put("pct", percent).put("code", code).build(),
            ms,
            ok,
        )

    companion object {
        private const val QUICK_MS = 1_500L

        /** The first screen the player saw, with the time from the process start. */
        fun firstScreen(screen: String, sinceStartMs: Long): BootMark =
            BootMark(EventData().put("screen", "boot").put("flow", "app").put("step", "first_screen").put("phase", "done").put("view", screen).build(), sinceStartMs, true)
    }
}
