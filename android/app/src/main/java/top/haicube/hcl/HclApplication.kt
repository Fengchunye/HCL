package top.haicube.hcl

import android.app.ActivityManager
import android.app.Application
import net.millida.launcher.core.packs.PhoneFit
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.time.Instant

class HclApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        // Enable Java 8-era versions, including the legacy window layer and
        // pre-1.13 Forge install path that the runtime exposes behind PhoneFit.
        PhoneFit.wire(
            legacyRuntime = { true },
            deviceTotalMb = {
                val manager = getSystemService(ActivityManager::class.java)
                val info = ActivityManager.MemoryInfo()
                manager.getMemoryInfo(info)
                (info.totalMem / (1024L * 1024L)).toInt()
            },
        )
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            runCatching {
                val directory = File(filesDir, "crash").apply { mkdirs() }
                val stack = StringWriter().also { writer ->
                    throwable.printStackTrace(PrintWriter(writer))
                }.toString()
                File(directory, "crash-${System.currentTimeMillis()}.log").writeText(
                    buildString {
                        appendLine("HCL crash")
                        appendLine("time: ${Instant.now()}")
                        appendLine("package: $packageName")
                        appendLine("thread: ${thread.name}")
                        appendLine()
                        append(stack)
                    },
                )
                // Keep the newest ten crash files so the diagnostic export stays small.
                directory.listFiles()
                    ?.filter { it.isFile }
                    ?.sortedByDescending { it.name }
                    ?.drop(10)
                    ?.forEach { it.delete() }
            }
            previous?.uncaughtException(thread, throwable)
        }
    }
}
