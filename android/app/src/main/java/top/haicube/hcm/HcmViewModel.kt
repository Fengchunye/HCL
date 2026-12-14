package top.haicube.hcm

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import java.io.File
import java.util.UUID
import kotlin.math.min
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import okhttp3.Response
import okhttp3.sse.EventSource
import okhttp3.sse.EventSourceListener
import org.json.JSONObject
import top.haicube.hcm.data.AndroidRelease
import top.haicube.hcm.data.AppLinks
import top.haicube.hcm.data.AppMeta
import top.haicube.hcm.data.AppSettings
import top.haicube.hcm.data.ChatBridgeStatus
import top.haicube.hcm.data.ChatMessage
import top.haicube.hcm.data.ChatStatus
import top.haicube.hcm.data.HcmApi
import top.haicube.hcm.data.HcmJson
import top.haicube.hcm.data.SettingsRepository
import top.haicube.hcm.data.normalizePlayerName
import top.haicube.hcm.ui.ChatConnection
import top.haicube.hcm.ui.ChatUiState
import top.haicube.hcm.ui.StatusUiState
import top.haicube.hcm.ui.UpdateUiState
import top.haicube.hcm.util.ApkInstaller
import top.haicube.hcm.util.InstallOutcome
import top.haicube.hcm.util.sha256Of
import top.haicube.hcm.work.UpdateScheduler

class HcmViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = SettingsRepository(application)
    private val app: Application = application

    val settings: StateFlow<AppSettings> = repository.settings.stateIn(
        viewModelScope,
        SharingStarted.Eagerly,
        AppSettings(),
    )

    private val api = HcmApi { settings.value.clientToken }

    val meta = MutableStateFlow(defaultMeta())
    val status = MutableStateFlow(StatusUiState())
    val chat = MutableStateFlow(ChatUiState())
    val update = MutableStateFlow(UpdateUiState())
    val events = MutableSharedFlow<String>(extraBufferCapacity = 16)

    private var activeServerUrl: String? = null
    private var lastRefreshSeconds: Int? = null
    private var serverGeneration = 0

    private var statusJob: Job? = null
    private val statusMutex = Mutex()

    private var eventSource: EventSource? = null
    private var chatReconnectJob: Job? = null
    private var chatAttempt = 0
    private var chatTabVisible = false

    private var updateScheduleApplied: Boolean? = null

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
                if (activeServerUrl != value.serverUrl) {
                    activeServerUrl = value.serverUrl
                    lastRefreshSeconds = value.refreshSeconds
                    restartConnections(value.serverUrl)
                } else if (lastRefreshSeconds != value.refreshSeconds) {
                    lastRefreshSeconds = value.refreshSeconds
                    startStatusLoop()
                }
            }
        }
    }

    private fun defaultMeta(): AppMeta {
        return AppMeta(
            appName = "HaiCubeMobile",
            version = BuildConfig.VERSION_NAME,
            links = AppLinks(
                website = "https://www.haicube.top/",
                map = "https://map.haicube.top/",
                qqGroup = "365828945",
            ),
            chat = ChatStatus(
                mode = "demo",
                bridge = ChatBridgeStatus(
                    configured = false,
                    online = false,
                    lastSeen = null,
                    staleAfterMs = 75_000L,
                ),
                instanceId = null,
            ),
            clientTokenRequired = false,
        )
    }

    /* ---------- settings ---------- */

    fun saveServerUrl(value: String) {
        viewModelScope.launch { repository.setServerUrl(value) }
    }

    fun setTheme(value: String) {
        viewModelScope.launch { repository.setTheme(value) }
    }

    fun setAccent(value: String) {
        viewModelScope.launch { repository.setAccent(value) }
    }

    fun setRefreshSeconds(value: Int) {
        viewModelScope.launch { repository.setRefreshSeconds(value) }
    }

    fun setPlayerName(value: String) {
        viewModelScope.launch { repository.setPlayerName(value) }
    }

    fun setChatTimestamps(value: Boolean) {
        viewModelScope.launch { repository.setChatTimestamps(value) }
    }

    fun setPixelFont(value: Boolean) {
        viewModelScope.launch { repository.setPixelFont(value) }
    }

    fun setClientToken(value: String) {
        viewModelScope.launch { repository.setClientToken(value) }
    }

    fun setUpdateNotifications(value: Boolean) {
        viewModelScope.launch {
            repository.setUpdateNotifications(value)
            if (value) UpdateScheduler.schedule(app) else UpdateScheduler.cancel(app)
        }
    }

    fun notifyUser(message: String) {
        events.tryEmit(message)
    }

    /* ---------- server connections ---------- */

    private fun restartConnections(serverUrl: String) {
        serverGeneration += 1
        val generation = serverGeneration
        statusJob?.cancel()
        statusJob = null
        chatReconnectJob?.cancel()
        chatReconnectJob = null
        eventSource?.cancel()
        eventSource = null
        chatAttempt = 0

        status.value = StatusUiState()
        chat.value = ChatUiState()
        meta.value = defaultMeta()
        update.value = UpdateUiState()
        if (serverUrl.isBlank()) return

        viewModelScope.launch { fetchMeta(serverUrl, generation) }
        startStatusLoop()
        startChat(serverUrl, generation)
        checkForUpdate(manual = false)
    }

    private suspend fun fetchMeta(serverUrl: String, generation: Int) {
        try {
            val info = api.getMeta(serverUrl)
            if (generation != serverGeneration) return
            meta.value = info
            chat.update { state ->
                if (state.status == null) state.copy(status = info.chat) else state
            }
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            // Status and chat have their own error states; fallback links remain usable.
        }
    }

    /* ---------- status ---------- */

    private fun startStatusLoop() {
        statusJob?.cancel()
        val serverUrl = activeServerUrl ?: return
        val generation = serverGeneration
        statusJob = viewModelScope.launch {
            while (isActive && generation == serverGeneration && activeServerUrl == serverUrl) {
                refreshStatusInternal(serverUrl, generation, force = false, manual = false)
                val seconds = settings.value.refreshSeconds
                if (seconds <= 0) break
                delay(seconds * 1000L)
            }
        }
    }

    fun refreshStatusNow() {
        val serverUrl = activeServerUrl ?: return
        val generation = serverGeneration
        viewModelScope.launch {
            refreshStatusInternal(serverUrl, generation, force = true, manual = true)
        }
    }

    private suspend fun refreshStatusInternal(
        serverUrl: String,
        generation: Int,
        force: Boolean,
        manual: Boolean,
    ) {
        if (generation != serverGeneration) return
        statusMutex.withLock {
            if (generation != serverGeneration) return
            status.update { it.copy(refreshing = true, error = if (it.snapshot == null) null else it.error) }
            try {
                val snapshot = api.getStatus(serverUrl, force)
                if (generation == serverGeneration) {
                    status.value = StatusUiState(
                        snapshot = snapshot,
                        refreshing = false,
                        error = null,
                        lastLoadedAt = System.currentTimeMillis(),
                    )
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                if (generation == serverGeneration) {
                    val message = error.message ?: "无法获取服务器状态"
                    status.update { it.copy(refreshing = false, error = message) }
                    if (manual) events.tryEmit(message)
                }
            } finally {
                if (generation == serverGeneration) {
                    status.update { it.copy(refreshing = false) }
                }
            }
        }
    }

    /* ---------- chat ---------- */

    private fun startChat(serverUrl: String, generation: Int) {
        chatReconnectJob?.cancel()
        chatReconnectJob = null
        eventSource?.cancel()
        eventSource = null
        chatAttempt = 0
        chat.value = ChatUiState(connection = ChatConnection.CONNECTING, initialLoading = true)
        openChatStream(serverUrl, generation)
    }

    private fun openChatStream(serverUrl: String, generation: Int) {
        if (generation != serverGeneration) return
        val state = chat.value
        eventSource?.cancel()
        val listener = object : EventSourceListener() {
            override fun onEvent(
                eventSource: EventSource,
                id: String?,
                type: String?,
                data: String,
            ) {
                if (generation != serverGeneration) return
                when (type) {
                    "message" -> handleChatMessageEvent(generation, data)
                    "ready" -> handleChatReadyEvent(generation, data)
                    "status" -> handleChatStatusEvent(generation, data)
                    "reset" -> handleChatResetEvent(generation, data)
                }
            }

            override fun onFailure(
                eventSource: EventSource,
                t: Throwable?,
                response: Response?,
            ) {
                if (generation != serverGeneration) return
                handleChatFailure(generation)
            }

            override fun onClosed(eventSource: EventSource) {
                if (generation != serverGeneration) return
                handleChatFailure(generation)
            }
        }
        eventSource = api.openChatStream(serverUrl, state.cursor, state.instanceId, listener)
    }

    private fun handleChatMessageEvent(generation: Int, data: String) {
        val message = runCatching {
            HcmJson.parseChatMessage(JSONObject(data))
        }.getOrNull() ?: return
        viewModelScope.launch {
            if (generation != serverGeneration) return@launch
            applyChatMessage(message, countUnread = true)
        }
    }

    private fun handleChatReadyEvent(generation: Int, data: String) {
        val json = runCatching { JSONObject(data) }.getOrNull() ?: return
        val parsedStatus = runCatching {
            HcmJson.parseChatStatus(json.optJSONObject("status"))
        }.getOrNull()
        val cursor = json.optInt("cursor", 0)
        viewModelScope.launch {
            if (generation != serverGeneration) return@launch
            chatAttempt = 0
            chat.value = chat.value.copy(
                status = parsedStatus ?: chat.value.status,
                cursor = maxOf(chat.value.cursor, cursor),
                instanceId = parsedStatus?.instanceId ?: chat.value.instanceId,
                connection = ChatConnection.CONNECTED,
                initialLoading = false,
                loadError = null,
            )
        }
    }

    private fun handleChatStatusEvent(generation: Int, data: String) {
        val status = runCatching {
            HcmJson.parseChatStatus(JSONObject(data))
        }.getOrNull() ?: return
        viewModelScope.launch {
            if (generation != serverGeneration) return@launch
            chat.value = chat.value.copy(status = status)
        }
    }

    private fun handleChatResetEvent(generation: Int, data: String) {
        val snapshot = runCatching {
            HcmJson.parseChatSnapshot(JSONObject(data))
        }.getOrNull() ?: return
        viewModelScope.launch {
            if (generation != serverGeneration) return@launch
            val state = chat.value
            chat.value = state.copy(
                messages = snapshot.messages,
                cursor = snapshot.cursor,
                instanceId = snapshot.instanceId,
                status = snapshot.status,
                connection = ChatConnection.CONNECTED,
                initialLoading = false,
                loadError = null,
            )
        }
    }

    private fun handleChatFailure(generation: Int) {
        viewModelScope.launch {
            if (generation != serverGeneration) return@launch
            eventSource = null
            val state = chat.value
            val hasMessages = state.messages.isNotEmpty()
            chat.value = state.copy(
                connection = if (hasMessages) ChatConnection.RECONNECTING else ChatConnection.OFFLINE,
                initialLoading = false,
                loadError = if (hasMessages) state.loadError else "无法连接聊天服务，请检查网络或服务器地址",
            )
            scheduleChatReconnect(generation)
        }
    }

    private fun scheduleChatReconnect(generation: Int) {
        if (generation != serverGeneration) return
        chatReconnectJob?.cancel()
        chatAttempt = min(chatAttempt + 1, 5)
        val delayMs = minOf(1000L shl (chatAttempt - 1), 15_000L)
        chatReconnectJob = viewModelScope.launch {
            delay(delayMs)
            if (generation != serverGeneration) return@launch
            val serverUrl = activeServerUrl ?: return@launch
            chatReconnectJob = null
            openChatStream(serverUrl, generation)
        }
    }

    fun retryChat() {
        val serverUrl = activeServerUrl ?: return
        val generation = serverGeneration
        chatReconnectJob?.cancel()
        chatReconnectJob = null
        chatAttempt = 0
        val state = chat.value
        chat.value = state.copy(
            connection = if (state.messages.isEmpty()) {
                ChatConnection.CONNECTING
            } else {
                ChatConnection.RECONNECTING
            },
            loadError = if (state.messages.isEmpty()) null else state.loadError,
            initialLoading = state.messages.isEmpty(),
        )
        openChatStream(serverUrl, generation)
    }

    fun setChatVisible(visible: Boolean) {
        chatTabVisible = visible
        if (visible) chat.value = chat.value.copy(unread = 0)
    }

    fun setChatDraft(value: String) {
        chat.value = chat.value.copy(draft = value.take(500), sendError = null)
    }

    private fun applyChatMessage(message: ChatMessage, countUnread: Boolean) {
        val state = chat.value
        val existingIndex = state.messages.indexOfFirst { it.id == message.id }
        val messages = if (existingIndex >= 0) {
            state.messages.toMutableList().also { it[existingIndex] = message }
        } else {
            (state.messages + message).takeLast(250)
        }
        val shouldCount = countUnread
            && existingIndex < 0
            && !state.initialLoading
            && !chatTabVisible
        chat.value = state.copy(
            messages = messages,
            cursor = maxOf(state.cursor, message.seq),
            unread = if (shouldCount) state.unread + 1 else state.unread,
        )
    }

    fun sendChatDraft() {
        val state = chat.value
        if (state.sending) return
        val serverUrl = activeServerUrl ?: return
        val generation = serverGeneration
        if (state.connection != ChatConnection.CONNECTED) {
            chat.value = state.copy(sendError = "聊天服务尚未连接，请稍后再试")
            return
        }
        val player = normalizePlayerName(settings.value.playerName)
        if (player.isEmpty()) {
            chat.value = state.copy(sendError = "请先在聊天身份中填写游戏 ID")
            return
        }
        val text = state.draft.trim()
        if (text.isEmpty()) return
        if (text.startsWith("/") || text.startsWith("／")) {
            chat.value = state.copy(sendError = "聊天栏不能发送服务器指令")
            return
        }
        if (text.length > 500) {
            chat.value = state.copy(sendError = "消息最多 500 个字符")
            return
        }
        chat.value = state.copy(sending = true, sendError = null)
        viewModelScope.launch {
            try {
                val message = api.sendChatMessage(
                    baseUrl = serverUrl,
                    player = player,
                    text = text,
                    clientId = "android-${UUID.randomUUID()}",
                )
                if (generation != serverGeneration) return@launch
                applyChatMessage(message, countUnread = false)
                chat.value = chat.value.copy(sending = false, draft = "", sendError = null)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                if (generation == serverGeneration) {
                    chat.value = chat.value.copy(
                        sending = false,
                        sendError = error.message ?: "发送失败，请稍后再试",
                    )
                }
            }
        }
    }

    /* ---------- updates ---------- */

    fun checkForUpdate(manual: Boolean) {
        if (update.value.checking) return
        val serverUrl = activeServerUrl?.takeIf { it.isNotBlank() } ?: return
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
                    showDialog = available,
                    error = null,
                    lastCheckedAt = System.currentTimeMillis(),
                )
                if (!available && manual) events.tryEmit("当前已是最新版本")
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                if (generation != serverGeneration) return@launch
                val message = error.message ?: "检查更新失败"
                update.value = update.value.copy(
                    checking = false,
                    error = message,
                    lastCheckedAt = System.currentTimeMillis(),
                )
                if (manual) events.tryEmit(message)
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
        update.value = update.value.copy(showDialog = false)
    }

    fun showUpdateDialog() {
        if (update.value.latest != null) {
            update.value = update.value.copy(showDialog = true)
        }
    }

    fun downloadUpdate() {
        val release = update.value.latest ?: return
        if (release.versionCode <= BuildConfig.VERSION_CODE) return
        if (update.value.downloading) return
        val baseUrl = activeServerUrl ?: return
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
            InstallOutcome.NEED_PERMISSION -> events.tryEmit("请允许 HCM 安装未知应用，返回后再次点击安装")
            InstallOutcome.FAILED -> update.value = update.value.copy(error = "无法启动安装程序")
        }
    }

    override fun onCleared() {
        eventSource?.cancel()
        eventSource = null
        super.onCleared()
    }
}
