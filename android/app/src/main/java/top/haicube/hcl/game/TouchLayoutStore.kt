package top.haicube.hcl.game

import android.content.Context
import android.content.SharedPreferences
import net.millida.launcher.ui.MouseMoveMode
import kotlin.math.roundToInt

/**
 * A control's top-left corner, normalized to the safe-area space it can slide in:
 * `0` is the left/top edge, `1` the right/bottom edge (the item itself is always
 * kept fully inside). The pixel position is `(safeArea - itemSize) * normalized`,
 * the same math FCL uses for its per-mille controller positions.
 */
internal data class TouchPoint(val x: Float, val y: Float)

/** Controls that move together when one of them is dragged in the layout editor. */
internal enum class TouchGroup { NONE, HOTBAR }

/**
 * Every movable control in HCL's MBE touch layer.
 *
 * [defaultX]/[defaultY] are normalized FCL/MBE per-mille positions divided by
 * 1000. Sources: FCL-Controllers id a90a5e03, "MBE键位（基岩版触控）" 1.9.6:
 *  - "方向键"   group: D-pad at 68/750 with a 500‰ (of screen height) box;
 *  - "十字格"   group: the action cross — jump/space at 818/439, attack/left
 *    mouse at 728/656, centre diamond/space at 818/656, use/right mouse at
 *    907/656 and sneak/left shift at 816/873, all 145‰ boxes;
 *  - "物品栏按键" group: inventory, swap-hands and drop strip at 995;
 *  - "游戏外"   group: Shift at 200/20 and Ctrl at 287/20 (160×100‰ boxes),
 *    the blank mouse pad at 107/809 (250‰ square), left mouse button at
 *    741/659 and right button at 820/471 (160‰ boxes), shown while the free
 *    cursor is active. The reference screenshots stack Shift/Ctrl vertically
 *    along the left edge, so HCL places them at x=90‰, y=150/270‰ with the
 *    mouse pad below; Tab and F3 are small top-bar-sized squares flush to the
 *    left edge at x=5‰, y=130/250‰ (clear of Shift/Ctrl from 4:3 to 21:9);
 *  - "按钮-顶" / "顶部按钮" groups: Esc at 30/10, ▽ at 73/10, ⊙/▼ at 962/920,
 *    top-centre chat/perspective/pause at 500/458/542.
 * The top-bar slots are respaced slightly so the tappable boxes in HCL's
 * always-visible top bar do not overlap at 4:3…21:9; HCL's layout button replaces
 * MBE's ◢ quick-window button and the mouse-mode pill replaces MBE's ⊙ hide key.
 * The four top-centre keys (⌨ ⇆ 💬 ≡) carry the compact centred MBE spacing
 * below; the HUD also auto-packs that row with a small fixed gap when none of
 * the four has a custom override, so the row stays compact and never overlaps.
 * The old "新触控" action keys (jump/sprint/sneak/attack/use) are gone; their
 * saved positions are simply ignored (sprint now lives in the left panel).
 */
internal enum class TouchItem(
    val key: String,
    val defaultX: Float,
    val defaultY: Float,
    val group: TouchGroup = TouchGroup.NONE,
) {
    // MBE "方向键": the cross D-pad at the lower left.
    DPAD("dpad", 68f / 1000f, 750f / 1000f),

    // MBE "十字格": the 3×3 action cross (all 145‰ boxes).
    CROSS_UP("cross_up", 818f / 1000f, 439f / 1000f),
    CROSS_LEFT("cross_left", 728f / 1000f, 656f / 1000f),
    CROSS_CENTER("cross_center", 818f / 1000f, 656f / 1000f),
    CROSS_RIGHT("cross_right", 907f / 1000f, 656f / 1000f),
    CROSS_DOWN("cross_down", 816f / 1000f, 873f / 1000f),

    // MBE "物品栏按键" strip above the hotbar; its three keys move as one strip.
    INV_E("inv_e", 701f / 1000f, 995f / 1000f, TouchGroup.HOTBAR),
    INV_F("inv_f", 733f / 1000f, 995f / 1000f, TouchGroup.HOTBAR),
    INV_Q("inv_q", 765f / 1000f, 995f / 1000f, TouchGroup.HOTBAR),

    // MBE "游戏外": controls shown while the free cursor is active.
    CURSOR_SHIFT("cursor_shift", 90f / 1000f, 150f / 1000f),
    // Square, same footprint as the mouse keys; parked below Shift with enough
    // vertical gap for the 160‰ height (the old 270‰ overlapped at this size).
    CURSOR_CTRL("cursor_ctrl", 90f / 1000f, 360f / 1000f),
    CURSOR_TAB("cursor_tab", 5f / 1000f, 250f / 1000f),
    CURSOR_F3("cursor_f3", 5f / 1000f, 130f / 1000f),
    CURSOR_PAD("cursor_pad", 107f / 1000f, 809f / 1000f),
    CURSOR_LEFT("cursor_left", 741f / 1000f, 659f / 1000f),
    CURSOR_RIGHT("cursor_right", 820f / 1000f, 471f / 1000f),

    // Top bar, always visible. Left cluster: Esc, ▽ left menus, HCL layout editor.
    ESC("esc", 20f / 1000f, 10f / 1000f),
    LEFT_MENU("left_menu", 100f / 1000f, 10f / 1000f),
    LAYOUT("layout", 180f / 1000f, 10f / 1000f),

    // Top centre: keyboard, perspective (F5), chat (T), pause (Esc).
    // ~43‰ MBE-like spacing, centred around .502 of the usable width.
    KEYBOARD("keyboard", 437.5f / 1000f, 10f / 1000f),
    PERSPECTIVE("perspective", 480.5f / 1000f, 10f / 1000f),
    CHAT("chat", 523.5f / 1000f, 10f / 1000f),
    PAUSE("pause", 566.5f / 1000f, 10f / 1000f),

    // Top right: ▼ right menus, mouse move mode (absolute CLICK / relative SLIDE).
    RIGHT_MENU("right_menu", 830f / 1000f, 10f / 1000f),
    MOUSE("mouse", 1000f / 1000f, 10f / 1000f),
    ;

    companion object {
        /** Every item in the same drag group as [item]; a lone item is its own group. */
        fun groupOf(item: TouchItem): List<TouchItem> =
            if (item.group == TouchGroup.NONE) listOf(item)
            else entries.filter { it.group == item.group }
    }
}

