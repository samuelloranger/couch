package cloud.samlo.couch.settings

import android.animation.ValueAnimator
import android.content.Context
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import cloud.samlo.couch.R
import cloud.samlo.couch.ui.FlatView
import cloud.samlo.couch.ui.Fonts
import cloud.samlo.couch.ui.Tokens
import cloud.samlo.couch.ui.Type
import cloud.samlo.couch.ui.canvasW
import cloud.samlo.couch.ui.dp
import cloud.samlo.couch.ui.dpf
import cloud.samlo.couch.ui.safeH
import cloud.samlo.couch.ui.safeHPx
import cloud.samlo.couch.ui.safeV
import cloud.samlo.couch.ui.safeVPx

/**
 * The settings screen's frame. With [withRail] (Customize itself) the groups run down the left as
 * icons, the focused group's options are a list beside them, and the focused option is drawn large
 * in a detail column. Without, a page has a breadcrumb, a title, a list and, under it, one fixed
 * slot that says what the focused row does. Everything sits at a fixed position inside the title-safe
 * area of the real canvas (see [safeH]), so moving focus never moves anything.
 */
class SettingsLayout(context: Context, val withRail: Boolean = false) {
    /** "Customize › Home screen": where this page is; empty on Customize itself. */
    val breadcrumb = TextView(context).apply {
        textSize = Type.LABEL
        typeface = Fonts.hanken(context, 500)
        setTextColor(Tokens.textMuted)
        maxLines = 1
    }
    val title = TextView(context).apply {
        setText(R.string.settings_title)
        textSize = Type.TITLE
        typeface = Fonts.hanken(context, 600)
        setTextColor(Tokens.textPrimary)
        maxLines = 1
    }
    val hint = TextView(context).apply {
        textSize = Type.LABEL
        typeface = Fonts.hanken(context, 500)
        setTextColor(Tokens.textMuted)
        // A sentence on a page of its own may take a second line; the list below starts after it.
        maxLines = 2
        setLineSpacing(0f, 1.1f)
    }

