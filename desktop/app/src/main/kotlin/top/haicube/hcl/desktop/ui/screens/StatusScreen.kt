package top.haicube.hcl.desktop.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Base64
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.jetbrains.skia.Image as SkiaImage
import net.millida.launcher.core.http.Downloader
import net.millida.launcher.core.servers.ServerPing
import net.millida.launcher.core.servers.ServerStatus
import top.haicube.hcl.desktop.LauncherController
import top.haicube.hcl.desktop.data.DesktopCustomServer
import top.haicube.hcl.desktop.ui.Badge
import top.haicube.hcl.desktop.ui.ConfirmDialog
import top.haicube.hcl.desktop.ui.HclCard
import top.haicube.hcl.desktop.ui.PageHeader

@Serializable
private data class ServerStatusPayload(
    val updatedAt: Long = 0,
    val serverCount: Int = 0,
    val onlineCount: Int = 0,
    val totalPlayers: Int = 0,
    val servers: List<ServerStatusItem> = emptyList(),
)

@Serializable
private data class ServerStatusItem(
    val id: String = "",
    val name: String = "",
    val type: String = "",
    val description: String = "",
    val versionHint: String = "",
    val tags: List<String> = emptyList(),
    val addresses: List<ServerAddressItem> = emptyList(),
    val online: Boolean = false,
    val players: ServerPlayers = ServerPlayers(),
    val version: ServerVersion = ServerVersion(),
    val motd: String = "",
    val icon: String = "",
    val latencyMs: Long? = null,
)

@Serializable
private data class ServerAddressItem(val label: String = "", val address: String = "", val primary: Boolean = false)

@Serializable
private data class ServerPlayers(val online: Int = 0, val max: Int = 0)

@Serializable
private data class ServerVersion(val name: String = "", val protocol: Int? = null)

private sealed interface CustomPingState {
    data object Loading : CustomPingState
    data class Online(val status: ServerStatus) : CustomPingState
    data object Offline : CustomPingState
}

