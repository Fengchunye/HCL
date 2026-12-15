package top.haicube.hcl.ui.screens

import androidx.compose.foundation.Image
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.ViewInAr
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import top.haicube.hcl.HclViewModel
import top.haicube.hcl.data.GameInstance
import top.haicube.hcl.data.LauncherStore
import top.haicube.hcl.data.OfflineAccount
import top.haicube.hcl.ui.GameInstallState
import top.haicube.hcl.ui.components.HclCard
import top.haicube.hcl.ui.components.ScreenHeading
import top.haicube.hcl.ui.components.TagChip
import top.haicube.hcl.ui.components.loaderIconRes

@Composable
fun InstancesScreen(
    viewModel: HclViewModel,
    account: OfflineAccount?,
    instances: List<GameInstance>,
    install: GameInstallState?,
    onOpenDownloads: () -> Unit,
) {
    var showAccountDialog by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<GameInstance?>(null) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding(),
        contentPadding = PaddingValues(bottom = 26.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            ScreenHeading(
                eyebrow = "HCL",
                title = "实例管理",
                subtitle = "本地实例与离线账号",
                trailing = {
                    IconButton(onClick = onOpenDownloads) {
                        Icon(Icons.Filled.Add, contentDescription = "去下载页新建实例")
                    }
                },
            )
        }

        item {
            AccountCard(
                account = account,
                onEdit = { showAccountDialog = true },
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
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Filled.ViewInAr,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(19.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "我的实例",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.ExtraBold,
                        )
                    }
                    Text(
                        text = if (instances.isEmpty()) {
                            "还没有创建实例"
                        } else {
                            "共 ${instances.size} 个实例"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                TextButton(onClick = onOpenDownloads) {
                    Text("选择版本")
                }
            }
        }

        if (instances.isEmpty()) {
            item {
                HclCard(
                    modifier = Modifier.padding(horizontal = 20.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(46.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primaryContainer,
                                modifier = Modifier.size(46.dp),
                            ) {}
                            Icon(
                                imageVector = Icons.Filled.Add,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(24.dp),
                            )
                        }
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(start = 12.dp),
                        ) {
                            Text(
                                text = "创建第一个实例",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                text = "前往下载页选择 Minecraft 版本，即可创建本地实例。",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Button(
                        onClick = onOpenDownloads,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("去下载页选择版本")
                    }
                }
            }
        } else {
            items(instances, key = { it.id }) { instance ->
                InstanceCard(
                    instance = instance,
                    installState = install?.takeIf { it.instanceId == instance.id },
                    installBusy = install != null,
                    onLaunch = { viewModel.launchInstance(instance) },
                    onInstall = { viewModel.installGameCore(instance) },
                    onDelete = { pendingDelete = instance },
                    modifier = Modifier.padding(horizontal = 20.dp),
                )
            }
        }

        item {
            HclCard(
                modifier = Modifier.padding(horizontal = 20.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
            ) {
                Text(
                    text = "启动内核接入中",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "原版、Fabric、Forge 与 NeoForge 实例的“启动”已接入引擎：仅支持 arm64 环境、Java 17+ 的 GLFW 版本（约 1.17–1.21.11）；Forge/NeoForge 首次启动会安装加载器并运行处理器，之后复用已安装的加载器配置。初版触摸控制（虚拟摇杆、动作键与光标/视角切换）已接入，仍需在真实设备上继续验证。Java 8 旧版（1.16.5 及更早）与 SDL3 版本（Minecraft 26.3+）仍在后续阶段接入。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }

    if (showAccountDialog) {
        AccountDialog(
            account = account,
            onDismiss = { showAccountDialog = false },
            onSave = { name ->
                if (viewModel.setOfflineAccount(name)) {
                    showAccountDialog = false
                }
            },
        )
    }

    pendingDelete?.let { instance ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("删除实例") },
            text = { Text("确定删除“${instance.name}”吗？实例的本地数据不会被上传。") },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.deleteInstance(instance.id)
                        pendingDelete = null
                    },
                ) {
                    Text("删除")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) {
                    Text("取消")
                }
            },
        )
    }
}

@Composable
private fun AccountCard(
    account: OfflineAccount?,
    onEdit: () -> Unit,
) {
    HclCard(
        modifier = Modifier.padding(horizontal = 20.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.size(54.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = account?.name?.take(1)?.uppercase() ?: "?",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 12.dp),
            ) {
                Text(
                    text = account?.name ?: "未设置账号",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = if (account == null) {
                        "设置离线玩家名后即可继续"
                    } else {
                        "离线账号 · ${account.uuid.take(8)}…"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            OutlinedButton(onClick = onEdit) {
                Text(if (account == null) "设置" else "修改")
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TagChip("离线账号")
            TagChip("微软登录待接入")
        }
    }
}

@Composable
private fun InstanceCard(
    instance: GameInstance,
    installState: GameInstallState?,
    installBusy: Boolean,
    onLaunch: () -> Unit,
    onInstall: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val loaderLabel = if (instance.loaderVersion.isBlank()) {
        instance.loader
    } else {
        "${instance.loader} ${instance.loaderVersion}"
    }
    val installed = instance.gameInstalled
    HclCard(modifier = modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.secondaryContainer,
                modifier = Modifier.size(46.dp),
            ) {
                Image(
                    painter = painterResource(loaderIconRes(instance.loader)),
                    contentDescription = "${instance.loader} 实例",
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                )
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 12.dp),
            ) {
                Text(
                    text = instance.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "Minecraft ${instance.minecraftVersion} · $loaderLabel",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            IconButton(onClick = onDelete) {
                Icon(
                    imageVector = Icons.Filled.Delete,
                    contentDescription = "删除实例",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            TagChip(versionTypeLabel(instance.versionType))
            Spacer(Modifier.width(8.dp))
            TagChip(loaderLabel)
        }
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedButton(
                onClick = if (installed) onLaunch else onInstall,
                enabled = installed || !installBusy,
            ) {
                Icon(
                    imageVector = if (installed) Icons.Filled.PlayArrow else Icons.Filled.Download,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(4.dp))
                Text(if (installed) "启动" else "下载游戏核心")
            }
        }
        Text(
            text = when {
                !installed -> if (installBusy) {
                    "游戏核心正在下载或等待下载，完成后按钮会变为“启动”。"
                } else {
                    "游戏核心尚未下载完成，点击“下载游戏核心”可继续下载。"
                }
                instance.loader == "Vanilla" -> "点击“启动”打开游戏（实验：仅原版、arm64 环境；Java 8 旧版暂不支持；触摸控制为初版）。"
                instance.loader == "Fabric" -> "点击“启动”补齐 Fabric 配置并打开游戏（实验：需 Java 17+、arm64 环境；触摸控制为初版）。"
                instance.loader == "Forge" || instance.loader == "NeoForge" ->
                    "点击“启动”首次自动安装 ${instance.loader} 加载器并打开游戏，之后复用已安装配置（实验：需 Java 17+、arm64 环境、非 SDL3 版本；触摸控制为初版）。"
                else -> "当前仅原版、Fabric、Forge 与 NeoForge 实例可启动；${instance.loader} 启动尚未接入。"
            },
            modifier = Modifier.padding(top = 8.dp),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (installState != null) {
            Spacer(Modifier.height(8.dp))
            Text(
                text = buildString {
                    append(installState.stage)
                    if (installState.total > 0) {
                        append(" ${installState.current}/${installState.total}")
                    }
                    append("…")
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary,
            )
            Spacer(Modifier.height(4.dp))
            if (installState.total > 0) {
                LinearProgressIndicator(
                    progress = {
                        if (installState.total == 0) {
                            0f
                        } else {
                            installState.current.toFloat() / installState.total
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            } else {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
private fun AccountDialog(
    account: OfflineAccount?,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
) {
    var name by remember { mutableStateOf(account?.name.orEmpty()) }
    var error by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("离线账号") },
        text = {
            Column {
                Text(
                    text = "离线账号只保存在本机，用于后续启动游戏。玩家名最多 16 个字符。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = name,
                    onValueChange = {
                        name = it
                        error = null
                    },
                    label = { Text("离线玩家名") },
                    singleLine = true,
                    isError = error != null,
                    supportingText = error?.let { message -> { Text(message) } },
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "微软正版登录将在配置 OAuth Client ID 后接入。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    if (!LauncherStore.isValidOfflineName(name)) {
                        error = "请输入 1–16 个字符的玩家名，不能包含 <>/\\ 等符号"
                    } else {
                        onSave(name)
                    }
                },
            ) {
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

private fun versionTypeLabel(type: String): String {
    return when (type) {
        "release" -> "正式版"
        "snapshot" -> "快照"
        "old_beta" -> "旧测试版"
        "old_alpha" -> "旧版"
        else -> type
    }
}
