package top.haicube.hcl.desktop

import androidx.compose.ui.graphics.Color as ComposeColor
import java.awt.AWTEvent
import java.awt.BasicStroke
import java.awt.Color
import java.awt.Cursor
import java.awt.Dimension
import java.awt.Font
import java.awt.Graphics
import java.awt.Graphics2D
import java.awt.GraphicsEnvironment
import java.awt.KeyEventDispatcher
import java.awt.KeyboardFocusManager
import java.awt.MouseInfo
import java.awt.Point
import java.awt.Rectangle
import java.awt.RenderingHints
import java.awt.Toolkit
import java.awt.Window
import java.awt.event.AWTEventListener
import java.awt.event.KeyEvent
import java.awt.event.MouseAdapter
import java.awt.event.MouseEvent
import java.awt.event.WindowAdapter
import java.awt.event.WindowEvent
import java.awt.geom.Arc2D
import java.awt.geom.Path2D
import java.awt.geom.RoundRectangle2D
import java.awt.image.BufferedImage
import com.sun.jna.platform.win32.User32
import javax.imageio.ImageIO
import javax.swing.JPanel
import javax.swing.Timer
import javax.swing.JWindow
import javax.swing.SwingUtilities
import kotlin.math.roundToInt
import top.haicube.hcl.desktop.ui.accentSpec

data class TrayMenuTheme(
    val card: Color,
    val border: Color,
    val primary: Color,
    val text: Color,
    val secondaryText: Color,
    val hover: Color,
    val divider: Color,
    val danger: Color,
    val dangerHover: Color,
    val shadow: Color,
)

fun trayMenuTheme(darkTheme: Boolean, accentId: String): TrayMenuTheme {
    val accent = accentSpec(accentId).color
    val accentColor = Color(
        (accent.red * 255f).roundToInt().coerceIn(0, 255),
        (accent.green * 255f).roundToInt().coerceIn(0, 255),
        (accent.blue * 255f).roundToInt().coerceIn(0, 255),
    )
    val white = Color.WHITE
    val nearBlack = Color(0x0B, 0x0D, 0x10)
    return if (darkTheme) {
        TrayMenuTheme(
            card = mix(accentColor, nearBlack, 0.88f),
            border = Color(0x3C, 0x4A, 0x5E, 200),
            primary = mix(accentColor, white, 0.51f),
            text = Color(0xDD, 0xE5, 0xF0),
            secondaryText = Color(0xB9, 0xC5, 0xD6),
            hover = mix(accentColor, Color.BLACK, 0.48f),
            divider = Color(0x3C, 0x4A, 0x5E, 180),
            danger = Color(0xFF, 0xB4, 0xAB),
            dangerHover = Color(0x93, 0x00, 0x0A),
            shadow = Color(0, 0, 0, 90),
        )
    } else {
        TrayMenuTheme(
            card = mix(accentColor, white, 0.94f),
            border = Color(0xC0, 0xCA, 0xD8, 190),
            primary = accentColor,
            text = Color(0x10, 0x1A, 0x26),
            secondaryText = Color(0x41, 0x4D, 0x5D),
            hover = mix(accentColor, white, 0.80f),
            divider = Color(0xC0, 0xCA, 0xD8, 130),
            danger = Color(0xBA, 0x1A, 0x1A),
            dangerHover = Color(0xFF, 0xDA, 0xD6),
            shadow = Color(0, 0, 0, 40),
        )
    }
}

private fun mix(first: Color, second: Color, amount: Float): Color {
    val ratio = amount.coerceIn(0f, 1f)
    return Color(
        (first.red + (second.red - first.red) * ratio).roundToInt().coerceIn(0, 255),
        (first.green + (second.green - first.green) * ratio).roundToInt().coerceIn(0, 255),
        (first.blue + (second.blue - first.blue) * ratio).roundToInt().coerceIn(0, 255),
        (first.alpha + (second.alpha - first.alpha) * ratio).roundToInt().coerceIn(0, 255),
    )
}

