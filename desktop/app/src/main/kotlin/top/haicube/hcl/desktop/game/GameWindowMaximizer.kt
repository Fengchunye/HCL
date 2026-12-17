package top.haicube.hcl.desktop.game

import com.sun.jna.Pointer
import com.sun.jna.platform.win32.User32
import com.sun.jna.platform.win32.WinUser
import com.sun.jna.ptr.IntByReference

/**
 * Windows has no Minecraft launch flag for a maximized (rather than
 * fullscreen) game window. GLFW and SDL both expose a normal native window, so
 * ask the window manager to maximize the process' game window once it exists.
 */
object GameWindowMaximizer {
    private const val WATCH_MILLIS = 120_000L
    private const val POLL_MILLIS = 500L

    fun maximizeWhenReady(process: Process) {
        val pid = runCatching { process.pid().toInt() }.getOrNull() ?: return
        Thread({
            val handled = HashSet<Long>()
            val deadline = System.nanoTime() + WATCH_MILLIS * 1_000_000L
            while (process.isAlive && System.nanoTime() < deadline) {
                runCatching {
                    User32.INSTANCE.EnumWindows({ hwnd, _ ->
                        val handle = Pointer.nativeValue(hwnd.pointer)
                        if (handle != 0L && handle !in handled) {
                            val owner = IntByReference()
                            User32.INSTANCE.GetWindowThreadProcessId(hwnd, owner)
                            if (owner.value == pid && User32.INSTANCE.IsWindowVisible(hwnd)) {
                                val title = windowText(hwnd)
                                val className = className(hwnd)
                                if (isMinecraftWindow(title, className)) {
                                    User32.INSTANCE.ShowWindow(hwnd, WinUser.SW_MAXIMIZE)
                                    handled += handle
                                }
                            }
                        }
                        true
                    }, null)
                }
                Thread.sleep(POLL_MILLIS)
            }
        }, "hcl-game-window").apply {
            isDaemon = true
            start()
        }
    }

    private fun windowText(hwnd: com.sun.jna.platform.win32.WinDef.HWND): String {
        val buffer = CharArray(256)
        val length = User32.INSTANCE.GetWindowText(hwnd, buffer, buffer.size)
        return String(buffer, 0, length.coerceAtLeast(0))
    }

    private fun className(hwnd: com.sun.jna.platform.win32.WinDef.HWND): String {
        val buffer = CharArray(256)
        val length = User32.INSTANCE.GetClassName(hwnd, buffer, buffer.size)
        return String(buffer, 0, length.coerceAtLeast(0))
    }

    private fun isMinecraftWindow(title: String, className: String): Boolean {
        val name = title.lowercase()
        val cls = className.lowercase()
        return name.contains("minecraft") ||
            cls.startsWith("glfw") ||
            cls == "sdl_app" ||
            cls.startsWith("sdl_")
    }
}
