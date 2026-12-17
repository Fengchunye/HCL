package top.haicube.hcl.desktop.game

import com.sun.jna.platform.win32.Kernel32
import com.sun.jna.platform.win32.WinNT
import top.haicube.hcl.desktop.data.PROCESS_PRIORITY_ABOVE_NORMAL
import top.haicube.hcl.desktop.data.PROCESS_PRIORITY_BELOW_NORMAL
import top.haicube.hcl.desktop.data.PROCESS_PRIORITY_HIGH

/**
 * Applies the optional Windows process priority after Minecraft starts.
 * High (but not real-time) priority only needs access to our own child process.
 */
object GameProcessPriority {
    fun apply(process: Process, priority: String) {
        val priorityClass = when (priority) {
            PROCESS_PRIORITY_BELOW_NORMAL -> Kernel32.BELOW_NORMAL_PRIORITY_CLASS
            PROCESS_PRIORITY_ABOVE_NORMAL -> Kernel32.ABOVE_NORMAL_PRIORITY_CLASS
            PROCESS_PRIORITY_HIGH -> Kernel32.HIGH_PRIORITY_CLASS
            else -> return
        }
        runCatching {
            val pid = process.pid().toInt()
            val handle = Kernel32.INSTANCE.OpenProcess(
                WinNT.PROCESS_SET_INFORMATION,
                false,
                pid,
            ) ?: return
            try {
                Kernel32.INSTANCE.SetPriorityClass(handle, priorityClass)
            } finally {
                Kernel32.INSTANCE.CloseHandle(handle)
            }
        }
    }
}
