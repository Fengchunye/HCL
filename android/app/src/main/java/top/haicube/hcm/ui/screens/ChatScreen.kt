package top.haicube.hcm.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Send
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import top.haicube.hcm.HcmViewModel
import top.haicube.hcm.data.AppMeta
import top.haicube.hcm.data.AppSettings
import top.haicube.hcm.data.ChatMessage
import top.haicube.hcm.data.normalizePlayerName
import top.haicube.hcm.ui.ChatConnection
import top.haicube.hcm.ui.ChatUiState
import top.haicube.hcm.ui.components.ScreenHeading
import top.haicube.hcm.ui.components.StatusPill
import top.haicube.hcm.ui.theme.PixelFontFamily
import top.haicube.hcm.util.formatClock
import top.haicube.hcm.util.playerColor

private val ChatPanel = Color(0xFF07111F)
private val ChatPanelBorder = Color(0x26FFFFFF)
private val ChatText = Color(0xFFE7EEF8)
private val ChatMuted = Color(0xFF94A6BC)
private val ChatBracket = Color(0xFFB9C8DC)
private val ChatSystemPrefix = Color(0xFF7FC8FF)
private val ChatJoin = Color(0xFF8FE39A)
private val ChatLeave = Color(0xFFFF9C9C)

private enum class ChatBannerTone {
    INFO,
    WARNING,
}

private data class ChatConnectionUi(
    val label: String,
    val color: Color,
    val background: Color,
    val banner: String? = null,
    val bannerTone: ChatBannerTone = ChatBannerTone.INFO,
)

@Composable
fun ChatScreen(
    viewModel: HcmViewModel,
    state: ChatUiState,
    meta: AppMeta,
    settings: AppSettings,
) {
    var showIdentity by remember { mutableStateOf(false) }
    val connectionUi = chatConnectionUi(state, meta)
    val chatFont = if (settings.pixelFont) PixelFontFamily else FontFamily.Default

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(
                        MaterialTheme.colorScheme.background,
                        MaterialTheme.colorScheme.surfaceContainerLow,
                    ),
                ),
            )
            .statusBarsPadding()
            .imePadding(),
    ) {
        ScreenHeading(
            eyebrow = "ProxyChat",
            title = "跨服聊天",
            subtitle = "群服消息实时同步",
        )

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp)
                .clip(RoundedCornerShape(26.dp))
                .background(ChatPanel)
                .border(1.dp, ChatPanelBorder, RoundedCornerShape(26.dp)),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .clickable { showIdentity = true },
                    shape = RoundedCornerShape(50),
                    color = Color(0xFF142A42),
                    border = BorderStroke(1.dp, Color(0x30FFFFFF)),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Person,
                            contentDescription = null,
                            tint = ChatSystemPrefix,
                            modifier = Modifier.size(15.dp),
                        )
                        Text(
                            text = settings.playerName.ifBlank { "设置游戏 ID" },
                            modifier = Modifier.padding(start = 5.dp),
                            color = ChatText,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                        )
                    }
                }
                Spacer(Modifier.weight(1f))
                StatusPill(
                    text = connectionUi.label,
                    color = connectionUi.color,
                    background = connectionUi.background,
                )
            }

            if (connectionUi.banner != null) {
                val bannerBg = if (connectionUi.bannerTone == ChatBannerTone.WARNING) {
                    Color(0xFF3A2E12)
                } else {
                    Color(0xFF123354)
                }
                val bannerColor = if (connectionUi.bannerTone == ChatBannerTone.WARNING) {
                    Color(0xFFFFD994)
                } else {
                    Color(0xFFA9DDFF)
                }
                Text(
                    text = connectionUi.banner,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(bannerBg)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    color = bannerColor,
                    fontSize = 11.5.sp,
                    lineHeight = 16.sp,
                )
                Spacer(Modifier.height(4.dp))
            }

            MessageArea(
                viewModel = viewModel,
                state = state,
                settings = settings,
                fontFamily = chatFont,
                modifier = Modifier.weight(1f),
            )

            if (state.sendError != null) {
                Text(
                    text = state.sendError,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                    color = ChatLeave,
                    fontSize = 11.5.sp,
                    lineHeight = 16.sp,
                )
            }

            ChatComposer(
                viewModel = viewModel,
                state = state,
                canSend = state.connection == ChatConnection.CONNECTED
                    && !state.initialLoading
                    && !state.sending
                    && state.draft.isNotBlank(),
                fontFamily = chatFont,
            )
        }
    }

    if (showIdentity) {
        IdentityDialog(
            currentName = settings.playerName,
            onDismiss = { showIdentity = false },
            onSave = { name ->
                viewModel.setPlayerName(name)
                showIdentity = false
            },
        )
    }
}

