package top.haicube.hcm.game

import android.app.Activity
import android.app.ActivityManager
import android.content.Context
import android.content.pm.ActivityInfo
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.os.Process
import android.util.Log
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import net.millida.launcher.core.GameLayout
import net.millida.launcher.core.account.GameSession
import net.millida.launcher.core.account.OfflineAuth
import net.millida.launcher.core.http.Downloader
import net.millida.launcher.core.http.TransferProgress
import net.millida.launcher.core.install.GameInstaller
import net.millida.launcher.core.install.InstallStage
import net.millida.launcher.core.launch.LaunchRequest
import net.millida.launcher.core.launch.LaunchSpecBuilder
import net.millida.launcher.core.loader.MetaLoaderInstaller
import net.millida.launcher.core.mojang.VersionResolver
import net.millida.launcher.core.runtime.JavaRequirement
import net.millida.launcher.core.runtime.RuntimeInstaller
import net.millida.launcher.core.runtime.runtimeManifestUrl
import net.millida.launcher.runtime.GameKeepAliveService
import net.millida.launcher.runtime.GameRunner
import net.millida.launcher.runtime.GameSurfaceView

/**
 * First-stage game host. The real JVM and GL surface live in a separate
 * process (see the manifest): the Java VM can be created only once per
 * process, and its signal handlers must not share a process with the launcher.
 *
 * The UI is deliberately minimal while the engine wiring is new: a game
 * surface plus a status overlay. HCM's instance files are used as a Millida
 * [GameLayout] root, so the existing per-instance downloads stay valid.
 */
