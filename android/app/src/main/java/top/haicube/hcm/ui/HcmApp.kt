package top.haicube.hcm.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import top.haicube.hcm.BuildConfig
import top.haicube.hcm.HcmViewModel
import top.haicube.hcm.ui.components.HcmLogo
import top.haicube.hcm.ui.screens.ChatScreen
import top.haicube.hcm.ui.screens.HelpScreen
import top.haicube.hcm.ui.screens.OnboardingScreen
import top.haicube.hcm.ui.screens.SettingsScreen
import top.haicube.hcm.ui.screens.StatusScreen

private data class DockItem(
    val tab: HcmTab,
    val label: String,
    val icon: ImageVector,
)

private val DOCK_ITEMS = listOf(
    DockItem(HcmTab.STATUS, "状态", Icons.Filled.Dns),
    DockItem(HcmTab.CHAT, "聊天", Icons.Filled.Forum),
    DockItem(HcmTab.HELP, "帮助", Icons.AutoMirrored.Filled.MenuBook),
    DockItem(HcmTab.SETTINGS, "设置", Icons.Filled.Tune),
)

@Composable
fun HcmApp(viewModel: HcmViewModel) {
    CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onBackground) {
        HcmAppContent(viewModel)
    }
}

@Composable
private fun HcmAppContent(viewModel: HcmViewModel) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val meta by viewModel.meta.collectAsStateWithLifecycle()
    val status by viewModel.status.collectAsStateWithLifecycle()
    val chat by viewModel.chat.collectAsStateWithLifecycle()
    val update by viewModel.update.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    var currentTab by rememberSaveable { mutableStateOf(HcmTab.STATUS) }

    LaunchedEffect(Unit) {
        viewModel.events.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }
    LaunchedEffect(currentTab) {
        viewModel.setChatVisible(currentTab == HcmTab.CHAT)
    }

    val density = LocalDensity.current
    val imeVisible = WindowInsets.ime.getBottom(density) > 0
    val onboarding = settings.loaded && settings.serverUrl.isBlank()
    val showDock = settings.loaded && !onboarding && !imeVisible

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        when {
            !settings.loaded -> SplashScreen()
            onboarding -> OnboardingScreen(viewModel)
            else -> {
                Column(Modifier.fillMaxSize()) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                    ) {
                        when (currentTab) {
                            HcmTab.STATUS -> StatusScreen(
                                viewModel = viewModel,
                                state = status,
                                meta = meta,
                                refreshSeconds = settings.refreshSeconds,
                            )
                            HcmTab.CHAT -> key(settings.serverUrl) {
                                ChatScreen(
                                    viewModel = viewModel,
                                    state = chat,
                                    meta = meta,
                                    settings = settings,
                                )
                            }
                            HcmTab.HELP -> HelpScreen(onNotify = viewModel::notifyUser)
                            HcmTab.SETTINGS -> SettingsScreen(
                                viewModel = viewModel,
                                settings = settings,
                                update = update,
                                meta = meta,
                                onOpenHelp = { currentTab = HcmTab.HELP },
                            )
                        }
                    }
                    if (showDock) {
                        BottomDock(
                            selected = currentTab,
                            unread = chat.unread,
                            onSelect = { currentTab = it },
                        )
                    }
                }
            }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = if (showDock) {
                Modifier
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 100.dp)
            } else {
                Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 16.dp)
            },
        )

        if (settings.loaded && !onboarding && update.latest != null && update.showDialog) {
            UpdateDialog(viewModel = viewModel, update = update)
        }
    }
}

@Composable
private fun SplashScreen() {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding(),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            HcmLogo(70.dp)
            Spacer(Modifier.height(18.dp))
            CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.5.dp)
        }
    }
}

@Composable
private fun BottomDock(
    selected: HcmTab,
    unread: Int,
    onSelect: (HcmTab) -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 10.dp),
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(30.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.97f),
            border = BorderStroke(
                1.dp,
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
            ),
            shadowElevation = 12.dp,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                DOCK_ITEMS.forEach { item ->
                    val isSelected = selected == item.tab
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(24.dp))
                            .clickable { onSelect(item.tab) }
                            .background(
                                if (isSelected) {
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)
                                } else {
                                    Color.Transparent
                                },
                            )
                            .padding(vertical = 7.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box {
                            Icon(
                                imageVector = item.icon,
                                contentDescription = item.label,
                                tint = if (isSelected) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.size(21.dp),
                            )
                            if (item.tab == HcmTab.CHAT && unread > 0) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .offset(x = 9.dp, y = (-7).dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.error)
                                        .padding(horizontal = 5.dp, vertical = 2.dp),
                                ) {
                                    Text(
                                        text = if (unread > 99) "99+" else unread.toString(),
                                        color = MaterialTheme.colorScheme.onError,
                                        fontSize = 8.5.sp,
                                        lineHeight = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                            }
                        }
                        Text(
                            text = item.label,
                            modifier = Modifier.padding(top = 2.dp),
                            color = if (isSelected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            fontSize = 10.5.sp,
                            lineHeight = 13.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun UpdateDialog(
    viewModel: HcmViewModel,
    update: UpdateUiState,
) {
    val latest = update.latest ?: return
    AlertDialog(
        onDismissRequest = { viewModel.dismissUpdateDialog() },
        title = {
            Text(
                text = "发现新版本 v${latest.versionName}",
                fontWeight = FontWeight.ExtraBold,
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
            ) {
                Text(
                    text = "当前 v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}) → 最新 v${latest.versionName} (${latest.versionCode})",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(10.dp))
                if (latest.notes.isEmpty()) {
                    Text(
                        text = "常规改进与修复",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                } else {
                    latest.notes.forEach { note ->
                        Row(modifier = Modifier.padding(bottom = 6.dp)) {
                            Text(
                                text = "•",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Text(
                                text = note,
                                modifier = Modifier.padding(start = 7.dp),
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                    }
                }
                if (update.downloading) {
                    Spacer(Modifier.height(8.dp))
                    if (update.progress > 0f) {
                        LinearProgressIndicator(
                            progress = { update.progress },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    } else {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }
                    Text(
                        text = if (update.progress > 0f) {
                            "正在下载更新包… ${(update.progress * 100).toInt()}%"
                        } else {
                            "正在下载更新包…"
                        },
                        modifier = Modifier.padding(top = 6.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (update.downloadedFile != null && !update.downloading) {
                    Text(
                        text = "安装包已下载并通过 SHA-256 校验，可以安装。",
                        modifier = Modifier.padding(top = 10.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                if (update.error != null && !update.downloading) {
                    Text(
                        text = "更新失败：${update.error}",
                        modifier = Modifier.padding(top = 10.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        confirmButton = {
            when {
                update.downloadedFile != null && !update.downloading -> {
                    Button(
                        onClick = { viewModel.installDownloadedUpdate() },
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Text("安装更新")
                    }
                }
                update.downloading -> {
                    Button(
                        onClick = {},
                        enabled = false,
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Text("下载中…")
                    }
                }
                else -> {
                    Button(
                        onClick = { viewModel.downloadUpdate() },
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Text("立即更新")
                    }
                }
            }
        },
        dismissButton = {
            TextButton(onClick = { viewModel.dismissUpdateDialog() }) {
                Text("稍后")
            }
        },
    )
}
