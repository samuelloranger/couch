package cloud.samlo.couch.settings

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import cloud.samlo.couch.R
import cloud.samlo.couch.ui.Focus
import cloud.samlo.couch.ui.Fonts
import cloud.samlo.couch.ui.Tokens
import cloud.samlo.couch.ui.Type
import cloud.samlo.couch.ui.dp
import cloud.samlo.couch.ui.dpf

/**
 * What the detail column of Customize shows for the focused row: the value itself, drawn large and
 * named. Each row builds its own view once; the column only swaps which one is visible, so a focus
 * move changes no layout.
 */

/** Children wrapped onto as many lines as the width needs. */
class Flow(context: Context, private val gap: Int) : ViewGroup(context) {
    override fun onMeasure(widthSpec: Int, heightSpec: Int) {
        val limit = MeasureSpec.getSize(widthSpec)
        var x = 0
        var y = 0
        var line = 0
        for (i in 0 until childCount) {
            val child = getChildAt(i)
            measureChild(child, MeasureSpec.makeMeasureSpec(limit, MeasureSpec.AT_MOST), heightSpec)
            if (x > 0 && x + child.measuredWidth > limit) {
                x = 0
                y += line + gap
                line = 0
            }
            x += child.measuredWidth + gap
            line = maxOf(line, child.measuredHeight)
        }
        setMeasuredDimension(limit, y + line)
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        val limit = r - l
        var x = 0
        var y = 0
        var line = 0
        for (i in 0 until childCount) {
            val child = getChildAt(i)
            if (x > 0 && x + child.measuredWidth > limit) {
                x = 0
                y += line + gap
                line = 0
            }
            child.layout(x, y, x + child.measuredWidth, y + child.measuredHeight)
            x += child.measuredWidth + gap
            line = maxOf(line, child.measuredHeight)
        }
    }
}

/** Every option of a choice side by side, the current one lit. */
@SuppressLint("ViewConstructor")
class OptionChips(context: Context, labels: List<String>) : LinearLayout(context) {
    private val cells = labels.map { label ->
        TextView(context).apply {
            text = label
            textSize = Type.BODY
            maxLines = 1
            gravity = Gravity.CENTER
            setPadding(context.dp(16), 0, context.dp(16), 0)
        }
    }

    init {
        val flow = Flow(context, context.dp(8))
        cells.forEach { flow.addView(it, LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, context.dp(CHIP_H))) }
        addView(flow, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
    }

    fun select(index: Int) = cells.forEachIndexed { i, cell ->
        val on = i == index
        cell.background = GradientDrawable().apply {
            cornerRadius = context.dpf(CHIP_H / 2f)
            setColor(if (on) Tokens.textPrimary else Tokens.surface)
        }
        cell.setTextColor(if (on) Tokens.background else Tokens.textMuted)
        cell.typeface = Fonts.hanken(context, if (on) 600 else 500)
    }

    private companion object {
        const val CHIP_H = 36
    }
}

/** The accent colours as named dots with a live preview of what the accent paints. */
@SuppressLint("ViewConstructor")
class NamedSwatches(context: Context, private val colors: List<Int>, names: List<String>) : LinearLayout(context) {
    private val dots = colors.map { View(context) }
    private val labels = names.map {
        TextView(context).apply {
            text = it
            textSize = Type.LABEL
            typeface = Fonts.hanken(context, 500)
            gravity = Gravity.CENTER
            maxLines = 1
        }
    }
    private val card = android.widget.FrameLayout(context).apply {
        // A card's art and title, drawn as plain shapes: only its ring and glow are the accent's.
        addView(View(context).apply { background = GradientDrawable().apply { cornerRadius = context.dpf(8f); setColor(Tokens.surfaceFocused) } },
            android.widget.FrameLayout.LayoutParams(context.dp(34), context.dp(34)).apply { leftMargin = context.dp(16); topMargin = context.dp(16) })
        addView(View(context).apply { background = GradientDrawable().apply { cornerRadius = context.dpf(3f); setColor(Tokens.surfaceFocused) } },
            android.widget.FrameLayout.LayoutParams(context.dp(80), context.dp(8)).apply { leftMargin = context.dp(16); topMargin = context.dp(66) })
    }
    private val fill = View(context)

