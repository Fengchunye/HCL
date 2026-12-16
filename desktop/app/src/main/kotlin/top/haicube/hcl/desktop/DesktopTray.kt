package top.haicube.hcl.desktop

import java.awt.Image
import java.awt.MenuItem
import java.awt.PopupMenu
import java.awt.SystemTray
import java.awt.TrayIcon
import java.awt.event.MouseAdapter
import java.awt.event.MouseEvent
import javax.imageio.ImageIO

/**
 * Owns the Windows notification-area icon. The Compose window remains alive
 * while hidden, so the tray menu can bring it back or exit the application.
 */
class DesktopTray(
    private val onShow: () -> Unit,
    private val onExit: () -> Unit,
) {
    private var trayIcon: TrayIcon? = null

    val isInstalled: Boolean
        get() = trayIcon != null

    fun install(): Boolean {
        if (trayIcon != null) return true
        if (!SystemTray.isSupported()) return false
        return try {
            val image = loadTrayImage() ?: return false
            val popup = PopupMenu()
            val showItem = MenuItem("显示 HaiCubeLauncher")
            showItem.addActionListener { onShow() }
            popup.add(showItem)
            popup.addSeparator()
            val exitItem = MenuItem("退出 HaiCubeLauncher")
            exitItem.addActionListener { onExit() }
            popup.add(exitItem)

            val icon = TrayIcon(image, "HaiCubeLauncher", popup)
            icon.isImageAutoSize = true
            icon.addMouseListener(
                object : MouseAdapter() {
                    override fun mouseClicked(event: MouseEvent) {
                        if (event.button == MouseEvent.BUTTON1) onShow()
                    }
                },
            )
            SystemTray.getSystemTray().add(icon)
            trayIcon = icon
            true
        } catch (_: Throwable) {
            false
        }
    }

    fun dispose() {
        val icon = trayIcon ?: return
        trayIcon = null
        runCatching { SystemTray.getSystemTray().remove(icon) }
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
