package cloud.samlo.couch.remote

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.view.Gravity
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import cloud.samlo.couch.data.Tile
import cloud.samlo.couch.hass.HassDevice
import cloud.samlo.couch.index.HomeIcons
import cloud.samlo.couch.index.HomePill
import cloud.samlo.couch.index.HomeStatus
import cloud.samlo.couch.index.IndexText
import cloud.samlo.couch.index.IndexTokens
import cloud.samlo.couch.ui.FlatView
import cloud.samlo.couch.ui.Tokens
import cloud.samlo.couch.ui.Type
import cloud.samlo.couch.ui.dp
import cloud.samlo.couch.ui.dpf

/**
 * One cell of a panel, drawn as what it is: a [Style.ROW] like a line of the Index list (settings),
 * a [Style.PILL] like the Home Assistant row's pills (a device, its state on the right), a
 * [Style.CARD] like an input card of the Index (brand colour, port underneath) or a [Style.TILE]
 * (an app's icon over its name). The item's detail (a value, a state) is read by [refresh].
 * Selecting a row only swaps colours; the plate or ring around it belongs to [PanelView], which
 * glides it, so a move never lays out.
 */
@SuppressLint("ViewConstructor")
class PanelRow(context: Context, val item: PanelItem, val style: Style = Style.ROW) : FrameLayout(context) {
    /** A cell's size and where it sits in a grid, in dp; a [w] of 0 shares the line with its neighbours. */
    enum class Style(val h: Int, val w: Int, val gapX: Int, val gapY: Int, val cols: Int) {
        ROW(IndexTokens.ROW_H, 0, 0, IndexTokens.ROW_PITCH - IndexTokens.ROW_H, 1),
        PILL(44, 0, 6, 6, 3),
        CARD(72, 168, 12, 12, 4),
        TILE(66, 112, 12, 10, 7);

        val pitch: Int get() = h + gapY

        /** Rounded as the Index's own pills (full height), cards and tiles. */
        val radius: Float get() = when (this) {
            ROW -> 6f
            PILL -> h / 2f
            else -> 10f
        }

        companion object {
            /** In a grid each kind of item has its own look; a list is all rows. */
            fun of(item: PanelItem, grid: Boolean): Style = if (!grid) ROW else when (item.icon) {
                is PanelItem.Icon.Home -> PILL
                is PanelItem.Icon.Input -> CARD
                is PanelItem.Icon.App -> TILE
                else -> ROW
            }
        }
    }

    private val unplugged = item.dimmed
    private val nameIdle = when (style) {
        Style.CARD -> Color.WHITE
        Style.PILL -> IndexTokens.pillText
        else -> Tokens.textMuted
    }.let { if (unplugged) fade(it) else it }
    private val nameFocus = (if (style == Style.CARD) Color.WHITE else Tokens.textPrimary).let { if (unplugged) fade(it) else it }

    private val name = IndexText(
        context,
        when (style) {
            Style.ROW -> Type.HEADING
            Style.PILL, Style.CARD -> Type.BODY
            Style.TILE -> Type.LABEL
        },
        if (style == Style.CARD) 700 else 600,
        nameIdle,
    ).apply {
        if (style == Style.ROW) letterSpacing = -0.015f
        if (style == Style.CARD) {
            maxLines = 2
        } else {
            maxLines = 1
        }
        ellipsize = TextUtils.TruncateAt.END
        text = item.label
    }
    private val port = IndexText(
        context,
        if (style == Style.ROW) Type.BODY else Type.LABEL,
        if (style == Style.CARD) 500 else 600,
        Tokens.textMuted,
    ).apply { maxLines = 1 }

    /** A Home Assistant device's icon, redrawn on [refresh]. */
    private var home: ImageView? = null
    private var face: GradientDrawable? = null

    // A settings row's value flanked by arrows, with a bar for a number, while it can be changed.
    private val left = arrow("◀")
    private val right = arrow("▶")
    private var fill: FlatView? = null
    private val barW = context.dp(BAR_W)

