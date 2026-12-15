package top.haicube.hcm

import android.app.Application
import android.content.ContentValues
import android.content.Intent
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import java.io.File
import java.io.IOException
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import top.haicube.hcm.data.AppSettings
import top.haicube.hcm.data.GameInstance
import top.haicube.hcm.data.HcmApi
import top.haicube.hcm.data.InstancePaths
import top.haicube.hcm.data.LauncherStore
import top.haicube.hcm.data.MinecraftVersion
import top.haicube.hcm.data.MinecraftCoreInstaller
import top.haicube.hcm.data.ModrinthInstallRules
import top.haicube.hcm.data.ModrinthProject
import top.haicube.hcm.data.OfflineAccount
import top.haicube.hcm.data.SettingsRepository
import top.haicube.hcm.data.isValidServerUrl
import top.haicube.hcm.data.normalizeServerUrl
import top.haicube.hcm.game.GameActivity
import top.haicube.hcm.ui.DownloadsUiState
import top.haicube.hcm.ui.GameInstallState
import top.haicube.hcm.ui.UpdateUiState
import top.haicube.hcm.util.ApkInstaller
import top.haicube.hcm.util.InstallOutcome
import top.haicube.hcm.util.sha256Of
import top.haicube.hcm.work.UpdateScheduler

class HcmViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = SettingsRepository(application)
    private val store = LauncherStore(application)
    private val app: Application = application

    val settings: StateFlow<AppSettings> = repository.settings.stateIn(
        viewModelScope,
        SharingStarted.Eagerly,
        AppSettings(),
    )

    val account = MutableStateFlow<OfflineAccount?>(store.loadAccount())
    val instances = MutableStateFlow(store.loadInstances())
    val downloads = MutableStateFlow(DownloadsUiState())
    val update = MutableStateFlow(UpdateUiState())
    val install = MutableStateFlow<GameInstallState?>(null)
    val events = MutableSharedFlow<String>(extraBufferCapacity = 16)

    private val api = HcmApi()
    private var updateScheduleApplied: Boolean? = null
    private var serverGeneration = 0
    private var initialUpdateCheckStarted = false
    private var modrinthSearchGeneration = 0
    private var loaderGeneration = 0
    private var installJob: Job? = null

    init {
        viewModelScope.launch {
            settings.collect { value ->
                if (!value.loaded) return@collect
                if (updateScheduleApplied != value.updateNotifications) {
                    updateScheduleApplied = value.updateNotifications
                    if (value.updateNotifications) {
                        UpdateScheduler.schedule(app)
                    } else {
                        UpdateScheduler.cancel(app)
                    }
                }
                if (!initialUpdateCheckStarted && value.serverUrl.isNotBlank()) {
                    initialUpdateCheckStarted = true
                    checkForUpdate(manual = false)
                }
            }
        }
    }

    /* ---------- settings ---------- */

    fun setTheme(value: String) {
        viewModelScope.launch { repository.setTheme(value) }
    }

    fun setAccent(value: String) {
        viewModelScope.launch { repository.setAccent(value) }
    }

    fun saveServerUrl(raw: String): Boolean {
        val normalized = normalizeServerUrl(raw)
        if (!isValidServerUrl(normalized)) {
            notifyUser("更新服务地址无效")
            return false
        }
        viewModelScope.launch {
            repository.setServerUrl(normalized)
            serverGeneration += 1
            notifyUser("更新服务地址已保存")
        }
        return true
    }

    fun setUpdateNotifications(value: Boolean) {
        viewModelScope.launch { repository.setUpdateNotifications(value) }
    }

    /* ---------- account ---------- */

    fun setOfflineAccount(name: String): Boolean {
        if (!LauncherStore.isValidOfflineName(name)) {
            notifyUser("请输入 1–16 个字符的离线玩家名，不能包含 <>/\\ 等符号")
            return false
        }
        val saved = store.saveOfflineAccount(name)
        account.value = saved
        notifyUser("已设置离线账号：${saved.name}")
        return true
    }

    /* ---------- instances ---------- */

    fun createInstance(
        version: MinecraftVersion,
        loader: String = "Vanilla",
        loaderVersion: String = "",
    ): GameInstance {
        val existingNames = instances.value.map { it.name }.toSet()
        var name = if (loader == "Vanilla") {
            version.id
        } else {
            "${version.id}-$loader"
        }
        var suffix = 2
        while (name in existingNames) {
            name = if (loader == "Vanilla") {
                "${version.id} (${suffix++})"
            } else {
                "${version.id}-$loader (${suffix++})"
            }
        }
        val instance = GameInstance(
            id = UUID.randomUUID().toString(),
            name = name,
            minecraftVersion = version.id,
            versionType = version.type,
            loader = loader,
            loaderVersion = loaderVersion,
        )
        val next = instances.value + instance
        instances.value = next
        store.saveInstances(next)
        runCatching { InstancePaths.ensure(app, instance) }
        notifyUser("已创建实例：${instance.name}")
        return instance
    }

    fun createLoaderInstance(
        loader: String,
        gameVersion: String,
        loaderVersion: String,
    ) {
        val version = downloads.value.versions.firstOrNull { it.id == gameVersion }
            ?: MinecraftVersion(
                id = gameVersion,
                type = "release",
                releaseTime = "",
                url = "",
            )
        createInstance(version, loader = loader, loaderVersion = loaderVersion)
    }

    fun deleteInstance(id: String) {
        val target = instances.value.firstOrNull { it.id == id } ?: return
        val next = instances.value.filterNot { it.id == id }
        instances.value = next
        store.saveInstances(next)
        runCatching { InstancePaths.directory(app, target).deleteRecursively() }
        notifyUser("已删除实例：${target.name}")
    }

    fun launchInstance(instance: GameInstance) {
        val player = account.value
        if (player == null) {
            notifyUser("请先在首页设置离线账号，再启动游戏")
            return
        }
        if (instance.loader !in setOf("Vanilla", "Fabric", "Forge", "NeoForge")) {
            notifyUser("${instance.loader} 实例的启动尚未接入，目前支持原版、Fabric、Forge 与 NeoForge")
            return
        }
        if (instance.loader != "Vanilla" && instance.loaderVersion.isBlank()) {
            notifyUser("${instance.loader} 实例缺少加载器版本")
            return
        }
        if (installJob?.isActive == true) {
            notifyUser("游戏文件正在下载，请等待完成后再启动")
            return
        }
        val directory = InstancePaths.ensure(app, instance)
        val intent = Intent(app, GameActivity::class.java).apply {
            putExtra(GameActivity.EXTRA_INSTANCE_DIR, directory.absolutePath)
            putExtra(GameActivity.EXTRA_VERSION_ID, instance.minecraftVersion)
            putExtra(GameActivity.EXTRA_INSTANCE_NAME, instance.name)
            putExtra(GameActivity.EXTRA_NICK, player.name)
            putExtra(GameActivity.EXTRA_LOADER, instance.loader)
            putExtra(GameActivity.EXTRA_LOADER_VERSION, instance.loaderVersion)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { app.startActivity(intent) }
            .onFailure { notifyUser("无法打开游戏界面：${it.message ?: "未知错误"}") }
    }

    fun installGameCore(instance: GameInstance) {
        if (instance.loader !in setOf("Vanilla", "Fabric")) {
            notifyUser("${instance.loader} 加载器文件安装暂未接入")
            return
        }
        if (installJob?.isActive == true) {
            notifyUser("已有下载任务正在进行，请等待完成")
            return
        }
        install.value = GameInstallState(
            instanceId = instance.id,
            instanceName = instance.name,
            stage = "准备中",
        )
        installJob = viewModelScope.launch(Dispatchers.IO) {
            try {
                val result = MinecraftCoreInstaller(app, api).install(instance) { progress ->
                    install.update { state ->
                        if (state?.instanceId == instance.id) {
                            state.copy(
                                stage = progress.stage,
                                current = progress.current,
                                total = progress.total,
                            )
                        } else {
                            state
                        }
                    }
                }
                install.value = null
                if (result.loaderProfileId != null) {
                    notifyUser(
                        "已下载游戏核心与 Fabric 加载器（${result.loaderProfileId}）：${result.assetCount} 个资源文件；启动内核待后续接入",
                    )
                } else {
                    notifyUser(
                        "已下载游戏核心文件 Minecraft ${result.versionId}：客户端 + ${result.libraryCount} 个依赖库 + ${result.assetCount} 个资源文件",
                    )
                }
            } catch (error: CancellationException) {
                install.value = null
                throw error
            } catch (error: Exception) {
                install.value = null
                notifyUser(error.message ?: "下载游戏文件失败")
            }
        }
    }

    /* ---------- downloads ---------- */

    fun loadMinecraftVersions(force: Boolean = false) {
        val current = downloads.value
        if (current.loadingVersions) return
        if (current.versionsLoaded && !force) return
        downloads.value = current.copy(loadingVersions = true, versionsError = null)
        viewModelScope.launch {
            try {
                val versions = api.getMinecraftVersions()
                downloads.value = downloads.value.copy(
                    versions = versions,
                    loadingVersions = false,
                    versionsLoaded = true,
                    versionsError = null,
                )
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                downloads.value = downloads.value.copy(
                    loadingVersions = false,
                    versionsError = error.message ?: "加载 Minecraft 版本失败",
                )
            }
        }
    }

    fun ensureLoaderDefaults() {
        val state = downloads.value
        if (state.loaderGameVersion.isNotBlank()) {
            if (state.loaderVersions.isEmpty() && !state.loadingLoaders && state.loaderError == null) {
                loadLoaderVersions()
            }
            return
        }
        if (!state.versionsLoaded) return
        val defaultVersion = state.versions.firstOrNull { it.latest && it.type == "release" }?.id
            ?: state.versions.firstOrNull { it.type == "release" }?.id
            ?: return
        downloads.value = state.copy(loaderGameVersion = defaultVersion)
        loadLoaderVersions()
    }

    fun selectLoaderType(loader: String) {
        if (loader !in listOf("Fabric", "Forge", "NeoForge")) return
        if (downloads.value.loaderType == loader) return
        downloads.value = downloads.value.copy(
            loaderType = loader,
            loaderVersions = emptyList(),
            loaderError = null,
        )
        loadLoaderVersions()
    }

    fun selectLoaderGameVersion(gameVersion: String) {
        if (gameVersion.isBlank()) return
        downloads.value = downloads.value.copy(
            loaderGameVersion = gameVersion,
            loaderVersions = emptyList(),
            loaderError = null,
        )
        loadLoaderVersions()
    }

    fun loadLoaderVersions() {
        val state = downloads.value
        val loader = state.loaderType
        val gameVersion = state.loaderGameVersion
        if (gameVersion.isBlank()) return
        val generation = ++loaderGeneration
        downloads.value = state.copy(
            loadingLoaders = true,
            loaderVersions = emptyList(),
            loaderError = null,
        )
        viewModelScope.launch {
            try {
                val versions = api.getLoaderVersions(loader, gameVersion)
                if (generation != loaderGeneration) return@launch
                downloads.value = downloads.value.copy(
                    loadingLoaders = false,
                    loaderVersions = versions,
                    loaderError = null,
                )
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                if (generation != loaderGeneration) return@launch
                downloads.value = downloads.value.copy(
                    loadingLoaders = false,
                    loaderVersions = emptyList(),
                    loaderError = error.message ?: "加载器版本加载失败",
                )
            }
        }
    }

    fun searchModrinth(projectType: String, query: String) {
        val generation = ++modrinthSearchGeneration
        downloads.value = downloads.value.copy(
            searching = true,
            searchError = null,
            searchedType = projectType,
            searchedQuery = query,
            searchResults = emptyList(),
        )
        viewModelScope.launch {
            try {
                val results = api.searchModrinth(projectType, query)
                if (generation != modrinthSearchGeneration) return@launch
                downloads.value = downloads.value.copy(
                    searching = false,
                    searchResults = results,
                    searchError = null,
                )
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                if (generation != modrinthSearchGeneration) return@launch
                downloads.value = downloads.value.copy(
                    searching = false,
                    searchError = error.message ?: "Modrinth 搜索失败",
                )
            }
        }
    }

    fun downloadModrinthProject(
        project: ModrinthProject,
        targetInstance: GameInstance? = null,
    ) {
        if (downloads.value.downloadingProjectId != null) {
            notifyUser("已有资源正在下载，请稍后再试")
            return
        }
        if (targetInstance != null && !ModrinthInstallRules.canInstall(project.projectType, targetInstance)) {
            notifyUser("该资源类型不能安装到所选实例")
            return
        }
        downloads.value = downloads.value.copy(
            downloadingProjectId = project.id,
            downloadProgress = 0f,
        )
        viewModelScope.launch {
            var temp: File? = null
            try {
                val file = if (targetInstance == null) {
                    api.latestModrinthFile(project.id)
                } else {
                    api.latestModrinthFile(
                        projectId = project.id,
                        gameVersion = targetInstance.minecraftVersion,
                        loader = ModrinthInstallRules.loaderTag(targetInstance.loader),
                        projectType = project.projectType,
                    )
                } ?: run {
                    if (targetInstance == null) {
                        throw IllegalStateException("该项目没有可用的下载文件")
                    }
                    val loaderSuffix = if (project.projectType == "mod") {
                        " · ${targetInstance.loader}"
                    } else {
                        ""
                    }
                    throw IllegalStateException(
                        "没有找到兼容 Minecraft ${targetInstance.minecraftVersion}$loaderSuffix 的文件",
                    )
                }
                val filename = sanitizeFilename(file.filename)
                val tempDir = File(app.cacheDir, "resource-downloads").also { it.mkdirs() }
                temp = File(tempDir, "$filename.part")
                temp.delete()
                var lastPercent = -1
                api.downloadFile(file.url, temp) { downloaded, total ->
                    val percent = if (total != null && total > 0) {
                        ((downloaded * 100) / total).toInt()
                    } else {
                        -1
                    }
                    if (percent != lastPercent) {
                        lastPercent = percent
                        val progress = if (total != null && total > 0) {
                            (downloaded.toFloat() / total).coerceIn(0f, 1f)
                        } else {
                            null
                        }
                        downloads.value = downloads.value.copy(downloadProgress = progress)
                    }
                }
                if (targetInstance == null) {
                    publishDownload(temp, filename)
                } else {
                    val installDir = InstancePaths.installDirectory(
                        app,
                        targetInstance,
                        project.projectType,
                    ) ?: throw IllegalStateException("该资源类型不支持安装到实例")
                    installDir.mkdirs()
                    temp.copyTo(File(installDir, filename), overwrite = true)
                }
                downloads.value = downloads.value.copy(
                    downloadingProjectId = null,
                    downloadProgress = null,
                )
                if (targetInstance == null) {
                    notifyUser("已下载到系统下载目录：HCM/$filename")
                } else {
                    notifyUser("已安装到 ${targetInstance.name}：$filename")
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                downloads.value = downloads.value.copy(
                    downloadingProjectId = null,
                    downloadProgress = null,
                )
                notifyUser(error.message ?: "无法创建下载任务")
            } finally {
                temp?.delete()
                if (downloads.value.downloadingProjectId == project.id) {
                    downloads.value = downloads.value.copy(
                        downloadingProjectId = null,
                        downloadProgress = null,
                    )
                }
            }
        }
    }

    private fun publishDownload(temp: File, filename: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val resolver = app.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, filename)
                put(MediaStore.MediaColumns.MIME_TYPE, mimeTypeFor(filename))
                put(MediaStore.MediaColumns.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/HCM")
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
            var uri: android.net.Uri? = null
            try {
                uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                    ?: throw IOException("无法在系统下载目录创建文件")
                resolver.openOutputStream(uri)?.use { output ->
                    temp.inputStream().use { input -> input.copyTo(output) }
                } ?: throw IOException("无法写入系统下载目录")
                val completed = ContentValues().apply {
                    put(MediaStore.MediaColumns.IS_PENDING, 0)
                }
                resolver.update(uri, completed, null, null)
                return
            } catch (error: Exception) {
                uri?.let { runCatching { resolver.delete(it, null, null) } }
                throw error
            }
        }
        if (Environment.getExternalStorageState() != Environment.MEDIA_MOUNTED) {
            throw IllegalStateException("外部存储不可用，无法保存下载文件")
        }
        val base = app.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
            ?: File(app.filesDir, "downloads")
        val directory = File(base, "HCM").also { it.mkdirs() }
        temp.copyTo(File(directory, filename), overwrite = true)
    }

    private fun mimeTypeFor(filename: String): String {
        return when (filename.substringAfterLast('.', "").lowercase()) {
            "jar" -> "application/java-archive"
            "zip", "mrpack" -> "application/zip"
            else -> "application/octet-stream"
        }
    }

    private fun sanitizeFilename(raw: String): String {
        val base = raw.substringAfterLast('/').substringAfterLast('\\')
        val cleaned = base.replace(Regex("[^A-Za-z0-9._()\\- ]"), "_").trim().trim('.')
        val fallback = if (cleaned.isNotEmpty()) cleaned else "download.bin"
        if (fallback.length <= 120) return fallback
        val dot = fallback.lastIndexOf('.')
        return if (dot > 0 && fallback.length - dot <= 12) {
            fallback.substring(0, 120 - (fallback.length - dot)) + fallback.substring(dot)
        } else {
            fallback.take(120)
        }
    }

    /* ---------- updates ---------- */

    fun checkForUpdate(manual: Boolean) {
        if (update.value.checking) return
        val serverUrl = settings.value.serverUrl.takeIf { it.isNotBlank() } ?: return
        val generation = serverGeneration
        update.value = update.value.copy(checking = true, error = null)
        viewModelScope.launch {
            try {
                val latest = api.getAndroidRelease(serverUrl)
                if (generation != serverGeneration) return@launch
                val available = latest != null && latest.versionCode > BuildConfig.VERSION_CODE
                update.value = update.value.copy(
                    checking = false,
                    latest = if (available) latest else null,
                    available = available,
                    dialogVisible = available,
                    error = null,
                )
                if (!available && manual) notifyUser("当前已是最新版本")
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                if (generation != serverGeneration) return@launch
                val message = error.message ?: "检查更新失败"
                update.value = update.value.copy(checking = false, error = message)
                if (manual) notifyUser(message)
            }
        }
    }

    fun onOpenUpdateIntent() {
        viewModelScope.launch {
            settings.filter { it.loaded && it.serverUrl.isNotBlank() }.first()
            checkForUpdate(manual = false)
        }
    }

    fun dismissUpdateDialog() {
        update.value = update.value.copy(dialogVisible = false)
    }

    fun showUpdateDialog() {
        if (update.value.latest != null) {
            update.value = update.value.copy(dialogVisible = true)
        }
    }

    fun downloadUpdate() {
        val release = update.value.latest ?: return
        if (release.versionCode <= BuildConfig.VERSION_CODE) return
        if (update.value.downloading) return
        val baseUrl = settings.value.serverUrl
        val url = api.resolveUrl(baseUrl, release.apkUrl)
        if (url == null) {
            update.value = update.value.copy(error = "更新地址无效")
            return
        }
        val generation = serverGeneration
        update.value = update.value.copy(
            downloading = true,
            progress = 0f,
            error = null,
            downloadedFile = null,
        )
        viewModelScope.launch {
            try {
                val directory = File(app.filesDir, "updates").also { it.mkdirs() }
                val file = File(directory, "hcm-${release.versionCode}.apk")
                val expectedHash = release.sha256
                if (file.isFile && (expectedHash == null || sha256Of(file).equals(expectedHash, true))) {
                    if (generation == serverGeneration) {
                        update.value = update.value.copy(
                            downloading = false,
                            progress = 1f,
                            downloadedFile = file.absolutePath,
                        )
                    }
                    return@launch
                }
                file.delete()
                var lastPercent = -1
                api.downloadApk(url, file) { downloaded, total ->
                    val percent = if (total != null && total > 0) {
                        ((downloaded * 100) / total).toInt()
                    } else {
                        -1
                    }
                    if (percent != lastPercent) {
                        lastPercent = percent
                        val fraction = if (total != null && total > 0) {
                            (downloaded.toFloat() / total).coerceIn(0f, 1f)
                        } else {
                            0f
                        }
                        viewModelScope.launch {
                            if (generation == serverGeneration && update.value.downloading) {
                                update.value = update.value.copy(progress = fraction)
                            }
                        }
                    }
                }
                if (generation != serverGeneration) {
                    file.delete()
                    return@launch
                }
                if (expectedHash != null) {
                    val actual = sha256Of(file)
                    if (!actual.equals(expectedHash, ignoreCase = true)) {
                        file.delete()
                        throw IllegalStateException("安装包校验失败，请稍后重试")
                    }
                }
                update.value = update.value.copy(
                    downloading = false,
                    progress = 1f,
                    downloadedFile = file.absolutePath,
                    error = null,
                )
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                if (generation == serverGeneration) {
                    update.value = update.value.copy(
                        downloading = false,
                        progress = 0f,
                        error = error.message ?: "下载更新失败",
                    )
                }
            }
        }
    }

    fun installDownloadedUpdate() {
        val path = update.value.downloadedFile ?: return
        val file = File(path)
        if (!file.isFile) {
            update.value = update.value.copy(error = "安装包不存在，请重新下载")
            return
        }
        when (ApkInstaller.install(app, file)) {
            InstallOutcome.STARTED -> Unit
            InstallOutcome.NEED_PERMISSION -> notifyUser("请允许 HCM 安装未知应用，返回后再次点击安装")
            InstallOutcome.FAILED -> update.value = update.value.copy(error = "无法启动安装程序")
        }
    }

    fun notifyUser(message: String) {
        events.tryEmit(message)
    }
}
