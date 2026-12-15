package top.haicube.hcl.game

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.flow.StateFlow
import net.millida.launcher.core.hud.HudKeys
import net.millida.launcher.runtime.GameInputSink
import net.millida.launcher.runtime.GameSurfaceView
import net.millida.launcher.ui.GameTouchArea
import kotlin.math.hypot
import kotlin.math.roundToInt

/**
 * HCL's in-game touch layer, laid out from Fold Craft Launcher's MBE controller
 * (the "仿基岩版" touch preset, id a90a5e03 in FCL-Controllers, version 1.9.6).
 *
 * The gameplay cluster follows MBE's joystick, action-button and inventory-button
 * positions and glyphs. MBE's auxiliary panels, chat/command UI and its own
 * launcher menus are intentionally not copied: HCL has no equivalent screens.
 * HCL's view/cursor toggle is placed at MBE's top-right top-bar slot.
 */
@Composable
internal fun HclTouchControls(
    sink: GameInputSink,
    grabbed: StateFlow<Boolean>,
    onFocusInput: () -> Unit,
) {
    val grabbedNow by grabbed.collectAsState()
    var lookMode by remember { mutableStateOf(false) }
    var cursor by remember { mutableStateOf(Offset.Unspecified) }
    var firstTouchSeen by remember { mutableStateOf(false) }
    val movement = remember(sink) { MovementKeys(sink) }
    val sprint = remember { mutableStateOf(false) }
    val sprintOn = sprint.value

    fun releaseSprint() {
        if (sprint.value) {
            sprint.value = false
            sink.key(HudKeys.LEFT_CONTROL, HudKeys.LEFT_CONTROL, false)
        }
    }

    LaunchedEffect(grabbedNow) {
        lookMode = grabbedNow
        if (!lookMode) {
            movement.releaseAll()
            releaseSprint()
        }
    }
    DisposableEffect(sink) {
        onDispose {
            movement.releaseAll()
            releaseSprint()
        }
    }

    Box(Modifier.fillMaxSize()) {
        GameTouchArea(
            sink = sink,
            lookMode = lookMode,
            sensitivity = 1f,
            lookTap = HudKeys.MOUSE_LEFT,
            holdDelay = 250,
            guiScale = 0,
            forceUnicode = false,
            haptics = true,
            resolution = 1f,
            acceleration = false,
            invertY = false,
            onCursor = { cursor = it },
            onFirstTouch = {
                if (!firstTouchSeen) {
                    firstTouchSeen = true
                    onFocusInput()
                }
            },
            onMouseLook = {},
            onMouse = {},
            onFinger = {},
        )

        if (!lookMode && cursor != Offset.Unspecified) {
            CursorMark(cursor)
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing),
        ) {
            BoxWithConstraints(Modifier.fillMaxSize()) {
                val topSize = 29.dp
                val actionSize = maxHeight * 0.145f
                val joystickSize = maxHeight * 0.410f
                val itemSize = maxHeight * 0.073f

                fun xAt(position: Int, size: Dp): Dp =
                    (maxWidth - size) * (position / 1000f)

                fun yAt(position: Int, size: Dp): Dp =
                    (maxHeight - size) * (position / 1000f)

                // MBE's top-left Esc and HCL's view/cursor switch at the top-right.
                MbeTapButton(
                    text = "Esc",
                    description = "暂停游戏（Esc）",
                    modifier = Modifier
                        .offset(xAt(30, topSize), yAt(10, topSize))
                        .size(topSize),
                    style = MbeTopStyle,
                    fontSize = 11.sp,
                    onTap = {
                        onFocusInput()
                        tapKey(sink, HudKeys.ESCAPE)
                    },
                )
                MbeIconButton(
                    icon = if (lookMode) Icons.Filled.Visibility else Icons.Filled.VisibilityOff,
                    description = if (lookMode) "切换到光标模式" else "切换到视角模式",
                    modifier = Modifier
                        .offset(xAt(962, topSize), yAt(10, topSize))
                        .size(topSize),
                    style = MbeTopStyle,
                    iconSize = 17.dp,
                    onTap = {
                        onFocusInput()
                        if (lookMode) {
                            movement.releaseAll()
                            releaseSprint()
                        }
                        lookMode = !lookMode
                    },
                )

                if (lookMode) {
                    MbeJoystick(
                        sink = sink,
                        movement = movement,
                        onFocusInput = onFocusInput,
                        modifier = Modifier
                            .offset(xAt(55, joystickSize), yAt(755, joystickSize))
                            .size(joystickSize),
                    )

                    // MBE "新触控": jump, sprint, sneak, attack, use.
                    MbeHoldButton(
                        text = "⬆",
                        description = "跳跃",
                        modifier = Modifier
                            .offset(xAt(948, actionSize), yAt(293, actionSize))
                            .size(actionSize),
                        sink = sink,
                        onFocusInput = onFocusInput,
                        keyCode = HudKeys.SPACE,
                    )
                    MbeToggleButton(
                        text = "≫",
                        description = "疾跑",
                        modifier = Modifier
                            .offset(xAt(838, actionSize), yAt(412, actionSize))
                            .size(actionSize),
                        active = sprintOn,
                        onToggle = {
                            onFocusInput()
                            val next = !sprint.value
                            sink.key(HudKeys.LEFT_CONTROL, HudKeys.LEFT_CONTROL, next)
                            sprint.value = next
                        },
                    )
                    MbeHoldButton(
                        text = "⬇",
                        description = "潜行",
                        modifier = Modifier
                            .offset(xAt(947, actionSize), yAt(548, actionSize))
                            .size(actionSize),
                        sink = sink,
                        onFocusInput = onFocusInput,
                        keyCode = HudKeys.LEFT_SHIFT,
                    )
                    MbeHoldButton(
                        text = "⚔︎",
                        description = "攻击",
                        modifier = Modifier
                            .offset(xAt(838, actionSize), yAt(697, actionSize))
                            .size(actionSize),
                        sink = sink,
                        onFocusInput = onFocusInput,
                        mouseButton = GameSurfaceView.BUTTON_LEFT,
                    )
                    MbeHoldButton(
                        text = "✛",
                        description = "使用",
                        modifier = Modifier
                            .offset(xAt(947, actionSize), yAt(814, actionSize))
                            .size(actionSize),
                        sink = sink,
                        onFocusInput = onFocusInput,
                        mouseButton = GameSurfaceView.BUTTON_RIGHT,
                    )

                    // MBE's inventory strip above the hotbar: inventory, swap hands, drop.
                    MbeTapButton(
                        text = "…",
                        description = "打开背包",
                        modifier = Modifier
                            .offset(xAt(701, itemSize), yAt(995, itemSize))
                            .size(itemSize),
                        style = MbeItemStyle,
                        fontSize = 14.sp,
                        onTap = {
                            onFocusInput()
                            tapKey(sink, HudKeys.E)
                        },
                    )
                    MbeTapButton(
                        text = "⇆",
                        description = "切换副手",
                        modifier = Modifier
                            .offset(xAt(733, itemSize), yAt(995, itemSize))
                            .size(itemSize),
                        style = MbeItemStyle,
                        fontSize = 14.sp,
                        onTap = {
                            onFocusInput()
                            tapKey(sink, HudKeys.F)
                        },
                    )
                    MbeTapButton(
                        text = "♻",
                        description = "丢弃物品",
                        modifier = Modifier
                            .offset(xAt(765, itemSize), yAt(995, itemSize))
                            .size(itemSize),
                        style = MbeItemStyle,
                        fontSize = 14.sp,
                        onTap = {
                            onFocusInput()
                            tapKey(sink, HudKeys.Q)
                        },
                    )
                }
            }
        }
    }
}

