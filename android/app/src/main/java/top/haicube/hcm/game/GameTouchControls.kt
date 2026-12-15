package top.haicube.hcm.game

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.flow.StateFlow
import net.millida.launcher.core.hud.HudKeys
import net.millida.launcher.runtime.GameInputSink
import net.millida.launcher.runtime.GameSurfaceView
import net.millida.launcher.ui.GameTouchArea
import kotlin.math.hypot
import kotlin.math.roundToInt

private val ControlBackground = Color(0x66000000)
private val ControlPressed = Color(0x99FFFFFF)
private val ControlBorder = Color(0x66FFFFFF)

/**
 * HCL's first in-game touch layer.
 *
 * [GameTouchArea] from the Millida engine owns finger look, menu pointer,
 * hotbar taps and tap/attack gestures. This overlay adds the buttons the HCL
 * host still needs: a walking stick, jump/use/hit/sneak/inventory/Esc, and a
 * pointer-mode toggle. The look mode follows the game's real cursor grab and
 * can also be switched by hand if a version does not report it.
 */
@Composable
internal fun HcmTouchControls(
    sink: GameInputSink,
    grabbed: StateFlow<Boolean>,
    onFocusInput: () -> Unit,
) {
    val grabbedNow by grabbed.collectAsState()
    var lookMode by remember { mutableStateOf(false) }
    var cursor by remember { mutableStateOf(Offset.Unspecified) }
    var firstTouchSeen by remember { mutableStateOf(false) }
    val movement = remember(sink) { MovementKeys(sink) }

    LaunchedEffect(grabbedNow) {
        lookMode = grabbedNow
        if (!lookMode) movement.releaseAll()
    }
    DisposableEffect(movement) {
        onDispose { movement.releaseAll() }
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
            if (lookMode) {
            HudJoystick(
                sink = sink,
                movement = movement,
                onFocusInput = onFocusInput,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 22.dp, bottom = 18.dp),
            )

            Column(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 20.dp, bottom = 16.dp),
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    HudTapButton(
                        label = "包",
                        modifier = Modifier.size(58.dp),
                        onTap = {
                            onFocusInput()
                            tapKey(sink, HudKeys.E)
                        },
                    )
                    HudHoldButton(
                        label = "蹲",
                        keyCode = HudKeys.LEFT_SHIFT,
                        modifier = Modifier.size(58.dp),
                        sink = sink,
                        onFocusInput = onFocusInput,
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    HudHoldButton(
                        label = "打",
                        mouseButton = GameSurfaceView.BUTTON_LEFT,
                        modifier = Modifier.size(64.dp),
                        sink = sink,
                        onFocusInput = onFocusInput,
                    )
                    HudHoldButton(
                        label = "用",
                        mouseButton = GameSurfaceView.BUTTON_RIGHT,
                        modifier = Modifier.size(64.dp),
                        sink = sink,
                        onFocusInput = onFocusInput,
                    )
                    HudHoldButton(
                        label = "跳",
                        keyCode = HudKeys.SPACE,
                        modifier = Modifier.size(72.dp),
                        sink = sink,
                        onFocusInput = onFocusInput,
                    )
                }
            }

            HudTapButton(
                label = "Esc",
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(12.dp)
                    .size(58.dp),
                onTap = {
                    onFocusInput()
                    tapKey(sink, HudKeys.ESCAPE)
                },
            )
            }

            HudTapButton(
                label = if (lookMode) "光标" else "视角",
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(12.dp)
                    .size(64.dp, 44.dp),
                onTap = {
                    onFocusInput()
                    lookMode = !lookMode
                    if (!lookMode) movement.releaseAll()
                },
            )
        }
    }
}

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
private fun HudJoystick(
    sink: GameInputSink,
    movement: MovementKeys,
    onFocusInput: () -> Unit,
    modifier: Modifier,
) {
    val travelPx = with(LocalDensity.current) { 38.dp.toPx() }
    var knob by remember { mutableStateOf(Offset.Zero) }
    var active by remember { mutableStateOf(false) }

    Box(
        modifier
            .size(132.dp)
            .clip(CircleShape)
            .background(Color(0x4D000000))
            .border(1.5.dp, ControlBorder, CircleShape)
            .pointerInput(sink, movement) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    down.consume()
                    onFocusInput()
                    active = true
                    val center = Offset(size.width / 2f, size.height / 2f)

                    fun follow(position: Offset) {
                        var delta = Offset(position.x - center.x, position.y - center.y)
                        val length = hypot(delta.x, delta.y)
                        if (length > travelPx && length > 0f) {
                            delta = Offset(delta.x / length * travelPx, delta.y / length * travelPx)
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
            Modifier
                .offset { IntOffset(knob.x.roundToInt(), knob.y.roundToInt()) }
                .size(54.dp)
                .clip(CircleShape)
                .background(if (active) ControlPressed else Color(0x77FFFFFF)),
        )
    }
}

@Composable
private fun HudHoldButton(
    label: String,
    sink: GameInputSink,
    onFocusInput: () -> Unit,
    modifier: Modifier,
    keyCode: Int? = null,
    mouseButton: Int? = null,
) {
    var pressed by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(18.dp)
    Box(
        modifier
            .clip(shape)
            .background(if (pressed) ControlPressed else ControlBackground)
            .border(1.dp, ControlBorder, shape)
            .pointerInput(sink, keyCode, mouseButton) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    down.consume()
                    onFocusInput()
                    pressed = true
                    if (keyCode != null) sink.key(keyCode, keyCode, true)
                    else sink.mouseButton(mouseButton ?: GameSurfaceView.BUTTON_LEFT, true)
                    try {
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            change.consume()
                            if (!change.pressed) break
                        }
                    } finally {
                        pressed = false
                        if (keyCode != null) sink.key(keyCode, keyCode, false)
                        else sink.mouseButton(mouseButton ?: GameSurfaceView.BUTTON_LEFT, false)
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            text = label,
            style = TextStyle(
                color = Color.White,
                fontSize = if (label.length > 2) 14.sp else 17.sp,
                fontWeight = FontWeight.Bold,
            ),
        )
    }
}

@Composable
private fun HudTapButton(
    label: String,
    modifier: Modifier,
    onTap: () -> Unit,
) {
    val shape = RoundedCornerShape(16.dp)
    Box(
        modifier
            .clip(shape)
            .background(ControlBackground)
            .border(1.dp, ControlBorder, shape)
            .pointerInput(Unit) {
                detectTapGestures {
                    onTap()
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            text = label,
            style = TextStyle(
                color = Color.White,
                fontSize = if (label.length > 2) 13.sp else 16.sp,
                fontWeight = FontWeight.Bold,
            ),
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
