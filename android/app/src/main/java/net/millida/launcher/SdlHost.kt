package net.millida.launcher

import android.app.Activity
import java.io.File

/**
 * HCM does not ship the SDL3 window layer yet. PackRuntime keeps the SDL
 * branches for the future; with sdl == null none of this is called.
 */
internal object SdlHost {
    fun attachActivity(activity: Activity) = Unit
    fun detachActivity(activity: Activity) = Unit
    fun onRelativeMouse(listener: ((Boolean) -> Unit)?) = Unit
    fun load(library: File, note: (String) -> Unit): String = ""
    fun surfaceChanged(
        @Suppress("UNUSED_PARAMETER") surface: android.view.Surface,
        @Suppress("UNUSED_PARAMETER") width: Int,
        @Suppress("UNUSED_PARAMETER") height: Int,
    ): Boolean = false
    fun surfaceDestroyed(): Boolean = false
    fun requestQuit(): Boolean = false
    fun windowShown(afterMs: Long): Boolean = false
}