    init {
        orientation = VERTICAL
        val row = LinearLayout(context).apply { orientation = HORIZONTAL }
        dots.forEachIndexed { i, dot ->
            val cell = LinearLayout(context).apply {
                orientation = VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                addView(dot, LayoutParams(context.dp(DOT), context.dp(DOT)))
                addView(labels[i], LayoutParams(context.dp(DOT + 12), ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = context.dp(6) })
            }
            row.addView(cell, LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        }
        addView(row, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        addView(TextView(context).apply {
            setText(R.string.preview_label)
            textSize = Type.LABEL
            letterSpacing = 0.06f
            typeface = Fonts.hanken(context, 600)
            setTextColor(Tokens.textMuted)
        }, LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = context.dp(28) })
        val preview = LinearLayout(context).apply { gravity = Gravity.CENTER_VERTICAL }
        preview.addView(card, LayoutParams(context.dp(164), context.dp(92)))
        val bar = LinearLayout(context).apply { orientation = VERTICAL }
        val track = android.widget.FrameLayout(context).apply {
            background = GradientDrawable().apply { cornerRadius = context.dpf(2f); setColor(Tokens.graphicIdle) }
            addView(fill, android.widget.FrameLayout.LayoutParams(context.dp(110), context.dp(4)))
        }
        bar.addView(track, LayoutParams(context.dp(180), context.dp(4)))
        bar.addView(TextView(context).apply {
            setText(R.string.preview_progress)
            textSize = Type.LABEL
            typeface = Fonts.hanken(context, 500)
            setTextColor(Tokens.textMuted)
        }, LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = context.dp(8) })
        preview.addView(bar, LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginStart = context.dp(24) })
        addView(preview, LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = context.dp(10) })
    }

    fun select(index: Int) {
        dots.forEachIndexed { i, dot -> dot.background = dot(colors[i], i == index) }
        labels.forEachIndexed { i, label -> label.setTextColor(if (i == index) Tokens.textPrimary else Tokens.textMuted) }
        // The preview paints with the accent as it is now, so it follows a change at once.
        card.background = Focus.tileRing(context, 6f, Tokens.surface)
        fill.background = GradientDrawable().apply { cornerRadius = context.dpf(2f); setColor(Tokens.accent) }
    }

    private fun dot(color: Int, on: Boolean): Drawable {
        val fill = oval(color)
        val inset = context.dp(5)
        if (!on) return LayerDrawable(arrayOf(fill)).apply { setLayerInset(0, inset, inset, inset, inset) }
        // A light ring, a dark gap, then the colour: readable around White too.
        return LayerDrawable(arrayOf(oval(Tokens.textPrimary), oval(Tokens.background), fill)).apply {
            val gap = context.dp(2)
            setLayerInset(1, gap, gap, gap, gap)
            setLayerInset(2, gap * 2, gap * 2, gap * 2, gap * 2)
        }
    }

    private fun oval(color: Int) = GradientDrawable().apply {
        shape = GradientDrawable.OVAL
        setColor(color)
    }

    private companion object {
        const val DOT = 52
    }
}

/** A value or state drawn large, with the switch beside it for an on/off row. */
@SuppressLint("ViewConstructor")
class ValueDetail(context: Context, withSwitch: Boolean) : LinearLayout(context) {
    private val switch = if (withSwitch) SwitchView(context) else null
    private val text = TextView(context).apply {
        textSize = Type.HEADING
        typeface = Fonts.hanken(context, 500)
        setTextColor(Tokens.textPrimary)
    }

    init {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        switch?.let { addView(it, LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginEnd = context.dp(16) }) }
        addView(text)
    }

    fun show(value: String, on: Boolean = false) {
        text.text = value
        switch?.on = on
    }
}