@Composable
fun StatusScreen(controller: LauncherController) {
    var status by remember { mutableStateOf<ServerStatusPayload?>(null) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var reload by remember { mutableIntStateOf(0) }
    var showAddDialog by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<DesktopCustomServer?>(null) }
    val settings by controller.settings.collectAsState()
    val customServers = settings.customServers
    val json = remember { Json { ignoreUnknownKeys = true; isLenient = true } }

    LaunchedEffect(controller.serverUrl, reload) {
        loading = true
        error = null
        val url = controller.serverUrl.trimEnd('/') + "/api/status"
        runCatching {
            val body = Downloader().text(url)
            json.decodeFromString(ServerStatusPayload.serializer(), body)
        }.onSuccess {
            status = it
            loading = false
        }.onFailure {
            error = it.message ?: "无法连接状态服务"
            loading = false
        }
    }

    Column(Modifier.fillMaxSize()) {
        PageHeader(
            title = "状态",
            subtitle = "查看海立方服务器，也可以添加自己的 Minecraft 服务器。",
            trailing = {
                Button(onClick = { reload += 1 }) { Text(if (loading) "刷新中…" else "刷新") }
            },
        )
        Spacer(Modifier.height(14.dp))
        LazyColumn(
            modifier = Modifier.fillMaxWidth().weight(1f),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(bottom = 24.dp),
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = "自定义服务器",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold,
                        )
                        Text(
                            text = "添加服务器地址，并设置显示名称和备注；支持 host 或 host:port。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Button(onClick = { showAddDialog = true }) {
                        Icon(Icons.Filled.Add, contentDescription = null)
                        Spacer(Modifier.width(5.dp))
                        Text("添加服务器")
                    }
                }
            }
            if (customServers.isEmpty()) {
                item {
                    Text(
                        text = "还没有添加自定义服务器。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 4.dp),
                    )
                }
            } else {
                items(customServers, key = { it.id }) { server ->
                    CustomServerCard(
                        server = server,
                        reload = reload,
                        onDelete = { pendingDelete = server },
                    )
                }
            }
            item {
                Column {
                    Text(
                        text = "海立方服务器",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold,
                    )
                    if (status == null && loading) {
                        Spacer(Modifier.height(8.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.width(10.dp))
                            Text(
                                "正在查询服务器状态…",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    if (status == null && error != null) {
                        Spacer(Modifier.height(8.dp))
                        Text(error.orEmpty(), color = MaterialTheme.colorScheme.error)
                        Spacer(Modifier.height(8.dp))
                        Button(onClick = { reload += 1 }) { Text("重试") }
                    }
                    val payload = status
                    if (payload != null) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "在线 ${payload.onlineCount}/${payload.serverCount} · 玩家 ${payload.totalPlayers} · 更新于 ${
                                DateTimeFormatter.ofPattern("HH:mm:ss")
                                    .format(
                                        Instant.ofEpochMilli(payload.updatedAt)
                                            .atZone(ZoneId.systemDefault()),
                                    )
                            }",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            val payload = status
            if (payload != null) {
                items(payload.servers, key = { it.id }) { server ->
                    ServerCard(server)
                }
            }
        }
    }

    if (showAddDialog) {
        AddCustomServerDialog(
            existing = customServers,
            onDismiss = { showAddDialog = false },
            onAdd = { address, name, note ->
                controller.addCustomServer(address, name, note)
            },
        )
    }
    pendingDelete?.let { server ->
        ConfirmDialog(
            title = "删除自定义服务器",
            message = "确定删除“${server.displayName}”吗？不会影响游戏内的服务器列表。",
            confirmLabel = "删除",
            onConfirm = {
                controller.deleteCustomServer(server.id)
                pendingDelete = null
            },
            onDismiss = { pendingDelete = null },
        )
    }
}

@Composable
private fun CustomServerCard(
    server: DesktopCustomServer,
    reload: Int,
    onDelete: () -> Unit,
) {
    val ping by produceState<CustomPingState>(
        initialValue = CustomPingState.Loading,
        key1 = server.address,
        key2 = reload,
    ) {
        value = try {
            CustomPingState.Online(ServerPing.ping(server.address))
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            CustomPingState.Offline
        }
    }
    val status = (ping as? CustomPingState.Online)?.status
    HclCard(modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            ServerIcon(status?.iconBase64.orEmpty())
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = server.displayName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.width(8.dp))
                    when (ping) {
                        CustomPingState.Loading -> Badge("查询中")
                        is CustomPingState.Online -> Badge("在线")
                        CustomPingState.Offline -> Badge(
                            "离线",
                            MaterialTheme.colorScheme.error,
                            MaterialTheme.colorScheme.errorContainer,
                        )
                    }
                }
                if (server.name.isNotBlank()) {
                    Spacer(Modifier.height(1.dp))
                    Text(
                        text = server.address,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (server.note.isNotBlank()) {
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = server.note,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
                when {
                    status != null -> {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = buildString {
                                append("${status.online} / ${status.max} 玩家")
                                if (status.version.isNotBlank()) append(" · ${status.version}")
                                append(" · ${status.latencyMs} ms")
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (status.motd.isNotBlank()) {
                            Spacer(Modifier.height(3.dp))
                            Text(
                                text = status.motd.replace(Regex("§."), ""),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    ping == CustomPingState.Offline -> {
                        Spacer(Modifier.height(4.dp))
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
                    Icons.Filled.Delete,
                    contentDescription = "删除${server.displayName}",
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

@Composable
private fun AddCustomServerDialog(
    existing: List<DesktopCustomServer>,
    onDismiss: () -> Unit,
    onAdd: (address: String, name: String, note: String) -> Boolean,
) {
    var address by remember { mutableStateOf("") }
    var displayName by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "添加自定义服务器",
                fontWeight = FontWeight.ExtraBold,
            )
        },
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

private fun validateCustomServerAddress(
    raw: String,
    existing: List<DesktopCustomServer>,
): String? {
    if (raw.isBlank()) return "请输入服务器地址"
    if (raw.any { it.isWhitespace() } || "://" in raw) {
        return "请输入 host 或 host:port 形式的地址"
    }
    val host = runCatching { ServerPing.splitHostPort(raw).first }.getOrNull().orEmpty()
    if (host.isBlank()) return "服务器地址无效"
    if (!raw.startsWith("[")) {
        val colon = raw.lastIndexOf(':')
        if (colon > 0 && raw.indexOf(':') == colon) {
            val portText = raw.substring(colon + 1)
            if (portText.isNotEmpty()) {
                val port = portText.toIntOrNull()
                if (port == null || port !in 1..65535) return "端口应在 1–65535 之间"
            }
        }
    }
    if (existing.any { it.address.equals(raw, ignoreCase = true) }) {
        return "这个服务器地址已经添加过了"
    }
    return null
}

@Composable
private fun ServerCard(server: ServerStatusItem) {
    HclCard(modifier = Modifier.fillMaxWidth()) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ServerIcon(server.icon)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = server.name,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold,
                        )
                        Spacer(Modifier.width(8.dp))
                        if (server.online) {
                            Badge("在线")
                        } else {
                            Badge("离线", MaterialTheme.colorScheme.error, MaterialTheme.colorScheme.errorContainer)
                        }
                    }
                    val details = listOfNotNull(
                        server.version.name.takeIf { it.isNotBlank() },
                        server.latencyMs?.let { "$it ms" },
                    )
                    if (details.isNotEmpty()) {
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = details.joinToString(" · "),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (server.description.isNotBlank()) {
                        Spacer(Modifier.height(3.dp))
                        Text(
                            text = server.description,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = "${server.players.online} / ${server.players.max}",
                        fontWeight = FontWeight.ExtraBold,
                        style = MaterialTheme.typography.titleMedium,
                        color = if (server.online) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = "玩家",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (server.addresses.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                Text(
                    text = server.addresses.joinToString("  ·  ") {
                        if (it.label.isBlank()) it.address else "${it.label} ${it.address}"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (server.motd.isNotBlank()) {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = server.motd.replace(Regex("§."), ""),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun ServerIcon(icon: String) {
    val bitmap = produceState<ImageBitmap?>(initialValue = null, key1 = icon) {
        value = withContext(Dispatchers.IO) {
            if (icon.isBlank()) return@withContext null
            runCatching {
                val raw = icon.substringAfter(',', icon)
                SkiaImage.makeFromEncoded(Base64.getDecoder().decode(raw)).toComposeImageBitmap()
            }.getOrNull()
        }
    }.value
    if (bitmap != null) {
        Image(
            bitmap = bitmap,
            contentDescription = null,
            modifier = Modifier.size(52.dp).clip(RoundedCornerShape(10.dp)),
            contentScale = ContentScale.Crop,
        )
    } else {
        androidx.compose.material3.Surface(
            modifier = Modifier.size(52.dp),
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHighest,
        ) {}
    }
}