class GameActivity : Activity() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var surfaceView: GameSurfaceView
    private lateinit var overlay: LinearLayout
    private lateinit var statusView: TextView
    private lateinit var backButton: Button

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_USER_LANDSCAPE
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        hideSystemBars()

        val root = FrameLayout(this).apply { setBackgroundColor(Color.BLACK) }
        surfaceView = GameSurfaceView(this)
        root.addView(
            surfaceView,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT,
            ),
        )

        val density = resources.displayMetrics.density
        val padding = (24f * density).toInt()
        overlay = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(Color.argb(235, 0, 0, 0))
            setPadding(padding, padding, padding, padding)
        }
        statusView = TextView(this).apply {
            setTextColor(Color.WHITE)
            textSize = 16f
        }
        backButton = Button(this).apply {
            text = "返回"
            visibility = View.GONE
            setOnClickListener { finish() }
        }
        overlay.addView(statusView)
        overlay.addView(backButton)
        root.addView(
            overlay,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT,
            ),
        )
        setContentView(root)

        val instanceDir = intent.getStringExtra(EXTRA_INSTANCE_DIR).orEmpty()
        val versionId = intent.getStringExtra(EXTRA_VERSION_ID).orEmpty()
        val instanceName = intent.getStringExtra(EXTRA_INSTANCE_NAME).orEmpty()
        val nick = intent.getStringExtra(EXTRA_NICK).orEmpty()
        val loader = intent.getStringExtra(EXTRA_LOADER).orEmpty().ifBlank { "Vanilla" }
        val loaderVersion = intent.getStringExtra(EXTRA_LOADER_VERSION).orEmpty()
        if (instanceDir.isBlank() || versionId.isBlank() || nick.isBlank()) {
            showError("启动参数不完整。")
            return
        }

        statusView.text = "准备启动 ${instanceName.ifBlank { versionId }}"
        scope.launch {
            launchGame(
                instanceDir = File(instanceDir),
                versionId = versionId,
                nick = nick,
                loader = loader,
                loaderVersion = loaderVersion,
            )
        }
    }

    private suspend fun launchGame(
        instanceDir: File,
        versionId: String,
        nick: String,
        loader: String,
        loaderVersion: String,
    ) {
        try {
            // Game files stay in HCM's visible per-instance directory. The
            // Java machine, its native libraries and renderers must live on
            // internal storage: Android's linker namespace refuses to dlopen
            // them from /storage/emulated/0/Android/data.
            val gameLayout = GameLayout(instanceDir)
            val engineLayout = GameLayout(File(filesDir, "engine")).also { it.ensure() }
            val downloader = Downloader()
            val runner = GameRunner(applicationContext, engineLayout)
            // The process ABI is what matters. Build.SUPPORTED_ABIS on an
            // x86_64 image with the ARM native bridge includes arm64-v8a as a
            // secondary ABI; using arm64 runtime packs there fails in the
            // linker. nativeLibraryDir names the ABI the package manager
            // actually loaded for this process.
            val abi = abiFromNativeLibraryDir(applicationInfo.nativeLibraryDir)
                ?: Build.SUPPORTED_ABIS.firstOrNull().orEmpty()
            if (abi != "arm64-v8a") {
                showError(
                    "当前设备架构是 $abi。\n" +
                        "首个引擎接入版本只支持 arm64-v8a 真机；x86_64 模拟器无法运行 Minecraft 的 Android 运行时。",
                )
                return
            }

            val resolver = VersionResolver(gameLayout, downloader)
            val installer = GameInstaller(gameLayout, downloader, resolver)

            val actualVersionId = when (loader) {
                "Vanilla" -> versionId
                "Fabric" -> {
                    if (loaderVersion.isBlank()) {
                        showError("Fabric 实例缺少加载器版本。")
                        return
                    }
                    postStatus("获取 Fabric 加载器配置…")
                    withContext(Dispatchers.IO) {
                        MetaLoaderInstaller.fabric(gameLayout, downloader)
                            .install(versionId, loaderVersion)
                    }
                }
                else -> {
                    showError("${loader} 实例的启动尚未接入；当前支持原版与 Fabric。")
                    return
                }
            }

            postStatus("读取版本描述…")
            val resolved = withContext(Dispatchers.IO) { resolver.resolve(actualVersionId) }
            if (resolved.sdlWindow) {
                showError(
                        "Minecraft $actualVersionId 需要 SDL3 窗口层。\n" +
                        "当前接入的是 GLFW 路径，SDL3 版本（Minecraft 26.3 及以后）暂不能启动；" +
                        "请先用 1.21.11 或更早的原版版本测试。",
                )
                return
            }
            if (resolved.javaMajor <= 8) {
                showError(
                    "Minecraft $actualVersionId 使用 Java 8。\n" +
                        "HCM 当前接入的是面向 Java 17+ 的简化窗口层；Java 8 旧版" +
                        "（一般为 1.16.5 及更早）启动所需的 Millida 原生窗口层尚未接入。\n" +
                        "请先用 Minecraft 1.17–1.21.11 的原版实例测试。",
                )
                return
            }

            postStatus("检查游戏文件…")
            withContext(Dispatchers.IO) {
                installer.install(actualVersionId) { stage -> reportInstallStage(stage) }
            }

            val requirement = JavaRequirement.of(resolved.javaMajor, resolved.mainClass)
            postStatus("准备运行时组件（Java ${requirement.minimum}）…")
            val runtimeInstaller = RuntimeInstaller(engineLayout, downloader, runtimeManifestUrl(abi))
            val runtime = runtimeInstaller.install(
                javaMajor = requirement.minimum,
                abi = abi,
                rendererId = null,
                javaMaximum = requirement.maximum,
            ) { transfer -> reportTransfer("下载运行时组件", transfer) }

            postStatus("生成启动参数…")
            val heapMb = heapSizeMb()
            val session = GameSession(
                nick = nick,
                uuid = OfflineAuth.offlineUuid(nick),
                accessToken = "",
            )
            val windowWidth = surfaceView.width.takeIf { it > 0 } ?: 1280
            val windowHeight = surfaceView.height.takeIf { it > 0 } ?: 720
            val spec = LaunchSpecBuilder(gameLayout).build(
                LaunchRequest(
                    version = resolved,
                    session = session,
                    gameDir = instanceDir,
                    memoryMb = heapMb,
                    windowWidth = windowWidth,
                    windowHeight = windowHeight,
                    launcherName = "HCM",
                    launcherVersion = appVersionName(),
                ),
            )

            withContext(Dispatchers.Main.immediate) {
                postStatus("启动游戏…")
                overlay.visibility = View.GONE
                surfaceView.requestFocus()
                GameKeepAliveService.start(applicationContext, "HCM：Minecraft 正在运行")
            }
            val logFile = File(gameLayout.logs, "hcm-game.log").apply {
                parentFile?.mkdirs()
            }
            val ok = runner.start(spec, runtime, heapMb, logFile)
            GameKeepAliveService.stop(applicationContext)
            if (ok) {
                showResult("游戏已退出。")
            } else {
                showResult("游戏异常退出。\n日志：${logFile.absolutePath}")
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Throwable) {
            Log.e(TAG, "Minecraft launch failed", error)
            showError("启动失败：${error.message ?: error.javaClass.simpleName}\n日志目录：${File(instanceDir, "logs").absolutePath}")
        }
    }

    private fun reportInstallStage(stage: InstallStage) {
        when (stage) {
            is InstallStage.Meta -> postStatus("读取版本描述…")
            is InstallStage.Client -> reportTransfer("下载客户端", stage.progress)
            is InstallStage.Libraries -> reportTransfer("下载依赖库", stage.progress)
            is InstallStage.Assets -> reportTransfer("下载游戏资源", stage.progress)
            InstallStage.Done -> postStatus("游戏文件就绪…")
        }
    }

    private fun reportTransfer(label: String, progress: TransferProgress) {
        val percent = if (progress.totalBytes > 0) {
            ((progress.doneBytes * 100) / progress.totalBytes).toInt().coerceIn(0, 100)
        } else {
            null
        }
        postStatus(if (percent != null) "$label… $percent%" else "$label…")
    }

    private fun postStatus(message: String) {
        runOnUiThread {
            if (!isDestroyed) statusView.text = message
        }
    }

    private fun showError(message: String) {
        runOnUiThread {
            if (isDestroyed) return@runOnUiThread
            GameKeepAliveService.stop(applicationContext)
            overlay.visibility = View.VISIBLE
            statusView.text = message
            backButton.visibility = View.VISIBLE
        }
    }

    private fun showResult(message: String) {
        runOnUiThread {
            if (isDestroyed) return@runOnUiThread
            overlay.visibility = View.VISIBLE
            statusView.text = message
            backButton.visibility = View.VISIBLE
        }
    }

    private fun heapSizeMb(): Int {
        val manager = getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val info = ActivityManager.MemoryInfo()
        manager.getMemoryInfo(info)
        val totalMb = (info.totalMem / (1024L * 1024L)).toInt()
        return when {
            totalMb >= 8192 -> 2048
            totalMb >= 6144 -> 1536
            else -> 1024
        }
    }

    private fun appVersionName(): String = runCatching {
        packageManager.getPackageInfo(packageName, 0).versionName.orEmpty()
    }.getOrDefault("")

    private fun abiFromNativeLibraryDir(path: String?): String? = when (File(path.orEmpty()).name) {
        "arm64" -> "arm64-v8a"
        "arm" -> "armeabi-v7a"
        "x86_64" -> "x86_64"
        "x86" -> "x86"
        else -> null
    }

    private fun hideSystemBars() {
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(WindowInsetsCompat.Type.systemBars())
    }

    override fun onDestroy() {
        scope.cancel()
        val leaving = isFinishing
        if (leaving) {
            GameKeepAliveService.stop(applicationContext)
        }
        super.onDestroy()
        if (leaving) {
            // The JVM cannot be created twice in one process. End the game
            // process with its screen so the next launch starts cleanly.
            Process.killProcess(Process.myPid())
        }
    }

    companion object {
        private const val TAG = "HCM-Game"
        const val EXTRA_INSTANCE_DIR = "hcm.instance.dir"
        const val EXTRA_VERSION_ID = "hcm.version.id"
        const val EXTRA_INSTANCE_NAME = "hcm.instance.name"
        const val EXTRA_NICK = "hcm.account.nick"
        const val EXTRA_LOADER = "hcm.loader"
        const val EXTRA_LOADER_VERSION = "hcm.loader.version"
    }
}
