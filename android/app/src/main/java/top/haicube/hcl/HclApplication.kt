package top.haicube.hcl

import android.app.Application
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.time.Instant

class HclApplication : Application() {
    override fun onCreate() {
        super.onCreate()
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
