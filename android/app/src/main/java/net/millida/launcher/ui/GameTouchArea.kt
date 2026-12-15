package net.millida.launcher.ui

import android.os.SystemClock
import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerButtons
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.isBackPressed
import androidx.compose.ui.input.pointer.isForwardPressed
import androidx.compose.ui.input.pointer.isPrimaryPressed
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.isTertiaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import net.millida.launcher.core.hud.Hotbar
import net.millida.launcher.core.hud.HudKeys
import net.millida.launcher.core.input.AndroidKeys
import net.millida.launcher.core.input.CursorMapping
import net.millida.launcher.core.input.KeyCodes
import net.millida.launcher.core.input.TouchAcceleration
import net.millida.launcher.core.input.TapRouting
import net.millida.launcher.core.input.TouchGestures
import net.millida.launcher.TapTargetFile
import net.millida.launcher.runtime.GameInputSink
import net.millida.launcher.runtime.GameSurfaceView
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.round
import kotlin.math.sin

private const val CLICK_MS = 70L
private const val TAP_MS = TouchGestures.TAP_MS
/** FCL's SLIDE tap window (its TouchPad uses 100 ms; 150 ms keeps very quick taps reliable). */
private const val CURSOR_TAP_MS = 150L
private const val TOUCH_SLOP_DP = 9f
private const val SCROLL_STEP_DP = 28f
private const val MENU_FRAME_GAP_MS = 40L
private const val MENU_HOVER_MS = 45L
private const val CURSOR_JUMP_PX = 6f
private const val DROP_PRESS_MS = 450L
private const val DROP_REPEAT_FROM_MS = 1_000L
private const val DROP_REPEAT_MS = 250L
private const val RING_TICKS = 16
private const val RING_RADIUS_DP = 30f
private const val RING_TICK_DP = 4f

/**
 * How touch moves the free cursor, mirroring FCL's MouseMoveMode. This is
 * independent of the camera/cursor mode itself (FCL's CursorEnabled/Disabled):
 *  - [CLICK] (absolute): a touch puts the cursor under the finger and holds the
 *    left button while the finger stays down, like FCL's CLICK mode;
 *  - [SLIDE] (relative): a touch remembers the cursor position and the finger
 *    displacement moves the cursor relative to it, clamped to the screen; a
 *    quick tap sends a left click (FCL's SLIDE mode).
 * The cursor marker stays visible in both modes while the free cursor is active.
 */
internal enum class MouseMoveMode { CLICK, SLIDE }

/**
 * Lets the MBE cursor touchpad (a HUD control drawn above GameTouchArea) move and
 * click the same free cursor that GameTouchArea renders. While GameTouchArea owns
 * a cursor it installs [moveBy] and [click]; the pad calls them from its own drag
 * gesture, so the CursorMark, the game pointer and the touchpad stay in sync.
 */
internal class CursorTouchpadHooks {
    internal var moveBy: ((Float, Float) -> Unit)? = null
    internal var click: (() -> Unit)? = null

    fun move(dx: Float, dy: Float) {
        moveBy?.invoke(dx, dy)
    }

    fun tap() {
        click?.invoke()
    }

    internal fun clear() {
        moveBy = null
        click = null
    }
}

/**
 * Pointer events of the game's own menus in one ordered line. A menu works out
 * what is under the cursor once per frame, so a press that lands in the same
 * frame as a long cursor jump hits whatever was hovered before; such a press
 * waits a couple of frames. Small moves are not delayed, and a release can
 * never overtake its press because a single consumer runs the line.
 */
internal class MenuPointer(private val sink: GameInputSink) {
    private val steps = Channel<suspend () -> Unit>(Channel.UNLIMITED)
    private val pressed = HashSet<Int>()
    private var lastX = Float.NaN
    private var lastY = Float.NaN
    private var jumpedAt = 0L

    suspend fun run() {
        for (step in steps) step()
    }

    fun move(x: Float, y: Float) {
        steps.trySend {
            val jumped = lastX.isNaN() || abs(x - lastX) + abs(y - lastY) > CURSOR_JUMP_PX
            sink.cursorPosition(x, y)
            lastX = x
            lastY = y
            if (jumped) jumpedAt = SystemClock.uptimeMillis()
        }
    }

