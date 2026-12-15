package top.haicube.hcl.ui.screens

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.net.Uri
import kotlinx.coroutines.launch
import top.haicube.hcl.HclViewModel
import top.haicube.hcl.data.AccountKind
import top.haicube.hcl.data.GameAccount
import top.haicube.hcl.data.LauncherStore
import top.haicube.hcl.data.SkinVariant
import top.haicube.hcl.ui.components.AccountAvatarShape
import top.haicube.hcl.ui.components.AccountFaceAvatar
import top.haicube.hcl.ui.components.HclCard
import top.haicube.hcl.ui.MicrosoftLoginUiState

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
    val microsoftLogin by viewModel.microsoftLogin.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var showAddDialog by rememberSaveable { mutableStateOf(false) }
    var renameTargetId by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingDeleteId by rememberSaveable { mutableStateOf<String?>(null) }
    var skinTargetId by rememberSaveable { mutableStateOf<String?>(null) }
    var skinPickerTargetId by rememberSaveable { mutableStateOf<String?>(null) }
    var skinImporting by remember { mutableStateOf(false) }
    var skinExporting by remember { mutableStateOf(false) }
    var skinError by remember { mutableStateOf<String?>(null) }
    var skinSuccess by remember { mutableStateOf<String?>(null) }
    val skinScope = rememberCoroutineScope()
    val skinPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val targetId = skinPickerTargetId
        skinPickerTargetId = null
        if (uri != null && targetId != null) {
            skinScope.launch {
                skinImporting = true
                skinError = null
                skinSuccess = null
                val error = viewModel.importAccountSkin(targetId, uri)
                skinImporting = false
                if (error == null) {
                    skinSuccess = "已从皮肤文件截取头像并更新"
                } else {
                    skinError = error
                }
            }
        }
    }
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
    val skinTarget = skinTargetId?.let { id -> accounts.firstOrNull { it.id == id } }
    LaunchedEffect(renameTargetId, accounts) {
        if (renameTargetId != null && renameTarget == null) renameTargetId = null
    }
    LaunchedEffect(pendingDeleteId, accounts) {
        if (pendingDeleteId != null && pendingDelete == null) pendingDeleteId = null
    }
    LaunchedEffect(skinTargetId, accounts) {
        if (skinTargetId != null && skinTarget == null) skinTargetId = null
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
                        "点击账号切换当前账号，点击头像更换皮肤"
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
                    onSkin = {
                        skinTargetId = account.id
                        skinError = null
                        skinSuccess = null
                    },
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
            AddAccountCard(
                onAddOffline = { showAddDialog = true },
                onAddMicrosoft = viewModel::startMicrosoftLogin,
            )
        }
    }

    microsoftLogin?.let { login ->
        MicrosoftLoginDialog(
            state = login,
            onRetry = viewModel::startMicrosoftLogin,
            onCancel = viewModel::cancelMicrosoftLogin,
            onOpenBrowser = { url ->
                runCatching {
                    context.startActivity(
                        Intent(Intent.ACTION_VIEW, Uri.parse(url.ifBlank { "https://www.microsoft.com/link" })),
                    )
                }.onFailure {
                    viewModel.notifyUser("无法打开浏览器：${it.message ?: "未知错误"}")
                }
            },
            onCopyCode = { code ->
                runCatching {
                    val clipboard = context.getSystemService(ClipboardManager::class.java)
                    clipboard?.setPrimaryClip(ClipData.newPlainText("Microsoft 登录代码", code))
                }.onSuccess {
                    viewModel.notifyUser("已复制 Microsoft 登录代码")
                }.onFailure {
                    viewModel.notifyUser("复制失败")
                }
            },
        )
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

    skinTarget?.let { account ->
        AccountSkinDialog(
            account = account,
            importing = skinImporting,
            exporting = skinExporting,
            error = skinError,
            success = skinSuccess,
            onDismiss = {
                if (!skinImporting && !skinExporting) {
                    skinTargetId = null
                    skinError = null
                    skinSuccess = null
                }
            },
            onVariantSelected = { variant ->
                if (viewModel.setDefaultSkin(account.id, variant)) {
                    skinError = null
                    skinSuccess = "已切换为默认头像：${variant.label}"
                } else {
                    skinError = "账号不存在"
                    skinSuccess = null
                }
            },
            onPickSkinFile = {
                skinError = null
                skinSuccess = null
                skinPickerTargetId = account.id
                try {
                    skinPicker.launch(arrayOf("image/*"))
                } catch (error: Exception) {
                    skinPickerTargetId = null
                    skinError = "无法打开文件选择器：${error.message ?: "未知错误"}"
                }
            },
            onRestoreDefault = {
                if (viewModel.restoreDefaultSkin(account.id)) {
                    skinError = null
                    skinSuccess = "已恢复默认头像：${account.skinVariant.label}"
                } else {
                    skinError = "账号不存在"
                    skinSuccess = null
                }
            },
            onExportAvatar = {
                skinError = null
                skinSuccess = null
                skinScope.launch {
                    skinExporting = true
                    val result = viewModel.exportAccountAvatar(account.id)
                    skinExporting = false
                    if (result.success) {
                        skinSuccess = result.message
                    } else {
                        skinError = result.message
                    }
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
                    text = "添加离线或微软账号后即可启动游戏，多个账号会分别保存。",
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
    onSkin: () -> Unit,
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
            Box(modifier = Modifier.size(44.dp)) {
                AccountFaceAvatar(
                    skinFile = account.skinFile,
                    variant = account.skinVariant,
                    fallbackText = account.initial,
                    contentDescription = "${account.name} 的皮肤头像",
                    containerColor = if (active) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.primaryContainer
                    },
                    contentColor = if (active) {
                        MaterialTheme.colorScheme.onPrimary
                    } else {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    },
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(AccountAvatarShape)
                        .clickable(onClickLabel = "打开账号皮肤", onClick = onSkin),
                )
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .size(16.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Filled.Palette,
                            contentDescription = null,
                            modifier = Modifier.size(10.dp),
                        )
                    }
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
private fun MicrosoftLoginDialog(
    state: MicrosoftLoginUiState,
    onRetry: () -> Unit,
    onCancel: () -> Unit,
    onOpenBrowser: (String) -> Unit,
    onCopyCode: (String) -> Unit,
) {
    val code = state.userCode
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text("登录 Microsoft 账号") },
        text = {
            Column {
                when {
                    state.starting -> {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(22.dp),
                                strokeWidth = 2.dp,
                            )
                            Spacer(Modifier.width(10.dp))
                            Text("正在从 Microsoft 获取登录代码…")
                        }
                    }
                    code != null -> {
                        Text(
                            text = "请在浏览器打开下面的地址并输入一次性代码（代码已自动复制；若浏览器未自动打开，请点“打开浏览器”）：",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = state.verificationUri.ifBlank { "https://www.microsoft.com/link" },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Spacer(Modifier.height(12.dp))
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.primaryContainer,
                        ) {
                            Text(
                                text = code,
                                modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
                                style = MaterialTheme.typography.headlineSmall,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = 3.sp,
                            )
                        }
                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = "使用拥有 Minecraft Java Edition 的 Microsoft 帐户登录并同意访问。完成后回到 HCL，本界面会自动保存账号。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    state.error != null -> {
                        Text(
                            text = state.error,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                    else -> Text("正在准备 Microsoft 登录…")
                }
                state.error?.takeIf { code != null }?.let { error ->
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = error,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        },
        confirmButton = {
            when {
                code != null -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = { onCopyCode(code) }) {
                        Text("复制代码")
                    }
                    Button(onClick = { onOpenBrowser(state.verificationUri) }) {
                        Text("打开浏览器")
                    }
                }
                state.error != null -> Button(onClick = onRetry) {
                    Text("重试")
                }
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

@Composable
private fun AddAccountCard(
    onAddOffline: () -> Unit,
    onAddMicrosoft: () -> Unit,
) {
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
            onClick = onAddMicrosoft,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text("登录微软账号")
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = "离线账号只保存在本机；微软账号使用 Microsoft 官方设备代码登录（自动复制代码并打开浏览器），不会读取密码，登录后自动同步官方皮肤，令牌保存在本机加密存储中。",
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

@Composable
private fun AccountSkinDialog(
    account: GameAccount,
    importing: Boolean,
    exporting: Boolean,
    error: String?,
    success: String?,
    onDismiss: () -> Unit,
    onVariantSelected: (SkinVariant) -> Unit,
    onPickSkinFile: () -> Unit,
    onRestoreDefault: () -> Unit,
    onExportAvatar: () -> Unit,
) {
    val hasCustomSkin = account.hasCustomSkin
    val busy = importing || exporting
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Filled.Palette,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text("账号皮肤")
            }
        },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    AccountFaceAvatar(
                        skinFile = account.skinFile,
                        variant = account.skinVariant,
                        fallbackText = account.initial,
                        contentDescription = "当前账号头像",
                        modifier = Modifier.size(80.dp),
                    )
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(start = 14.dp),
                    ) {
                        Text(
                            text = account.name,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = if (hasCustomSkin && account.kind == AccountKind.MICROSOFT && account.autoSkin) {
                                "Microsoft 官方皮肤（自动同步）"
                            } else if (hasCustomSkin) {
                                "自定义皮肤"
                            } else {
                                "默认皮肤：${account.skinVariant.label}"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Text(
                            text = "头像截取头部正面，并保留第二层头发/外层的透明镂空轮廓。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (account.kind == AccountKind.MICROSOFT) {
                            Text(
                                text = "登录时会自动同步 Microsoft 官方皮肤；手动选择皮肤或默认头像后，下次重新登录可恢复自动同步。",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))
                Text(
                    text = "默认皮肤",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = "点选后立即切换为对应默认头像；已有自定义皮肤时会被替换。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    SkinVariant.entries.forEach { variant ->
                        DefaultSkinOption(
                            variant = variant,
                            selected = !hasCustomSkin && account.skinVariant == variant,
                            enabled = !busy,
                            onClick = { onVariantSelected(variant) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                Spacer(Modifier.height(14.dp))
                Button(
                    onClick = onPickSkinFile,
                    enabled = !busy,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Image,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(if (importing) "正在读取皮肤文件…" else "从皮肤文件截取头像")
                }
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = onRestoreDefault,
                    enabled = !busy && hasCustomSkin,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("恢复默认头像")
                }
                Spacer(Modifier.height(4.dp))
                TextButton(
                    onClick = onExportAvatar,
                    enabled = !busy,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Download,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(if (exporting) "正在导出头像…" else "导出头像到下载目录")
                }
                if (busy) {
                    Spacer(Modifier.height(10.dp))
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
                if (success != null) {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = success,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                if (error != null) {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = error,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                Spacer(Modifier.height(12.dp))
                Text(
                    text = "支持 64×64、64×32 及 128/256 高清倍数的 PNG 皮肤；导入后保存在本机应用存储中，非 PNG 或尺寸不符的文件会被拒绝。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !busy,
            ) {
                Text("完成")
            }
        },
    )
}

@Composable
private fun DefaultSkinOption(
    variant: SkinVariant,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(18.dp)
    Surface(
        shape = shape,
        color = if (selected) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
        border = BorderStroke(
            1.dp,
            if (selected) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
            },
        ),
        modifier = modifier
            .clip(shape)
            .clickable(enabled = enabled, onClick = onClick),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            AccountFaceAvatar(
                skinFile = null,
                variant = variant,
                fallbackText = variant.label.take(1),
                contentDescription = "${variant.label}默认头像",
                modifier = Modifier.size(36.dp),
                fallbackTextStyle = MaterialTheme.typography.titleSmall,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = variant.label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = if (selected) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = if (selected) "当前默认" else "默认",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
    }
}
