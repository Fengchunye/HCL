package top.haicube.hcl.desktop

import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.WindowState
import androidx.compose.ui.window.application
import java.awt.Dimension
import java.awt.Frame
import java.awt.event.WindowAdapter
import java.awt.event.WindowEvent
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.filterIsInstance
import top.haicube.hcl.desktop.data.CLOSE_ACTION_TRAY
import top.haicube.hcl.desktop.data.DesktopStore
import top.haicube.hcl.desktop.ui.HclDesktopApp
import top.haicube.hcl.desktop.ui.HclDesktopTheme
import top.haicube.hcl.desktop.ui.rememberResourceImage

private class DesktopTrayHolder {
    var tray: DesktopTray? = null
}

fun main() = application {
    val store = remember { DesktopStore() }
    val savedPosition = remember { store.loadWindowPosition() }
    val windowState = remember {
        WindowState(
            size = DpSize(1280.dp, 820.dp),
            position = savedPosition?.let { WindowPosition(it.x.dp, it.y.dp) }
                ?: WindowPosition(Alignment.Center),
        )
    }
    val iconBitmap = rememberResourceImage("branding/hcl_logo.png")
    val iconPainter = remember(iconBitmap) { iconBitmap?.let { BitmapPainter(it) } }
    var windowVisible by remember { mutableStateOf(true) }
    val trayHolder = remember { DesktopTrayHolder() }
    val saveWindowPosition: () -> Unit = {
        (windowState.position as? WindowPosition.Absolute)?.let { position ->
            store.saveWindowPosition(position.x.value, position.y.value)
        }
    }
    val exitLauncher: () -> Unit = {
        saveWindowPosition()
        trayHolder.tray?.dispose()
        exitApplication()
    }
    val showLauncher: () -> Unit = {
        windowState.isMinimized = false
        windowVisible = true
    }
    val hideLauncher: () -> Unit = {
        if (trayHolder.tray?.isInstalled == true) {
            windowVisible = false
        } else {
            windowState.isMinimized = true
        }
    }
    val closeWindow: () -> Unit = {
        saveWindowPosition()
        val action = runCatching { store.loadSettings().closeWindowAction }
            .getOrDefault(CLOSE_ACTION_TRAY)
        if (action == CLOSE_ACTION_TRAY && trayHolder.tray?.isInstalled == true) {
            windowVisible = false
        } else {
            trayHolder.tray?.dispose()
            exitApplication()
        }
    }
    Window(
        onCloseRequest = closeWindow,
        visible = windowVisible,
        title = "HaiCubeLauncher",
        state = windowState,
        icon = iconPainter,
        undecorated = true,
    ) {
        val scope = rememberCoroutineScope()
        val controller = remember { LauncherController(store = store, scope = scope) }
        val settings by controller.settings.collectAsState()
        val update by controller.update.collectAsState()
        LaunchedEffect(Unit) {
            runCatching { window.minimumSize = Dimension(1060, 680) }
        }
        LaunchedEffect(update.installRequested) {
            if (update.installRequested) {
                // Give the installer process time to initialize before the old
                // process releases the installed files, then exit completely.
                delay(700)
                saveWindowPosition()
                exitApplication()
            }
        }
        LaunchedEffect(windowVisible) {
            if (windowVisible) {
                runCatching {
                    if (window.extendedState and Frame.ICONIFIED != 0) {
                        window.extendedState = Frame.NORMAL
                    }
                    window.toFront()
                    window.requestFocus()
                }
            }
        }
        DisposableEffect(window) {
            val listener = object : WindowAdapter() {
                override fun windowOpened(event: WindowEvent) {
                    WindowEffects.applyRoundedCorners(window)
                }
            }
            window.addWindowListener(listener)
            WindowEffects.applyRoundedCorners(window)
            onDispose { window.removeWindowListener(listener) }
        }
        DisposableEffect(window) {
            val tray = DesktopTray(
                onShow = {
                    windowState.isMinimized = false
                    windowVisible = true
                    runCatching {
                        window.toFront()
                        window.requestFocus()
                    }
                },
                onExit = {
                    saveWindowPosition()
                    trayHolder.tray?.dispose()
                    exitApplication()
                },
                themeProvider = {
                    val current = controller.settings.value
                    trayMenuTheme(
                        darkTheme = current.darkTheme,
                        accentId = current.accentId,
                    )
                },
            )
            if (tray.install()) {
                trayHolder.tray = tray
            } else {
                tray.dispose()
            }
            onDispose {
                tray.dispose()
                if (trayHolder.tray === tray) trayHolder.tray = null
            }
        }
        LaunchedEffect(windowState) {
            snapshotFlow { windowState.position }
                .filterIsInstance<WindowPosition.Absolute>()
                .collectLatest { position ->
                    delay(450)
                    store.saveWindowPosition(position.x.value, position.y.value)
                }
        }
        HclDesktopTheme(
            darkTheme = settings.darkTheme,
            accentId = settings.accentId,
        ) {
            HclDesktopApp(
                controller = controller,
                windowState = windowState,
                onClose = closeWindow,
                onHideLauncher = hideLauncher,
                onShowLauncher = showLauncher,
                onExitLauncher = exitLauncher,
            )
        }
    }
}