internal class TrayMenuWindow(
    onShowMain: () -> Unit,
    onExit: () -> Unit,
) : JWindow() {
    private val menuPanel = TrayMenuPanel(
        version = DesktopBuildInfo.VERSION,
        onShowMain = {
            hideMenu()
            onShowMain()
        },
        onExit = {
            hideMenu()
            onExit()
        },
    )
    private var globalMouseListener: AWTEventListener? = null
    private var pointerMonitor: Thread? = null
    @Volatile
    private var pointerMonitorToken = 0L
    private val escapeDispatcher = KeyEventDispatcher { event ->
        if (isVisible && event.id == KeyEvent.KEY_PRESSED && event.keyCode == KeyEvent.VK_ESCAPE) {
            hideMenu()
            true
        } else {
            false
        }
    }

    init {
        isAlwaysOnTop = true
        setFocusableWindowState(true)
        setAutoRequestFocus(true)
        background = Color(0, 0, 0, 0)
        menuPanel.isFocusable = true
        contentPane = menuPanel
        addWindowFocusListener(
            object : WindowAdapter() {
                override fun windowLostFocus(event: WindowEvent) {
                    hideMenu()
                }
            },
        )
        addMouseListener(
            object : MouseAdapter() {
                override fun mousePressed(event: MouseEvent) {
                    if (SwingUtilities.isRightMouseButton(event)) hideMenu()
                }
            },
        )
    }

    val isMenuVisible: Boolean
        get() = isVisible

    fun showMenu(theme: TrayMenuTheme) {
        if (isVisible) hideMenu()
        menuPanel.applyTheme(theme)
        val size = Dimension(TrayMenuPanel.WINDOW_WIDTH, TrayMenuPanel.WINDOW_HEIGHT)
        setSize(size)
        val pointer = runCatching { MouseInfo.getPointerInfo()?.location }.getOrNull()
        if (pointer != null) {
            val workArea = workAreaFor(pointer)
            val x = (pointer.x - size.width + TrayMenuPanel.SHADOW_MARGIN + 4)
                .coerceIn(workArea.x, workArea.x + workArea.width - size.width)
            val y = (pointer.y - size.height + TrayMenuPanel.SHADOW_MARGIN - 8)
                .coerceIn(workArea.y, workArea.y + workArea.height - size.height)
            setLocation(x, y)
        }
        installGlobalMouseListener()
        KeyboardFocusManager.getCurrentKeyboardFocusManager().addKeyEventDispatcher(escapeDispatcher)
        isVisible = true
        toFront()
        requestFocus()
        startPointerMonitor()
        SwingUtilities.invokeLater {
            if (isVisible) {
                toFront()
                requestFocus()
                menuPanel.requestFocusInWindow()
            }
        }
        Timer(110) {
            if (isVisible) {
                toFront()
                requestFocus()
                menuPanel.requestFocusInWindow()
            }
        }.apply {
            isRepeats = false
            start()
        }
    }

    fun hideMenu() {
        if (!isVisible) return
        menuPanel.clearHover()
        removeGlobalMouseListener()
        stopPointerMonitor()
        KeyboardFocusManager.getCurrentKeyboardFocusManager().removeKeyEventDispatcher(escapeDispatcher)
        isVisible = false
    }

    fun disposeMenu() {
        hideMenu()
        dispose()
    }

    private fun installGlobalMouseListener() {
        if (globalMouseListener != null) return
        val listener = AWTEventListener { event ->
            if (event is MouseEvent && event.id == MouseEvent.MOUSE_PRESSED) {
                val location = runCatching { event.locationOnScreen }.getOrNull()
                if (location != null && !bounds.contains(location)) {
                    hideMenu()
                }
            }
        }
        Toolkit.getDefaultToolkit().addAWTEventListener(listener, AWTEvent.MOUSE_EVENT_MASK)
        globalMouseListener = listener
    }

    private fun removeGlobalMouseListener() {
        val listener = globalMouseListener ?: return
        Toolkit.getDefaultToolkit().removeAWTEventListener(listener)
        globalMouseListener = null
    }

    private fun startPointerMonitor() {
        stopPointerMonitor()
        val token = ++pointerMonitorToken
        val monitor = Thread {
            runCatching {
                var leftDown = isKeyDown(VK_LBUTTON)
                var rightDown = isKeyDown(VK_RBUTTON)
                var escapeDown = isKeyDown(VK_ESCAPE)
                while (token == pointerMonitorToken) {
                    Thread.sleep(35)
                    if (token != pointerMonitorToken) break
                    val left = isKeyDown(VK_LBUTTON)
                    val right = isKeyDown(VK_RBUTTON)
                    val escape = isKeyDown(VK_ESCAPE)
                    val pointer = MouseInfo.getPointerInfo()?.location
                    val pressedOutside = ((left && !leftDown) || (right && !rightDown)) &&
                        pointer != null && !bounds.contains(pointer)
                    val escapePressed = escape && !escapeDown
                    leftDown = left
                    rightDown = right
                    escapeDown = escape
                    if (pressedOutside || escapePressed) {
                        SwingUtilities.invokeLater {
                            if (token == pointerMonitorToken && isVisible) hideMenu()
                        }
                        break
                    }
                }
            }
        }.apply {
            isDaemon = true
            name = "hcl-tray-menu-monitor"
            start()
        }
        pointerMonitor = monitor
    }

    private fun stopPointerMonitor() {
        pointerMonitorToken += 1
        pointerMonitor = null
    }

    private fun isKeyDown(virtualKey: Int): Boolean {
        return (User32.INSTANCE.GetAsyncKeyState(virtualKey).toInt() and 0x8000) != 0
    }

    private fun workAreaFor(pointer: Point): Rectangle {
        val environment = GraphicsEnvironment.getLocalGraphicsEnvironment()
        val device = environment.screenDevices.firstOrNull { device ->
            device.defaultConfiguration.bounds.contains(pointer)
        } ?: environment.defaultScreenDevice
        val configuration = device.defaultConfiguration
        val bounds = configuration.bounds
        val insets = Toolkit.getDefaultToolkit().getScreenInsets(configuration)
        return Rectangle(
            bounds.x + insets.left,
            bounds.y + insets.top,
            bounds.width - insets.left - insets.right,
            bounds.height - insets.top - insets.bottom,
        )
    }
}