    fun press(button: Int) {
        steps.trySend {
            // The game finds the hovered button from the last move it saw: the press repeats the
            // position and lets one more frame pass, so the first tap in a fresh menu clicks at once
            // instead of only putting the cursor there.
            if (!lastX.isNaN()) sink.cursorPosition(lastX, lastY)
            val wait = maxOf(MENU_FRAME_GAP_MS - (SystemClock.uptimeMillis() - jumpedAt), MENU_HOVER_MS)
            delay(wait)
            pressed += button
            sink.mouseButton(button, true)
        }
    }

    fun release(button: Int) {
        steps.trySend {
            if (pressed.remove(button)) sink.mouseButton(button, false)
        }
    }

    fun click(button: Int) {
        press(button)
        steps.trySend { delay(CLICK_MS) }
        release(button)
    }

    fun scroll(notches: Double) {
        steps.trySend { sink.scroll(0.0, notches) }
    }

    /** The line dies with the screen, and a button it left down would stay held in the game. */
    fun releaseAll() {
        pressed.forEach { sink.mouseButton(it, false) }
        pressed.clear()
    }
}

private enum class TouchRole { LOOK, HOTBAR, MENU, DEAD }

private class Touch(val id: PointerId, val start: Offset, val startedAt: Long, var role: TouchRole) {
    var moved = false
    var holding = false
    var dragging = false
    var scrolling = false
    var dropping = false
    var slot: Int? = null
    var hotbarTravel = 0f
    var timer: Job? = null

    /** Cursor-mode gesture in progress: CLICK anchors at the touch, SLIDE at the cursor. */
    var relative = false
    var initialCursor = Offset.Unspecified
}

internal data class HoldRing(val centre: Offset, val from: Float, val durationMs: Int, val held: Boolean)

private fun buttonMask(buttons: PointerButtons): Int {
    var mask = 0
    if (buttons.isPrimaryPressed) mask = mask or AndroidKeys.BUTTON_PRIMARY
    if (buttons.isSecondaryPressed) mask = mask or AndroidKeys.BUTTON_SECONDARY
    if (buttons.isTertiaryPressed) mask = mask or AndroidKeys.BUTTON_TERTIARY
    if (buttons.isBackPressed) mask = mask or AndroidKeys.BUTTON_BACK
    if (buttons.isForwardPressed) mask = mask or AndroidKeys.BUTTON_FORWARD
    return mask
}

private val MOUSE_BITS = listOf(
    AndroidKeys.BUTTON_PRIMARY,
    AndroidKeys.BUTTON_SECONDARY,
    AndroidKeys.BUTTON_TERTIARY,
    AndroidKeys.BUTTON_BACK,
    AndroidKeys.BUTTON_FORWARD,
).mapNotNull { bit -> KeyCodes.mouseButton(bit)?.let { bit to it } }

/**
 * The screen behind the buttons. Every finger is followed on its own, so one
 * thumb can look around while the other holds a block or walks. The gesture is
 * read from where the finger started: a finger that began in a game menu never
 * turns into a click in the world once the menu closes under it.
 *
 * Two independent modes decide what a touch does:
 *  - [lookMode] (FCL CursorDisabled): camera look, hotbar, tap/hold clicks;
 *  - [mouseMode] (FCL MouseMoveMode): only applies while [lookMode] is false,
 *    where the free cursor is always visible and moves either absolutely
 *    (CLICK) or relatively (SLIDE) as described on [MouseMoveMode].
 */
