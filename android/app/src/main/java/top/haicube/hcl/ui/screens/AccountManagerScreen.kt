package top.haicube.hcl.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import top.haicube.hcl.HclViewModel
import top.haicube.hcl.data.AccountKind
import top.haicube.hcl.data.GameAccount
import top.haicube.hcl.data.LauncherStore
import top.haicube.hcl.ui.components.HclCard

/**
 * Full-screen account manager reached from the Home account card. All page and dialog state is
 * saveable so HclApp's pager state holder preserves it across tab switches.
 */
@Composable
internal fun AccountManagerScreen(
    viewModel: HclViewModel,
    onBack: () -> Unit,
) {
    BackHandler(onBack = onBack)
    val accounts by viewModel.accounts.collectAsStateWithLifecycle()
    val activeAccountId by viewModel.activeAccountId.collectAsStateWithLifecycle()
    var showAddDialog by rememberSaveable { mutableStateOf(false) }
    var renameTargetId by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingDeleteId by rememberSaveable { mutableStateOf<String?>(null) }
    var entered by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { entered = true }
    val panelAlpha by animateFloatAsState(
        targetValue = if (entered) 1f else 0f,
        animationSpec = tween(220),
        label = "account-manager-alpha",
    )
    val panelOffset by animateFloatAsState(
        targetValue = if (entered) 0f else 36f,
        animationSpec = tween(260),
        label = "account-manager-slide",
    )
    val renameTarget = renameTargetId?.let { id -> accounts.firstOrNull { it.id == id } }
    val pendingDelete = pendingDeleteId?.let { id -> accounts.firstOrNull { it.id == id } }
    LaunchedEffect(renameTargetId, accounts) {
        if (renameTargetId != null && renameTarget == null) renameTargetId = null
    }
    LaunchedEffect(pendingDeleteId, accounts) {
        if (pendingDeleteId != null && pendingDelete == null) pendingDeleteId = null
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .graphicsLayer {
                alpha = panelAlpha
                translationY = panelOffset
            },
        contentPadding = PaddingValues(bottom = 26.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回首页")
                }
                Column {
                    Text(
                        text = "账号管理",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.ExtraBold,
                    )
                    Text(
                        text = if (accounts.isEmpty()) {
                            "还没有账号"
                        } else {
                            "共 ${accounts.size} 个账号"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
            ) {
                Text(
                    text = "账号列表",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = if (accounts.isEmpty()) {
                        "添加账号后即可用于启动游戏"
                    } else {
                        "点击账号即可设为启动游戏时使用的账号"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        if (accounts.isEmpty()) {
            item {
                AccountEmptyCard()
            }
        } else {
            items(accounts, key = { it.id }) { account ->
                AccountRow(
                    account = account,
                    active = account.id == activeAccountId,
                    onSelect = { viewModel.selectAccount(account.id) },
                    onRename = if (account.kind == AccountKind.OFFLINE) {
                        { renameTargetId = account.id }
                    } else {
                        null
                    },
                    onDelete = { pendingDeleteId = account.id },
                )
            }
        }

        item {
            AddAccountCard(onAddOffline = { showAddDialog = true })
        }
    }

    if (showAddDialog) {
        OfflineAccountDialog(
            title = "添加离线账号",
            initialName = "",
            confirmLabel = "添加",
            existingAccounts = accounts,
            editingId = null,
            onDismiss = { showAddDialog = false },
            onSave = viewModel::addOfflineAccount,
        )
    }

    renameTarget?.let { account ->
        OfflineAccountDialog(
            title = "重命名离线账号",
            initialName = account.name,
            confirmLabel = "保存",
            existingAccounts = accounts,
            editingId = account.id,
            onDismiss = { renameTargetId = null },
            onSave = { name -> viewModel.renameAccount(account.id, name) },
        )
    }

    pendingDelete?.let { account ->
        val active = account.id == activeAccountId
        AlertDialog(
            onDismissRequest = { pendingDeleteId = null },
            title = { Text("删除账号") },
            text = {
                Text(
                    text = if (active) {
                        "确定删除“${account.name}”吗？如果还有其他账号，会自动切换到下一个账号。"
                    } else {
                        "确定删除“${account.name}”吗？"
                    },
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.deleteAccount(account.id)
                        pendingDeleteId = null
                    },
                ) {
                    Text("删除")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteId = null }) {
                    Text("取消")
                }
            },
        )
    }
}

@Composable
private fun AccountEmptyCard() {
    HclCard(modifier = Modifier.padding(horizontal = 20.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.size(46.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Filled.Person,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(24.dp),
                    )
                }
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 12.dp),
            ) {
                Text(
                    text = "还没有账号",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = "添加离线账号后即可启动游戏，多个离线账号会分别保存。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun AccountRow(
    account: GameAccount,
    active: Boolean,
    onSelect: () -> Unit,
    onRename: (() -> Unit)?,
    onDelete: () -> Unit,
) {
    HclCard(
        modifier = Modifier
            .padding(horizontal = 20.dp)
            .clickable(onClick = onSelect),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
        color = if (active) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        },
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Surface(
                shape = CircleShape,
                color = if (active) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.primaryContainer
                },
                modifier = Modifier.size(44.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = account.initial,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = if (active) {
                            MaterialTheme.colorScheme.onPrimary
                        } else {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        },
                    )
                }
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 12.dp),
            ) {
                Text(
                    text = account.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = account.typeLabel,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (active) {
                        Spacer(Modifier.width(6.dp))
                        ActiveAccountBadge()
                    }
                }
            }
            if (onRename != null) {
                IconButton(onClick = onRename) {
                    Icon(
                        imageVector = Icons.Filled.Edit,
                        contentDescription = "重命名账号",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            IconButton(onClick = onDelete) {
                Icon(
                    imageVector = Icons.Filled.Delete,
                    contentDescription = "删除账号",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun ActiveAccountBadge() {
    Surface(
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Filled.Check,
                contentDescription = "当前账号",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(12.dp),
            )
            Spacer(Modifier.width(2.dp))
            Text(
                text = "当前",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

@Composable
private fun AddAccountCard(onAddOffline: () -> Unit) {
    HclCard(modifier = Modifier.padding(horizontal = 20.dp)) {
        Text(
            text = "添加账号",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.height(10.dp))
        Button(
            onClick = onAddOffline,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Icon(
                imageVector = Icons.Filled.Add,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(6.dp))
            Text("添加离线账号")
        }
        Spacer(Modifier.height(10.dp))
        OutlinedButton(
            onClick = {},
            enabled = false,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text("添加微软账号（待接入）")
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = "离线账号只保存在本机；微软正版登录将在接入后开放，届时可在这里添加多个微软账号。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun OfflineAccountDialog(
    title: String,
    initialName: String,
    confirmLabel: String,
    existingAccounts: List<GameAccount>,
    editingId: String?,
    onDismiss: () -> Unit,
    onSave: (String) -> Boolean,
) {
    var name by rememberSaveable(initialName) { mutableStateOf(initialName) }
    var error by rememberSaveable(initialName) { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                Text(
                    text = if (editingId != null) {
                        "离线账号只保存在本机，玩家名最多 16 个字符。重命名会同时更新对应的离线 UUID。"
                    } else {
                        "离线账号只保存在本机，玩家名最多 16 个字符，可用于启动游戏。"
                    },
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
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val normalized = LauncherStore.normalizeOfflineName(name)
                    val duplicate = existingAccounts.any {
                        it.id != editingId &&
                            it.kind == AccountKind.OFFLINE &&
                            it.name.equals(normalized, ignoreCase = true)
                    }
                    when {
                        !LauncherStore.isValidOfflineName(name) -> {
                            error = "请输入 1–16 个字符的玩家名，不能包含 <>/\\ 等符号"
                        }
                        duplicate -> {
                            error = "已存在同名离线账号：$normalized"
                        }
                        onSave(name) -> onDismiss()
                    }
                },
            ) {
                Text(confirmLabel)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消")
            }
        },
    )
}
