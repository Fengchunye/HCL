package top.haicube.hcl.desktop

import java.awt.Image
import java.awt.SystemTray
import java.awt.TrayIcon
import java.awt.event.MouseAdapter
import java.awt.event.MouseEvent
import javax.imageio.ImageIO
import javax.swing.SwingUtilities

/**
 * Owns the Windows notification-area icon. The Compose window remains alive
 * while hidden, so the tray menu can bring it back or exit the application.
 * The right-click menu is rendered as a small branded popup instead of the
 * native AWT menu so it follows the launcher's palette and typography.
 */
class DesktopTray(
    private val onShow: () -> Unit,
    private val onExit: () -> Unit,
    private val themeProvider: () -> TrayMenuTheme = { trayMenuTheme(false, "sea") },
) {
    private var trayIcon: TrayIcon? = null
    private var menuWindow: TrayMenuWindow? = null
    private var lastMenuToggle = 0L

    val isInstalled: Boolean
        get() = trayIcon != null

    fun install(): Boolean {
        if (trayIcon != null) return true
        if (!SystemTray.isSupported()) return false
        return try {
            val image = loadTrayImage() ?: return false
            val menu = TrayMenuWindow(onShow, onExit)
            val icon = TrayIcon(image, "HaiCubeLauncher")
            icon.isImageAutoSize = true
            icon.addMouseListener(
                object : MouseAdapter() {
                    override fun mousePressed(event: MouseEvent) {
                        if (SwingUtilities.isRightMouseButton(event)) toggleMenu()
                    }

                    override fun mouseClicked(event: MouseEvent) {
                        when (event.button) {
                            MouseEvent.BUTTON1 -> {
                                menuWindow?.hideMenu()
                                onShow()
                            }
                            MouseEvent.BUTTON3 -> toggleMenu()
                        }
                    }
                },
            )
            SystemTray.getSystemTray().add(icon)
            trayIcon = icon
            menuWindow = menu
            true
        } catch (_: Throwable) {
            menuWindow?.disposeMenu()
            menuWindow = null
            false
        }
    }

    fun dispose() {
        menuWindow?.disposeMenu()
        menuWindow = null
        val icon = trayIcon ?: return
        trayIcon = null
        runCatching { SystemTray.getSystemTray().remove(icon) }
    }

    private fun toggleMenu() {
        val now = System.nanoTime()
        if (now - lastMenuToggle < 250_000_000L) return
        lastMenuToggle = now
        val menu = menuWindow ?: return
        if (menu.isMenuVisible) {
            menu.hideMenu()
        } else {
            menu.showMenu(themeProvider())
        }
    }

    private fun loadTrayImage(): Image? {
        return runCatching {
            val stream = DesktopTray::class.java.classLoader
                .getResourceAsStream("branding/hcl_logo.png")
                ?: return@runCatching null
            stream.use { ImageIO.read(it) }
        }.getOrNull()?.getScaledInstance(32, 32, Image.SCALE_SMOOTH)
    }
}
