package top.haicube.hcl.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.ViewInAr
import androidx.compose.material.icons.filled.ViewAgenda
import androidx.compose.material.icons.filled.ViewModule
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.CancellationException
import net.millida.launcher.core.servers.ServerPing
import net.millida.launcher.core.servers.ServerStatus
import top.haicube.hcl.HclViewModel
import top.haicube.hcl.data.CustomServer
import top.haicube.hcl.data.ServerInfo
import top.haicube.hcl.data.StatusSnapshot
import top.haicube.hcl.data.validateCustomServerAddress
import top.haicube.hcl.ui.StatusUiState
import top.haicube.hcl.ui.components.HclCard
import top.haicube.hcl.ui.components.HclLogo
import top.haicube.hcl.ui.components.ScreenHeading
import top.haicube.hcl.ui.components.StatusPill
import top.haicube.hcl.ui.components.TagChip
import top.haicube.hcl.ui.theme.hclExtraColors
import top.haicube.hcl.util.copyToClipboard
import top.haicube.hcl.util.decodeServerIcon
import top.haicube.hcl.util.formatRelativeTime
import top.haicube.hcl.util.openUrl

@Composable
fun StatusScreen(
    viewModel: HclViewModel,
    state: StatusUiState,
    refreshSeconds: Int,
    twoColumns: Boolean,
    onTwoColumnsChange: (Boolean) -> Unit,
) {
    val snapshot = state.snapshot
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var customReload by remember { mutableIntStateOf(0) }
    var showAddCustomServer by rememberSaveable { mutableStateOf(false) }
    var pendingCustomDelete by remember { mutableStateOf<CustomServer?>(null) }
    val onCopy: (String) -> Unit = { address ->
        val copied = copyToClipboard(
            context,
            "服务器地址",
            address,
        )
        viewModel.notifyUser(if (copied) "已复制服务器地址" else "复制失败，请稍后再试")
    }
    val onOpenMap: (String) -> Unit = { url ->
        if (!openUrl(context, url)) {
            viewModel.notifyUser("无法打开网页地图")
        }
    }
    fun serverKey(server: ServerInfo): String =
        server.id.ifBlank { "${server.name}-${server.addresses.firstOrNull()?.address}" }
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(bottom = 24.dp),
    ) {
        item {
            ScreenHeading(
                eyebrow = "HaiCubeLauncher",
                title = "服务器状态",
                trailing = {
                    IconButton(
                        onClick = {
                            viewModel.refreshStatusNow()
                            customReload += 1
                        },
                        enabled = !state.refreshing,
                        modifier = Modifier
                            .size(44.dp)
                            .background(
                                MaterialTheme.colorScheme.surfaceContainerHigh,
                                RoundedCornerShape(16.dp),
                            ),
                    ) {
                        if (state.refreshing) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Filled.Refresh,
                                contentDescription = "刷新服务器状态",
                                tint = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                },
            )
        }

        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "自定义服务器",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold,
                    )
                    Text(
                        text = "添加服务器地址，并设置显示名称和备注。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                TextButton(onClick = { showAddCustomServer = true }) {
                    Icon(
                        imageVector = Icons.Filled.Add,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(4.dp))
                    Text("添加")
                }
            }
        }
        if (settings.customServers.isEmpty()) {
            item {
                Text(
                    text = "还没有添加自定义服务器。",
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            items(settings.customServers, key = { it.id }) { server ->
                CustomServerCard(
                    server = server,
                    reload = customReload,
                    onDelete = { pendingCustomDelete = server },
                )
                Spacer(Modifier.height(10.dp))
            }
        }
        item {
            Text(
                text = "海立方服务器",
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.ExtraBold,
            )
        }

        if (snapshot == null) {
            if (state.error != null) {
                item {
                    StatusErrorCard(
                        message = state.error,
                        onRetry = { viewModel.refreshStatusNow() },
                    )
                }
            } else {
                item {
                    StatusLoadingCard()
                }
            }
            return@LazyColumn
        }

        item { StatusHero(snapshot) }

        if (state.error != null) {
            item {
                StatusNotice(text = "刷新失败：${state.error}")
            }
        }

        item {
            ServerListHeading(
                snapshot = snapshot,
                refreshSeconds = refreshSeconds,
                twoColumns = twoColumns,
                onToggleColumns = { onTwoColumnsChange(!twoColumns) },
            )
        }

        if (twoColumns) {
            items(
                items = snapshot.servers.chunked(2),
                key = { row -> row.joinToString("|") { serverKey(it) } },
            ) { row ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    row.forEach { server ->
                        ServerCard(
                            server = server,
                            compact = true,
                            modifier = Modifier.weight(1f),
                            onCopy = onCopy,
                            onOpenMap = onOpenMap,
                        )
                    }
                    if (row.size == 1) {
                        Spacer(Modifier.weight(1f))
                    }
                }
                Spacer(Modifier.height(8.dp))
            }
        } else {
            items(
                items = snapshot.servers,
                key = { serverKey(it) },
            ) { server ->
                ServerCard(
                    server = server,
                    compact = false,
                    modifier = Modifier.padding(horizontal = 20.dp),
                    onCopy = onCopy,
                    onOpenMap = onOpenMap,
                )
                Spacer(Modifier.height(12.dp))
            }
        }
    }

    if (showAddCustomServer) {
        AddCustomServerDialog(
            existing = settings.customServers,
            onDismiss = { showAddCustomServer = false },
            onAdd = { address, name, note ->
                viewModel.addCustomServer(address, name, note)
            },
        )
    }
    pendingCustomDelete?.let { server ->
        AlertDialog(
            onDismissRequest = { pendingCustomDelete = null },
            title = { Text("删除自定义服务器") },
            text = { Text("确定删除“${server.displayName}”吗？不会影响游戏内的服务器列表。") },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.deleteCustomServer(server.id)
                        pendingCustomDelete = null
                    },
                ) {
                    Text("删除")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingCustomDelete = null }) {
                    Text("取消")
                }
            },
        )
    }
}