private data class MbeButtonStyle(
    val shape: RoundedCornerShape,
    val idleFill: Color,
    val pressedFill: Color,
    val idleBorder: Color,
    val pressedBorder: Color,
    val idleContent: Color,
    val pressedContent: Color,
)

// Colours follow MBE's "基岩版触控" and "背包" button styles.
private val MbeActionStyle = MbeButtonStyle(
    shape = RoundedCornerShape(6.dp),
    idleFill = Color(0x7A9A9A9A),
    pressedFill = Color(0x8FA0A0A0),
    idleBorder = Color(0x66929292),
    pressedBorder = Color(0x7CBABABA),
    idleContent = Color(0xC0000000),
    pressedContent = Color(0xF0FFFFFF),
)

private val MbeTopStyle = MbeButtonStyle(
    shape = RoundedCornerShape(4.dp),
    idleFill = Color(0x7A9A9A9A),
    pressedFill = Color(0x8F868686),
    idleBorder = Color(0x66000000),
    pressedBorder = Color(0x7CBABABA),
    idleContent = Color(0xC1000000),
    pressedContent = Color(0xF0FFFFFF),
)

private val MbeItemStyle = MbeButtonStyle(
    shape = RoundedCornerShape(0.dp),
    idleFill = Color(0x9E242424),
    pressedFill = Color(0xB3037F02),
    idleBorder = Color(0xFF575757),
    pressedBorder = Color(0xFF575757),
    idleContent = Color.White,
    pressedContent = Color.White,
)

