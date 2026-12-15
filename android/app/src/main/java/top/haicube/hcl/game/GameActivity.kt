package top.haicube.hcl.game

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.res.ColorStateList
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.os.Process
import android.util.Log
import android.view.Gravity
import android.view.Surface
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import java.io.File
import java.time.Instant
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import net.millida.launcher.AndroidProcessorRunner
import net.millida.launcher.PackInputSink
import net.millida.launcher.PackRuntime
import net.millida.launcher.SdlHost
import net.millida.launcher.SdlInputSink
import net.millida.launcher.core.GameLayout
import net.millida.launcher.core.account.GameSession
import net.millida.launcher.core.account.OfflineAuth
import net.millida.launcher.core.http.Downloader
import net.millida.launcher.core.http.DownloadSource
import net.millida.launcher.core.http.TransferProgress
import net.millida.launcher.core.hud.HudKeys
import net.millida.launcher.core.install.GameInstaller
import net.millida.launcher.core.install.InstallStage
import net.millida.launcher.core.launch.LaunchRequest
import net.millida.launcher.core.launch.LaunchSpecBuilder
import net.millida.launcher.core.loader.MetaLoaderInstaller
import net.millida.launcher.core.loader.ForgeFamilyInstaller
import net.millida.launcher.core.loader.ForgeInstallStep
import net.millida.launcher.core.loader.ForgeLaunch
import net.millida.launcher.core.mojang.VersionResolver
import net.millida.launcher.core.runtime.InstalledSdl
import net.millida.launcher.core.runtime.InstalledRuntime
import net.millida.launcher.core.runtime.JavaRequirement
import net.millida.launcher.core.runtime.DeviceGraphics
import net.millida.launcher.core.runtime.PhoneJvmArgs
import net.millida.launcher.core.runtime.RendererChoice
import net.millida.launcher.core.runtime.RendererVerdict
import net.millida.launcher.core.runtime.RuntimeInstaller
import net.millida.launcher.core.runtime.runtimeManifestUrl
import net.millida.launcher.runtime.GameInputSink
import net.millida.launcher.runtime.GameKeepAliveService
import net.millida.launcher.runtime.GameSurfaceView
import org.lwjgl.glfw.CallbackBridge
import top.haicube.hcl.util.DiagnosticExporter
import top.haicube.hcl.MainActivity

/**
 * First-stage game host. The real JVM and GL surface live in a separate
 * process (see the manifest): the Java VM can be created only once per
 * process, and its signal handlers must not share a process with the launcher.
 *
 * The UI is a game surface, a status overlay and an initial touch HUD. HCL's
 * instance files are used as a Millida [GameLayout] root, so the existing
 * per-instance downloads stay valid.
 */
