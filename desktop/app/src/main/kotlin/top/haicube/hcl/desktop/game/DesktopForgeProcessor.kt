package top.haicube.hcl.desktop.game

import java.io.File
import java.io.IOException
import java.util.jar.JarEntry
import java.util.jar.JarOutputStream
import java.util.zip.ZipFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import net.millida.launcher.core.GameLayout
import net.millida.launcher.core.loader.ForgePlanFile
import net.millida.launcher.core.loader.ForgeProcessorPlan
import net.millida.launcher.core.loader.ForgeProcessorRunner
import net.millida.launcher.processors.ProcessorDriver

private data class ProcessorStatus(
    val done: Int = 0,
    val total: Int = 0,
    val current: String = "",
    val finished: Boolean = false,
    val failure: String? = null,
)

private fun readProcessorStatus(lines: List<String>): ProcessorStatus {
    var state = ProcessorStatus()
    for (line in lines) {
        val parts = line.trim().split(' ', limit = 4)
        when (parts.firstOrNull()) {
            "start" -> {
                state = state.copy(
                    done = (parts.getOrNull(1)?.toIntOrNull() ?: 1) - 1,
                    total = parts.getOrNull(2)?.toIntOrNull() ?: state.total,
                    current = parts.getOrNull(3).orEmpty(),
                )
            }
            "skip", "done" -> {
                state = state.copy(
                    done = parts.getOrNull(1)?.toIntOrNull() ?: state.done,
                    total = parts.getOrNull(2)?.toIntOrNull() ?: state.total,
                )
            }
            "ok" -> state = state.copy(finished = true)
            "fail" -> state = state.copy(
                finished = true,
                failure = line.trim().removePrefix("fail").trim().ifEmpty { "无说明" },
            )
        }
    }
    return state
}

/**
 * Runs the Forge/NeoForge patch steps in a normal Windows Java process. The
 * driver jar bundled as a resource is compiled for Java 8, so old loaders work
 * with the oldest game Java instead of requiring the UI runtime.
 */
class DesktopForgeProcessorRunner(
    private val java: JavaRuntime,
    private val layout: GameLayout,
    private val heapMb: Int = 1536,
) : ForgeProcessorRunner {
    override suspend fun run(
        plan: ForgeProcessorPlan,
        onStep: (done: Int, total: Int) -> Unit,
    ) = withContext(Dispatchers.IO) {
        if (plan.jobs.isEmpty()) return@withContext
        val work = File(File(layout.caches, "loaders"), "${plan.versionId}-desktop-run")
        work.deleteRecursively()
        work.mkdirs()
        val planFile = File(work, "plan.bin")
        val statusFile = File(work, "status.txt")
        val log = File(layout.logs, "install-${plan.versionId}.log")
        log.parentFile?.mkdirs()
        val driver = File(work, "millida-processors.jar")
        createDriverJar(driver)
        ForgePlanFile.write(plan, planFile)
        val command = listOf(
            java.launchExecutable.absolutePath,
            "-Djava.class.path=${driver.absolutePath}",
            "-Djava.library.path=${File(java.home, "bin").absolutePath}",
            "-Djava.io.tmpdir=${work.absolutePath}",
            "-Duser.home=${work.absolutePath}",
            "-Djava.awt.headless=true",
            "-XX:+UseSerialGC",
            "-Xmx${heapMb}M",
            "net.millida.launcher.processors.ProcessorDriver",
            planFile.absolutePath,
            statusFile.absolutePath,
        )
        val process = try {
            ProcessBuilder(command)
                .directory(work)
                .redirectErrorStream(true)
                .redirectOutput(log)
                .start()
        } catch (error: IOException) {
            work.deleteRecursively()
            throw IOException("无法启动 Forge 安装程序：${error.message}", error)
        }
        try {
            val deadline = System.currentTimeMillis() + RUN_LIMIT_MS
            var lastDone = -1
            while (true) {
                val state = readProcessorStatus(
                    if (statusFile.isFile) runCatching { statusFile.readLines() }.getOrDefault(emptyList()) else emptyList(),
                )
                if (state.done != lastDone) {
                    lastDone = state.done
                    onStep(state.done, state.total.takeIf { it > 0 } ?: plan.jobs.size)
                }
                if (state.finished) {
                    val exit = process.waitFor()
                    if (!state.failure.isNullOrBlank()) {
                        throw IOException("加载器安装失败：${state.failure}。日志：${log.name}")
                    }
                    if (exit != 0) throw IOException("加载器安装程序退出代码 $exit。日志：${log.name}")
                    return@withContext
                }
                if (!process.isAlive) {
                    delay(150)
                    val finalState = readProcessorStatus(
                        if (statusFile.isFile) runCatching { statusFile.readLines() }.getOrDefault(emptyList()) else emptyList(),
                    )
                    if (finalState.finished) {
                        if (!finalState.failure.isNullOrBlank()) {
                            throw IOException("加载器安装失败：${finalState.failure}。日志：${log.name}")
                        }
                        return@withContext
                    }
                    throw IOException("加载器安装程序提前退出（代码 ${process.exitValue()}）。日志：${log.name}")
                }
                if (System.currentTimeMillis() > deadline) {
                    throw IOException("加载器安装超时。日志：${log.name}")
                }
                delay(250)
            }
        } finally {
            if (process.isAlive) process.destroyForcibly()
            work.deleteRecursively()
        }
    }

    private companion object {
        const val RUN_LIMIT_MS = 40 * 60_000L
    }

    /**
     * The processor driver is compiled for Java 8. A packaged launcher may merge
     * it into a newer multi-class jar, so copy just its class files into a clean
     * driver jar; the old game Java then never has to load the launcher's own
     * newer classes.
     */
    private fun createDriverJar(target: File) {
        val source = try {
            File(ProcessorDriver::class.java.protectionDomain.codeSource.location.toURI())
        } catch (error: Exception) {
            throw IOException("无法定位 Forge 安装驱动程序", error)
        }
        JarOutputStream(target.outputStream().buffered()).use { jar ->
            if (source.isDirectory) {
                val base = File(source, "net/millida/launcher/processors")
                if (!base.isDirectory) throw IOException("找不到 Forge 安装驱动程序类文件")
                base.walkTopDown().filter { it.isFile }.forEach { file ->
                    val name = "net/millida/launcher/processors/" + file.relativeTo(base).path.replace('\\', '/')
                    jar.putNextEntry(JarEntry(name))
                    file.inputStream().use { it.copyTo(jar) }
                    jar.closeEntry()
                }
            } else if (source.isFile) {
                ZipFile(source).use { zip ->
                    zip.entries().asSequence()
                        .filter { !it.isDirectory && it.name.startsWith("net/millida/launcher/processors/") }
                        .forEach { entry ->
                            jar.putNextEntry(JarEntry(entry.name))
                            zip.getInputStream(entry).use { it.copyTo(jar) }
                            jar.closeEntry()
                        }
                }
            } else {
                throw IOException("无法读取 Forge 安装驱动程序")
            }
        }
    }
}