/**
 * Custom positions of the touch controls and the persisted mouse move mode, in a
 * dedicated SharedPreferences file so no other settings code has to change.
 * An item without a stored point renders at its MBE default; clearing the layout
 * returns to the MBE layout without touching the mouse mode. Unknown keys from
 * older builds (or a renamed item) are simply ignored.
 */
internal class TouchLayoutStore(context: Context) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun load(): Map<TouchItem, TouchPoint> {
        val saved = HashMap<TouchItem, TouchPoint>()
        for (item in TouchItem.entries) {
            val xKey = "${item.key}.x"
            val yKey = "${item.key}.y"
            if (!prefs.contains(xKey) || !prefs.contains(yKey)) continue
            // getFloat throws if a key ever held another type; treat that as "no override".
            val x = runCatching { prefs.getFloat(xKey, Float.NaN) }.getOrDefault(Float.NaN)
            val y = runCatching { prefs.getFloat(yKey, Float.NaN) }.getOrDefault(Float.NaN)
            if (x.isFinite() && y.isFinite()) {
                saved[item] = TouchPoint(x.coerceIn(0f, 1f), y.coerceIn(0f, 1f))
            }
        }
        return saved
    }

    fun save(layout: Map<TouchItem, TouchPoint>) {
        val editor = prefs.edit()
        for (item in TouchItem.entries) {
            editor.remove("${item.key}.x")
            editor.remove("${item.key}.y")
        }
        for ((item, point) in layout) {
            editor.putFloat("${item.key}.x", snap(point.x))
            editor.putFloat("${item.key}.y", snap(point.y))
        }
        editor.apply()
    }

    /** Back to the MBE default layout only; the mouse move mode is kept. */
    fun reset() {
        val editor = prefs.edit()
        for (item in TouchItem.entries) {
            editor.remove("${item.key}.x")
            editor.remove("${item.key}.y")
        }
        editor.apply()
    }

    /** Absolute (CLICK) is the default, matching FCL's MouseMoveMode.CLICK id 0. */
    fun loadMouseMode(): MouseMoveMode =
        if (prefs.getString(KEY_MOUSE_MODE, null) == MOUSE_MODE_SLIDE) MouseMoveMode.SLIDE else MouseMoveMode.CLICK

    fun saveMouseMode(mode: MouseMoveMode) {
        prefs.edit()
            .putString(KEY_MOUSE_MODE, if (mode == MouseMoveMode.SLIDE) MOUSE_MODE_SLIDE else MOUSE_MODE_CLICK)
            .apply()
    }

    private companion object {
        const val PREFS_NAME = "hcl_touch_layout"
        const val KEY_MOUSE_MODE = "mouse_mode"
        const val MOUSE_MODE_SLIDE = "slide"
        const val MOUSE_MODE_CLICK = "click"
    }
}

/** The effective position of [item]: the custom one when set, otherwise its MBE default. */
internal fun Map<TouchItem, TouchPoint>.positionOf(item: TouchItem): TouchPoint =
    this[item] ?: TouchPoint(item.defaultX, item.defaultY)

/**
 * Moves [item] (and the rest of its group, e.g. the inventory strip) by a
 * normalized delta. The delta is clamped as a whole so every member of the
 * group stays inside the safe area and the group keeps its shape at the edges.
 */
internal fun Map<TouchItem, TouchPoint>.moved(item: TouchItem, dx: Float, dy: Float): Map<TouchItem, TouchPoint> {
    if (!dx.isFinite() || !dy.isFinite()) return this
    val members = TouchItem.groupOf(item)
    var minX = Float.MAX_VALUE
    var maxX = -Float.MAX_VALUE
    var minY = Float.MAX_VALUE
    var maxY = -Float.MAX_VALUE
    for (member in members) {
        val point = positionOf(member)
        minX = minOf(minX, point.x)
        maxX = maxOf(maxX, point.x)
        minY = minOf(minY, point.y)
        maxY = maxOf(maxY, point.y)
    }
    val stepX = dx.coerceIn(-minX, 1f - maxX)
    val stepY = dy.coerceIn(-minY, 1f - maxY)
    val next = HashMap(this)
    for (member in members) {
        val point = positionOf(member)
        next[member] = TouchPoint(
            (point.x + stepX).coerceIn(0f, 1f),
            (point.y + stepY).coerceIn(0f, 1f),
        )
    }
    return next
}

/** Keeps stored positions short and stable (1/10000 of the usable span). */
private fun snap(value: Float): Float =
    (value.coerceIn(0f, 1f) * 10000f).roundToInt() / 10000f