    /** Marks what is on the screen now (the input or app in front). */
    private val dot = FlatView(context).apply {
        background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(if (style == Style.CARD) Color.WHITE else Tokens.accent)
        }
        visibility = INVISIBLE
    }

    var now = false
        set(value) {
            field = value
            dot.visibility = if (value) VISIBLE else INVISIBLE
        }

    /** Held OK: Left and Right change the value, shown between arrows. */
    var adjusting = false

    var chosen = false
        set(value) {
            if (field == value) return
            field = value
            colour()
        }

    init {
        when (style) {
            Style.ROW -> row()
            Style.PILL -> pill()
            Style.CARD -> card()
            Style.TILE -> tile()
        }
        val d = context.dp(DOT)
        val gap = context.dp(7)
        addView(dot, LayoutParams(d, d, if (style == Style.CARD) Gravity.END or Gravity.BOTTOM else Gravity.END or Gravity.TOP).apply {
            marginEnd = gap
            if (style == Style.CARD) bottomMargin = gap else topMargin = gap
        })
        refresh()
        colour()
    }

    /** Reads the item's detail again, after OK changed it in place. */
    fun refresh() {
        val detail = item.detail().orEmpty()
        port.text = if (adjusting && style != Style.ROW) "◀  $detail  ▶" else detail
        fraction()
        val icon = item.icon as? PanelItem.Icon.Home
        if (icon == null) {
            colour()
            return
        }
        val d = icon.state()
        val offline = !icon.reachable() || d?.available == false
        val on = !offline && d?.on == true
        port.setTextColor(stateColour(d, icon.reachable()))
        home?.apply {
            setImageResource(HomeIcons.of(icon.id, on))
            val tint = when {
                offline -> IndexTokens.hours
                on && d?.isLight == true -> HomePill.GOLD
                on -> Tokens.accent
                else -> Tokens.textMuted
            }
            setColorFilter(tint)
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(if (on) (tint and 0x00FFFFFF) or 0x2E000000 else Tokens.surfaceFocused)
            }
        }
    }

    private fun stateColour(d: HassDevice?, reachable: Boolean): Int {
        val c = HomeStatus.color(d, reachable, dimming = adjusting)
        // Plain "off" reads as muted text; the state that matters keeps its own colour.
        return if (c == Tokens.textMuted && chosen) Tokens.textMutedFocused else c
    }

    /** Text and fill for the current selection; the cell's size never changes. */
    private fun colour() {
        name.setTextColor(if (chosen) nameFocus else nameIdle)
        when (style) {
            Style.ROW -> {
                port.setTextColor(if (chosen) Tokens.accent else Tokens.textMuted)
                val live = chosen && (item.adjust != null || adjusting)
                left.visibility = if (live) VISIBLE else INVISIBLE
                right.visibility = if (live) VISIBLE else INVISIBLE
                (fill?.background as? GradientDrawable)?.setColor(if (chosen) Tokens.accent else Tokens.textMuted)
            }
            Style.PILL, Style.TILE -> {
                face?.setColor(if (chosen) Tokens.surfaceFocused else Tokens.surface)
                if (style == Style.PILL) {
                    val icon = item.icon as? PanelItem.Icon.Home
                    if (icon != null) port.setTextColor(stateColour(icon.state(), icon.reachable()))
                }
            }
            Style.CARD -> port.setTextColor(
                if (unplugged) Tokens.warning else if (chosen) Color.WHITE else fade(Color.WHITE, 0xC7),
            )
        }
        // An unplugged input or a lost device says why in the warning colour, at full strength.
        if (unplugged && style != Style.CARD) port.setTextColor(Tokens.warning)
    }

    private fun fraction() {
        val f = item.fraction() ?: return
        val width = (barW * f.coerceIn(0f, 1f)).toInt().coerceAtLeast(if (f > 0f) context.dp(2) else 0)
        fill?.let {
            if (it.layoutParams.width != width) {
                it.layoutParams = it.layoutParams.apply { this.width = width }
            }
        }
    }

    private fun arrow(glyph: String) = IndexText(context, Type.LABEL, 600, Tokens.accent).apply {
        text = glyph
        visibility = INVISIBLE
    }

    // The settings list: icon slot, name, then ◀ bar value ▶ on the right.
    private fun row() {
        val slot = FrameLayout(context)
        when (val icon = item.icon) {
            is PanelItem.Icon.Input -> slot.addView(inputIcon(context, icon.tile), LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
            is PanelItem.Icon.Glyph -> slot.addView(glyph(context, icon.res), LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
            is PanelItem.Icon.Home -> {
                val size = context.dp(IndexTokens.ICON)
                home = homeView()
                slot.addView(home, LayoutParams(size, size, Gravity.CENTER))
            }
            is PanelItem.Icon.App -> {
                val size = context.dp(IndexTokens.ICON)
                slot.addView(ImageView(context).apply { setImageBitmap(icon.bitmap) }, LayoutParams(size, size, Gravity.CENTER))
            }
            PanelItem.Icon.None -> Unit
        }
        val line = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(context.dp(15), 0, context.dp(13), 0)
        }
        if (item.icon != PanelItem.Icon.None) {
            line.addView(slot, LinearLayout.LayoutParams(context.dp(SLOT_W), context.dp(IndexTokens.ICON)).apply { marginEnd = context.dp(12) })
        }
        line.addView(name, LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
        line.addView(left, LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply { marginStart = context.dp(8) })
        if (item.fraction() != null) {
            val track = FrameLayout(context)
            track.addView(FlatView(context).apply { background = rounded(Tokens.graphicIdle) }, LayoutParams(barW, context.dp(BAR_H)))
            fill = FlatView(context).apply { background = rounded(Tokens.textMuted) }
            track.addView(fill, LayoutParams(0, context.dp(BAR_H)))
            line.addView(track, LinearLayout.LayoutParams(barW, context.dp(BAR_H)).apply { marginStart = context.dp(8) })
        }
        line.addView(port, LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply { marginStart = context.dp(8) })
        line.addView(right, LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply { marginStart = context.dp(8) })
        addView(line, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
    }

    // A Home Assistant device: round icon, name, state at the right edge so neither is cut for the other.
    private fun pill() {
        background()
        val size = context.dp(PILL_ICON)
        home = homeView()
        val line = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(context.dp(8), 0, context.dp(16), 0)
            addView(home, LinearLayout.LayoutParams(size, size))
            addView(name, LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = context.dp(8) })
            addView(port, LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply { marginStart = context.dp(8) })
        }
        addView(line, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
    }

    // An input: its brand colour, name on top, port under it.
    private fun card() {
        val tile = (item.icon as? PanelItem.Icon.Input)?.tile
        val base = tile?.cardColor ?: Tokens.surface
        face = GradientDrawable().apply {
            cornerRadius = context.dpf(style.radius)
            setColor(if (unplugged) subdued(base) else base)
        }
        background = face
        clipToOutline = true
        tile?.banner?.let { bitmap ->
            addView(ImageView(context).apply {
                scaleType = ImageView.ScaleType.CENTER_CROP
                setImageBitmap(bitmap)
                if (unplugged) alpha = 0.6f
            }, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
            // Text over a picture needs a floor to read from.
            addView(FlatView(context).apply {
                background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(0x00000000, 0x99000000.toInt()))
            }, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        }
        val text = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(context.dp(12), context.dp(8), context.dp(12), context.dp(8))
            addView(name, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f))
            addView(port, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        }
        addView(text, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        if (tile?.banner == null && tile != null && tile.iconRes != 0) {
            val size = context.dp(CARD_ICON)
            addView(ImageView(context).apply {
                setImageResource(tile.iconRes)
                setColorFilter(Color.WHITE)
                alpha = if (unplugged) 0.6f else 0.9f
            }, LayoutParams(size, size, Gravity.END or Gravity.TOP).apply {
                topMargin = context.dp(8)
                marginEnd = context.dp(10)
            })
            (name.layoutParams as? LinearLayout.LayoutParams)?.marginEnd = size
        }
    }

    // An app: its icon over its name.
    private fun tile() {
        background()
        val icon = item.icon as? PanelItem.Icon.App
        val size = context.dp(TILE_ICON)
        val column = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(context.dp(6), 0, context.dp(6), 0)
            addView(ImageView(context).apply {
                setImageBitmap(icon?.bitmap)
                if (unplugged) alpha = 0.6f
            }, LinearLayout.LayoutParams(size, size))
            name.gravity = Gravity.CENTER
            addView(name, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply { topMargin = context.dp(4) })
        }
        addView(column, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
    }

    private fun background() {
        face = GradientDrawable().apply {
            cornerRadius = context.dpf(style.radius)
            setColor(Tokens.surface)
        }
        background = face
        clipToOutline = true
    }

    private fun homeView() = ImageView(context).apply {
        val pad = context.dp(5)
        setPadding(pad, pad, pad, pad)
        scaleType = ImageView.ScaleType.FIT_CENTER
    }

    private fun rounded(color: Int) = GradientDrawable().apply {
        cornerRadius = context.dpf(BAR_H / 2f)
        setColor(color)
    }

    private fun glyph(context: Context, res: Int) = ImageView(context).apply {
        background = GradientDrawable().apply {
            cornerRadius = context.dpf(ICON_RADIUS)
            setColor(Tokens.surface)
        }
        val pad = context.dp(6)
        setPadding(pad, pad, pad, pad)
        scaleType = ImageView.ScaleType.FIT_CENTER
        setImageResource(res)
        setColorFilter(Tokens.textPrimary)
    }

    private fun inputIcon(context: Context, tile: Tile) = ImageView(context).apply {
        background = GradientDrawable().apply {
            cornerRadius = context.dpf(ICON_RADIUS)
            setColor(tile.cardColor ?: Tokens.surface)
        }
        val pad = context.dp(if (tile.iconWide) 3 else 6)
        setPadding(pad, pad, pad, pad)
        scaleType = ImageView.ScaleType.FIT_CENTER
        when {
            tile.banner != null -> {
                setPadding(0, 0, 0, 0)
                scaleType = ImageView.ScaleType.CENTER_CROP
                clipToOutline = true
                setImageBitmap(tile.banner)
            }
            tile.iconRes != 0 -> {
                setImageResource(tile.iconRes)
                setColorFilter(Tokens.textPrimary)
            }
        }
    }

    companion object {
        /** 16:9 like the input cards on the home screen, so brand colours read the same. */
        const val SLOT_W = 52
        const val ICON_RADIUS = 6f
        const val PILL_ICON = 28
        const val TILE_ICON = 34
        const val CARD_ICON = 22
        const val DOT = 6
        const val BAR_W = 64
        const val BAR_H = 6

        /** [color] at [alpha] (70% by default), for what is there but out of reach. */
        fun fade(color: Int, alpha: Int = 0xB3): Int = (color and 0x00FFFFFF) or (alpha shl 24)

        /** A card colour of an input with nothing plugged in: less saturated and a little darker. */
        fun subdued(color: Int): Int {
            val hsv = FloatArray(3)
            Color.colorToHSV(color, hsv)
            hsv[1] *= 0.45f
            hsv[2] *= 0.8f
            return Color.HSVToColor(hsv)
        }
    }
}