private val MbeJoystickFill = Color(0x66535254)
private val MbeJoystickKnobFill = Color(0x8C535254)
private val MbeJoystickKnobPressed = Color(0xB3535254)
private val MbeJoystickBorder = Color(0x78000000)

/** The visible pointer of the menus; the game itself does not draw one in this layer. */
@Composable
private fun CursorMark(position: Offset) {
    Canvas(Modifier.fillMaxSize()) {
        val radius = 11.dp.toPx()
        drawCircle(Color(0xAA000000), radius = radius, center = position)
        drawCircle(Color.White, radius = radius * 0.55f, center = position)
        drawLine(
            Color.White,
            Offset(position.x - radius * 0.8f, position.y),
            Offset(position.x + radius * 0.8f, position.y),
            strokeWidth = 1.5.dp.toPx(),
        )
        drawLine(
            Color.White,
            Offset(position.x, position.y - radius * 0.8f),
            Offset(position.x, position.y + radius * 0.8f),
            strokeWidth = 1.5.dp.toPx(),
        )
    }
}

@Composable
private fun MbeButtonChrome(
    modifier: Modifier,
    style: MbeButtonStyle,
    pressed: Boolean,
    content: @Composable () -> Unit,
) {
    Box(
        modifier = modifier
            .clip(style.shape)
            .background(if (pressed) style.pressedFill else style.idleFill)
            .border(
                1.dp,
                if (pressed) style.pressedBorder else style.idleBorder,
                style.shape,
            ),
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}

@Composable
private fun MbeGlyph(
    text: String,
    style: MbeButtonStyle,
    pressed: Boolean,
    fontSize: TextUnit,
) {
    BasicText(
        text = text,
        style = TextStyle(
            color = if (pressed) style.pressedContent else style.idleContent,
            fontSize = fontSize,
            fontWeight = FontWeight.Bold,
        ),
    )
}

@Composable
private fun MbeHoldButton(
    text: String,
    description: String,
    modifier: Modifier,
    sink: GameInputSink,
    onFocusInput: () -> Unit,
    style: MbeButtonStyle = MbeActionStyle,
    fontSize: TextUnit = 25.sp,
    keyCode: Int? = null,
    mouseButton: Int? = null,
) {
    var pressed by remember { mutableStateOf(false) }
    MbeButtonChrome(
        modifier = modifier
            .semantics { contentDescription = description }
            .pointerInput(sink, keyCode, mouseButton) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    down.consume()
                    onFocusInput()
                    pressed = true
                    if (keyCode != null) {
                        sink.key(keyCode, keyCode, true)
                    } else {
                        sink.mouseButton(mouseButton ?: GameSurfaceView.BUTTON_LEFT, true)
                    }
                    try {
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            change.consume()
                            if (!change.pressed) break
                        }
                    } finally {
                        pressed = false
                        if (keyCode != null) {
                            sink.key(keyCode, keyCode, false)
                        } else {
                            sink.mouseButton(mouseButton ?: GameSurfaceView.BUTTON_LEFT, false)
                        }
                    }
                }
            },
        style = style,
        pressed = pressed,
    ) {
        MbeGlyph(text, style, pressed, fontSize)
    }
}

@Composable
private fun MbeTapButton(
    text: String,
    description: String,
    modifier: Modifier,
    onTap: () -> Unit,
    style: MbeButtonStyle = MbeActionStyle,
    fontSize: TextUnit = 20.sp,
) {
    MbeButtonChrome(
        modifier = modifier
            .semantics { contentDescription = description }
            .pointerInput(onTap) {
                detectTapGestures { onTap() }
            },
        style = style,
        pressed = false,
    ) {
        MbeGlyph(text, style, false, fontSize)
    }
}

