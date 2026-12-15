package top.haicube.hcl.game

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.flow.StateFlow
import net.millida.launcher.core.hud.HudKeys
import net.millida.launcher.runtime.GameInputSink
import net.millida.launcher.runtime.GameSurfaceView
import net.millida.launcher.ui.GameTouchArea

/**
 * HCL's in-game touch layer, laid out from Fold Craft Launcher's MBE controller
 * (the "仿基岩版" touch preset, id a90a5e03 in FCL-Controllers, version 1.9.6).
 *
 * Movement is MBE's "方向键" cross D-pad, not a joystick: the 500‰ widget at
 * 68/750 holds five 30% keys (interval 50) bound to W/A/S/D. The action cluster
 * keeps MBE's "新触控" positions and the inventory strip keeps MBE's
 * "物品栏按键" strip. MBE's auxiliary panels, chat/command UI and its own
 * launcher menus are intentionally not copied: HCL has no equivalent screens.
 *
 * HCL adds three things of its own: the top-right relative/absolute mouse switch
 * (which shows the current mode and sits in MBE's top-right slot), the "布局"
 * button beside Esc that opens the drag-to-arrange layout editor, and the
 * layout persistence in [TouchLayoutStore].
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

    val context = LocalContext.current
    val store = remember(context) { TouchLayoutStore(context) }
    var custom by remember { mutableStateOf(store.load()) }
    var editMode by remember { mutableStateOf(false) }

    fun releaseSprint() {
        if (sprint.value) {
            sprint.value = false
            sink.key(HudKeys.LEFT_CONTROL, HudKeys.LEFT_CONTROL, false)
        }
    }

    fun releaseGameplay() {
        movement.releaseAll()
        releaseSprint()
    }

    fun setEditing(on: Boolean) {
        if (on) releaseGameplay()
        editMode = on
    }

    fun resetLayout() {
        custom = emptyMap()
        store.reset()
    }

    // Hardware/gesture Back leaves the editor instead of sending Esc to the game.
    BackHandler(enabled = editMode) {
        setEditing(false)
    }

    LaunchedEffect(grabbedNow) {
        lookMode = grabbedNow
        if (!lookMode) releaseGameplay()
    }
    DisposableEffect(sink) {
        onDispose {
            movement.releaseAll()
            releaseSprint()
        }
    }

    Box(Modifier.fillMaxSize()) {
        if (!editMode) {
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
        } else {
            // The editor never composes GameTouchArea and this backdrop swallows any
            // touch that does not land on a draggable control, so edit gestures can
            // never reach the game.
            EditBackdrop()
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing),
        ) {
            BoxWithConstraints(Modifier.fillMaxSize()) {
                // MBE sizes, in per-mille of the safe height (FCL percentageHeight
                // with reference SCREEN_HEIGHT).
                val topSize = maxHeight * 0.083f
                val mouseWidth = topSize * 2.5f
                val layoutWidth = topSize * 1.5f
                val actionSize = maxHeight * 0.145f
                val dpadSize = maxHeight * 0.5f
                val itemSize = maxHeight * 0.073f

                val onDragBy: (TouchItem, Float, Float) -> Unit = { item, dx, dy ->
                    custom = custom.moved(item, dx, dy)
                }
                val onDragEnd: () -> Unit = { store.save(custom) }

                fun pointOf(item: TouchItem): TouchPoint = custom.positionOf(item)

                // ---- top bar: always visible, in both mouse modes ------------

                TouchSlot(
                    item = TouchItem.ESC,
                    position = pointOf(TouchItem.ESC),
                    width = topSize,
                    height = topSize,
                    boundsWidth = maxWidth,
                    boundsHeight = maxHeight,
                    editMode = editMode,
                    onDragBy = onDragBy,
                    onDragEnd = onDragEnd,
                ) {
                    MbeTapButton(
                        text = "Esc",
                        description = "暂停游戏（Esc）",
                        modifier = Modifier.fillMaxSize(),
                        interactive = !editMode,
                        style = MbeTopStyle,
                        fontSize = 11.sp,
                        onTap = {
                            onFocusInput()
                            tapKey(sink, HudKeys.ESCAPE)
                        },
                    )
                }
                TouchSlot(
                    item = TouchItem.LAYOUT,
                    position = pointOf(TouchItem.LAYOUT),
                    width = layoutWidth,
                    height = topSize,
                    boundsWidth = maxWidth,
                    boundsHeight = maxHeight,
                    editMode = editMode,
                    onDragBy = onDragBy,
                    onDragEnd = onDragEnd,
                ) {
                    MbeTapButton(
                        text = "布局",
                        description = "编辑按键布局",
                        modifier = Modifier.fillMaxSize(),
                        interactive = !editMode,
                        style = MbeTopStyle,
                        fontSize = 11.sp,
                        onTap = {
                            onFocusInput()
                            setEditing(true)
                        },
                    )
                }
                TouchSlot(
                    item = TouchItem.MOUSE,
                    position = pointOf(TouchItem.MOUSE),
                    width = mouseWidth,
                    height = topSize,
                    boundsWidth = maxWidth,
                    boundsHeight = maxHeight,
                    editMode = editMode,
                    onDragBy = onDragBy,
                    onDragEnd = onDragEnd,
                ) {
                    MbeTapButton(
                        // The label is the mode in effect now; the description says what
                        // the tap will do. Relative = camera look (grabbed), absolute =
                        // free cursor (menus), matching GameTouchArea's lookMode.
                        text = if (lookMode) "相对鼠标" else "绝对鼠标",
                        description = if (lookMode) {
                            "当前是相对鼠标（视角模式），点击切换到绝对鼠标（光标模式）"
                        } else {
                            "当前是绝对鼠标（光标模式），点击切换到相对鼠标（视角模式）"
                        },
                        modifier = Modifier.fillMaxSize(),
                        interactive = !editMode,
                        style = MbeTopStyle,
                        fontSize = 11.sp,
                        onTap = {
                            onFocusInput()
                            releaseGameplay()
                            lookMode = !lookMode
                        },
                    )
                }

                // ---- MBE gameplay layer: shown while looking around (or editing) ----
                if (lookMode || editMode) {
                    // MBE "方向键": cross D-pad that replaced the joystick.
                    TouchSlot(
                        item = TouchItem.DPAD,
                        position = pointOf(TouchItem.DPAD),
                        width = dpadSize,
                        height = dpadSize,
                        boundsWidth = maxWidth,
                        boundsHeight = maxHeight,
                        editMode = editMode,
                        onDragBy = onDragBy,
                        onDragEnd = onDragEnd,
                    ) {
                        MbeDpad(
                            movement = movement,
                            onFocusInput = onFocusInput,
                            modifier = Modifier.fillMaxSize(),
                            interactive = !editMode,
                        )
                    }

                    // MBE "新触控": jump, sprint, sneak, attack, use.
                    TouchSlot(
                        item = TouchItem.JUMP,
                        position = pointOf(TouchItem.JUMP),
                        width = actionSize,
                        height = actionSize,
                        boundsWidth = maxWidth,
                        boundsHeight = maxHeight,
                        editMode = editMode,
                        onDragBy = onDragBy,
                        onDragEnd = onDragEnd,
                    ) {
                        MbeHoldButton(
                            text = "⬆",
                            description = "跳跃",
                            modifier = Modifier.fillMaxSize(),
                            interactive = !editMode,
                            sink = sink,
                            onFocusInput = onFocusInput,
                            keyCode = HudKeys.SPACE,
                        )
                    }
                    TouchSlot(
                        item = TouchItem.SPRINT,
                        position = pointOf(TouchItem.SPRINT),
                        width = actionSize,
                        height = actionSize,
                        boundsWidth = maxWidth,
                        boundsHeight = maxHeight,
                        editMode = editMode,
                        onDragBy = onDragBy,
                        onDragEnd = onDragEnd,
                    ) {
                        MbeToggleButton(
                            text = "≫",
                            description = "疾跑",
                            modifier = Modifier.fillMaxSize(),
                            interactive = !editMode,
                            active = sprintOn,
                            onToggle = {
                                onFocusInput()
                                val next = !sprint.value
                                sink.key(HudKeys.LEFT_CONTROL, HudKeys.LEFT_CONTROL, next)
                                sprint.value = next
                            },
                        )
                    }
                    TouchSlot(
                        item = TouchItem.SNEAK,
                        position = pointOf(TouchItem.SNEAK),
                        width = actionSize,
                        height = actionSize,
                        boundsWidth = maxWidth,
                        boundsHeight = maxHeight,
                        editMode = editMode,
                        onDragBy = onDragBy,
                        onDragEnd = onDragEnd,
                    ) {
                        MbeHoldButton(
                            text = "⬇",
                            description = "潜行",
                            modifier = Modifier.fillMaxSize(),
                            interactive = !editMode,
                            sink = sink,
                            onFocusInput = onFocusInput,
                            keyCode = HudKeys.LEFT_SHIFT,
                        )
                    }
                    TouchSlot(
                        item = TouchItem.ATTACK,
                        position = pointOf(TouchItem.ATTACK),
                        width = actionSize,
                        height = actionSize,
                        boundsWidth = maxWidth,
                        boundsHeight = maxHeight,
                        editMode = editMode,
                        onDragBy = onDragBy,
                        onDragEnd = onDragEnd,
                    ) {
                        MbeHoldButton(
                            text = "⚔︎",
                            description = "攻击",
                            modifier = Modifier.fillMaxSize(),
                            interactive = !editMode,
                            sink = sink,
                            onFocusInput = onFocusInput,
                            mouseButton = GameSurfaceView.BUTTON_LEFT,
                        )
                    }
                    TouchSlot(
                        item = TouchItem.USE,
                        position = pointOf(TouchItem.USE),
                        width = actionSize,
                        height = actionSize,
                        boundsWidth = maxWidth,
                        boundsHeight = maxHeight,
                        editMode = editMode,
                        onDragBy = onDragBy,
                        onDragEnd = onDragEnd,
                    ) {
                        MbeHoldButton(
                            text = "✛",
                            description = "使用",
                            modifier = Modifier.fillMaxSize(),
                            interactive = !editMode,
                            sink = sink,
                            onFocusInput = onFocusInput,
                            mouseButton = GameSurfaceView.BUTTON_RIGHT,
                        )
                    }

                    // MBE's inventory strip above the hotbar: inventory, swap hands, drop.
                    TouchSlot(
                        item = TouchItem.INV_E,
                        position = pointOf(TouchItem.INV_E),
                        width = itemSize,
                        height = itemSize,
                        boundsWidth = maxWidth,
                        boundsHeight = maxHeight,
                        editMode = editMode,
                        onDragBy = onDragBy,
                        onDragEnd = onDragEnd,
                    ) {
                        MbeTapButton(
                            text = "…",
                            description = "打开背包",
                            modifier = Modifier.fillMaxSize(),
                            interactive = !editMode,
                            style = MbeItemStyle,
                            fontSize = 14.sp,
                            onTap = {
                                onFocusInput()
                                tapKey(sink, HudKeys.E)
                            },
                        )
                    }
                    TouchSlot(
                        item = TouchItem.INV_F,
                        position = pointOf(TouchItem.INV_F),
                        width = itemSize,
                        height = itemSize,
                        boundsWidth = maxWidth,
                        boundsHeight = maxHeight,
                        editMode = editMode,
                        onDragBy = onDragBy,
                        onDragEnd = onDragEnd,
                    ) {
                        MbeTapButton(
                            text = "⇆",
                            description = "切换副手",
                            modifier = Modifier.fillMaxSize(),
                            interactive = !editMode,
                            style = MbeItemStyle,
                            fontSize = 14.sp,
                            onTap = {
                                onFocusInput()
                                tapKey(sink, HudKeys.F)
                            },
                        )
                    }
                    TouchSlot(
                        item = TouchItem.INV_Q,
                        position = pointOf(TouchItem.INV_Q),
                        width = itemSize,
                        height = itemSize,
                        boundsWidth = maxWidth,
                        boundsHeight = maxHeight,
                        editMode = editMode,
                        onDragBy = onDragBy,
                        onDragEnd = onDragEnd,
                    ) {
                        MbeTapButton(
                            text = "♻",
                            description = "丢弃物品",
                            modifier = Modifier.fillMaxSize(),
                            interactive = !editMode,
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

        if (editMode) {
            EditPanel(
                onReset = { resetLayout() },
                onDone = { setEditing(false) },
            )
        }
    }
}

/**
 * Places one control at `(safeArea - size) * normalized` and, in edit mode,
 * turns the whole control into a drag handle (the control itself stops taking
 * input while editing). A white outline marks what can be dragged.
 */
