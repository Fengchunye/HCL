package top.haicube.hcl.desktop

import com.sun.jna.Library
import com.sun.jna.Memory
import com.sun.jna.Native
import com.sun.jna.Pointer
import java.awt.Window

/** DWM decorations that AWT does not expose through normal window properties. */
object WindowEffects {
    private const val DWMWA_WINDOW_CORNER_PREFERENCE = 33
    private const val DWMWCP_ROUND = 2

    private interface DwmApi : Library {
        fun DwmSetWindowAttribute(
            hwnd: Pointer,
            attribute: Int,
            value: Pointer,
            valueSize: Int,
        ): Int
    }

    /**
     * Asks Windows 11 DWM to round the window frame. Older Windows versions
     * reject the attribute and simply keep the square frame.
     */
    fun applyRoundedCorners(window: Window): Boolean = runCatching {
        val api = Native.load("dwmapi", DwmApi::class.java)
        val value = Memory(4).apply { setInt(0, DWMWCP_ROUND) }
        api.DwmSetWindowAttribute(
            Native.getWindowPointer(window),
            DWMWA_WINDOW_CORNER_PREFERENCE,
            value,
            4,
        ) == 0
    }.getOrDefault(false)
}