@Composable
private fun MbeToggleButton(
    text: String,
    description: String,
    modifier: Modifier,
    active: Boolean,
    onToggle: () -> Unit,
    style: MbeButtonStyle = MbeActionStyle,
    fontSize: TextUnit = 25.sp,
) {
    MbeButtonChrome(
        modifier = modifier
            .semantics { contentDescription = description }
            .pointerInput(onToggle) {
                detectTapGestures { onToggle() }
            },
        style = style,
        pressed = active,
    ) {
        MbeGlyph(text, style, active, fontSize)
    }
}

@Composable
private fun MbeIconButton(
    icon: ImageVector,
    description: String,
    modifier: Modifier,
    onTap: () -> Unit,
    style: MbeButtonStyle = MbeTopStyle,
    iconSize: Dp = 17.dp,
) {
    MbeButtonChrome(
        modifier = modifier
            .semantics { contentDescription = description }
            .pointerInput(onTap) {
                detectTapGestures { onTap() }
            },
        style = style,
        pressed = false,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = style.idleContent,
            modifier = Modifier.size(iconSize),
        )
    }
}

@Composable
private fun MbeJoystick(
    sink: GameInputSink,
    movement: MovementKeys,
    onFocusInput: () -> Unit,
    modifier: Modifier,
) {
    var knob by remember { mutableStateOf(Offset.Zero) }
    var active by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(7.dp)
    BoxWithConstraints(
        modifier = modifier
            .clip(shape)
            .background(MbeJoystickFill)
            .border(1.5.dp, MbeJoystickBorder, shape)
            .pointerInput(sink, movement) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    down.consume()
                    onFocusInput()
                    active = true
                    val center = Offset(size.width / 2f, size.height / 2f)
                    val travelPx = minOf(size.width, size.height) * 0.36f

                    fun follow(position: Offset) {
                        var delta = Offset(position.x - center.x, position.y - center.y)
                        val length = hypot(delta.x, delta.y)
                        if (length > travelPx && length > 0f) {
                            delta = Offset(
                                delta.x / length * travelPx,
                                delta.y / length * travelPx,
                            )
                        }
                        knob = delta
                        movement.set(delta.x / travelPx, delta.y / travelPx)
                    }

                    follow(down.position)
                    try {
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            change.consume()
                            if (!change.pressed) break
                            follow(change.position)
                        }
                    } finally {
                        active = false
                        knob = Offset.Zero
                        movement.releaseAll()
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .offset { IntOffset(knob.x.roundToInt(), knob.y.roundToInt()) }
                .size(maxWidth * 0.30f)
                .clip(shape)
                .background(if (active) MbeJoystickKnobPressed else MbeJoystickKnobFill)
                .border(1.5.dp, MbeJoystickBorder, shape),
        )
    }
}

private fun tapKey(sink: GameInputSink, code: Int) {
    sink.key(code, code, true)
    sink.key(code, code, false)
}

/**
 * The stick writes W/A/S/D through the same input queue as the rest of the
 * controls. A little hysteresis stops a finger resting on a threshold from
 * flickering a key on and off on every frame.
 */
internal class MovementKeys(private val sink: GameInputSink) {
    private val down = HashSet<Int>()

    fun set(x: Float, y: Float) {
        update(HudKeys.W, -y)
        update(HudKeys.S, y)
        update(HudKeys.A, -x)
        update(HudKeys.D, x)
    }

    fun releaseAll() {
        if (down.isEmpty()) return
        down.toList().forEach { code ->
            sink.key(code, code, false)
        }
        down.clear()
    }

    private fun update(code: Int, amount: Float) {
        val current = code in down
        val threshold = if (current) RELEASE_THRESHOLD else PRESS_THRESHOLD
        val next = amount > threshold
        if (next == current) return
        if (next) down += code else down -= code
        sink.key(code, code, next)
    }

    private companion object {
        const val PRESS_THRESHOLD = 0.35f
        const val RELEASE_THRESHOLD = 0.22f
    }
}
