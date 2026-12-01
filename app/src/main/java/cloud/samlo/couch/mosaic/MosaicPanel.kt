package cloud.samlo.couch.mosaic

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.app.Activity
import android.graphics.Color
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.widget.FrameLayout
import cloud.samlo.couch.index.AppSheet
import cloud.samlo.couch.ui.FlatView
import cloud.samlo.couch.ui.Popover
import cloud.samlo.couch.ui.Tokens
import cloud.samlo.couch.ui.dp

/**
 * The long-press menu: an app's [AppSheet] in a panel that slides in from the right edge over a
 * dim scrim, and slides back out. Back and Left (from the sheet's left edge) step back a page or
 * close it; focus returns to the view that opened it. Render properties only: translation and alpha.
 */
@SuppressLint("ViewConstructor")
class MosaicPanel(private val activity: Activity, private val fallback: () -> View?) : FrameLayout(activity) {
    private val scrim = FlatView(activity).apply { setBackgroundColor(SCRIM) }
    private val panel = FrameLayout(activity).apply { setBackgroundColor(PANEL) }
    private val sheet = AppSheet(activity, modal = true)
    private val width = activity.dp(PANEL_W)
    /** The view the open sheet returns focus to, found again by [anchorFind] when a reload replaced it. */
    private var anchor: View? = null
    private var anchorFind: (() -> View?)? = null

    val isOpen: Boolean get() = visibility == VISIBLE && !closing
    private var closing = false
    private var generation = 0

    init {
        visibility = GONE
        addView(scrim, LayoutParams(-1, -1))
        addView(panel, LayoutParams(width, -1, Gravity.END))
        panel.addView(FlatView(activity).apply { setBackgroundColor(RULE) }, LayoutParams(activity.dp(1), -1))
        panel.addView(sheet, LayoutParams(-1, -2).apply {
            leftMargin = activity.dp(SIDE)
            rightMargin = activity.dp(SIDE)
            topMargin = activity.dp(TOP)
        })
        sheet.onPick = { item -> pick(item) }
    }

    /**
     * Opens [spec], or turns the open sheet to it (the folder list, then back). [find] finds the
     * view to return focus to again after a reload, [anchor] is the one that opened it.
     */
    fun show(spec: AppSheet.Spec, anchor: View, find: () -> View? = { null }) {
        val open = isOpen
        if (!open) {
            this.anchor = anchor
            anchorFind = find
        }
        sheet.show(spec)
        panel.accessibilityPaneTitle = spec.name
        if (!open) {
            visibility = VISIBLE
            closing = false
            animate(open = true)
        }
        sheet.focusFirst()
    }

    /** Closes the sheet, giving focus back to what opened it unless [focus] is false. */
    fun dismiss(focus: Boolean = true) {
        if (visibility != VISIBLE || closing) return
        val back = anchor?.takeIf { it.isAttachedToWindow && it.visibility == VISIBLE } ?: anchorFind?.invoke() ?: fallback()
        anchor = null
        anchorFind = null
        // Focus first: the panel going away would leave it to the framework.
        if (focus) back?.requestFocus()
        closing = true
        animate(open = false)
    }

    private fun animate(open: Boolean) {
        panel.animate().cancel()
        scrim.animate().cancel()
        val mine = ++generation
        if (!ValueAnimator.areAnimatorsEnabled()) {
            settle(open)
            return
        }
        if (open) {
            panel.translationX = width.toFloat()
            panel.alpha = 0f
            scrim.alpha = 0f
        }
        // A newer open or close supersedes this one: its end action must not hide a reopened panel.
        panel.animate().translationX(if (open) 0f else width.toFloat()).alpha(if (open) 1f else 0f)
            .setDuration(Tokens.GLIDE_MS).setInterpolator(Tokens.ease).withEndAction { if (mine == generation) settle(open) }.start()
        scrim.animate().alpha(if (open) 1f else 0f).setDuration(Tokens.GLIDE_MS).setInterpolator(Tokens.ease).start()
    }

    private fun settle(open: Boolean) {
        panel.translationX = if (open) 0f else width.toFloat()
        panel.alpha = if (open) 1f else 0f
        scrim.alpha = if (open) 1f else 0f
        if (!open) {
            visibility = GONE
            closing = false
        }
    }

    /** A pick runs, then the sheet closes unless the action turned its page. */
    private fun pick(item: Popover.Item) {
        val page = sheet.page()
        item.action()
        if (isOpen && sheet.page() === page) dismiss()
    }

    /** One step back: the page the sheet came from, or out of it. */
    private fun back() {
        val up = sheet.up()
        if (up == null) {
            dismiss()
        } else {
            sheet.show(up)
            sheet.focusFirst()
        }
    }

    /** While open, Back and Left (from the sheet's left edge) step out; the rest go to its views. */
    fun consumesKey(event: KeyEvent): Boolean {
        if (!isOpen) return false
        when (event.keyCode) {
            // On release, so the press's other half doesn't reach what it returns to.
            KeyEvent.KEYCODE_BACK -> {
                if (event.action == KeyEvent.ACTION_UP) back()
                return true
            }
            KeyEvent.KEYCODE_DPAD_LEFT -> if (sheet.atLeftEdge(activity.currentFocus)) {
                if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) back()
                return true
            }
            KeyEvent.KEYCODE_MENU -> return true
        }
        return false
    }

    private companion object {
        // Three action tiles (AppSheet: 3 x 114 + 2 x 8, inset 8 each side) plus the side margins.
        const val PANEL_W = 424
        const val SIDE = 24
        const val TOP = 36
        const val SCRIM = 0x8C000000.toInt()
        const val RULE = 0x14FFFFFF
        val PANEL = Color.parseColor("#101413")
    }
}