@Composable
internal fun GameTouchArea(
    sink: GameInputSink,
    lookMode: Boolean,
    mouseMode: MouseMoveMode,
    sensitivity: Float,
    lookTap: Int,
    holdDelay: Int,
    guiScale: Int,
    forceUnicode: Boolean,
    haptics: Boolean,
    resolution: Float = 1f,
    acceleration: Boolean = false,
    invertY: Boolean = false,
    cursorSensitivity: Float = 1f,
    cursorPad: CursorTouchpadHooks? = null,
    onFirstTouch: () -> Unit,
    onMouseLook: () -> Unit,
    onMouse: () -> Unit,
    onFinger: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val view = LocalView.current
    val density = LocalDensity.current
    val slop = with(density) { TOUCH_SLOP_DP.dp.toPx() }
    val scrollStep = with(density) { SCROLL_STEP_DP.dp.toPx() }
    val look by rememberUpdatedState(lookMode)
    val lookSensitivity by rememberUpdatedState(sensitivity)
    val tapButton by rememberUpdatedState(lookTap)
    val holdMs by rememberUpdatedState(holdDelay.toLong())
    val wantedScale by rememberUpdatedState(guiScale)
    val unicode by rememberUpdatedState(forceUnicode)
    val buzzOn by rememberUpdatedState(haptics)
    val gamePixels by rememberUpdatedState(resolution)
    val accelerated by rememberUpdatedState(acceleration)
    val inverted by rememberUpdatedState(invertY)
    val firstTouch by rememberUpdatedState(onFirstTouch)
    val mouseLook by rememberUpdatedState(onMouseLook)
    val mouseUsed by rememberUpdatedState(onMouse)
    val fingerUsed by rememberUpdatedState(onFinger)
    val menu = remember(sink) { MenuPointer(sink) }
    LaunchedEffect(menu) { menu.run() }
    val rings = remember { mutableStateMapOf<PointerId, HoldRing>() }

    fun buzz(kind: Int) {
        if (buzzOn) view.performHapticFeedback(kind)
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val widthPx = with(density) { maxWidth.toPx() }
        val heightPx = with(density) { maxHeight.toPx() }
        // The free cursor of the game menus. It is owned here rather than by the
        // HUD so relative (SLIDE) moves have a position to move from, and it is
        // shown whenever the free cursor is active, in both mouse modes.
        var cursor by remember { mutableStateOf(Offset.Unspecified) }
        val currentMouseMode by rememberUpdatedState(mouseMode)
        val currentCursorSensitivity by rememberUpdatedState(cursorSensitivity)

        // The HUD's MBE touchpad moves this very cursor state (and therefore the
        // CursorMark below and the game pointer) while cursor mode is active.
        DisposableEffect(cursorPad, menu, lookMode, widthPx, heightPx) {
            if (cursorPad != null && !lookMode) {
                cursorPad.moveBy = { dx, dy ->
                    val base = if (cursor == Offset.Unspecified) {
                        Offset(widthPx / 2f, heightPx / 2f)
                    } else {
                        cursor
                    }
                    val moved = Offset(
                        (base.x + dx).coerceIn(0f, widthPx),
                        (base.y + dy).coerceIn(0f, heightPx),
                    )
                    cursor = moved
                    menu.move(moved.x, moved.y)
                }
                cursorPad.click = { menu.click(GameSurfaceView.BUTTON_LEFT) }
            }
            onDispose {
                cursorPad?.clear()
            }
        }

        // FCL shows the cursor and re-centres the game pointer when cursor mode is
        // enabled. Seeding the centre here makes the marker visible at once instead
        // of waiting for a first mouse or touch move.
        LaunchedEffect(lookMode, widthPx, heightPx) {
            if (!lookMode && widthPx > 0f && heightPx > 0f) {
                val centre = Offset(widthPx / 2f, heightPx / 2f)
                cursor = centre
                menu.move(centre.x, centre.y)
            }
        }

        Box(
            Modifier
                .fillMaxSize()
                .pointerInput(sink, menu) {
                    val touches = HashMap<PointerId, Touch>()
                    var mouseDown = 0
                    // The last position given to the game, kept here rather than read from the event:
                    // a hover move can arrive with previousPosition equal to its own position, and the
                    // inventory highlight then stuck on the slot where the pointer entered.
                    var mouseSentAt = Offset.Unspecified
                    var leftHolders = 0
                    var scrollRest = 0f
                    var selectedSlot = 0

                    fun holdLeft(down: Boolean) {
                        if (down) {
                            if (leftHolders++ == 0) sink.mouseButton(GameSurfaceView.BUTTON_LEFT, true)
                        } else if (leftHolders > 0) {
                            leftHolders--
                            if (leftHolders == 0) sink.mouseButton(GameSurfaceView.BUTTON_LEFT, false)
                        }
                    }

                    fun tapKey(code: Int) {
                        sink.key(code, code, true)
                        sink.key(code, code, false)
                    }

                    // The hotbar is laid out in the game's pixels, which a reduced resolution makes fewer.
                    fun gameWidth(): Int = (size.width * gamePixels).toInt().coerceAtLeast(1)
                    fun gameHeight(): Int = (size.height * gamePixels).toInt().coerceAtLeast(1)
                    fun hotbarScale(): Int = Hotbar.scale(gameWidth(), gameHeight(), wantedScale, unicode)

                    fun stopMenu(touch: Touch) {
                        touch.timer?.cancel()
                        if (touch.dragging) {
                            touch.dragging = false
                            menu.release(GameSurfaceView.BUTTON_LEFT)
                        }
                    }

                    fun menuCursor(position: Offset) {
                        cursor = position
                        menu.move(position.x, position.y)
                    }

                    // The game took or gave back the cursor while this finger was down.
                    fun drop(touch: Touch) {
                        touch.timer?.cancel()
                        rings.remove(touch.id)
                        when (touch.role) {
                            TouchRole.MENU -> stopMenu(touch)
                            TouchRole.LOOK -> if (touch.holding) {
                                touch.holding = false
                                holdLeft(false)
                            }
                            TouchRole.HOTBAR, TouchRole.DEAD -> Unit
                        }
                        touch.role = TouchRole.DEAD
                    }

                    fun beginLook(touch: Touch) {
                        val waitForRing = minOf(TAP_MS, holdMs)
                        touch.timer = scope.launch {
                            delay(waitForRing)
                            if (touch.moved || touch.role != TouchRole.LOOK) return@launch
                            val rest = holdMs - waitForRing
                            rings[touch.id] = HoldRing(touch.start, waitForRing.toFloat() / holdMs, rest.toInt(), held = false)
                            delay(rest)
                            if (touch.moved || touch.role != TouchRole.LOOK) return@launch
                            touch.holding = true
                            holdLeft(true)
                            rings[touch.id] = HoldRing(touch.start, 1f, 0, held = true)
                            buzz(HapticFeedbackConstants.LONG_PRESS)
                        }
                    }

                    fun beginHotbar(touch: Touch, scale: Int) {
                        touch.slot = Hotbar.slotAt(touch.start.x * gamePixels, touch.start.y * gamePixels, gameWidth(), gameHeight(), scale)
                        touch.timer = scope.launch {
                            delay(DROP_PRESS_MS)
                            if (touch.moved || touch.role != TouchRole.HOTBAR || touch.slot != selectedSlot) return@launch
                            touch.dropping = true
                            tapKey(HudKeys.Q)
                            buzz(HapticFeedbackConstants.LONG_PRESS)
                            delay(DROP_REPEAT_FROM_MS - DROP_PRESS_MS)
                            while (isActive) {
                                tapKey(HudKeys.Q)
                                delay(DROP_REPEAT_MS)
                            }
                        }
                    }

                    fun beginMenu(touch: Touch) {
                        val others = touches.values.filter { it !== touch && it.role == TouchRole.MENU }
                        if (others.isNotEmpty()) {
                            // A second finger switches the pair to scrolling, as before.
                            others.forEach {
                                stopMenu(it)
                                it.scrolling = true
                            }
                            touch.scrolling = true
                            scrollRest = 0f
                            return
                        }
                        // A finger on the pad with no seeded cursor (e.g. the very first
                        // frame after a mode switch) starts from the screen centre.
                        if (cursor == Offset.Unspecified) {
                            menuCursor(Offset(size.width / 2f, size.height / 2f))
                        }
                        if (currentMouseMode == MouseMoveMode.CLICK) {
                            // Absolute (FCL CLICK): the cursor jumps under the finger and
                            // the left button stays down while the finger is down.
                            menuCursor(touch.start)
                            menu.press(GameSurfaceView.BUTTON_LEFT)
                            touch.dragging = true
                        } else {
                            // Relative (FCL SLIDE): remember where the cursor is and move
                            // it by the finger's displacement from the touch-down point.
                            touch.relative = true
                            touch.initialCursor = cursor
                        }
                    }

                    fun begin(change: PointerInputChange) {
                        firstTouch()
                        fingerUsed()
                        val position = change.position
                        val scale = hotbarScale()
                        val role = when {
                            !look -> TouchRole.MENU
                            Hotbar.contains(position.x * gamePixels, position.y * gamePixels, gameWidth(), gameHeight(), scale) -> TouchRole.HOTBAR
                            else -> TouchRole.LOOK
                        }
                        val touch = Touch(change.id, position, change.uptimeMillis, role)
                        touches[change.id] = touch
                        when (role) {
                            TouchRole.LOOK -> beginLook(touch)
                            TouchRole.HOTBAR -> beginHotbar(touch, scale)
                            TouchRole.MENU -> beginMenu(touch)
                            TouchRole.DEAD -> Unit
                        }
                    }

                    fun move(touch: Touch, change: PointerInputChange) {
                        val delta = change.position - change.previousPosition
                        val beyond = !touch.moved && (change.position - touch.start).getDistance() > slop
                        when (touch.role) {
                            TouchRole.LOOK -> {
                                if (delta != Offset.Zero) {
                                    val gain = if (accelerated) {
                                        TouchAcceleration.gain(delta.x, delta.y, change.uptimeMillis - change.previousUptimeMillis)
                                    } else {
                                        1f
                                    }
                                    sink.cursorDelta(delta.x * lookSensitivity * gain, TouchGestures.lookY(delta.y, inverted) * lookSensitivity * gain)
                                }

                                if (beyond) {
                                    touch.moved = true
                                    if (!touch.holding) {
                                        touch.timer?.cancel()
                                        rings.remove(touch.id)
                                    }
                                }
                                if (touch.holding) rings[touch.id]?.let { rings[touch.id] = it.copy(centre = change.position) }
                            }
                            TouchRole.HOTBAR -> {
                                if (beyond) {
                                    touch.moved = true
                                    touch.timer?.cancel()
                                }
                                touch.hotbarTravel += delta.x
                                val step = Hotbar.slotPixels(hotbarScale()) / gamePixels

                                val (passed, rest) = TouchGestures.slotSteps(touch.hotbarTravel, step)
                                touch.hotbarTravel = rest
                                repeat(abs(passed)) {
                                    sink.scroll(0.0, if (passed > 0) -1.0 else 1.0)
                                    selectedSlot = (selectedSlot + (if (passed > 0) 1 else Hotbar.SLOTS - 1)) % Hotbar.SLOTS
                                }
                                if (passed != 0) buzz(HapticFeedbackConstants.CLOCK_TICK)
                            }
                            TouchRole.MENU -> {
                                if (touch.scrolling) {
                                    val fingers = touches.values.count { it.role == TouchRole.MENU && it.scrolling }.coerceAtLeast(1)
                                    scrollRest += delta.y / fingers
                                    while (scrollRest >= scrollStep) {
                                        menu.scroll(1.0)
                                        scrollRest -= scrollStep
                                    }
                                    while (scrollRest <= -scrollStep) {
                                        menu.scroll(-1.0)
                                        scrollRest += scrollStep
                                    }
                                    return
                                }
                                if (touch.relative) {
                                    // Relative (SLIDE): cursor = anchor + finger displacement,
                                    // clamped to the screen. Anchoring at touch-down keeps slow
                                    // drags lossless (no per-frame rounding).
                                    val anchor = touch.initialCursor
                                    val sensitivityNow = currentCursorSensitivity
                                    val moved = Offset(
                                        (anchor.x + (change.position.x - touch.start.x) * sensitivityNow)
                                            .coerceIn(0f, size.width.toFloat()),
                                        (anchor.y + (change.position.y - touch.start.y) * sensitivityNow)
                                            .coerceIn(0f, size.height.toFloat()),
                                    )
                                    menuCursor(moved)
                                } else {
                                    // Absolute (CLICK): the cursor stays under the finger.
                                    menuCursor(change.position)
                                }
                                if (beyond) touch.moved = true
                            }
                            TouchRole.DEAD -> Unit
                        }
                    }

                    fun end(touch: Touch, change: PointerInputChange) {
                        touch.timer?.cancel()
                        rings.remove(touch.id)
                        val position = change.position
                        when (touch.role) {
                            TouchRole.LOOK -> when {
                                touch.holding -> {
                                    touch.holding = false
                                    holdLeft(false)
                                }
                                TouchGestures.isTap(
                                    change.uptimeMillis - touch.startedAt,
                                    (position - touch.start).getDistance(),
                                    slop,
                                    holdMs,
                                ) && !touch.moved -> {
                                    val button = TapRouting.button(tapButton, TapTargetFile.current())
                                    buzz(HapticFeedbackConstants.KEYBOARD_TAP)
                                    if (button != GameSurfaceView.BUTTON_LEFT || leftHolders == 0) {
                                        scope.launch {
                                            sink.mouseButton(button, true)
                                            delay(CLICK_MS)
                                            sink.mouseButton(button, false)
                                        }
                                    }
                                }
                            }
                            TouchRole.HOTBAR -> if (!touch.moved && !touch.dropping) {
                                touch.slot?.let { slot ->
                                    tapKey(HudKeys.slot(slot))
                                    selectedSlot = slot
                                    buzz(HapticFeedbackConstants.KEYBOARD_TAP)
                                }
                            }
                            TouchRole.MENU -> {
                                when {
                                    touch.scrolling -> Unit
                                    touch.relative -> {
                                        // SLIDE: a quick tap is a left click; the cursor stays
                                        // where the drag left it.
                                        if (!touch.moved && TouchGestures.isTap(
                                                change.uptimeMillis - touch.startedAt,
                                                (position - touch.start).getDistance(),
                                                slop,
                                                CURSOR_TAP_MS,
                                            )
                                        ) {
                                            menu.click(GameSurfaceView.BUTTON_LEFT)
                                            buzz(HapticFeedbackConstants.KEYBOARD_TAP)
                                        }
                                    }
                                    else -> {
                                        // CLICK: let the left button up at the final position.
                                        menuCursor(position)
                                        if (touch.dragging) {
                                            touch.dragging = false
                                            menu.release(GameSurfaceView.BUTTON_LEFT)
                                        }
                                    }
                                }
                            }
                            TouchRole.DEAD -> Unit
                        }
                    }

                    awaitPointerEventScope {
                        try {
                            while (true) {
                                val event = awaitPointerEvent()
                                val mouse = event.changes.firstOrNull { it.type == PointerType.Mouse }
                                if (mouse != null) {
                                    mouseUsed()
                                    if (event.type == PointerEventType.Scroll) {
                                        val vertical = mouse.scrollDelta.y
                                        val horizontal = mouse.scrollDelta.x
                                        // Compose reports down and right as positive; GLFW wants up and left.
                                        if (vertical != 0f || horizontal != 0f) sink.scroll((-horizontal).toDouble(), (-vertical).toDouble())
                                    } else if (look) {
                                        if (event.type == PointerEventType.Press) mouseLook()
                                    } else {
                                        val position = mouse.position
                                        val now = buttonMask(event.buttons)
                                        // The game moves its own cursor (it centres it on leaving the camera), so a
                                        // click that did not repeat the pointer position would land where the game
                                        // last put it rather than under the system arrow. Routing the move through
                                        // the ordered pointer line also keeps a following touch press in sync.
                                        val clicked = now != mouseDown
                                        if (clicked || position != mouseSentAt || event.type == PointerEventType.Enter) {
                                            mouseSentAt = position
                                            val (x, y) = CursorMapping.toWindow(
                                                position.x, position.y, size.width, size.height, size.width, size.height,
                                            )
                                            menuCursor(Offset(x, y))
                                        }
                                        MOUSE_BITS.forEach { (bit, button) ->
                                            if ((now and bit) != (mouseDown and bit)) sink.mouseButton(button, (now and bit) != 0)
                                        }
                                        mouseDown = now
                                    }
                                    event.changes.forEach { it.consume() }
                                    continue
                                }

                                touches.values.forEach { touch ->
                                    val stale = when (touch.role) {
                                        TouchRole.MENU -> look
                                        TouchRole.LOOK, TouchRole.HOTBAR -> !look
                                        TouchRole.DEAD -> false
                                    }
                                    if (stale) drop(touch)
                                }

                                for (change in event.changes) {
                                    val touch = touches[change.id]
                                    if (touch == null) {
                                        if (change.pressed && !change.previousPressed) {
                                            begin(change)
                                            change.consume()
                                        }
                                        continue
                                    }
                                    if (change.pressed) {
                                        move(touch, change)
                                    } else {
                                        end(touch, change)
                                        touches.remove(change.id)
                                    }
                                    change.consume()
                                }
                            }
                        } finally {
                            touches.values.forEach { it.timer?.cancel() }
                            touches.clear()
                            if (leftHolders > 0) sink.mouseButton(GameSurfaceView.BUTTON_LEFT, false)
                            leftHolders = 0
                            menu.releaseAll()
                            rings.clear()
                            MOUSE_BITS.forEach { (bit, button) ->
                                if ((mouseDown and bit) != 0) sink.mouseButton(button, false)
                            }
                        }
                    }
                },
        ) {
            rings.forEach { (id, ring) ->
                key(id) { HoldRingMark(ring) }
            }
            // The cursor is visible whenever the free cursor is active (both CLICK
            // and SLIDE modes) and hidden while the game holds the pointer (lookMode).
            if (!lookMode && cursor != Offset.Unspecified) {
                CursorMark(cursor)
            }
        }
    }
}

