package cloud.samlo.couch.remote

import android.content.Context
import android.graphics.PixelFormat
import android.os.Handler
import android.os.Looper
import android.view.KeyEvent
import android.view.View
import android.view.ViewTreeObserver
import android.view.WindowManager
import cloud.samlo.couch.ui.Tokens
import cloud.samlo.couch.ui.UiScale
import cloud.samlo.couch.ui.dpf

/**
 * A list a remote button opens over whatever is playing. It is an accessibility overlay that takes
 * the remote's focus while open; the app or HDMI picture underneath keeps running.
 *
 * Building a long list takes longer than a frame, which used to eat most of the opening fade. So
 * the panel is built and attached ahead of time, hidden, by [prepare]; [show] only reveals it,
 * and starts the fade on the first frame actually drawn.
 *
 * A [grid] panel spans the screen with as many columns as it takes to show every item at once;
 * the D-pad moves in both directions and holding OK adjusts an item that allows it.
 */
class OverlayPanel(
    private val context: Context,
    private val hint: String,
    private val end: Boolean = false,
    private val grid: Boolean = false,
) {
    private val windows = context.getSystemService(WindowManager::class.java)
    private val main = Handler(Looper.getMainLooper())
    private var view: PanelView? = null
    private var ui: Context = context
    /** The interface size [ui] was made at; 0 before the first build. */
    private var builtScale = 0
    /** The list the panel was last built from, for [refit]. */
    private var built: List<PanelItem> = emptyList()
    private var params: WindowManager.LayoutParams? = null
    private var rows: List<PanelRow> = emptyList()
    private var keys: List<String> = emptyList()
    private var shownHint = ""
    private var selected = 0
    /** Where the D-pad is among the pages of a list panel. */
    private var cursor: PanelCursor? = null
    /** Fading out: a list prepared meanwhile waits for it to be gone. */
    private var closing = false
    private var pending: Pair<List<PanelItem>, String>? = null
    /** OK is held on the selected item: Left and Right adjust it. */
    private var holding = false
    /** The press that started [holding]: its release mustn't also choose. */
    private var holdPress = false
    private val idle = Runnable { close() }

    /** Told the key of each item opened, so the next opening can start on it. */
    var onChosen: ((String) -> Unit)? = null

    /** Runs each time the panel closes, a good moment to rebuild it for the next opening. */
    var onClosed: (() -> Unit)? = null

    /** Runs each time the panel opens, to read live values again. */
    var onShown: (() -> Unit)? = null

    /** The key of what is on the screen now, marked in the list; set before each opening. */
    var now: String? = null
        set(value) {
            field = value
            view?.mark(value)
        }

    /** Where a list that replaces the open one starts when the item the user was on is gone. */
    var opensOn: String? = null

    val isOpen: Boolean get() = view?.visibility == View.VISIBLE

    /** True once a list is built, ready for [show]. */
    val ready: Boolean get() = view != null

    /**
     * Builds the panel for [items] while it's hidden, unless it already shows the same list. A list
     * that arrives while the panel is open (values read from the TV a moment after the button was
     * pressed) replaces it in place, keeping the item the user is on.
     */
    fun prepare(items: List<PanelItem>, hint: String = this.hint) {
        if (closing) {
            pending = items to hint
            return
        }
        // A panel built before the interface size changed is built again at the new size.
        val sameSize = builtScale == UiScale.percent(context)
        when (plan(items.isEmpty(), isOpen, items.map { it.key } == keys && hint == shownHint && sameSize)) {
            Plan.SKIP -> return
            Plan.BUILD -> {
                detach()
                build(items, hint)
            }
            Plan.REPLACE_OPEN -> replaceOpen(items, hint)
        }
    }

    /**
     * Builds the hidden panel again when the interface size changed since it was built, so the
     * next opening draws at the new size. Called right before [show].
     */
    fun refit() {
        if (view == null || isOpen || closing || builtScale == UiScale.percent(context)) return
        val items = built
        val hint = shownHint
        detach()
        build(items, hint)
    }

    private fun build(items: List<PanelItem>, hint: String) {
        built = items
        // The window is the service's; the views inside it are drawn at the chosen interface size.
        ui = UiScale.wrap(context)
        builtScale = UiScale.percent(context)
        val style = items.map { PanelRow.Style.of(it, grid) }
        rows = items.mapIndexed { i, it -> PanelRow(ui, it, style[i]) }
        keys = items.map { it.key }
        shownHint = hint
        val sections = PanelView.sections(items.map { it.section })
        val paged = !grid && sections.size > 1
        cursor = if (grid) null else PanelCursor(sections, paged)
        val created = PanelView(ui, rows, hint, end, grid, paged)
        created.onKey = ::onKey
        created.visibility = View.GONE
        created.mark(now)
        val p = params()
        windows.addView(created, p)
        view = created
        params = p
    }

    private fun replaceOpen(items: List<PanelItem>, hint: String) {
        endHold()
        val old = view ?: return
        val on = current
        build(items, hint)
        val panel = view ?: return
        val index = rows.indexOfFirst { it.item.key == on }.takeIf { it >= 0 } ?: rows.indexOfFirst { it.item.key == opensOn }.coerceAtLeast(0)
        move(panel, index)
        focusable(true)
        panel.visibility = View.VISIBLE
        panel.requestFocus()
        if (old.isAttachedToWindow) windows.removeView(old)
        restartIdle()
    }

    /** Opens on the item with [key] (the first one when none matches); already open, moves there. */
    fun show(key: String?) {
        val panel = view ?: return
        val index = rows.indexOfFirst { it.item.key == key }.coerceAtLeast(0)
        if (isOpen) {
            move(panel, index)
            restartIdle()
            return
        }
        rows.forEach { it.refresh() }
        onShown?.invoke()
        closing = false
        move(panel, index)
        focusable(true)
        panel.alpha = 0f
        panel.content.translationX = ui.dpf(if (end) SLIDE_DP else -SLIDE_DP)
        panel.visibility = View.VISIBLE
        panel.requestFocus()
        panel.viewTreeObserver.addOnPreDrawListener(object : ViewTreeObserver.OnPreDrawListener {
            override fun onPreDraw(): Boolean {
                panel.viewTreeObserver.removeOnPreDrawListener(this)
                panel.animate().alpha(1f).setDuration(Tokens.APPEAR_MS).setInterpolator(Tokens.ease).start()
                panel.content.animate().translationX(0f).setDuration(Tokens.APPEAR_MS).setInterpolator(Tokens.ease).start()
                return true
            }
        })
        restartIdle()
    }

    operator fun contains(key: String): Boolean = key in keys

    /** The key of the selected item, for a second press to step from. */
    val current: String? get() = rows.getOrNull(selected)?.item?.key

    /** Keys of the inputs with something plugged in. */
    val pluggedInputKeys: List<String> get() = rows.filter { it.item.icon is PanelItem.Icon.Input && !it.item.dimmed }.map { it.item.key }

    /** Keys of the inputs among the items, in order. */
    val inputKeys: List<String> get() = rows.filter { it.item.icon is PanelItem.Icon.Input }.map { it.item.key }

    fun close() {
        main.removeCallbacks(idle)
        endHold()
        val panel = view ?: return
        if (!isOpen) return
        focusable(false)
        closing = true
        panel.animate().alpha(0f).setDuration(Tokens.FOCUS_OUT_MS).setInterpolator(Tokens.ease).withEndAction {
            if (panel.alpha == 0f) panel.visibility = View.GONE
            if (!closing) return@withEndAction
            closing = false
            pending?.let { (items, hint) ->
                pending = null
                prepare(items, hint)
            }
            onClosed?.invoke()
        }.start()
    }

    /** Removes the window for good, when the service goes away. */
    fun release() {
        main.removeCallbacks(idle)
        detach()
    }

    private fun onKey(event: KeyEvent): Boolean {
        val panel = view ?: return false
        if (!isOpen) return false
        if (grid) return gridKey(panel, event).also { if (it) restartIdle() }
        val down = event.action == KeyEvent.ACTION_DOWN
        when (event.keyCode) {
            KeyEvent.KEYCODE_DPAD_UP -> if (down) go(panel) { it.up() }
            KeyEvent.KEYCODE_DPAD_DOWN -> if (down) go(panel) { it.down() }
            // Acting on release keeps the press's other half from reaching the app that opens.
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER -> if (!down) choose()
            KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_ESCAPE -> if (!down) close()
            KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT -> if (down) {
                val by = if (event.keyCode == KeyEvent.KEYCODE_DPAD_RIGHT) 1 else -1
                // On the tab strip they change the page; on a row, the value.
                if (cursor?.onTabs == true) go(panel) { it.across(by) } else adjust(by)
            }
            else -> return false
        }
        restartIdle()
        return true
    }

    /** Moves the list's cursor with [step] and shows where it went: a tab, or a row. */
    private fun go(panel: PanelView, step: (PanelCursor) -> Boolean) {
        val c = cursor ?: return
        if (!step(c)) return
        if (c.onTabs) {
            panel.showPage(c.page)
            panel.focusTabs(true)
        } else {
            panel.showPage(c.page)
            panel.focusTabs(false)
            selected = c.row
            panel.select(c.row)
        }
    }

    private fun gridKey(panel: PanelView, event: KeyEvent): Boolean {
        val down = event.action == KeyEvent.ACTION_DOWN
        when (event.keyCode) {
            KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN -> if (down && !holding) {
                move(panel, panel.neighbour(selected, 0, if (event.keyCode == KeyEvent.KEYCODE_DPAD_UP) -1 else 1))
            }
            KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT -> if (down) {
                val by = if (event.keyCode == KeyEvent.KEYCODE_DPAD_RIGHT) 1 else -1
                if (holding) adjust(by) else move(panel, panel.neighbour(selected, by, 0))
            }
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER -> when {
                down -> if (event.repeatCount == 1 && !holding) startHold()
                holdPress -> holdPress = false
                holding -> endHold()
                else -> choose()
            }
            KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_ESCAPE -> if (!down) {
                if (holding) endHold() else close()
            }
            else -> return false
        }
        return true
    }

    private fun startHold() {
        val row = rows.getOrNull(selected) ?: return
        if (row.item.hold?.invoke() != true) return
        holding = true
        holdPress = true
        row.adjusting = true
        row.refresh()
    }

    private fun endHold() {
        if (!holding) return
        holding = false
        holdPress = false
        val row = rows.getOrNull(selected) ?: return
        row.adjusting = false
        row.item.endHold()
        row.refresh()
    }

    private fun move(panel: PanelView, index: Int) {
        if (index !in rows.indices) return
        selected = index
        cursor?.go(index)
        panel.focusTabs(false)
        panel.select(index)
    }

    /** Redraws every row's value, after the values were read again. */
    fun refreshRows() = rows.forEach { it.refresh() }

    private fun adjust(by: Int) {
        val row = rows.getOrNull(selected) ?: return
        val adjust = row.item.adjust ?: return
        adjust(context, by)
        row.refresh()
    }

    private fun choose() {
        // OK on a tab goes into its page.
        if (cursor?.onTabs == true) {
            view?.let { panel -> go(panel) { it.down() } }
            return
        }
        val row = rows.getOrNull(selected) ?: return
        // A note ("Loading...") does nothing and must not count as a choice.
        if (row.item.icon == PanelItem.Icon.None) return
        if (row.item.keepOpen || row.item.adjust != null) {
            row.item.action(context)
            row.refresh()
            return
        }
        close()
        onChosen?.invoke(row.item.key)
        row.item.action(context)
    }

    private fun detach() {
        val panel = view ?: return
        view = null
        params = null
        keys = emptyList()
        shownHint = ""
        cursor = null
        if (panel.isAttachedToWindow) windows.removeView(panel)
    }

    private fun focusable(on: Boolean) {
        val panel = view ?: return
        val p = params ?: return
        val flags = if (on) p.flags and NOT_FOCUSABLE.inv() else p.flags or NOT_FOCUSABLE
        if (flags == p.flags) return
        p.flags = flags
        windows.updateViewLayout(panel, p)
    }

    private fun restartIdle() {
        main.removeCallbacks(idle)
        main.postDelayed(idle, IDLE_MS)
    }

    private fun params() = WindowManager.LayoutParams(
        WindowManager.LayoutParams.MATCH_PARENT,
        WindowManager.LayoutParams.MATCH_PARENT,
        WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or NOT_FOCUSABLE,
        PixelFormat.TRANSLUCENT,
    )

    /** What [prepare] does with a new list. */
    enum class Plan { SKIP, BUILD, REPLACE_OPEN }

    companion object {
        /**
         * A list that changed while the panel is open must replace it: dropping it (as opening a
         * panel once did) left rows read a moment late missing until the next opening.
         */
        fun plan(empty: Boolean, open: Boolean, same: Boolean): Plan = when {
            empty || same -> Plan.SKIP
            open -> Plan.REPLACE_OPEN
            else -> Plan.BUILD
        }

        private const val NOT_FOCUSABLE = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
        /** Closes on its own like the TV's own menus when left alone. */
        private const val IDLE_MS = 8_000L
        private const val SLIDE_DP = 16f
    }
}
