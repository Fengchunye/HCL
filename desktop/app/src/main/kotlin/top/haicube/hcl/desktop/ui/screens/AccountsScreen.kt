package top.haicube.hcl.desktop.ui.screens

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import top.haicube.hcl.desktop.DesktopMicrosoftLoginState
import top.haicube.hcl.desktop.LauncherController
import top.haicube.hcl.desktop.data.DesktopAccount
import top.haicube.hcl.desktop.data.DesktopAccountKind
import top.haicube.hcl.desktop.ui.AccountAvatar
import top.haicube.hcl.desktop.ui.Badge
import top.haicube.hcl.desktop.ui.ConfirmDialog
import top.haicube.hcl.desktop.ui.HclCard
import top.haicube.hcl.desktop.ui.PageHeader

@Composable
fun AccountsScreen(
    controller: LauncherController,
) {
    val accounts by controller.accounts.collectAsState()
    val settings by controller.settings.collectAsState()
    val login by controller.login.collectAsState()
    val skinRevision by controller.skinRevision.collectAsState()
    var showOfflineDialog by remember { mutableStateOf(false) }
    var deleteTarget by remember { mutableStateOf<DesktopAccount?>(null) }
    val activeAccount = accounts.firstOrNull { it.id == settings.activeAccountId }

    Column(Modifier.fillMaxSize()) {
        PageHeader(
            title = "账号",
            subtitle = "离线账号完全保存在本机；微软账号令牌保存在 Windows 凭据保护（DPAPI）中。",
            trailing = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { showOfflineDialog = true }) {
                        Icon(Icons.Filled.AccountCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("添加离线账号")
                    }
                    Button(onClick = controller::startMicrosoftLogin) {
                        Text("登录微软账号")
                    }
                }
            },
        )
        Spacer(Modifier.height(16.dp))
        if (accounts.isEmpty()) {
            HclCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 22.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = "还没有账号",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.ExtraBold,
                    )
                    Spacer(Modifier.height(5.dp))
                    Text(
                        text = "添加离线账号，或使用 Microsoft 设备代码登录正版账号。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxWidth().weight(1f),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 28.dp),
            ) {
                items(accounts, key = { it.id }) { account ->
                    AccountCard(
                        controller = controller,
                        account = account,
                        active = account.id == settings.activeAccountId,
                        skinRevision = skinRevision,
                        onSelect = { controller.selectAccount(account.id) },
                        onDelete = { deleteTarget = account },
                    )
                }
                item(key = "account-skin-panel") {
                    if (activeAccount != null) {
                        AccountSkinPanel(
                            controller = controller,
                            account = activeAccount,
                            skinRevision = skinRevision,
                        )
                    } else {
                        HclCard(modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = "选择一个账号后，这里会显示该账号的 3D 皮肤。",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }

    if (showOfflineDialog) {
        AddOfflineDialog(
            onDismiss = { showOfflineDialog = false },
            onConfirm = { name ->
                if (controller.addOfflineAccount(name)) showOfflineDialog = false
            },
        )
    }
    login?.let { state ->
        MicrosoftLoginDialog(
            state = state,
            onRetry = controller::startMicrosoftLogin,
            onCopy = controller::copyMicrosoftCode,
            onOpen = controller::openMicrosoftLoginPage,
            onCancel = controller::cancelMicrosoftLogin,
        )
    }
    deleteTarget?.let { target ->
        ConfirmDialog(
            title = "删除账号",
            message = "确定删除“${target.nick}”吗？" +
                if (target.kind == DesktopAccountKind.MICROSOFT) "该账号的本地登录令牌也会被删除。" else "",
            onConfirm = {
                controller.removeAccount(target.id)
                deleteTarget = null
            },
            onDismiss = { deleteTarget = null },
        )
    }
}

@Composable
private fun AccountCard(
    controller: LauncherController,
    account: DesktopAccount,
    active: Boolean,
    skinRevision: Long,
    onSelect: () -> Unit,
    onDelete: () -> Unit,
) {
    HclCard(
        modifier = Modifier.fillMaxWidth(),
        onClick = onSelect,
        contentPadding = androidx.compose.foundation.layout.PaddingValues(18.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            AccountAvatar(controller, account, 56.dp, skinRevision)
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = account.nick,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.width(8.dp))
                    Badge(account.kind.label)
                    if (active) {
                        Spacer(Modifier.width(6.dp))
                        Badge("当前", MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.primaryContainer)
                    }
                }
                Spacer(Modifier.height(3.dp))
                Text(
                    text = when (account.kind) {
                        DesktopAccountKind.OFFLINE -> "离线账号 · 本机生成 UUID"
                        DesktopAccountKind.MICROSOFT ->
                            "Microsoft 正版账号" +
                                if (account.xuid.isNotBlank()) " · XUID ${account.xuid.take(8)}…" else ""
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (!active) {
                    Spacer(Modifier.height(8.dp))
                    TextButton(onClick = onSelect) { Text("使用这个账号") }
                }
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Filled.Delete, contentDescription = "删除账号")
            }
        }
    }
}

@Composable
private fun AddOfflineDialog(
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var name by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("添加离线账号", fontWeight = FontWeight.Bold) },
        text = {
            Column {
                Text(
                    text = "玩家名最多 16 个字符，不能包含 < > / \\ : 等字符。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(16) },
                    singleLine = true,
                    label = { Text("离线玩家名") },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(name) },
                enabled = name.isNotBlank(),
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
private fun MicrosoftLoginDialog(
    state: DesktopMicrosoftLoginState,
    onRetry: () -> Unit,
    onCopy: (String) -> Unit,
    onOpen: (String) -> Unit,
    onCancel: () -> Unit,
) {
    val code = state.userCode
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text("登录 Microsoft 账号", fontWeight = FontWeight.Bold) },
        text = {
            Column(Modifier.width(500.dp)) {
                when {
                    state.starting -> Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(10.dp))
                        Text("正在向 Microsoft 请求设备代码…")
                    }
                    code != null -> {
                        Text(
                            "代码已自动复制，并已尝试打开 Microsoft 登录页。请在浏览器中输入下面的地址和一次性代码：",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = state.verificationUri.ifBlank { "https://www.microsoft.com/link" },
                            color = MaterialTheme.colorScheme.primary,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        Spacer(Modifier.height(10.dp))
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.primaryContainer,
                        ) {
                            Text(
                                text = code,
                                modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
                                style = MaterialTheme.typography.headlineSmall,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.ExtraBold,
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                        Text(
                            "使用拥有 Minecraft Java Edition 的 Microsoft 账号登录并同意；完成后保持 HCL 打开，账号会自动加入。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (state.error != null) {
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = state.error,
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                    state.error != null -> Text(
                        text = state.error,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    else -> Text("正在准备 Microsoft 登录…")
                }
            }
        },
        confirmButton = {
            when {
                code != null -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = { onCopy(code) }) { Text("复制代码") }
                    Button(onClick = { onOpen(state.verificationUri) }) { Text("打开浏览器") }
                }
                state.error != null -> Button(onClick = onRetry) { Text("重试") }
                else -> Unit
            }
        },
        dismissButton = {
            TextButton(onClick = onCancel) {
                Text(if (state.error != null && code == null) "关闭" else "取消")
            }
        },
    )
}