private fun chatConnectionUi(state: ChatUiState, meta: AppMeta): ChatConnectionUi {
    val status = state.status ?: meta.chat
    val mode = status.mode
    val bridgeOnline = status.bridge.online
    val offlineEmpty = state.loadError != null && state.messages.isEmpty() && !state.initialLoading
    return when {
        offlineEmpty -> ChatConnectionUi(
            label = "连接中断",
            color = Color(0xFFFFB4AB),
            background = Color(0xFF421B18),
        )
        state.initialLoading || state.connection == ChatConnection.CONNECTING -> ChatConnectionUi(
            label = "连接中",
            color = Color(0xFF9FDDFF),
            background = Color(0xFF123354),
        )
        state.connection == ChatConnection.RECONNECTING -> ChatConnectionUi(
            label = "重连中",
            color = Color(0xFFFFD37A),
            background = Color(0xFF3A2E12),
            banner = "与聊天服务的连接中断，正在自动重连…",
            bannerTone = ChatBannerTone.WARNING,
        )
        state.connection == ChatConnection.OFFLINE -> ChatConnectionUi(
            label = "连接中断",
            color = Color(0xFFFFB4AB),
            background = Color(0xFF421B18),
        )
        state.connection == ChatConnection.CONNECTED && mode == "demo" -> ChatConnectionUi(
            label = "演示模式",
            color = Color(0xFFB9D2F5),
            background = Color(0xFF1B3048),
            banner = "演示模式 · 当前消息来自本地模拟，尚未连接游戏服务器。",
            bannerTone = ChatBannerTone.INFO,
        )
        state.connection == ChatConnection.CONNECTED && mode == "bridge" && !bridgeOnline -> ChatConnectionUi(
            label = "等待聊天桥",
            color = Color(0xFFFFD37A),
            background = Color(0xFF3A2E12),
            banner = "聊天桥尚未就绪，发送消息可能会失败。",
            bannerTone = ChatBannerTone.WARNING,
        )
        else -> ChatConnectionUi(
            label = "已连接",
            color = Color(0xFF8FE39A),
            background = Color(0xFF153B21),
        )
    }
}

@Composable
private fun MessageArea(
    viewModel: HcmViewModel,
    state: ChatUiState,
    settings: AppSettings,
    fontFamily: FontFamily,
    modifier: Modifier = Modifier,
) {
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    var loadedOnce by remember { mutableStateOf(false) }
    var previousCount by remember { mutableStateOf(0) }
    var newBelow by remember { mutableStateOf(0) }
    val isAtBottom by remember {
        derivedStateOf {
            val layout = listState.layoutInfo
            val total = layout.totalItemsCount
            total == 0 || (layout.visibleItemsInfo.lastOrNull()?.index ?: -1) >= total - 2
        }
    }

    LaunchedEffect(state.messages.size, state.initialLoading) {
        val count = state.messages.size
        if (state.initialLoading) {
            previousCount = count
            return@LaunchedEffect
        }
        if (!loadedOnce) {
            loadedOnce = true
            previousCount = count
            if (count > 0) listState.scrollToItem(count - 1)
            return@LaunchedEffect
        }
        if (count > previousCount) {
            if (isAtBottom) {
                listState.animateScrollToItem(count - 1)
                newBelow = 0
            } else {
                newBelow += count - previousCount
            }
        }
        previousCount = count
    }

    Box(
        modifier = modifier.fillMaxWidth(),
    ) {
        PixelChatBackground(Modifier.matchParentSize())

        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            items(
                count = state.messages.size,
                key = { index ->
                    state.messages[index].id.ifBlank {
                        "seq-${state.messages[index].seq}-${state.messages[index].ts}-$index"
                    }
                },
            ) { index ->
                ChatLine(
                    message = state.messages[index],
                    showTimestamp = settings.chatTimestamps,
                    fontFamily = fontFamily,
                )
            }
        }

        if (state.messages.isEmpty()) {
            when {
                state.initialLoading || state.connection == ChatConnection.CONNECTING -> {
                    Column(
                        modifier = Modifier.align(Alignment.Center),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(24.dp),
                            strokeWidth = 2.5.dp,
                            color = ChatSystemPrefix,
                        )
                        Text(
                            text = "正在进入聊天频道…",
                            modifier = Modifier.padding(top = 12.dp),
                            color = ChatMuted,
                            fontSize = 12.5.sp,
                        )
                    }
                }
                state.loadError != null -> {
                    Column(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(horizontal = 28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Icon(
                            imageVector = Icons.Filled.CloudOff,
                            contentDescription = null,
                            tint = ChatLeave,
                            modifier = Modifier.size(30.dp),
                        )
                        Text(
                            text = "无法进入聊天频道",
                            modifier = Modifier.padding(top = 10.dp),
                            color = ChatText,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = state.loadError,
                            modifier = Modifier.padding(top = 4.dp),
                            color = ChatMuted,
                            fontSize = 12.sp,
                            lineHeight = 17.sp,
                        )
                        Button(
                            onClick = { viewModel.retryChat() },
                            modifier = Modifier.padding(top = 14.dp),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary,
                            ),
                        ) {
                            Text("重新连接")
                        }
                    }
                }
                state.connection == ChatConnection.CONNECTED -> {
                    Text(
                        text = "还没有人说话，来打个招呼吧！",
                        modifier = Modifier.align(Alignment.Center),
                        color = ChatMuted,
                        fontSize = 13.sp,
                    )
                }
            }
        }

        if (newBelow > 0) {
            Surface(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 10.dp)
                    .clip(RoundedCornerShape(50))
                    .clickable {
                        scope.launch {
                            if (state.messages.isNotEmpty()) {
                                listState.animateScrollToItem(state.messages.lastIndex)
                            }
                            newBelow = 0
                        }
                    },
                shape = RoundedCornerShape(50),
                color = Color(0xEE142A42),
                border = BorderStroke(1.dp, Color(0x33FFFFFF)),
            ) {
                Text(
                    text = "下方有 $newBelow 条新消息",
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    color = ChatSystemPrefix,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                )
            }
        }
    }
}