private sealed interface CustomServerPing {
    data object Loading : CustomServerPing
    data class Online(val status: ServerStatus) : CustomServerPing
    data object Offline : CustomServerPing
}

@Composable
private fun CustomServerCard(
    server: CustomServer,
    reload: Int,
    onDelete: () -> Unit,
) {
    val extra = hclExtraColors()
    val ping by produceState<CustomServerPing>(
        initialValue = CustomServerPing.Loading,
        key1 = server.address,
        key2 = reload,
    ) {
        value = try {
            CustomServerPing.Online(ServerPing.ping(server.address))
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            CustomServerPing.Offline
        }
    }
    val status = (ping as? CustomServerPing.Online)?.status
    val icon = remember(status?.iconBase64) {
        decodeServerIcon(status?.iconBase64?.let { "data:image/png;base64,$it" })
    }
    HclCard(
        modifier = Modifier.padding(horizontal = 20.dp),
        contentPadding = PaddingValues(14.dp),
    ) {
        Row(verticalAlignment = Alignment.Top) {
            Surface(
                modifier = Modifier.size(44.dp),
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
            ) {
                if (icon != null) {
                    Image(
                        bitmap = icon,
                        contentDescription = null,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop,
                    )
                } else {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Filled.ViewInAr,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(24.dp),
                        )
                    }
                }
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 12.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = server.displayName,
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    when (ping) {
                        CustomServerPing.Loading -> StatusPill(
                            text = "查询中",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            background = MaterialTheme.colorScheme.surfaceContainerHigh,
                        )
                        is CustomServerPing.Online -> StatusPill(
                            text = "在线",
                            color = extra.success,
                            background = extra.successContainer.copy(alpha = 0.85f),
                        )
                        CustomServerPing.Offline -> StatusPill(
                            text = "离线",
                            color = MaterialTheme.colorScheme.error,
                            background = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.80f),
                        )
                    }
                }
                if (server.name.isNotBlank()) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = server.address,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (server.note.isNotBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = server.note,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
                when {
                    status != null -> {
                        Spacer(Modifier.height(6.dp))
                        val details = buildString {
                            append("${status.online}/${status.max} 名玩家")
                            if (status.version.isNotBlank()) append(" · ${status.version}")
                            append(" · ${status.latencyMs} ms")
                        }
                        Text(
                            text = details,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (status.motd.isNotBlank()) {
                            Spacer(Modifier.height(6.dp))
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.65f),
                            ) {
                                Text(
                                    text = status.motd.replace(Regex("§."), ""),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                    ping == CustomServerPing.Offline -> {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "无法连接，服务器可能离线或地址有误。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            IconButton(
                onClick = onDelete,
                modifier = Modifier.size(38.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.Delete,
                    contentDescription = "删除${server.displayName}",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun AddCustomServerDialog(
    existing: List<CustomServer>,
    onDismiss: () -> Unit,
    onAdd: (address: String, name: String, note: String) -> Boolean,
) {
    var address by remember { mutableStateOf("") }
    var displayName by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("添加自定义服务器") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = address,
                    onValueChange = {
                        address = it
                        error = null
                    },
                    label = { Text("服务器地址") },
                    placeholder = { Text("例如 play.example.com 或 host:25565") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = displayName,
                    onValueChange = { displayName = it },
                    label = { Text("显示名称（可选）") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("备注（可选）") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (error != null) {
                    Text(
                        text = error.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val cleanedAddress = address.trim()
                    val problem = validateCustomServerAddress(cleanedAddress, existing)
                    if (problem != null) {
                        error = problem
                    } else if (onAdd(cleanedAddress, displayName, note)) {
                        onDismiss()
                    } else {
                        error = "无法添加这个服务器，请检查地址或是否已存在。"
                    }
                },
            ) {
                Text("添加")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        },
    )
}

@Composable
private fun StatusLoadingCard() {
    HclCard(
        modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
        contentPadding = PaddingValues(28.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.5.dp)
            Column(Modifier.padding(start = 14.dp)) {
                Text(
                    text = "正在查询服务器状态",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = "稍等，正在尝试直连探测和公共状态服务。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun StatusErrorCard(message: String, onRetry: () -> Unit) {
    val extra = hclExtraColors()
    HclCard(
        modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
        contentPadding = PaddingValues(24.dp),
    ) {
        Icon(
            imageVector = Icons.Filled.CloudOff,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.error,
            modifier = Modifier.size(34.dp),
        )
        Spacer(Modifier.height(12.dp))
        Text(
            text = "无法连接服务器状态服务",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(14.dp))
        Button(onClick = onRetry, shape = RoundedCornerShape(14.dp)) {
            Text("重试")
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = "请确认 HCL 服务地址正确并且手机可以访问该服务。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun StatusNotice(text: String) {
    val extra = hclExtraColors()
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 4.dp),
        shape = RoundedCornerShape(16.dp),
        color = extra.warningContainer.copy(alpha = 0.72f),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Filled.Warning,
                contentDescription = null,
                tint = extra.onWarningContainer,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = text,
                modifier = Modifier.padding(start = 8.dp),
                style = MaterialTheme.typography.bodySmall,
                color = extra.onWarningContainer,
            )
        }
    }
}

@Composable
private fun StatusHero(snapshot: StatusSnapshot) {
    val extra = hclExtraColors()
    val allOnline = snapshot.serverCount > 0 && snapshot.onlineCount == snapshot.serverCount
    val noneOnline = snapshot.onlineCount == 0
    val pillColor = when {
        allOnline -> extra.success
        noneOnline -> MaterialTheme.colorScheme.error
        else -> extra.warning
    }
    val pillBg = when {
        allOnline -> extra.successContainer.copy(alpha = 0.85f)
        noneOnline -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.85f)
        else -> extra.warningContainer.copy(alpha = 0.85f)
    }
    val heroLine = when {
        allOnline -> "所有分组运行正常"
        noneOnline -> "服务器暂时都无法连接"
        else -> "部分分组暂时无法连接"
    }
    Box(
        modifier = Modifier
            .padding(horizontal = 20.dp, vertical = 8.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(28.dp))
            .background(
                Brush.linearGradient(
                    listOf(
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f),
                        MaterialTheme.colorScheme.surfaceContainerLow,
                    ),
                ),
            )
            .border(
                1.dp,
                MaterialTheme.colorScheme.primary.copy(alpha = 0.20f),
                RoundedCornerShape(28.dp),
            ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "HCL NETWORK",
                    style = MaterialTheme.typography.labelSmall,
                    letterSpacing = 1.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(
                    text = "海立方服务器",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(10.dp))
                StatusPill(
                    text = "${snapshot.onlineCount} / ${snapshot.serverCount} 组在线 · ${snapshot.totalPlayers} 名玩家",
                    color = pillColor,
                    background = pillBg,
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    text = heroLine,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            HclLogo(
                size = 104.dp,
                modifier = Modifier.padding(start = 8.dp),
            )
        }
    }
}

@Composable
private fun ServerListHeading(
    snapshot: StatusSnapshot,
    refreshSeconds: Int,
    twoColumns: Boolean,
    onToggleColumns: () -> Unit,
) {
    val refreshText = if (refreshSeconds <= 0) {
        "自动刷新已关闭"
    } else {
        "每 $refreshSeconds 秒自动刷新"
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "服务器列表",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Text(
                text = "更新于 ${formatRelativeTime(snapshot.updatedAt)} · $refreshText",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        IconButton(
            onClick = onToggleColumns,
            modifier = Modifier
                .size(40.dp)
                .background(
                    MaterialTheme.colorScheme.surfaceContainerHigh,
                    RoundedCornerShape(14.dp),
                ),
        ) {
            Icon(
                imageVector = if (twoColumns) Icons.Filled.ViewAgenda else Icons.Filled.ViewModule,
                contentDescription = if (twoColumns) "切换为单列显示" else "切换为双列显示",
                tint = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

@Composable
private fun ServerCard(
    server: ServerInfo,
    compact: Boolean,
    onCopy: (String) -> Unit,
    onOpenMap: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val extra = hclExtraColors()
    val icon = remember(server.icon) { decodeServerIcon(server.icon) }
    var expanded by rememberSaveable(server.id) { mutableStateOf(false) }
    val primaryAddress = server.addresses.firstOrNull { it.primary } ?: server.addresses.firstOrNull()

    HclCard(
        modifier = modifier,
        contentPadding = PaddingValues(if (compact) 12.dp else 16.dp),
    ) {
        Row(verticalAlignment = Alignment.Top) {
            Surface(
                modifier = Modifier.size(if (compact) 38.dp else 46.dp),
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
            ) {
                if (icon != null) {
                    Image(
                        bitmap = icon,
                        contentDescription = null,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop,
                    )
                } else {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Filled.ViewInAr,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(if (compact) 22.dp else 26.dp),
                        )
                    }
                }
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = if (compact) 10.dp else 12.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = server.name,
                        modifier = Modifier.weight(1f),
                        style = if (compact) {
                            MaterialTheme.typography.titleSmall
                        } else {
                            MaterialTheme.typography.titleMedium
                        },
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (!compact) {
                        StatusPill(
                            text = if (server.online) "在线" else "离线",
                            color = if (server.online) extra.success else MaterialTheme.colorScheme.error,
                            background = if (server.online) {
                                extra.successContainer.copy(alpha = 0.85f)
                            } else {
                                MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.80f)
                            },
                        )
                    }
                }
                if (!compact) {
                    Spacer(Modifier.height(6.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (server.type.isNotBlank()) {
                            TagChip(server.type.uppercase())
                        }
                        server.tags.take(2).forEach { tag -> TagChip(tag) }
                    }
                }
            }
        }

        if (!compact && server.description.isNotBlank()) {
            Text(
                text = server.description,
                modifier = Modifier.padding(top = 12.dp),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (!server.online && !server.error.isNullOrBlank()) {
            Text(
                text = "离线原因：${server.error}",
                modifier = Modifier.padding(top = 4.dp),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }
        if (!compact && server.motd.isNotBlank() && server.motd != server.description) {
            Spacer(Modifier.height(8.dp))
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.65f),
            ) {
                Text(
                    text = server.motd,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        if (compact) {
            Spacer(Modifier.height(8.dp))
            val summary = if (server.online) {
                listOfNotNull(
                    "在线 ${server.players.online}/${server.players.max}",
                    server.latencyMs?.let { "延迟 $it ms" },
                    server.version.name.takeIf { it.isNotBlank() },
                ).joinToString(" · ")
            } else {
                "离线"
            }
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.7f),
            ) {
                Text(
                    text = summary,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.height(8.dp))
        } else {
            Spacer(Modifier.height(12.dp))
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.7f),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 10.dp),
                ) {
                    StatColumn(
                        label = "在线玩家",
                        value = if (server.online) "${server.players.online}/${server.players.max}" else "—",
                        modifier = Modifier.weight(1f),
                    )
                    StatColumn(
                        label = "延迟",
                        value = if (server.online && server.latencyMs != null) "${server.latencyMs} ms" else "—",
                        modifier = Modifier.weight(0.85f),
                    )
                    StatColumn(
                        label = "版本",
                        value = if (server.online) server.version.name.ifBlank { "—" } else "—",
                        modifier = Modifier.weight(1.25f),
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
        }

        if (primaryAddress != null) {
            AddressPill(
                address = primaryAddress.address,
                onCopy = onCopy,
            )
        }
        if (!compact && server.addresses.isNotEmpty()) {
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "全部线路 (${server.addresses.size})",
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { expanded = !expanded }
                        .padding(vertical = 6.dp),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                val mapUrl = server.mapUrl
                if (mapUrl != null) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onOpenMap(mapUrl) }
                            .padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "网页地图",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Icon(
                            imageVector = Icons.Filled.OpenInNew,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .padding(start = 4.dp)
                                .size(15.dp),
                        )
                    }
                }
                Icon(
                    imageVector = if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                    contentDescription = if (expanded) "收起线路" else "展开线路",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .padding(start = 6.dp)
                        .size(18.dp),
                )
            }
        }
        if (!compact && expanded) {
            server.addresses.forEach { address ->
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = address.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = address.address,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    IconButton(onClick = { onCopy(address.address) }) {
                        Icon(
                            imageVector = Icons.Filled.ContentCopy,
                            contentDescription = "复制 ${address.address}",
                            modifier = Modifier.size(19.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StatColumn(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier = modifier.padding(horizontal = 6.dp)) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun AddressPill(address: String, onCopy: (String) -> Unit) {
    Surface(
        modifier = Modifier
            .clip(RoundedCornerShape(13.dp))
            .clickable { onCopy(address) },
        shape = RoundedCornerShape(13.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
    ) {
        Row(
            modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = address,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            Icon(
                imageVector = Icons.Filled.ContentCopy,
                contentDescription = "复制服务器地址",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .padding(8.dp)
                    .size(17.dp),
            )
        }
    }
}
