package top.haicube.hcl.desktop.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import androidx.compose.ui.unit.dp
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.jetbrains.skia.Image as SkiaImage
import net.millida.launcher.core.http.Downloader
import top.haicube.hcl.desktop.LauncherController
import top.haicube.hcl.desktop.ui.Badge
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

@Composable
fun StatusScreen(controller: LauncherController) {
    var status by remember { mutableStateOf<ServerStatusPayload?>(null) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var reload by remember { mutableIntStateOf(0) }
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
            subtitle = "海立方服务器的在线状态、版本与线路。",
            trailing = {
                Button(onClick = { reload += 1 }) { Text(if (loading) "刷新中…" else "刷新") }
            },
        )
        Spacer(Modifier.height(14.dp))
        when {
            loading && status == null -> Row(
                modifier = Modifier.padding(vertical = 28.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(10.dp))
                Text("正在查询服务器状态…", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            error != null && status == null -> Column(Modifier.padding(vertical = 20.dp)) {
                Text(error.orEmpty(), color = MaterialTheme.colorScheme.error)
                Spacer(Modifier.height(8.dp))
                Button(onClick = { reload += 1 }) { Text("重试") }
            }
            status != null -> {
                val payload = status!!
                Text(
                    text = "在线 ${payload.onlineCount}/${payload.serverCount} · 玩家 ${payload.totalPlayers} · 更新于 ${
                        DateTimeFormatter.ofPattern("HH:mm:ss")
                            .format(Instant.ofEpochMilli(payload.updatedAt).atZone(ZoneId.systemDefault()))
                    }",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(10.dp))
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(payload.servers, key = { it.id }) { server ->
                        ServerCard(server)
                    }
                }
            }
        }
    }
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
