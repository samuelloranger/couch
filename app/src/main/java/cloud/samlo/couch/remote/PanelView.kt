package cloud.samlo.couch.remote

import android.annotation.SuppressLint
import cloud.samlo.couch.ui.canvasW
import cloud.samlo.couch.ui.safeVPx
import cloud.samlo.couch.ui.safeH
import cloud.samlo.couch.ui.safeHPx
import android.content.Context
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import cloud.samlo.couch.index.IndexText
import cloud.samlo.couch.ui.Focus
import cloud.samlo.couch.ui.FlatView
import cloud.samlo.couch.ui.Tokens
import cloud.samlo.couch.ui.Type
import cloud.samlo.couch.ui.dp
import cloud.samlo.couch.ui.dpf
import java.util.Locale
import kotlin.math.abs

/**
 * What a panel draws over the playing picture: a dark layer behind the cells, and on it the
 * cells, each section under its title (or, in a [paged] list, each section a tab), and a hint. As
 * in the Index list, the selection is one view that glides to the selected cell, and the list
 * glides by translation to keep it in sight, so moving never lays out.
 *
 * A [grid] panel spans the screen and lays each section out in its own way (pills, input cards,
 * app tiles; see [PanelRow.Style]); [neighbour] then gives the cell in each direction. Rows,
 * otherwise, in a column at one side ([end]), under tabs when [paged].
 */
