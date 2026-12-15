package top.haicube.hcl.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.ViewInAr
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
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
    onImportModpack: () -> Unit,
) {
    var showAccountDialog by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<GameInstance?>(null) }
    var detailInstanceId by rememberSaveable { mutableStateOf<String?>(null) }
    val selectedInstanceId by viewModel.selectedInstanceId.collectAsStateWithLifecycle()
    val detailInstance = detailInstanceId?.let { id -> instances.firstOrNull { it.id == id } }
    LaunchedEffect(detailInstanceId, instances) {
        if (detailInstanceId != null && detailInstance == null) detailInstanceId = null
    }
    if (detailInstance != null) {
        InstanceDetailScreen(
            viewModel = viewModel,
            instance = detailInstance,
            install = install,
            onBack = { detailInstanceId = null },
        )
        return
    }
    val selectedInstance = instances.firstOrNull { it.id == selectedInstanceId } ?: instances.firstOrNull()

    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding(),
            contentPadding = PaddingValues(bottom = if (instances.isEmpty()) 26.dp else 114.dp),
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
                TextButton(onClick = onImportModpack) {
                    Text("导入整合包")
                }
                TextButton(onClick = onOpenDownloads) {
                    Text("新建实例")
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
                                text = "前往下载页选择 Minecraft 版本，或导入整合包，即可创建本地实例。",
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
                InstanceRow(
                    instance = instance,
                    installState = install?.takeIf { it.instanceId == instance.id },
                    onOpen = { detailInstanceId = instance.id },
                    onDelete = { pendingDelete = instance },
                    modifier = Modifier.padding(horizontal = 20.dp),
                )
            }
        }
    }

        if (instances.isNotEmpty()) {
            LaunchCapsule(
                instances = instances,
                selected = selectedInstance,
                onSelect = viewModel::selectInstance,
                onLaunch = {
                    selectedInstance?.let(viewModel::launchInstance)
                },
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 20.dp, bottom = 18.dp),
            )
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
private fun InstanceRow(
    instance: GameInstance,
    installState: GameInstallState?,
    onOpen: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val loaderLabel = if (instance.loaderVersion.isBlank()) {
        instance.loader
    } else {
        "${instance.loader} ${instance.loaderVersion}"
    }
    HclCard(
        modifier = modifier.clickable(onClick = onOpen),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Image(
                painter = painterResource(loaderIconRes(instance.loader)),
                contentDescription = "${instance.loader} 实例",
                modifier = Modifier.size(44.dp),
                contentScale = ContentScale.Fit,
            )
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
        if (installState != null) {
            Spacer(Modifier.height(6.dp))
            if (installState.total > 0) {
                LinearProgressIndicator(
                    progress = {
                        (installState.current.toFloat() / installState.total).coerceIn(0f, 1f)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp),
                )
            } else {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp),
                )
            }
        }
    }
}

@Composable
private fun LaunchCapsule(
    instances: List<GameInstance>,
    selected: GameInstance?,
    onSelect: (String) -> Unit,
    onLaunch: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var expanded by remember { mutableStateOf(false) }
    val arrowRotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = tween(180),
        label = "version-arrow",
    )
    Box(modifier) {
        Surface(
            shape = RoundedCornerShape(50),
            color = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            shadowElevation = 6.dp,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Row(
                    modifier = Modifier
                        .clickable(enabled = selected != null, onClick = onLaunch)
                        .padding(start = 16.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Filled.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(22.dp),
                    )
                    Spacer(Modifier.width(5.dp))
                    Column(Modifier.widthIn(max = 164.dp)) {
                        Text(
                            text = "启动",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.ExtraBold,
                        )
                        Text(
                            text = selected?.name ?: "选择版本",
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .height(32.dp)
                        .background(MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.3f)),
                )
                Box(
                    modifier = Modifier
                        .clickable { expanded = true }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.ArrowDropDown,
                        contentDescription = "选择版本",
                        modifier = Modifier.rotate(arrowRotation),
                    )
                }
            }
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
        ) {
            instances.forEach { instance ->
                DropdownMenuItem(
                    text = {
                        Column {
                            Text(
                                text = instance.name,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = instanceSummary(instance),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    },
                    leadingIcon = if (instance.id == selected?.id) {
                        { Icon(Icons.Filled.Check, contentDescription = "当前版本") }
                    } else {
                        null
                    },
                    onClick = {
                        onSelect(instance.id)
                        expanded = false
                    },
                )
            }
        }
    }
}

private fun instanceSummary(instance: GameInstance): String {
    return "Minecraft ${instance.minecraftVersion} · " +
        if (instance.loaderVersion.isBlank()) {
            instance.loader
        } else {
            "${instance.loader} ${instance.loaderVersion}"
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
