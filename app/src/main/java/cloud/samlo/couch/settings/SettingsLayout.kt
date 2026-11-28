package cloud.samlo.couch.settings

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
import cloud.samlo.couch.ui.dp

/**
 * The settings screen's frame. With [withRail] (Customize itself) the groups run down the left as
 * icons, the focused group's options are a list beside them, and the focused option is drawn large
 * in a detail column. Without, a page has a breadcrumb, a title, a list and, under it, one fixed
 * slot that says what the focused row does. Everything sits at a fixed position inside the title-safe
 * area, so moving focus never moves anything.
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

    val root = FrameLayout(context).apply {
        if (withRail) buildRail(context) else buildPage(context)
        addView(keys, FrameLayout.LayoutParams(WRAP_CONTENT, context.dp(KEYS_H), Gravity.BOTTOM or Gravity.START).apply {
            leftMargin = context.dp(if (withRail) DETAIL_X else Tokens.OVERSCAN_H)
            bottomMargin = context.dp(Tokens.OVERSCAN_V)
        })
    }

    private fun FrameLayout.buildRail(context: Context) {
        addView(rail, FrameLayout.LayoutParams(context.dp(RAIL_W), MATCH_PARENT).apply { topMargin = context.dp(RAIL_TOP) })
        addView(title, at(context, LIST_X, Tokens.OVERSCAN_V, LIST_W))
        addView(hint, at(context, LIST_X, Tokens.OVERSCAN_V + 36, LIST_W))
        addView(scroll, FrameLayout.LayoutParams(context.dp(LIST_W), MATCH_PARENT).apply {
            leftMargin = context.dp(LIST_X)
            topMargin = context.dp(LIST_TOP)
            bottomMargin = context.dp(Tokens.OVERSCAN_V)
        })
        addView(FlatView(context).apply { setBackgroundColor(Tokens.surface) }, FrameLayout.LayoutParams(context.dp(1), MATCH_PARENT).apply {
            leftMargin = context.dp(DIVIDER_X)
            topMargin = context.dp(70)
            bottomMargin = context.dp(Tokens.OVERSCAN_V + 13)
        })
        addView(detailTitle, at(context, DETAIL_X, DETAIL_TOP, DETAIL_W))
        addView(detailDesc, FrameLayout.LayoutParams(context.dp(DETAIL_W), context.dp(DETAIL_DESC_H)).apply {
            leftMargin = context.dp(DETAIL_X)
            topMargin = context.dp(DETAIL_TOP + 38)
        })
        addView(detailControls, FrameLayout.LayoutParams(context.dp(DETAIL_W), context.dp(DETAIL_CONTROL_H)).apply {
            leftMargin = context.dp(DETAIL_X)
            topMargin = context.dp(DETAIL_TOP + 38 + DETAIL_DESC_H + 12)
        })
    }

    private fun FrameLayout.buildPage(context: Context) {
        val x = Tokens.OVERSCAN_H
        addView(breadcrumb, at(context, x, Tokens.OVERSCAN_V, PAGE_W))
        addView(title, at(context, x, Tokens.OVERSCAN_V + 22, PAGE_W))
        addView(hint, at(context, x, Tokens.OVERSCAN_V + 58, DESC_W))
        addView(headerActions, FrameLayout.LayoutParams(WRAP_CONTENT, context.dp(44), Gravity.TOP or Gravity.END).apply {
            rightMargin = context.dp(Tokens.OVERSCAN_H)
            topMargin = context.dp(Tokens.OVERSCAN_V + 10)
        })
        addView(scroll, FrameLayout.LayoutParams(context.dp(COLUMN_W), MATCH_PARENT).apply {
            leftMargin = context.dp(x)
            topMargin = context.dp(PAGE_LIST_TOP)
            bottomMargin = context.dp(FOOT_WITH_DESC)
        })
        addView(help, FrameLayout.LayoutParams(context.dp(300), WRAP_CONTENT).apply {
            leftMargin = context.dp(Tokens.OVERSCAN_H + 600)
            topMargin = context.dp(Tokens.OVERSCAN_V + 120)
        })
        addView(desc, FrameLayout.LayoutParams(context.dp(DESC_W), context.dp(DESC_H), Gravity.BOTTOM or Gravity.START).apply {
            leftMargin = context.dp(x)
            bottomMargin = context.dp(Tokens.OVERSCAN_V + KEYS_H + 2)
        })
    }

    private fun at(context: Context, x: Int, y: Int, w: Int) = FrameLayout.LayoutParams(context.dp(w), WRAP_CONTENT).apply {
        leftMargin = context.dp(x)
        topMargin = context.dp(y)
    }

    /** The slot under the list is for pages whose rows explain themselves; without it the list runs to the key hint. */
    fun useDescription(on: Boolean) {
        desc.visibility = if (on) View.VISIBLE else View.GONE
        (scroll.layoutParams as FrameLayout.LayoutParams).bottomMargin = root.context.dp(if (on) FOOT_WITH_DESC else FOOT_NO_DESC)
    }

    /** A page of two columns, or any other width than the default. */
    fun columnWidth(dp: Int) {
        (scroll.layoutParams as FrameLayout.LayoutParams).width = root.context.dp(dp)
    }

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

    /** [row] has focus: write what it says into the fixed slot, or the detail column. */
    fun describe(row: OptionRow) {
        if (!withRail) {
            desc.text = row.description()
            return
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

        /** Fixed slot: three lines of the label size and the line gap. */
        private const val DESC_H = 56
        private const val DESC_W = 864
        private const val KEYS_H = 22
        private const val FOOT_WITH_DESC = Tokens.OVERSCAN_V + KEYS_H + 2 + DESC_H + 8
        private const val FOOT_NO_DESC = Tokens.OVERSCAN_V + KEYS_H + 8
        const val PAGE_LIST_TOP = 126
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