@Composable
private fun TouchSlot(
    item: TouchItem,
    position: TouchPoint,
    width: Dp,
    height: Dp,
    boundsWidth: Dp,
    boundsHeight: Dp,
    editMode: Boolean,
    onDragBy: (TouchItem, Float, Float) -> Unit,
    onDragEnd: () -> Unit,
    content: @Composable () -> Unit,
) {
    val density = LocalDensity.current
    val offsetX = (boundsWidth - width) * position.x
    val offsetY = (boundsHeight - height) * position.y
    val spanX = with(density) { (boundsWidth - width).toPx() }.coerceAtLeast(1f)
    val spanY = with(density) { (boundsHeight - height).toPx() }.coerceAtLeast(1f)
    val currentDragBy by rememberUpdatedState(onDragBy)
    val currentDragEnd by rememberUpdatedState(onDragEnd)
    // Read through state so a rotation/inset change between drags (which only
    // recomposes, it does not restart this pointerInput node) normalizes by the
    // span the control is actually in now.
    val liveSpanX by rememberUpdatedState(spanX)
    val liveSpanY by rememberUpdatedState(spanY)

    val editorModifier = if (editMode) {
        Modifier
            .border(1.dp, Color(0xD9FFFFFF), RoundedCornerShape(6.dp))
            .pointerInput(item) {
                detectDragGestures(
                    onDragEnd = { currentDragEnd() },
                    onDragCancel = { currentDragEnd() },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        currentDragBy(item, dragAmount.x / liveSpanX, dragAmount.y / liveSpanY)
                    },
                )
            }
    } else {
        Modifier
    }

    Box(
        modifier = Modifier
            .offset(x = offsetX, y = offsetY)
            .size(width, height)
            .then(editorModifier),
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}