/**
 * The visible pointer of the menus; drawn for both absolute and relative mouse
 * modes. A white Windows-style arrow with a black outline reads clearly over
 * inventory slots and textured world backgrounds, and leaves the slot it points
 * at visible (the old circle/crosshair covered the item under it).
 */
@Composable
private fun CursorMark(position: Offset) {
    Canvas(Modifier.fillMaxSize()) {
        val unit = 1.dp.toPx()
        fun arrow(ox: Float, oy: Float): Path {
            val width = 14f * unit
            val height = 22f * unit
            return Path().apply {
                moveTo(ox, oy)
                lineTo(ox, oy + height)
                lineTo(ox + width * 0.30f, oy + height * 0.76f)
                lineTo(ox + width * 0.50f, oy + height * 0.98f)
                lineTo(ox + width * 0.70f, oy + height * 0.93f)
                lineTo(ox + width * 0.52f, oy + height * 0.70f)
                lineTo(ox + width * 0.98f, oy + height * 0.70f)
                close()
            }
        }
        // Windows shows a soft drop shadow under the white pointer. Draw it first,
        // offset down-right, then the white body and its dark outline.
        drawPath(arrow(position.x + 0.8f * unit, position.y + 1.2f * unit), Color(0x66000000))
        val pointer = arrow(position.x, position.y)
        drawPath(pointer, Color.White)
        drawPath(
            pointer,
            Color(0xFF1A1A1A),
            style = Stroke(width = 1.5f * unit, join = StrokeJoin.Round),
        )
    }
}