@SuppressLint("ViewConstructor")
class PanelView(
    context: Context,
    private val rows: List<PanelRow>,
    hint: String,
    end: Boolean,
    private val grid: Boolean = false,
    private val paged: Boolean = false,
) : FrameLayout(context) {
    /** Each grid line's row indices, top to bottom. */
    private val lines = ArrayList<List<Int>>()
    /** Where each grid cell's middle is across the line, in dp, for moves up and down. */
    private val centre = FloatArray(rows.size)
    /** The row ranges of each page, one column of rows each; a plain panel has one. */
    private val pages = if (paged) sections(rows.map { it.item.section }) else listOf(rows.indices)
    private val columns = pages.map { LinearLayout(context).apply { orientation = LinearLayout.VERTICAL } }
    private val ringDrawables = HashMap<PanelRow.Style, android.graphics.drawable.Drawable>()
    /** Behind the cells: a row's plate with its marker. */
    private val plate = FlatView(context).apply {
        background = Focus.plate(context)
        visibility = INVISIBLE
    }
    /** Over the cells: the ring and glow around a pill, card or tile, whose own fills would hide it. */
    private val ring = FlatView(context).apply { visibility = INVISIBLE }
    /** The titles, rows and selection, moving as one. */
    private val track = FrameLayout(context)
    /** Shows as much of [track] as fits in the screen's safe area. */
    private val viewport = object : FrameLayout(context) {
        override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
            track.measure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED))
            // Every page takes the tallest one's height, so the tabs and hint never jump between pages.
            var tallest = track.measuredHeight
            val width = MeasureSpec.makeMeasureSpec(MeasureSpec.getSize(widthMeasureSpec), MeasureSpec.EXACTLY)
            columns.forEachIndexed { i, c ->
                if (i != page) {
                    c.measure(width, MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED))
                    tallest = maxOf(tallest, c.measuredHeight)
                }
            }
            val most = resources.displayMetrics.heightPixels - 2 * context.safeVPx() - context.dp(HINT_H) -
                (if (paged) context.dp(TABS_H) else 0)
            setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), tallest.coerceAtMost(most))
        }
    }
    val content = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
    private val tabs = ArrayList<LinearLayout>()
    private val tabLabels = ArrayList<IndexText>()
    private val tabLines = ArrayList<FlatView>()
    private var selected = -1
    private var hidden = false
    private var tabsFocused = false
    private var needsPlace = false

    /** The page showing, in a [paged] panel. */
    var page = 0
        private set

    /** Gets every key while the panel has focus; false lets it go on. */
    var onKey: ((KeyEvent) -> Boolean)? = null

    init {
        isFocusable = true
        val bg = Tokens.background and 0x00FFFFFF
        if (grid) {
            // The grid covers the screen: one even, nearly solid layer (what plays underneath, or
            // the Index, never reads through the text).
            addView(FlatView(context).apply { setBackgroundColor(bg or SCRIM_ALPHA) }, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        } else {
            // Solid as wide as the panel plus a margin, then a fade into the picture; the two
            // never overlap, so no pixel is blended twice.
            val solid = context.dp(PANEL_W + SCRIM_MARGIN) + context.safeHPx()
            val gravity = if (end) Gravity.END else Gravity.START
            addView(FlatView(context).apply { setBackgroundColor(bg or SCRIM_ALPHA) }, LayoutParams(solid, LayoutParams.MATCH_PARENT, gravity))
            addView(
                FlatView(context).apply {
                    background = GradientDrawable(
                        if (end) GradientDrawable.Orientation.RIGHT_LEFT else GradientDrawable.Orientation.LEFT_RIGHT,
                        intArrayOf(bg or SCRIM_ALPHA, bg),
                    )
                },
                LayoutParams(context.dp(SCRIM_FADE), LayoutParams.MATCH_PARENT, gravity).apply {
                    if (end) marginEnd = solid else marginStart = solid
                },
            )
        }
        if (grid) {
            val column = columns[0]
            sections(rows.map { it.item.section }).forEach { range ->
                val style = rows[range.first].style
                if (rows[range.first].item.section.isNotEmpty()) title(column, if (column.childCount == 0) 0 else context.dp(SECTION_GAP), rows[range.first].item.section)
                range.chunked(style.cols).forEach { line(column, it, style) }
            }
        } else {
            pages.forEachIndexed { i, range ->
                var section: String? = null
                range.forEach { index ->
                    val row = rows[index]
                    if (!paged && row.item.section != section) {
                        section = row.item.section
                        if (section!!.isNotEmpty()) title(columns[i], if (columns[i].childCount == 0) 0 else context.dp(SECTION_GAP), row.item.section)
                    }
                    columns[i].addView(row, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, context.dp(row.style.h)).apply {
                        bottomMargin = context.dp(row.style.gapY)
                    })
                }
            }
        }
        track.addView(plate, LayoutParams(0, 0))
        columns.forEachIndexed { i, c ->
            if (i != 0) c.visibility = GONE
            track.addView(c, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        }
        track.addView(ring, LayoutParams(0, 0))
        viewport.addView(track, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        if (paged) content.addView(tabStrip(), LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, context.dp(TAB_H)).apply {
            bottomMargin = context.dp(TABS_H - TAB_H)
        })
        content.addView(viewport, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        val hintView = IndexText(context, Type.LABEL, 500, Tokens.textMuted).apply { text = hint }
        content.addView(hintView, hintView.stack(LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
            marginStart = context.dp(15)
        }, top = context.dp(10)))
        val width = if (grid) LayoutParams.MATCH_PARENT else context.dp(PANEL_W)
        addView(content, LayoutParams(width, LayoutParams.WRAP_CONTENT, (if (end) Gravity.END else Gravity.START) or Gravity.CENTER_VERTICAL).apply {
            if (grid || end) rightMargin = context.safeHPx()
            if (grid || !end) leftMargin = context.safeHPx()
        })
        styleTabs()
    }

    /** The page names, the current one underlined; Left and Right change it while the strip has focus. */
    private fun tabStrip(): LinearLayout = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.BOTTOM
        pages.forEachIndexed { i, range ->
            val label = IndexText(context, Type.BODY, 600, Tokens.textMuted).apply { text = rows[range.first].item.section }
            val line = FlatView(context).apply {
                background = GradientDrawable().apply {
                    cornerRadius = context.dpf(1.5f)
                    setColor(Tokens.accent)
                }
                visibility = INVISIBLE
            }
            val tab = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                background = GradientDrawable().apply {
                    cornerRadius = context.dpf(Focus.ROW_RADIUS)
                    setColor(0)
                }
                setPadding(context.dp(12), 0, context.dp(12), 0)
                label.gravity = Gravity.CENTER
                addView(label, LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, 0, 1f))
                addView(line, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, context.dp(3)))
            }
            tabs.add(tab)
            tabLabels.add(label)
            tabLines.add(line)
            addView(tab, LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.MATCH_PARENT).apply {
                if (i > 0) marginStart = context.dp(8)
            })
        }
    }

    private fun styleTabs() {
        tabs.forEachIndexed { i, tab ->
            val current = i == page
            tabLabels[i].setTextColor(if (current) Tokens.textPrimary else Tokens.textMuted)
            tabLines[i].visibility = if (current) VISIBLE else INVISIBLE
            (tab.background as GradientDrawable).setColor(if (current && tabsFocused) Focus.PLATE else 0)
        }
    }

    /** One grid line: [indices] of one [style], left to right; equal widths when the style has none of its own. */
    private fun line(column: LinearLayout, indices: List<Int>, style: PanelRow.Style) {
        val line = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        val avail = context.canvasW() - 2f * context.safeH()
        val shared = (avail - (style.cols - 1) * style.gapX) / style.cols
        val cell = if (style.w > 0) style.w.toFloat() else shared
        for (c in 0 until (if (style.w > 0) indices.size else style.cols)) {
            val params = LinearLayout.LayoutParams(if (style.w > 0) context.dp(style.w) else 0, LayoutParams.MATCH_PARENT, if (style.w > 0) 0f else 1f).apply {
                if (c < style.cols - 1) marginEnd = context.dp(style.gapX)
            }
            val index = indices.getOrNull(c)
            if (index != null) centre[index] = c * (cell + style.gapX) + cell / 2
            line.addView(if (index != null) rows[index] else FlatView(context), params)
        }
        column.addView(line, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, context.dp(style.h)).apply {
            bottomMargin = context.dp(style.gapY)
        })
        lines.add(indices)
    }

    /** In a grid, the cell next to [index] across ([dx]) or the one nearest above or below it ([dy]); [index] itself at an edge. */
    fun neighbour(index: Int, dx: Int, dy: Int): Int {
        val at = lines.indexOfFirst { index in it }
        if (at < 0) return index
        if (dx != 0) return lines[at].getOrNull(lines[at].indexOf(index) + dx) ?: index
        val target = lines.getOrNull(at + dy) ?: return index
        return target[nearest(target.map { centre[it] }, centre[index])]
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean = onKey?.invoke(event) == true || super.dispatchKeyEvent(event)

    private fun title(column: LinearLayout, top: Int, text: String) {
        val view = IndexText(context, Type.LABEL, 700, Tokens.textMuted).apply {
            this.text = text.uppercase(Locale.getDefault())
            letterSpacing = 0.09f
        }
        column.addView(view, view.stack(LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
            marginStart = context.dp(if (grid) 2 else 15)
        }, top = top, bottom = context.dp(if (grid) 6 else 12)))
    }

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        super.onLayout(changed, left, top, right, bottom)
        // The first selection, and the first after a page change, wait for the rows to have places.
        if (selected >= 0 && (needsPlace || (selection().visibility != VISIBLE && !hidden))) {
            needsPlace = false
            if (!hidden) place(animate = false)
        }
    }

    private fun selection(): View = if (rows[selected].style == PanelRow.Style.ROW) plate else ring

    /** The page [index] is on, in a [paged] panel. */
    fun pageOf(index: Int): Int = pages.indexOfFirst { index in it }.coerceAtLeast(0)

    /** Shows page [to] (a tab); the selection waits for [select]. */
    fun showPage(to: Int) {
        if (to !in pages.indices || to == page) return
        columns[page].visibility = GONE
        columns[to].visibility = VISIBLE
        page = to
        track.animate().cancel()
        track.translationY = 0f
        plate.visibility = INVISIBLE
        ring.visibility = INVISIBLE
        needsPlace = true
        styleTabs()
    }

    /** Moves focus to the tab strip, or back to the rows. */
    fun focusTabs(on: Boolean) {
        if (!paged || tabsFocused == on) return
        tabsFocused = on
        hidden = on
        if (on) {
            plate.visibility = INVISIBLE
            ring.visibility = INVISIBLE
            rows.getOrNull(selected)?.chosen = false
        } else {
            rows.getOrNull(selected)?.chosen = true
            needsPlace = true
        }
        styleTabs()
        if (!on) requestLayout()
    }

    fun select(index: Int) {
        if (index !in rows.indices) return
        if (paged) showPage(pageOf(index))
        if (index == selected && !needsPlace) {
            if (!tabsFocused) rows[index].chosen = true
            return
        }
        val moved = index != selected
        selected = index
        rows.forEachIndexed { i, row -> row.chosen = i == index && !tabsFocused }
        if (tabsFocused) return
        if (needsPlace || isLayoutRequested || !isLaidOut) {
            needsPlace = true
            return
        }
        if (moved) place(animate = selection().visibility == VISIBLE)
    }

    /** Marks the cell with [key] as what is on the screen now; no cell when null or unmatched. */
    fun mark(key: String?) = rows.forEach { it.now = it.item.key == key }

    /** Moves the selection to the selected row, scrolling so a couple of rows stay visible above it. */
    private fun place(animate: Boolean) {
        val row = rows[selected]
        var x = 0f
        var y = 0f
        var v: View = row
        while (v !== track) {
            x += v.left
            y += v.top
            v = v.parent as View
        }
        val show: FlatView
        val other: FlatView
        if (row.style == PanelRow.Style.ROW) {
            show = plate
            other = ring
        } else {
            show = ring
            other = plate
            val look = ringDrawables.getOrPut(row.style) { Focus.tileRing(context, row.style.radius) }
            if (show.background !== look) show.background = look
        }
        other.visibility = INVISIBLE
        val first = show.visibility != VISIBLE
        if (show.layoutParams.width != row.width || show.layoutParams.height != row.height) {
            show.layoutParams = show.layoutParams.apply {
                width = row.width
                height = row.height
            }
        }
        val room = (track.height - viewport.height).coerceAtLeast(0).toFloat()
        val scroll = -(y - context.dp(row.style.pitch * ROWS_ABOVE)).coerceIn(0f, room)
        if (!animate || first) {
            show.animate().cancel()
            track.animate().cancel()
            show.translationX = x
            show.translationY = y
            track.translationY = scroll
            show.visibility = VISIBLE
            return
        }
        show.animate().translationX(x).translationY(y).setDuration(Tokens.GLIDE_MS).setInterpolator(Tokens.ease).start()
        track.animate().translationY(scroll).setDuration(Tokens.GLIDE_MS).setInterpolator(Tokens.ease).start()
    }

    companion object {
        const val PANEL_W = 440
        /** Nearly solid, so nothing under the panel reads through its text. */
        const val SCRIM_ALPHA = 0xF5000000.toInt()
        /** A side panel's solid scrim extends this far past it, then fades over [SCRIM_FADE]. */
        const val SCRIM_MARGIN = 40
        const val SCRIM_FADE = 80
        const val SECTION_GAP = 14
        /** The hint under the list, with its gap. */
        const val HINT_H = 30
        const val ROWS_ABOVE = 2
        /** A tab, and the tab strip with the gap under it. */
        const val TAB_H = 44
        const val TABS_H = 54

        /** Runs of the same section in [sections], as index ranges, in order. */
        fun sections(sections: List<String>): List<IntRange> {
            val out = ArrayList<IntRange>()
            var start = 0
            for (i in 1..sections.size) {
                if (i == sections.size || sections[i] != sections[start]) {
                    out.add(start until i)
                    start = i
                }
            }
            return out
        }

        /** The index of the centre in [centres] closest to [x]; the first of two equally close. */
        fun nearest(centres: List<Float>, x: Float): Int = centres.indices.minByOrNull { abs(centres[it] - x) } ?: 0
    }
}