/** Dimmed, input-swallowing layer shown under the controls while editing their layout. */
@Composable
private fun EditBackdrop() {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0x59000000))
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        event.changes.forEach { it.consume() }
                    }
                }
            },
    )
}

/** Fixed Save/Reset bar of the layout editor; it is never part of the saved layout. */
@Composable
private fun EditPanel(
    onReset: () -> Unit,
    onDone: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing),
        contentAlignment = Alignment.TopCenter,
    ) {
        Row(
            modifier = Modifier
                .padding(top = 2.dp)
                .clip(RoundedCornerShape(9.dp))
                .background(Color(0xE61C1C1F))
                .border(1.dp, Color(0x66FFFFFF), RoundedCornerShape(9.dp))
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BasicText(
                text = "拖动按钮调整位置",
                style = TextStyle(
                    color = Color.White,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                ),
            )
            Spacer(Modifier.width(10.dp))
            MbeTapButton(
                text = "复位",
                description = "恢复 MBE 默认按键布局",
                modifier = Modifier.size(width = 56.dp, height = 30.dp),
                style = MbePanelStyle,
                fontSize = 12.sp,
                onTap = onReset,
            )
            Spacer(Modifier.width(6.dp))
            MbeTapButton(
                text = "完成",
                description = "保存布局并退出编辑",
                modifier = Modifier.size(width = 56.dp, height = 30.dp),
                style = MbePanelStyle,
                fontSize = 12.sp,
                onTap = onDone,
            )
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

private val MbePanelStyle = MbeButtonStyle(
    shape = RoundedCornerShape(5.dp),
    idleFill = Color(0xCC44444A),
    pressedFill = Color(0xCC8F8D8D),
    idleBorder = Color(0x66FFFFFF),
    pressedBorder = Color(0x99FFFFFF),
    idleContent = Color.White,
    pressedContent = Color.White,
)

// MBE direction style "基岩版方向键—" (BUTTON type, interval 50): the 30% keys
// are separated by 5% gaps, so the left/top column is 0..30%, the centre key
// 35..65% and the right/bottom key 70..100% of the D-pad box.
private const val MbeDpadKeyFraction = 0.30f
private const val MbeDpadNearFraction = 0.35f
private const val MbeDpadFarFraction = 0.70f
private const val MbeDpadHitFarFraction = 0.65f

private val MbeDpadFill = Color(0x7839393C)
private val MbeDpadBorder = Color(0x78000000)
private val MbeDpadContent = Color(0xA5000000)
private val MbeDpadPressedFill = Color(0x8F8D8D8D)
private val MbeDpadPressedBorder = Color(0x7C000000)
private val MbeDpadPressedContent = Color(0x9CFFFFFF)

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
    interactive: Boolean = true,
    style: MbeButtonStyle = MbeActionStyle,
    fontSize: TextUnit = 25.sp,
    keyCode: Int? = null,
    mouseButton: Int? = null,
) {
    var pressed by remember { mutableStateOf(false) }
    val gesture = if (interactive) {
        Modifier.pointerInput(sink, keyCode, mouseButton) {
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
        }
    } else {
        Modifier
    }
    MbeButtonChrome(
        modifier = modifier
            .semantics { contentDescription = description }
            .then(gesture),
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
    interactive: Boolean = true,
    style: MbeButtonStyle = MbeActionStyle,
    fontSize: TextUnit = 20.sp,
) {
    val tap by rememberUpdatedState(onTap)
    val gesture = if (interactive) {
        Modifier.pointerInput(Unit) {
            detectTapGestures { tap() }
        }
    } else {
        Modifier
    }
    MbeButtonChrome(
        modifier = modifier
            .semantics { contentDescription = description }
            .then(gesture),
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
    interactive: Boolean = true,
    style: MbeButtonStyle = MbeActionStyle,
    fontSize: TextUnit = 25.sp,
) {
    val toggle by rememberUpdatedState(onToggle)
    val gesture = if (interactive) {
        Modifier.pointerInput(Unit) {
            detectTapGestures { toggle() }
        }
    } else {
        Modifier
    }
    MbeButtonChrome(
        modifier = modifier
            .semantics { contentDescription = description }
            .then(gesture),
        style = style,
        pressed = active,
    ) {
        MbeGlyph(text, style, active, fontSize)
    }
}

/**
 * MBE's "方向键" cross D-pad: up, left, right and down keys laid out in the
 * 3x3 grid of the MbeDpadKeyFraction/MbeDpadNearFraction/MbeDpadFarFraction
 * MBE geometry, with the decorative centre diamond. Any finger on the pad maps
 * to the W/A/S/D keys of the cell it is in, so corners (and two arrows held by
 * two fingers) move diagonally. One gesture block owns the whole pad: it sends
 * only key transitions through [MovementKeys] and releases every key when the
 * gesture ends, is cancelled, the pad loses interactivity (edit mode), the
 * cursor mode hides it, or the composable is disposed.
 */
@Composable
private fun MbeDpad(
    movement: MovementKeys,
    onFocusInput: () -> Unit,
    modifier: Modifier,
    interactive: Boolean,
) {
    var held by remember { mutableStateOf(emptySet<Int>()) }

    val gesture = if (interactive) {
        Modifier.pointerInput(movement) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                down.consume()
                onFocusInput()
                val span = size
                val width = span.width.toFloat()
                val height = span.height.toFloat()
                val pointers = HashMap<PointerId, Set<Int>>()

                fun publish() {
                    val codes = HashSet<Int>()
                    for (keys in pointers.values) codes += keys
                    held = codes
                    movement.hold(codes)
                }

                pointers[down.id] = dpadDirectionsAt(down.position, width, height)
                publish()
                try {
                    while (pointers.isNotEmpty()) {
                        val event = awaitPointerEvent()
                        for (change in event.changes) {
                            change.consume()
                            if (change.pressed) {
                                pointers[change.id] =
                                    dpadDirectionsAt(change.position, width, height)
                            } else {
                                pointers.remove(change.id)
                            }
                        }
                        publish()
                    }
                } finally {
                    pointers.clear()
                    held = emptySet()
                    movement.releaseAll()
                }
            }
        }
    } else {
        Modifier
    }

    BoxWithConstraints(
        modifier = modifier
            .semantics {
                contentDescription = "方向键：上 W、下 S、左 A、右 D，按在斜角可斜向移动"
            }
            .then(gesture),
    ) {
        val keySize = maxWidth * MbeDpadKeyFraction
        val near = maxWidth * MbeDpadNearFraction
        val far = maxWidth * MbeDpadFarFraction

        // Pure visuals: the gesture block above owns all input for the pad.
        DpadKey(
            glyph = "▲",
            modifier = Modifier
                .offset(x = near, y = 0.dp)
                .size(keySize),
            pressed = HudKeys.W in held,
        )
        DpadKey(
            glyph = "◀",
            modifier = Modifier
                .offset(x = 0.dp, y = near)
                .size(keySize),
            pressed = HudKeys.A in held,
        )
        DpadKey(
            glyph = "◆",
            modifier = Modifier
                .offset(x = near, y = near)
                .size(keySize),
            pressed = false,
        )
        DpadKey(
            glyph = "▶",
            modifier = Modifier
                .offset(x = far, y = near)
                .size(keySize),
            pressed = HudKeys.D in held,
        )
        DpadKey(
            glyph = "▼",
            modifier = Modifier
                .offset(x = near, y = far)
                .size(keySize),
            pressed = HudKeys.S in held,
        )
    }
}

/** Which axis-aligned W/A/S/D keys a touch at [position] inside the D-pad holds. */
private fun dpadDirectionsAt(position: Offset, width: Float, height: Float): Set<Int> {
    if (width <= 0f || height <= 0f) return emptySet()
    val x = position.x / width
    val y = position.y / height
    val keys = HashSet<Int>(2)
    if (y < MbeDpadNearFraction) {
        keys += HudKeys.W
    } else if (y > MbeDpadHitFarFraction) {
        keys += HudKeys.S
    }
    if (x < MbeDpadNearFraction) {
        keys += HudKeys.A
    } else if (x > MbeDpadHitFarFraction) {
        keys += HudKeys.D
    }
    return keys
}

@Composable
private fun DpadKey(
    glyph: String,
    modifier: Modifier,
    pressed: Boolean,
) {
    val shape = RoundedCornerShape(6.dp)
    Box(
        modifier = modifier
            .clip(shape)
            .background(if (pressed) MbeDpadPressedFill else MbeDpadFill)
            .border(
                2.7.dp,
                if (pressed) MbeDpadPressedBorder else MbeDpadBorder,
                shape,
            ),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            text = glyph,
            style = TextStyle(
                color = if (pressed) MbeDpadPressedContent else MbeDpadContent,
                fontSize = if (pressed) 20.sp else 25.sp,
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
 * Holds the movement keys W/A/S/D through the same input queue as the rest of
 * the controls. [hold] takes the complete set the D-pad currently wants held
 * and sends only the press/release transitions, so diagonals are simply two
 * keys in the set and a finger moving between cells never leaves a key stuck.
 */
internal class MovementKeys(private val sink: GameInputSink) {
    private val down = HashSet<Int>()

    fun hold(codes: Set<Int>) {
        for (code in down.toList()) {
            if (code !in codes) {
                down -= code
                sink.key(code, code, false)
            }
        }
        for (code in codes) {
            if (down.add(code)) {
                sink.key(code, code, true)
            }
        }
    }

    fun releaseAll() {
        if (down.isEmpty()) return
        down.toList().forEach { code ->
            sink.key(code, code, false)
        }
        down.clear()
    }
}