/** Squares around the finger fill up while holding turns into breaking, so the wait is never a guess. */
@Composable
private fun HoldRingMark(ring: HoldRing) {
    val progress = remember { Animatable(ring.from) }
    LaunchedEffect(ring.held) {
        if (ring.held) {
            progress.snapTo(1f)
        } else {
            progress.animateTo(1f, tween(ring.durationMs, easing = LinearEasing))
        }
    }
    val radius = with(LocalDensity.current) { RING_RADIUS_DP.dp.toPx() }
    val tick = with(LocalDensity.current) { RING_TICK_DP.dp.toPx() }
    val lit = Color(0xFFFFFFFF)
    val dim = Color(0x59FFFFFF)
    Canvas(Modifier.fillMaxSize()) {
        val filled = (progress.value * RING_TICKS).toInt()
        for (index in 0 until RING_TICKS) {
            val angle = -PI / 2 + 2 * PI * index / RING_TICKS
            val x = ring.centre.x + (cos(angle) * radius).toFloat()
            val y = ring.centre.y + (sin(angle) * radius).toFloat()
            drawRect(
                color = if (index < filled) lit else dim,
                topLeft = Offset(round(x - tick / 2f), round(y - tick / 2f)),
                size = Size(tick, tick),
            )
        }
    }
}