@Composable
private fun ChatComposer(
    viewModel: HcmViewModel,
    state: ChatUiState,
    canSend: Boolean,
    fontFamily: FontFamily,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .weight(1f)
                .clip(RoundedCornerShape(16.dp))
                .background(Color(0xFF101F31))
                .border(1.dp, Color(0x26FFFFFF), RoundedCornerShape(16.dp))
                .padding(horizontal = 12.dp, vertical = 11.dp),
        ) {
            if (state.draft.isEmpty()) {
                Text(
                    text = if (state.connection == ChatConnection.CONNECTED) {
                        "发送到跨服聊天…"
                    } else {
                        "连接聊天服务后即可发言…"
                    },
                    color = Color(0xFF6C819B),
                    fontSize = 14.sp,
                )
            }
            BasicTextField(
                value = state.draft,
                onValueChange = viewModel::setChatDraft,
                modifier = Modifier.fillMaxWidth(),
                enabled = !state.initialLoading,
                singleLine = true,
                textStyle = TextStyle(
                    color = ChatText,
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                    fontFamily = fontFamily,
                ),
                cursorBrush = SolidColor(ChatSystemPrefix),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(
                    onSend = { if (canSend) viewModel.sendChatDraft() },
                ),
            )
        }
        Spacer(Modifier.width(8.dp))
        Surface(
            modifier = Modifier
                .size(46.dp)
                .clip(CircleShape)
                .clickable(enabled = canSend) { if (canSend) viewModel.sendChatDraft() },
            shape = CircleShape,
            color = if (canSend) MaterialTheme.colorScheme.primary else Color(0xFF1B2B3D),
        ) {
            Box(contentAlignment = Alignment.Center) {
                if (state.sending) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = ChatPanel,
                    )
                } else {
                    Icon(
                        imageVector = Icons.Filled.Send,
                        contentDescription = "发送消息",
                        tint = if (canSend) MaterialTheme.colorScheme.onPrimary else ChatMuted,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun ChatLine(
    message: ChatMessage,
    showTimestamp: Boolean,
    fontFamily: FontFamily,
) {
    val text = buildChatAnnotatedString(message, showTimestamp)
    SelectionContainer {
        Text(
            text = text,
            fontFamily = fontFamily,
            fontSize = 14.sp,
            lineHeight = 21.sp,
            color = ChatText,
        )
    }
}

private fun buildChatAnnotatedString(
    message: ChatMessage,
    showTimestamp: Boolean,
): AnnotatedString {
    return buildAnnotatedString {
        if (showTimestamp && message.ts > 0) {
            withStyle(SpanStyle(color = ChatMuted)) {
                append("[${formatClock(message.ts)}] ")
            }
        }
        when (message.kind) {
            "chat" -> {
                if (!message.server.isNullOrBlank()) {
                    withStyle(SpanStyle(color = ChatMuted)) {
                        append("[${message.server}] ")
                    }
                }
                withStyle(SpanStyle(color = ChatBracket)) { append("<") }
                withStyle(SpanStyle(color = playerColor(message.player))) {
                    append(message.player.ifBlank { "未知玩家" })
                }
                withStyle(SpanStyle(color = ChatBracket)) { append("> ") }
                withStyle(SpanStyle(color = ChatText)) { append(message.text) }
            }
            "join", "leave" -> {
                val join = message.kind == "join"
                withStyle(
                    SpanStyle(
                        color = if (join) ChatJoin else ChatLeave,
                        fontWeight = FontWeight.Bold,
                    ),
                ) {
                    append(if (join) "[+] " else "[-] ")
                }
                val fallback = if (join) "加入了游戏" else "离开了游戏"
                withStyle(SpanStyle(color = ChatText)) {
                    val playerPart = if (message.player.isNotBlank()) "${message.player} " else ""
                    append(playerPart + (message.text.ifBlank { fallback }))
                }
                if (!message.server.isNullOrBlank()) {
                    withStyle(SpanStyle(color = ChatMuted)) {
                        append(" · ${message.server}")
                    }
                }
            }
            else -> {
                withStyle(SpanStyle(color = ChatSystemPrefix)) { append("[HCM] ") }
                withStyle(SpanStyle(color = ChatBracket)) { append(message.text) }
            }
        }
    }
}

@Composable
private fun IdentityDialog(
    currentName: String,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
) {
    var value by remember(currentName) { mutableStateOf(currentName) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("聊天身份") },
        text = {
            Column {
                Text(
                    text = "设置游戏中使用的 ID，聊天栏会以这个名字显示你的发言。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = value,
                    onValueChange = { value = it.take(24) },
                    singleLine = true,
                    label = { Text("游戏 ID") },
                    placeholder = { Text("例如 Misaka") },
                    supportingText = { Text("${value.length}/24") },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(normalizePlayerName(value)) }) {
                Text("保存")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消")
            }
        },
    )
}

@Composable
private fun PixelChatBackground(modifier: Modifier) {
    Canvas(modifier = modifier) {
        drawRect(
            brush = Brush.verticalGradient(
                listOf(Color(0xFF0B2037), Color(0xFF07182A), Color(0xFF05111E)),
            ),
        )
        val w = size.width
        val h = size.height
        val starSize = w * 0.008f
        val stars = listOf(
            0.12f to 0.10f,
            0.28f to 0.22f,
            0.44f to 0.07f,
            0.62f to 0.18f,
            0.78f to 0.09f,
            0.90f to 0.26f,
            0.35f to 0.34f,
            0.70f to 0.36f,
        )
        stars.forEachIndexed { index, (x, y) ->
            drawRect(
                color = Color(0xFFCFE3FF).copy(alpha = if (index % 2 == 0) 0.35f else 0.22f),
                topLeft = Offset(w * x, h * y),
                size = Size(starSize, starSize),
            )
        }
        // Blocky clouds near the top.
        val clouds = listOf(
            Triple(0.05f, 0.42f, 0.22f),
            Triple(0.56f, 0.50f, 0.30f),
            Triple(0.32f, 0.15f, 0.14f),
        )
        clouds.forEach { (x, y, width) ->
            val cloudColor = Color(0xFF7C9ABF).copy(alpha = 0.10f)
            drawRect(
                color = cloudColor,
                topLeft = Offset(w * x, h * y),
                size = Size(w * width, h * 0.035f),
            )
            drawRect(
                color = cloudColor,
                topLeft = Offset(w * (x + 0.04f), h * (y - 0.025f)),
                size = Size(w * (width - 0.08f), h * 0.035f),
            )
        }
        // Pixel hills at the bottom.
        val columns = 16
        for (column in 0 until columns) {
            val wave = when (column % 4) {
                0 -> 0.80f
                1 -> 0.84f
                2 -> 0.78f
                else -> 0.86f
            }
            drawRect(
                color = Color(0xFF0D263C).copy(alpha = 0.85f),
                topLeft = Offset(w * column / columns, h * wave),
                size = Size(w / columns + 1f, h * (1f - wave)),
            )
        }
        // Ground line.
        drawRect(
            color = Color(0xFF173A55).copy(alpha = 0.55f),
            topLeft = Offset(0f, h * 0.93f),
            size = Size(w, h * 0.07f),
        )
    }
}