private class TrayMenuPanel(
    private val version: String,
    private val onShowMain: () -> Unit,
    private val onExit: () -> Unit,
) : JPanel() {
    private var theme: TrayMenuTheme = trayMenuTheme(darkTheme = false, accentId = "sea")
    private var hoveredRow = -1
    private val titleFont = Font(menuFontFamily, Font.BOLD, 15)
    private val subtitleFont = Font(menuFontFamily, Font.PLAIN, 11)
    private val itemFont = Font(menuFontFamily, Font.PLAIN, 14)

    init {
        isOpaque = false
        isFocusable = true
        preferredSize = Dimension(WINDOW_WIDTH, WINDOW_HEIGHT)
        addMouseListener(
            object : MouseAdapter() {
                override fun mouseExited(event: MouseEvent) {
                    updateHover(-1)
                }

                override fun mouseClicked(event: MouseEvent) {
                    if (!SwingUtilities.isLeftMouseButton(event)) return
                    when (rowAt(event.point)) {
                        0 -> onShowMain()
                        1 -> onExit()
                    }
                }
            },
        )
        addMouseMotionListener(
            object : MouseAdapter() {
                override fun mouseMoved(event: MouseEvent) {
                    updateHover(rowAt(event.point))
                }
            },
        )
    }

    fun applyTheme(value: TrayMenuTheme) {
        theme = value
        repaint()
    }

    fun clearHover() {
        updateHover(-1)
    }

    private fun updateHover(row: Int) {
        if (row == hoveredRow) return
        hoveredRow = row
        cursor = if (row >= 0) {
            Cursor.getPredefinedCursor(Cursor.HAND_CURSOR)
        } else {
            Cursor.getDefaultCursor()
        }
        repaint()
    }

    private fun rowAt(point: Point): Int {
        val x = point.x
        val y = point.y
        if (x !in ROW_LEFT..ROW_LEFT + ROW_WIDTH) return -1
        for (index in 0 until ROW_COUNT) {
            val top = rowTop(index)
            if (y in top until top + ROW_HEIGHT) return index
        }
        return -1
    }

    override fun paintComponent(graphics: Graphics) {
        super.paintComponent(graphics)
        val g = graphics.create() as Graphics2D
        try {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON)
            g.setRenderingHint(
                RenderingHints.KEY_FRACTIONALMETRICS,
                RenderingHints.VALUE_FRACTIONALMETRICS_ON,
            )
            drawShadow(g)
            drawCard(g)
            drawHeader(g)
            drawDivider(g)
            drawRow(g, 0, "显示主窗口", isExit = false)
            drawRow(g, 1, "退出 HaiCubeLauncher", isExit = true)
        } finally {
            g.dispose()
        }
    }

    private fun drawShadow(g: Graphics2D) {
        val baseAlpha = theme.shadow.alpha.coerceAtLeast(1)
        val steps = intArrayOf(10, 8, 6, 4)
        for (spread in steps) {
            val alpha = (baseAlpha * 0.22f * (11 - spread) / 7f).roundToInt().coerceIn(1, 255)
            g.color = Color(theme.shadow.red, theme.shadow.green, theme.shadow.blue, alpha)
            g.fill(
                RoundRectangle2D.Double(
                    (SHADOW_MARGIN - spread).toDouble(),
                    (SHADOW_MARGIN - spread + 2).toDouble(),
                    (CARD_WIDTH + spread * 2).toDouble(),
                    (CARD_HEIGHT + spread * 2).toDouble(),
                    (CARD_RADIUS + spread).toDouble(),
                    (CARD_RADIUS + spread).toDouble(),
                ),
            )
        }
    }

    private fun drawCard(g: Graphics2D) {
        g.color = theme.card
        g.fill(
            RoundRectangle2D.Double(
                SHADOW_MARGIN.toDouble(),
                SHADOW_MARGIN.toDouble(),
                CARD_WIDTH.toDouble(),
                CARD_HEIGHT.toDouble(),
                CARD_RADIUS.toDouble(),
                CARD_RADIUS.toDouble(),
            ),
        )
        g.color = theme.border
        g.stroke = BasicStroke(1f)
        g.draw(
            RoundRectangle2D.Double(
                SHADOW_MARGIN + 0.5,
                SHADOW_MARGIN + 0.5,
                CARD_WIDTH - 1.0,
                CARD_HEIGHT - 1.0,
                CARD_RADIUS.toDouble(),
                CARD_RADIUS.toDouble(),
            ),
        )
    }

    private fun drawHeader(g: Graphics2D) {
        val logoX = SHADOW_MARGIN + 16
        val logoY = SHADOW_MARGIN + (HEADER_HEIGHT - LOGO_SIZE) / 2
        val logo = trayMenuLogo
        if (logo != null) {
            g.setRenderingHint(
                RenderingHints.KEY_INTERPOLATION,
                RenderingHints.VALUE_INTERPOLATION_BILINEAR,
            )
            g.drawImage(logo, logoX, logoY, LOGO_SIZE, LOGO_SIZE, null)
        } else {
            g.color = theme.primary
            g.fillOval(logoX, logoY, LOGO_SIZE, LOGO_SIZE)
            g.color = Color.WHITE
            g.font = Font(menuFontFamily, Font.BOLD, 20)
            val text = "H"
            val metrics = g.fontMetrics
            g.drawString(
                text,
                logoX + (LOGO_SIZE - metrics.stringWidth(text)) / 2,
                logoY + (LOGO_SIZE - metrics.height) / 2 + metrics.ascent,
            )
        }
        val textX = logoX + LOGO_SIZE + 10
        val titleMetrics = g.getFontMetrics(titleFont)
        val subtitleMetrics = g.getFontMetrics(subtitleFont)
        val combinedHeight = titleMetrics.height + 1 + subtitleMetrics.height
        val textTop = logoY + (LOGO_SIZE - combinedHeight) / 2
        g.font = titleFont
        g.color = theme.primary
        g.drawString("HaiCubeLauncher", textX, textTop + titleMetrics.ascent)
        g.font = subtitleFont
        g.color = theme.secondaryText
        g.drawString(
            "v$version · 系统托盘",
            textX,
            textTop + titleMetrics.height + 1 + subtitleMetrics.ascent,
        )
    }

    private fun drawDivider(g: Graphics2D) {
        val y = SHADOW_MARGIN + HEADER_HEIGHT
        g.color = theme.divider
        g.stroke = BasicStroke(1f)
        g.drawLine(SHADOW_MARGIN + 12, y, SHADOW_MARGIN + CARD_WIDTH - 12, y)
    }

    private fun drawRow(g: Graphics2D, index: Int, label: String, isExit: Boolean) {
        val top = rowTop(index)
        val hovered = index == hoveredRow
        if (hovered) {
            g.color = if (isExit) theme.dangerHover else theme.hover
            g.fill(
                RoundRectangle2D.Double(
                    ROW_LEFT.toDouble(),
                    top.toDouble(),
                    ROW_WIDTH.toDouble(),
                    ROW_HEIGHT.toDouble(),
                    12.0,
                    12.0,
                ),
            )
        }
        val foreground = when {
            hovered && isExit -> theme.danger
            hovered -> theme.primary
            else -> theme.text
        }
        val iconColor = when {
            hovered && isExit -> theme.danger
            hovered -> theme.primary
            else -> theme.secondaryText
        }
        val centerY = top + ROW_HEIGHT / 2
        if (isExit) {
            drawPowerIcon(g, SHADOW_MARGIN + 24, centerY, iconColor)
        } else {
            drawHomeIcon(g, SHADOW_MARGIN + 24, centerY, iconColor)
        }
        g.font = itemFont
        g.color = foreground
        val metrics = g.fontMetrics
        val textX = SHADOW_MARGIN + 44
        val textY = top + (ROW_HEIGHT - metrics.height) / 2 + metrics.ascent
        g.drawString(label, textX, textY)
    }

    private fun drawHomeIcon(g: Graphics2D, centerX: Int, centerY: Int, color: Color) {
        val scale = 18f / 24f
        val originX = centerX - 9f
        val originY = centerY - 9f
        fun x(value: Float) = originX + value * scale
        fun y(value: Float) = originY + value * scale
        val path = Path2D.Double()
        path.moveTo(x(12f).toDouble(), y(3f).toDouble())
        path.lineTo(x(2f).toDouble(), y(12f).toDouble())
        path.lineTo(x(5f).toDouble(), y(12f).toDouble())
        path.lineTo(x(5f).toDouble(), y(21f).toDouble())
        path.lineTo(x(10f).toDouble(), y(21f).toDouble())
        path.lineTo(x(10f).toDouble(), y(14f).toDouble())
        path.lineTo(x(14f).toDouble(), y(14f).toDouble())
        path.lineTo(x(14f).toDouble(), y(21f).toDouble())
        path.lineTo(x(19f).toDouble(), y(21f).toDouble())
        path.lineTo(x(19f).toDouble(), y(12f).toDouble())
        path.lineTo(x(22f).toDouble(), y(12f).toDouble())
        path.closePath()
        g.color = color
        g.fill(path)
    }

    private fun drawPowerIcon(g: Graphics2D, centerX: Int, centerY: Int, color: Color) {
        g.color = color
        g.stroke = BasicStroke(
            2.1f,
            BasicStroke.CAP_ROUND,
            BasicStroke.JOIN_ROUND,
        )
        val radius = 6.4f
        val arcCenterY = centerY + 1.2f
        g.draw(
            Arc2D.Double(
                (centerX - radius).toDouble(),
                (arcCenterY - radius).toDouble(),
                (radius * 2).toDouble(),
                (radius * 2).toDouble(),
                120.0,
                300.0,
                Arc2D.OPEN,
            ),
        )
        g.drawLine(centerX, (centerY - 8.3f).roundToInt(), centerX, (centerY - 2f).roundToInt())
    }

    private fun rowTop(index: Int): Int =
        SHADOW_MARGIN + HEADER_HEIGHT + ROWS_TOP_GAP + index * (ROW_HEIGHT + ROW_GAP)

    companion object {
        const val SHADOW_MARGIN = 14
        const val CARD_WIDTH = 300
        const val CARD_RADIUS = 20
        const val HEADER_HEIGHT = 64
        const val ROWS_TOP_GAP = 6
        const val ROW_HEIGHT = 40
        const val ROW_GAP = 4
        const val BOTTOM_PADDING = 12
        const val ROW_COUNT = 2
        const val ROW_LEFT = SHADOW_MARGIN + 8
        const val ROW_WIDTH = CARD_WIDTH - 16
        const val CARD_HEIGHT = HEADER_HEIGHT + ROWS_TOP_GAP + ROW_HEIGHT * ROW_COUNT + ROW_GAP + BOTTOM_PADDING
        const val WINDOW_WIDTH = CARD_WIDTH + SHADOW_MARGIN * 2
        const val WINDOW_HEIGHT = CARD_HEIGHT + SHADOW_MARGIN * 2
        const val LOGO_SIZE = 36
    }
}

private const val VK_LBUTTON = 0x01
private const val VK_RBUTTON = 0x02
private const val VK_ESCAPE = 0x1B

private val menuFontFamily: String by lazy {
    val available = GraphicsEnvironment.getLocalGraphicsEnvironment().availableFontFamilyNames
    listOf("Microsoft YaHei UI", "Segoe UI")
        .firstOrNull { candidate -> available.any { it.equals(candidate, ignoreCase = true) } }
        ?: Font.SANS_SERIF
}

private val trayMenuLogo: BufferedImage? by lazy {
    runCatching {
        val stream = TrayMenuPanel::class.java.classLoader
            .getResourceAsStream("branding/hcl_logo.png")
            ?: return@runCatching null
        stream.use { ImageIO.read(it) }
    }.getOrNull()
}
