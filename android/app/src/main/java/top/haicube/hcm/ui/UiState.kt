package top.haicube.hcm.ui

import top.haicube.hcm.data.AndroidRelease
import top.haicube.hcm.data.ChatMessage
import top.haicube.hcm.data.ChatStatus
import top.haicube.hcm.data.StatusSnapshot

enum class HcmTab {
    STATUS,
    CHAT,
    HELP,
    SETTINGS,
}

data class StatusUiState(
    val snapshot: StatusSnapshot? = null,
    val refreshing: Boolean = false,
    val error: String? = null,
    val lastLoadedAt: Long = 0L,
)

enum class ChatConnection {
    IDLE,
    CONNECTING,
    CONNECTED,
    RECONNECTING,
    OFFLINE,
}

data class ChatUiState(
    val messages: List<ChatMessage> = emptyList(),
    val status: ChatStatus? = null,
    val connection: ChatConnection = ChatConnection.IDLE,
    val loadError: String? = null,
    val draft: String = "",
    val sending: Boolean = false,
    val sendError: String? = null,
    val unread: Int = 0,
    val instanceId: String? = null,
    val cursor: Int = 0,
    val initialLoading: Boolean = true,
)

data class UpdateUiState(
    val checking: Boolean = false,
    val latest: AndroidRelease? = null,
    val showDialog: Boolean = false,
    val error: String? = null,
    val downloading: Boolean = false,
    val progress: Float = 0f,
    val downloadedFile: String? = null,
    val lastCheckedAt: Long = 0L,
)