class GameActivity : ComponentActivity() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var surfaceView: GameSurfaceView
    private lateinit var overlay: LinearLayout
    private lateinit var statusView: TextView
    private lateinit var backButton: Button
    private lateinit var shareButton: Button
    private lateinit var loadingView: ProgressBar
    private lateinit var controlsView: ComposeView
    private val surfaceReady = CompletableDeferred<Unit>()
    private val grabbed = MutableStateFlow(false)
    private var runtimeSurface: Surface? = null
    private var runtimeWidth = 0
    private var runtimeHeight = 0
    private var packRuntime: PackRuntime? = null
    private var packPrepared = false
    @Volatile
    private var sdlWindow = false
    @Volatile
    private var gameRunning = false
    private var inputSyncJob: Job? = null
    private var activeInstanceDir: String? = null
    private var lastFailureMessage: String? = null

    /**
     * The surface, the HUD and the back button are built before the version
     * is known, so they keep this one sink: it forwards to SDL3 for a version
     * that opens its window through SDL and to the ready-made GLFW layer
     * otherwise.
     */
    private val inputSink: GameInputSink = object : GameInputSink {
        private fun target(): GameInputSink = if (sdlWindow) SdlInputSink else PackInputSink

        override fun key(code: Int, scancode: Int, pressed: Boolean) = target().key(code, scancode, pressed)
        override fun repeat(code: Int, scancode: Int) = target().repeat(code, scancode)
        override fun char(codePoint: Int) = target().char(codePoint)
        override fun mouseButton(button: Int, pressed: Boolean) = target().mouseButton(button, pressed)
        override fun cursorPosition(x: Float, y: Float) = target().cursorPosition(x, y)
        override fun cursorDelta(x: Float, y: Float) = target().cursorDelta(x, y)
        override fun scroll(horizontal: Double, vertical: Double) = target().scroll(horizontal, vertical)
        override fun screenSize(width: Int, height: Int) = target().screenSize(width, height)
        override fun focus(focused: Boolean) = target().focus(focused)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_USER_LANDSCAPE
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        hideSystemBars()
        SdlHost.attachActivity(this)

        val root = FrameLayout(this).apply { setBackgroundColor(Color.BLACK) }
        surfaceView = GameSurfaceView(this)
        surfaceView.sink = inputSink
        surfaceView.onSurfaceReady = { surface, width, height ->
            runtimeSurface = surface
            runtimeWidth = width
            runtimeHeight = height
            if (!surfaceReady.isCompleted) surfaceReady.complete(Unit)
            packRuntime?.let { pack ->
                if (packPrepared) {
                    runCatching { pack.attachSurface(surface, width, height) }
                        .onFailure { Log.w(TAG, "surface re-attach failed", it) }
                }
            }
        }
        surfaceView.onSurfaceGone = {
            runtimeSurface = null
            packRuntime?.detachSurface()
        }
        root.addView(
            surfaceView,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT,
            ),
        )
        controlsView = ComposeView(this).apply {
            visibility = View.GONE
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
        }
        root.addView(
            controlsView,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT,
            ),
        )
        controlsView.setContent {
            HclTouchControls(
                sink = inputSink,
                grabbed = grabbed,
                onFocusInput = ::focusGameInput,
                onToggleKeyboard = surfaceView::toggleDirectKeyboard,
                onShowKeyboard = surfaceView::showDirectKeyboard,
            )
        }
        CallbackBridge.setGrabListener { grabbing -> grabbed.value = grabbing }
        SdlHost.onRelativeMouse { grabbing -> grabbed.value = grabbing }
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (gameRunning) {
                    focusGameInput()
                    tapKey(HudKeys.ESCAPE)
                } else {
                    finish()
                }
            }
        })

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
            gravity = Gravity.CENTER
            visibility = View.GONE
        }
        loadingView = ProgressBar(this).apply {
            isIndeterminate = true
            indeterminateTintList = ColorStateList.valueOf(Color.WHITE)
            contentDescription = "正在启动游戏"
        }
        backButton = Button(this).apply {
            text = "返回"
            visibility = View.GONE
            setOnClickListener { finish() }
        }
        shareButton = Button(this).apply {
            text = "分享日志"
            visibility = View.GONE
            setOnClickListener { shareLogs() }
        }
        val spinnerSize = (64f * density).toInt()
        overlay.addView(
            loadingView,
            LinearLayout.LayoutParams(spinnerSize, spinnerSize),
        )
        overlay.addView(statusView)
        overlay.addView(backButton)
        overlay.addView(shareButton)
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
        val downloadSource = intent.getStringExtra(EXTRA_DOWNLOAD_SOURCE).orEmpty()
        if (instanceDir.isBlank() || versionId.isBlank() || nick.isBlank()) {
            showError("启动参数不完整。")
            return
        }
        activeInstanceDir = instanceDir

        statusView.text = "准备启动 ${instanceName.ifBlank { versionId }}"
        scope.launch {
            launchGame(
                instanceDir = File(instanceDir),
                versionId = versionId,
                nick = nick,
                loader = loader,
                loaderVersion = loaderVersion,
                downloadSource = downloadSource,
            )
        }
    }

    private suspend fun launchGame(
        instanceDir: File,
        versionId: String,
        nick: String,
        loader: String,
        loaderVersion: String,
        downloadSource: String,
    ) {
        try {
            // Game files stay in HCL's visible per-instance directory. The
            // Java machine, its native libraries and renderers must live on
            // internal storage: Android's linker namespace refuses to dlopen
            // them from /storage/emulated/0/Android/data.
            val gameLayout = GameLayout(instanceDir)
            val engineLayout = GameLayout(File(filesDir, "engine")).also { it.ensure() }
            // Missing files fetched at launch (client jar, libraries, assets, loader files)
            // follow the same download source chosen in Settings for the initial install.
            val source = DownloadSource.fromId(downloadSource)
            val downloader = Downloader(source = source)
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

            val runtimeInstaller = RuntimeInstaller(engineLayout, downloader, runtimeManifestUrl(abi))
            var runtime: InstalledRuntime? = null
            var actualVersionId = versionId

            when (loader) {
                "Vanilla" -> Unit
                "Fabric" -> {
                    if (loaderVersion.isBlank()) {
                        showError("Fabric 实例缺少加载器版本。")
                        return
                    }
                    postStatus("获取 Fabric 加载器配置…")
                    actualVersionId = withContext(Dispatchers.IO) {
                        MetaLoaderInstaller.fabric(gameLayout, downloader)
                            .install(versionId, loaderVersion)
                    }
                }
                "Forge", "NeoForge" -> {
                    if (loaderVersion.isBlank()) {
                        showError("$loader 实例缺少加载器版本。")
                        return
                    }
                    postStatus("读取版本描述…")
                    val base = withContext(Dispatchers.IO) { resolver.resolve(versionId) }
                    val cached = cachedLoaderProfile(instanceDir, loader, versionId, loaderVersion)
                    val cachedReady = if (cached == null) {
                        false
                    } else {
                        withContext(Dispatchers.IO) {
                            try {
                                val cachedVersion = resolver.resolve(cached)
                                cachedVersion.libraries.filter { it.produced }.all { library ->
                                    gameLayout.library(library.path).let { file ->
                                        file.isFile && file.length() > 0
                                    }
                                }
                            } catch (error: Exception) {
                                false
                            }
                        }
                    }
                    if (cached != null && cachedReady) {
                        actualVersionId = cached
                        postStatus("复用已安装的 $loader 加载器…")
                    } else {
                        val baseRequirement = JavaRequirement.of(base.javaMajor, base.mainClass)
                        postStatus("准备运行时组件（Java ${baseRequirement.minimum}）…")
                        val installed = runtimeInstaller.install(
                            javaMajor = baseRequirement.minimum,
                            abi = abi,
                            rendererId = chooseRendererId(
                                installer = runtimeInstaller,
                                gameVersion = versionId,
                                releaseTime = base.releaseTime,
                                sdl = base.sdlWindow,
                                instanceDir = instanceDir,
                            ),
                            javaMaximum = baseRequirement.maximum,
                        ) { transfer -> reportTransfer("下载运行时组件", transfer) }
                        runtime = installed
                        postStatus("安装 $loader 加载器…")
                        val processors = AndroidProcessorRunner(
                            context = applicationContext,
                            layout = gameLayout,
                            runtime = { installed },
                            heapMb = { heapSizeMb() },
                        )
                        actualVersionId = withContext(Dispatchers.IO) {
                            val factory = if (loader == "Forge") {
                                ForgeFamilyInstaller.forge(
                                    layout = gameLayout,
                                    downloader = downloader,
                                    processors = processors,
                                    game = installer,
                                )
                            } else {
                                ForgeFamilyInstaller.neoforge(
                                    layout = gameLayout,
                                    downloader = downloader,
                                    processors = processors,
                                    game = installer,
                                )
                            }
                            val profileId = factory.install(versionId, loaderVersion) { step ->
                                reportLoaderStep(step)
                            }
                            writeLoaderProfile(instanceDir, loader, versionId, loaderVersion, profileId)
                            profileId
                        }
                    }
                }
                else -> {
                    showError("${loader} 实例的启动尚未接入；当前支持原版、Fabric、Forge 与 NeoForge。")
                    return
                }
            }

            postStatus("读取版本描述…")
            val resolved = withContext(Dispatchers.IO) { resolver.resolve(actualVersionId) }

            postStatus("检查游戏文件…")
            withContext(Dispatchers.IO) {
                installer.install(actualVersionId) { stage -> reportInstallStage(stage) }
            }

            val requirement = JavaRequirement.of(resolved.javaMajor, resolved.mainClass)
            val rendererId = chooseRendererId(
                installer = runtimeInstaller,
                gameVersion = versionId,
                releaseTime = resolved.releaseTime,
                sdl = resolved.sdlWindow,
                instanceDir = instanceDir,
            )
            val gameRuntime = runtime?.takeIf { it.javaMajor >= requirement.minimum } ?: run {
                postStatus("准备运行时组件（Java ${requirement.minimum}）…")
                runtimeInstaller.install(
                    javaMajor = requirement.minimum,
                    abi = abi,
                    rendererId = rendererId,
                    javaMaximum = requirement.maximum,
                ) { transfer -> reportTransfer("下载运行时组件", transfer) }
            }

            // Minecraft 26.3 and later open the window through SDL3. The
            // component brings the SDL library and the matching LWJGL build;
            // the ready-made window layer uses it instead of its GLFW path.
            val sdl: InstalledSdl? = if (resolved.sdlWindow) {
                postStatus("准备 SDL3 组件…")
                runtimeInstaller.installSdl { transfer -> reportTransfer("下载 SDL3 组件", transfer) }
            } else {
                null
            }
            sdlWindow = sdl != null

            postStatus("生成启动参数…")
            val heapMb = heapSizeMb()
            val session = GameSession(
                nick = nick,
                uuid = OfflineAuth.offlineUuid(nick),
                accessToken = "",
            )

            if (!surfaceReady.isCompleted) postStatus("等待游戏画面…")
            if (!surfaceReady.isCompleted) {
                withTimeoutOrNull(15_000) { surfaceReady.await() }
            }
            val surface = runtimeSurface
            val windowWidth = runtimeWidth
            val windowHeight = runtimeHeight
            if (surface == null || windowWidth <= 0 || windowHeight <= 0) {
                throw IllegalStateException("游戏画面没有准备好，请重试")
            }
            // Vanilla 1.8.9 has no mod API for reporting what the crosshair is
            // on. Its JVM agent writes the same 16-byte target file HCL's touch
            // layer already reads, so a short tap can strike entities without
            // giving up tap-to-use on blocks.
            val touchAgent = touchTargetAgent(loader, versionId)
            val launchRequest = LaunchRequest(
                version = resolved,
                session = session,
                gameDir = instanceDir,
                memoryMb = heapMb,
                windowWidth = windowWidth,
                windowHeight = windowHeight,
                launcherName = "HCL",
                launcherVersion = appVersionName(),
                extraJvmArgs = touchAgent?.let { listOf("-javaagent:${it.absolutePath}") } ?: emptyList(),
            )
            val builtSpec = if (loader == "Forge" || loader == "NeoForge") {
                ForgeLaunch.build(gameLayout, launchRequest)
            } else {
                LaunchSpecBuilder(gameLayout).build(launchRequest)
            }
            val spec = builtSpec.copy(jvmArgs = PhoneJvmArgs.filter(builtSpec.jvmArgs, gameRuntime.javaMajor))

            val logFile = File(gameLayout.logs, "hcl-game.log").apply {
                parentFile?.mkdirs()
            }

            // The ready-made window layer from the runtime pack. The runtime
            // module's simpler GameRunner path cannot load the pack's GLFW
            // classes: it uses the launcher's own Java-17 GLFW bridge, whose
            // data classes do not match the version the game was compiled
            // against (NoSuchMethodError in GLFWVidMode.Buffer).
            val pack = PackRuntime(applicationContext, gameRuntime, logFile, sdl)
            packRuntime = pack
            postStatus("准备窗口层…")
            pack.prepare(instanceDir, windowWidth, windowHeight)
            packPrepared = true
            pack.attachSurface(surface, windowWidth, windowHeight)
            surfaceView.sink.screenSize(windowWidth, windowHeight)
            surfaceView.sink.focus(true)

            val bridgeJars = gameRuntime.bridgeClasspath.filterNot {
                it.name.startsWith("millida-glfw")
            }
            withContext(Dispatchers.Main.immediate) {
                postStatus("启动游戏…")
                surfaceView.requestFocus()
                controlsView.visibility = View.VISIBLE
                overlay.visibility = View.GONE
                GameKeepAliveService.start(applicationContext, "HCL：Minecraft 正在运行")
            }
            gameRunning = true
            startInputSync()
            val exitCode = try {
                withContext(Dispatchers.IO) {
                    pack.start(
                        spec = spec,
                        heapMb = heapMb,
                        windowWidth = windowWidth,
                        windowHeight = windowHeight,
                        bridgeJars = bridgeJars,
                    )
                }
            } finally {
                gameRunning = false
                inputSyncJob?.cancel()
                inputSyncJob = null
            }
            GameKeepAliveService.stop(applicationContext)
            if (exitCode == 0) {
                returnToHome()
            } else {
                showResult("游戏异常退出（代码 $exitCode）。\n日志：${logFile.absolutePath}")
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Throwable) {
            Log.e(TAG, "Minecraft launch failed", error)
            recordLaunchError(instanceDir, error)
            showError(
                "启动失败：${error.message ?: error.javaClass.simpleName}\n" +
                    "日志：${File(instanceDir, "logs").absolutePath}\n" +
                    "可点击“分享日志”导出诊断压缩包。",
            )
        }
    }

    private fun cachedLoaderProfile(
        instanceDir: File,
        loader: String,
        minecraftVersion: String,
        loaderVersion: String,
    ): String? {
        val lines = runCatching { File(instanceDir, LOADER_PROFILE_FILE).readLines() }.getOrNull()
            ?: return null
        if (lines.size != 5 || lines[0] != LOADER_PROFILE_HEADER) return null
        if (lines[1] != loader || lines[2] != minecraftVersion || lines[3] != loaderVersion) return null
        return lines[4].takeIf { it.isNotBlank() }
    }

    private fun writeLoaderProfile(
        instanceDir: File,
        loader: String,
        minecraftVersion: String,
        loaderVersion: String,
        profileId: String,
    ) {
        val target = File(instanceDir, LOADER_PROFILE_FILE)
        val temp = File(instanceDir, "$LOADER_PROFILE_FILE.part")
        temp.writeText(
            listOf(LOADER_PROFILE_HEADER, loader, minecraftVersion, loaderVersion, profileId)
                .joinToString("\n"),
        )
        if (!temp.renameTo(target)) {
            target.writeText(temp.readText())
            temp.delete()
        }
    }

    /**
     * HCL used to load the first renderer in the runtime manifest (Krypton).
     * Minecraft 26.3+ switched to RenderPearl and Krypton aborts on the missing
     * GL 3.3 core entry points, so use the runtime's own renderer rules: pick
     * MobileGlues for RenderPearl/Sodium builds while keeping the previous
     * renderer for older versions.
     */
    private suspend fun chooseRendererId(
        installer: RuntimeInstaller,
        gameVersion: String,
        releaseTime: String,
        sdl: Boolean,
        instanceDir: File,
    ): String? {
        val manifest = runCatching { installer.manifestForLaunch() }.getOrElse {
            Log.w(TAG, "runtime manifest unavailable for renderer choice", it)
            return null
        }
        val verdict = RendererChoice.choose(
            gameVersion = gameVersion,
            releaseTime = releaseTime,
            graphics = DeviceGraphics.UNKNOWN,
            offered = manifest.renderers,
            requested = "",
            sodium = sodiumFamilyPresent(File(instanceDir, "mods")),
            sdl = sdl,
        )
        return when (verdict) {
            is RendererVerdict.Use -> {
                Log.i(TAG, "renderer ${verdict.renderer.id}: ${verdict.reason}")
                verdict.renderer.id
            }
            is RendererVerdict.Refused -> {
                Log.w(TAG, "no suitable renderer: ${verdict.message}")
                null
            }
        }
    }

    private fun sodiumFamilyPresent(mods: File): Boolean {
        val jarName = Regex(
            "^(?:sodium|embeddium|rubidium|iris|oculus|nvidium)" +
                "(?:[-_+](?:fabric|forge|neoforge|quilt))*[-_+]?(?:mc)?v?\\d.*\\.jar$",
        )
        return mods.listFiles()?.any { file ->
            !file.isDirectory && jarName.matches(file.name.lowercase())
        } == true
    }

    private fun reportLoaderStep(step: ForgeInstallStep) {
        val text = when (step) {
            ForgeInstallStep.Installer -> "下载加载器安装包…"
            is ForgeInstallStep.Libraries -> "下载加载器依赖库（${step.done}/${step.total}）…"
            ForgeInstallStep.Client -> "构建加载器客户端…"
            is ForgeInstallStep.Processors -> "运行加载器处理器（${step.done}/${step.total}）…"
        }
        postStatus(text)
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

    /**
     * The game only starts reading the queued input after its window exists. The
     * ready-made layer's own sync loop arms the queue and repeats the window size
     * around the first frame, because the exact moment differs per version. On
     * the SDL3 path the surface carries the size and only the focus is repeated.
     */
    private fun startInputSync() {
        inputSyncJob?.cancel()
        inputSyncJob = scope.launch(Dispatchers.Default) {
            for (step in SIZE_SYNC_STEPS) {
                delay(step)
                if (!gameRunning) return@launch
                focusGameInput()
                if (frameDrawn()) {
                    delay(700L)
                    if (!gameRunning) return@launch
                    focusGameInput()
                    return@launch
                }
            }
        }
    }

    private fun frameDrawn(): Boolean = if (sdlWindow) {
        // The GLFW frame counter is not driven on the SDL3 path; there the
        // window half reports when the game first asked for its surface.
        SdlHost.windowShown(SDL_FIRST_FRAME_MS)
    } else {
        runCatching { CallbackBridge.getCurrentFps() }.getOrDefault(0) > 0
    }

    private fun focusGameInput() {
        if (!packPrepared || runtimeWidth <= 0 || runtimeHeight <= 0) return
        if (sdlWindow) {
            // SDL gets the surface size with the surface itself and has no
            // input queue to arm; only the focus state has to be repeated.
            inputSink.focus(true)
            return
        }
        runCatching { PackInputSink.arm() }
        PackInputSink.windowSize(runtimeWidth, runtimeHeight) { error ->
            Log.w(TAG, "window size not delivered: ${error.message}")
        }
        inputSink.focus(true)
    }

    private fun tapKey(code: Int) {
        inputSink.key(code, code, true)
        inputSink.key(code, code, false)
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
            controlsView.visibility = View.GONE
            overlay.visibility = View.VISIBLE
            loadingView.visibility = View.GONE
            statusView.visibility = View.VISIBLE
            statusView.text = message
            backButton.visibility = View.VISIBLE
            lastFailureMessage = message
            shareButton.visibility = View.VISIBLE
        }
    }

    private fun showResult(message: String) {
        runOnUiThread {
            if (isDestroyed) return@runOnUiThread
            controlsView.visibility = View.GONE
            overlay.visibility = View.VISIBLE
            loadingView.visibility = View.GONE
            statusView.visibility = View.VISIBLE
            statusView.text = message
            backButton.visibility = View.VISIBLE
            lastFailureMessage = message
            shareButton.visibility = View.VISIBLE
        }
    }

    /**
     * A normal game exit returns straight to the launcher's home page. The
     * launcher consumes the extra through AppNavigation, resets its tab and
     * clears any instance-detail state without showing an ended-game screen.
     */
    private fun returnToHome() {
        runOnUiThread {
            if (isDestroyed) return@runOnUiThread
            runCatching {
                startActivity(
                    Intent(this, MainActivity::class.java).apply {
                        addFlags(
                            Intent.FLAG_ACTIVITY_NEW_TASK or
                                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                                Intent.FLAG_ACTIVITY_SINGLE_TOP,
                        )
                        putExtra(MainActivity.EXTRA_RETURN_HOME, true)
                    },
                )
            }
            finish()
        }
    }

    private fun recordLaunchError(instanceDir: File, error: Throwable) {
        runCatching {
            val logs = File(instanceDir, "logs").apply { mkdirs() }
            File(logs, "hcl-game.log").appendText(
                "\n[${Instant.now()}] 启动失败：${error.message ?: error.javaClass.simpleName}\n" +
                    error.stackTraceToString() + "\n",
            )
        }
    }

    private fun shareLogs() {
        val instance = activeInstanceDir?.takeIf { it.isNotBlank() }?.let(::File)
        val message = lastFailureMessage
        scope.launch {
            val archive = runCatching {
                withContext(Dispatchers.IO) {
                    DiagnosticExporter.createArchive(
                        context = applicationContext,
                        instanceDirs = listOfNotNull(instance),
                        errorMessage = message,
                    )
                }
            }.getOrElse { error ->
                runOnUiThread {
                    statusView.text = "${statusView.text}\n无法生成日志压缩包：${error.message}"
                }
                return@launch
            }
            val shared = withContext(Dispatchers.Main.immediate) {
                DiagnosticExporter.shareArchive(this@GameActivity, archive)
            }
            if (!shared) {
                runOnUiThread {
                    statusView.text = "${statusView.text}\n没有可用的分享应用。"
                }
            }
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

    private fun touchTargetAgent(loader: String, versionId: String): File? {
        if (loader != "Vanilla" || versionId != "1.8.9") return null
        return runCatching {
            val target = File(filesDir, "touch-agent/hcl-touch-agent.jar")
            target.parentFile?.mkdirs()
            assets.open("hcl-touch-agent.jar").use { input ->
                target.outputStream().use { output -> input.copyTo(output) }
            }
            Log.i(TAG, "1.8.9 触控目标读取器已准备：${target.absolutePath}")
            target
        }.onFailure {
            Log.w(TAG, "无法准备 1.8.9 触控目标读取器", it)
        }.getOrNull()
    }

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
        runCatching { CallbackBridge.setGrabListener(null) }
        SdlHost.onRelativeMouse(null)
        SdlHost.detachActivity(this)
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
        private const val TAG = "HCL-Game"
        private const val SDL_FIRST_FRAME_MS = 1_500L
        private val SIZE_SYNC_STEPS = listOf(
            1_200L, 1_800L, 3_000L, 4_000L, 6_000L,
            8_000L, 12_000L, 15_000L, 20_000L, 30_000L, 40_000L,
        )
        const val EXTRA_INSTANCE_DIR = "hcl.instance.dir"
        const val EXTRA_VERSION_ID = "hcl.version.id"
        const val EXTRA_INSTANCE_NAME = "hcl.instance.name"
        const val EXTRA_NICK = "hcl.account.nick"
        const val EXTRA_LOADER = "hcl.loader"
        const val EXTRA_LOADER_VERSION = "hcl.loader.version"
        const val EXTRA_DOWNLOAD_SOURCE = "hcl.download.source"
        private const val LOADER_PROFILE_FILE = ".hcl-loader-profile.txt"
        private const val LOADER_PROFILE_HEADER = "hcl-loader-profile-v1"
    }
}