    /** Top right of a page: a counter, an action chip. */
    val headerActions = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
    }
    val list = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }

    /** The side panel that explains the focused tile of a grid (the debloat page). */
    val help = TextView(context).apply {
        textSize = Type.BODY
        typeface = Fonts.hanken(context, 500)
        setTextColor(Tokens.textMuted)
        setLineSpacing(0f, 1.25f)
    }

    /** The fixed slot under a page's list: what the focused row does. Its size never changes. */
    val desc = TextView(context).apply {
        textSize = Type.LABEL
        typeface = Fonts.hanken(context, 500)
        setTextColor(Tokens.textMuted)
        setLineSpacing(0f, 1.2f)
        maxLines = DESC_LINES
        gravity = Gravity.BOTTOM
    }

    /** The key hint on the last line of the safe area; its text is swapped, its size is not. */
    val keys = TextView(context).apply {
        textSize = Type.LABEL
        typeface = Fonts.hanken(context, 500)
        setTextColor(Tokens.textMuted)
        maxLines = 1
    }

    /** The groups of Customize; empty unless [withRail]. */
    val rail = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }

    // The detail column of Customize: the focused row's title, its description and its control.
    private val detailTitle = TextView(context).apply {
        textSize = Type.TITLE
        typeface = Fonts.hanken(context, 500)
        setTextColor(Tokens.textPrimary)
        maxLines = 1
    }
    private val detailDesc = TextView(context).apply {
        textSize = Type.BODY
        typeface = Fonts.hanken(context, 500)
        setTextColor(Tokens.textMuted)
        setLineSpacing(0f, 1.2f)
        maxLines = 3
    }
    private val detailControls = FrameLayout(context)

    private val scroll = ScrollView(context).apply {
        isVerticalScrollBarEnabled = false
        isVerticalFadingEdgeEnabled = true
        setFadingEdgeLength(context.dp(32))
        addView(list)
    }

    /** The safe margins in pixels; the canvas, not 960x540, decides them. */
    private val sh = context.safeHPx()
    private val sv = context.safeVPx()
    private val footWithDesc = sv + KEYS_H + 2 + DESC_H + 8
    private val footNoDesc = sv + KEYS_H + 8

    val root = FrameLayout(context).apply {
        if (withRail) buildRail(context) else buildPage(context)
        addView(keys, FrameLayout.LayoutParams(WRAP_CONTENT, context.dp(KEYS_H), Gravity.BOTTOM or Gravity.START).apply {
            leftMargin = if (withRail) context.dp(DETAIL_X) else sh
            bottomMargin = sv
        })
    }

    private fun FrameLayout.buildRail(context: Context) {
        addView(rail, FrameLayout.LayoutParams(context.dp(RAIL_W), MATCH_PARENT).apply { topMargin = sv + context.dp(RAIL_TOP - BASE_V) })
        addView(title, at(context, LIST_X, 0, LIST_W))
        addView(hint, at(context, LIST_X, 36, LIST_W))
        addView(scroll, FrameLayout.LayoutParams(context.dp(LIST_W), MATCH_PARENT).apply {
            leftMargin = context.dp(LIST_X)
            topMargin = sv + context.dp(LIST_TOP - BASE_V)
            bottomMargin = sv
        })
        addView(FlatView(context).apply { setBackgroundColor(Tokens.surface) }, FrameLayout.LayoutParams(context.dp(1), MATCH_PARENT).apply {
            leftMargin = context.dp(DIVIDER_X)
            topMargin = sv + context.dp(70 - BASE_V)
            bottomMargin = sv + context.dp(13)
        })
        // The detail column takes the room the canvas leaves to the right of the list.
        val detailW = context.canvasW() - DETAIL_X - context.safeH()
        addView(detailTitle, FrameLayout.LayoutParams(context.dp(detailW), WRAP_CONTENT).apply {
            leftMargin = context.dp(DETAIL_X)
            topMargin = sv + context.dp(DETAIL_TOP - BASE_V)
        })
        addView(detailDesc, FrameLayout.LayoutParams(context.dp(detailW), context.dp(DETAIL_DESC_H)).apply {
            leftMargin = context.dp(DETAIL_X)
            topMargin = sv + context.dp(DETAIL_TOP - BASE_V + 38)
        })
        addView(detailControls, FrameLayout.LayoutParams(context.dp(detailW), context.dp(DETAIL_CONTROL_H)).apply {
            leftMargin = context.dp(DETAIL_X)
            topMargin = sv + context.dp(DETAIL_TOP - BASE_V + 38 + DETAIL_DESC_H + 12)
        })
    }

    private fun FrameLayout.buildPage(context: Context) {
        val width = context.canvasW() - 2 * context.safeH()
        addView(breadcrumb, at(context, 0, 0, PAGE_W))
        addView(title, at(context, 0, 22, PAGE_W))
        addView(hint, at(context, 0, 58, width))
        addView(headerActions, FrameLayout.LayoutParams(WRAP_CONTENT, context.dp(44), Gravity.TOP or Gravity.END).apply {
            rightMargin = sh
            topMargin = sv + context.dp(10)
        })
        addView(scroll, FrameLayout.LayoutParams(context.dp(COLUMN_W), MATCH_PARENT).apply {
            leftMargin = sh
            topMargin = sv + context.dp(PAGE_LIST_TOP - BASE_V)
            bottomMargin = footWithDesc
        })
        addView(help, FrameLayout.LayoutParams(context.dp(300), WRAP_CONTENT).apply {
            leftMargin = sh + context.dp(600)
            topMargin = sv + context.dp(120)
        })
        addView(desc, FrameLayout.LayoutParams(context.dp(width), context.dp(DESC_H), Gravity.BOTTOM or Gravity.START).apply {
            leftMargin = sh
            bottomMargin = sv + context.dp(KEYS_H + 2)
        })
    }

    /**
     * A view [x] dp from the left safe margin of a page (or from the left edge in [rail] mode, whose
     * columns have their own x) and [y] dp under the top one.
     */
    private fun at(context: Context, x: Int, y: Int, w: Int) = FrameLayout.LayoutParams(context.dp(w), WRAP_CONTENT).apply {
        leftMargin = context.dp(x) + (if (withRail) 0 else sh)
        topMargin = sv + context.dp(y)
    }

    /** The slot under the list is for pages whose rows explain themselves; without it the list runs to the key hint. */
    fun useDescription(on: Boolean) {
        desc.visibility = if (on) View.VISIBLE else View.GONE
        (scroll.layoutParams as FrameLayout.LayoutParams).bottomMargin = if (on) footWithDesc else footNoDesc
    }

    /** A page of two columns, or any other width than the default. */
    fun columnWidth(dp: Int) {
        (scroll.layoutParams as FrameLayout.LayoutParams).width = root.context.dp(dp)
    }

    /** The list as wide as the safe area, for a page that lays its rows out in several columns. */
    fun fullColumn() = columnWidth(root.context.canvasW() - 2 * root.context.safeH())

    /** Everything currently in the list: section headers and option rows, in the order they show. */
    fun items(): List<View> = buildList {
        fun walk(group: ViewGroup) {
            for (i in 0 until group.childCount) {
                val child = group.getChildAt(i)
                // Rows are laid out in pairs for a two-column grid: the pair is not an item, its rows are.
                if (child is LinearLayout && child !is OptionRow && child.isFocusable.not() && child.tag == PAIR) walk(child) else add(child)
            }
        }
        walk(list)
    }

    /** Empties the list and the detail column, ready for another group's rows. */
    fun clear() {
        list.removeAllViews()
        detailControls.removeAllViews()
    }

    fun addDetail(view: View) {
        view.visibility = View.GONE
        detailControls.addView(view, FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
    }

    /** The row the detail column last described: a value change on the same row doesn't animate. */
    private var described: OptionRow? = null

    /**
     * Brings the detail column in as [dx] dp from the side it arrives from (negative from the left,
     * positive from the right), fading up. [from] is the alpha it starts at, so a held key that
     * changes the row every few frames dims it only a little.
     */
    private fun arrive(dx: Float, from: Float) {
        if (!ValueAnimator.areAnimatorsEnabled()) return
        val offset = root.context.dpf(dx)
        for (view in arrayOf(detailTitle, detailDesc, detailControls)) {
            view.animate().cancel()
            view.alpha = from
            view.translationX = offset
            view.animate().alpha(1f).translationX(0f).setDuration(Tokens.APPEAR_MS).setInterpolator(Tokens.ease).start()
        }
    }

    /** The page comes up from transparent, once; after a size change it replaces the one that faded out. */
    fun fadeIn() {
        if (!ValueAnimator.areAnimatorsEnabled()) return
        root.alpha = 0f
        root.animate().alpha(1f).setDuration(Tokens.APPEAR_MS).setInterpolator(Tokens.ease).start()
    }

    /**
     * [row] has focus: write what it says into the fixed slot, or the detail column. [direction] is
     * which way focus moved (1 toward later groups, -1 toward earlier ones, 0 within a list), which
     * sets the side the detail column slides in from.
     */
    fun describe(row: OptionRow, direction: Int = 0) {
        if (!withRail) {
            desc.text = row.description()
            return
        }
        if (row !== described) {
            val before = described
            described = row
            if (before != null) {
                val order = items()
                val step = if (direction != 0) direction else order.indexOf(row).compareTo(order.indexOf(before))
                // A group change is a whole new column; moving between rows of one list is a nudge.
                if (direction != 0) arrive(step * SLIDE_DP, 0f) else arrive(step * SLIDE_NUDGE_DP, NUDGE_ALPHA)
            }
        }
        detailTitle.text = row.label.text
        detailDesc.text = row.description()
        for (i in 0 until detailControls.childCount) {
            val child = detailControls.getChildAt(i)
            child.visibility = if (child === row.detailView) View.VISIBLE else View.GONE
        }
        keys.setText(row.keys)
    }

    companion object {
        /** Tags the horizontal container that holds one row of a two-column grid. */
        const val PAIR = "pair"
        const val DESC_LINES = 3
        private const val SLIDE_DP = Tokens.SLIDE_DP
        private const val SLIDE_NUDGE_DP = 8f
        private const val NUDGE_ALPHA = 0.4f

        /** Fixed slot: three lines of the label size and the line gap. */
        private const val DESC_H = 56
        private const val KEYS_H = 22
        /** The safe top margin the vertical offsets below were measured from (27 dp on a 960x540 canvas). */
        private const val BASE_V = 27

        private const val PAGE_LIST_TOP = 126

        /** Where a page's list starts, in pixels from the top; side panels line up with it. */
        fun pageListTop(context: Context): Int = context.safeVPx() + context.dp(PAGE_LIST_TOP - BASE_V)
        private const val PAGE_W = 560
        private const val COLUMN_W = 560

        // Customize: icon rail, list, divider, detail column.
        private const val RAIL_W = 60
        private const val RAIL_TOP = 75
        private const val LIST_X = 84
        private const val LIST_W = 290
        private const val LIST_TOP = 106
        private const val DIVIDER_X = 400
        private const val DETAIL_X = 432
        private const val DETAIL_W = 480
        private const val DETAIL_TOP = 78
        private const val DETAIL_DESC_H = 74
        private const val DETAIL_CONTROL_H = 250
    }
}
