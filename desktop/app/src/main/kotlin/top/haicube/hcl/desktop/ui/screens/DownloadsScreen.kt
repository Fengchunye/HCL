package top.haicube.hcl.desktop.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import net.millida.launcher.core.mojang.VersionManifest
import top.haicube.hcl.desktop.LauncherController
import top.haicube.hcl.desktop.ui.Badge
import top.haicube.hcl.desktop.ui.HclCard
import top.haicube.hcl.desktop.ui.NewInstanceDialog
import top.haicube.hcl.desktop.ui.PageHeader

@Composable
fun DownloadsScreen(
    controller: LauncherController,
    onOpenHome: () -> Unit,
) {
    var versions by remember { mutableStateOf<List<VersionManifest.ManifestEntry>?>(null) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var reload by remember { mutableIntStateOf(0) }
    var query by remember { mutableStateOf("") }
    var allTypes by remember { mutableStateOf(false) }
    var showNewInstance by remember { mutableStateOf(false) }
    var initialVersion by remember { mutableStateOf<VersionManifest.ManifestEntry?>(null) }

    LaunchedEffect(reload) {
        loading = true
        error = null
        runCatching { controller.listVersions() }
            .onSuccess {
                versions = it
                loading = false
            }
            .onFailure {
                error = it.message ?: "无法读取 Minecraft 版本列表"
                loading = false
            }
    }

    val filtered = versions.orEmpty().filter { entry ->
        (allTypes || entry.type == "release") &&
            (query.isBlank() || entry.id.contains(query.trim(), ignoreCase = true))
    }

    Column(Modifier.fillMaxSize()) {
        PageHeader(
            title = "下载",
            subtitle = "Minecraft 版本与加载器；创建实例后在首页安装并启动。",
            trailing = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = onOpenHome) { Text("返回首页") }
                    Button(onClick = {
                        initialVersion = null
                        showNewInstance = true
                    }) {
                        Icon(Icons.Filled.Add, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("新建实例")
                    }
                }
            },
        )
        Spacer(Modifier.height(14.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                singleLine = true,
                placeholder = { Text("搜索版本号…") },
                modifier = Modifier.weight(1f),
            )
            if (allTypes) {
                OutlinedButton(onClick = { allTypes = false }) { Text("正式版") }
                Button(onClick = {}) { Text("全部版本") }
            } else {
                Button(onClick = {}) { Text("正式版") }
                OutlinedButton(onClick = { allTypes = true }) { Text("全部版本") }
            }
        }
        Spacer(Modifier.height(12.dp))
        when {
            loading && versions == null -> Row(
                modifier = Modifier.padding(vertical = 28.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CircularProgressIndicator(Modifier.width(22.dp).height(22.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(10.dp))
                Text("正在读取版本列表…", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            error != null && versions == null -> Column(Modifier.padding(vertical = 20.dp)) {
                Text(error.orEmpty(), color = MaterialTheme.colorScheme.error)
                Spacer(Modifier.height(8.dp))
                Button(onClick = { reload += 1 }) { Text("重试") }
            }
            else -> LazyColumn(
                modifier = Modifier.fillMaxWidth().weight(1f),
                verticalArrangement = Arrangement.spacedBy(9.dp),
            ) {
                items(filtered, key = { it.id }) { entry ->
                    HclCard(
                        modifier = Modifier.fillMaxWidth(),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(15.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = entry.id,
                                        fontWeight = FontWeight.ExtraBold,
                                        style = MaterialTheme.typography.titleMedium,
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Badge(if (entry.type == "release") "正式版" else entry.type)
                                }
                                Text(
                                    text = entry.releaseTime.take(10),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Button(onClick = {
                                initialVersion = entry
                                showNewInstance = true
                            }) {
                                Text("创建实例")
                            }
                        }
                    }
                }
            }
        }
    }

    if (showNewInstance) {
        NewInstanceDialog(
            controller = controller,
            initialVersion = initialVersion,
            onDismiss = { showNewInstance = false },
            onCreated = {
                showNewInstance = false
                onOpenHome()
            },
        )
    }
}
