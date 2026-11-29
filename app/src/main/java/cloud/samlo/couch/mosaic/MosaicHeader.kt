package cloud.samlo.couch.mosaic

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.drawable.Animatable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextClock
import cloud.samlo.couch.R
import cloud.samlo.couch.data.WeatherNow
import cloud.samlo.couch.hass.HomeAssistant
import cloud.samlo.couch.index.HomeRow
import cloud.samlo.couch.index.IndexText
import cloud.samlo.couch.ui.Fonts
import cloud.samlo.couch.ui.GodBadge
import cloud.samlo.couch.ui.InputChip
import cloud.samlo.couch.ui.Tokens
import cloud.samlo.couch.ui.Type
import cloud.samlo.couch.ui.UpdateChip
import cloud.samlo.couch.ui.appear
import cloud.samlo.couch.ui.dp
import cloud.samlo.couch.data.Prefs

/**
 * The Mosaic's top row, [MosaicLayout.HEADER_H] tall: the clock and the animated weather on the
 * left; on the right the update chip, an input offer and the godmode badge, then the Home Assistant
 * pills. Chips take room before pills do: the pills shown are as many as fit between the weather and
 * the chips ([HomeRow.fitCount]).
 */
@SuppressLint("ViewConstructor")
class MosaicHeader(context: Context, private val layout: MosaicLayout, onUpdate: () -> Unit) : FrameLayout(context) {
    val inputOffer = InputChip(context)
    val update = UpdateChip(context).apply { setOnClickListener { onUpdate() } }
    val god = GodBadge(context, Type.CAPTION)
    val homeRow = HomeRow(context, HomeAssistant(Prefs.of(context)), big = true)

    private val clock = TextClock(context).apply {
        typeface = Fonts.hanken(context, 800)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, CLOCK_SP)
        setTextColor(Tokens.textPrimary)
        includeFontPadding = false
        letterSpacing = -0.02f
        fontFeatureSettings = "tnum"
        maxLines = 1
        format12Hour = CLOCK_12
        format24Hour = CLOCK_24
    }
    private val weatherIcon = ImageView(context)
    private val temperature = IndexText(context, TEMP_SP, 800, Tokens.textPrimary).apply { letterSpacing = -0.02f }
    private val high = IndexText(context, Type.CAPTION, 500, Tokens.textMuted)
    private val low = IndexText(context, Type.CAPTION, 500, Tokens.textMuted)
    private val weather = LinearLayout(context).apply {
        gravity = Gravity.CENTER_VERTICAL
        visibility = GONE
        clipChildren = false
    }
    private val left = LinearLayout(context).apply {
        gravity = Gravity.CENTER_VERTICAL
        clipChildren = false
    }
    private val chips = LinearLayout(context).apply { gravity = Gravity.CENTER_VERTICAL }

    /** Set once the first paint is done: the weather then fades in instead of popping. */
    var animate = false
    private var animating = false

    init {
        clipChildren = false
        clipToPadding = false
        left.addView(clock)
        // Meteocons leave a margin around the drawing, so the 60dp box overhangs the row.
        weather.addView(weatherIcon, LinearLayout.LayoutParams(context.dp(WEATHER_BOX), context.dp(WEATHER_BOX)).apply {
            topMargin = -context.dp(WEATHER_BOX - MosaicLayout.HEADER_H) / 2
            bottomMargin = topMargin
        })
        weather.addView(temperature, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        val range = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            addView(high)
            addView(low)
        }
        weather.addView(range, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { marginStart = context.dp(8) })
        left.addView(weather, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { marginStart = context.dp(10) })
        addView(left, LayoutParams(LayoutParams.WRAP_CONTENT, context.dp(MosaicLayout.HEADER_H), Gravity.START).apply { leftMargin = context.dp(layout.margin) })

        chips.addView(inputOffer, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, context.dp(CHIP_H)).apply { marginEnd = context.dp(CHIP_GAP) })
        chips.addView(update, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, context.dp(CHIP_H)).apply { marginEnd = context.dp(CHIP_GAP) })
        chips.addView(god, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { marginEnd = context.dp(CHIP_GAP) })
        val right = LinearLayout(context).apply {
            gravity = Gravity.CENTER_VERTICAL
            clipChildren = false
            addView(chips)
            addView(homeRow, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        }
        // The row carries a ring-sized margin of its own, so it sits that much further right.
        addView(right, LayoutParams(LayoutParams.WRAP_CONTENT, context.dp(MosaicLayout.HEADER_H + 2 * Tokens.RING_INSET), Gravity.END).apply {
            rightMargin = context.dp(layout.margin - Tokens.RING_INSET)
            topMargin = -context.dp(Tokens.RING_INSET)
        })
        clipChildren = false
    }

    /** What the pills may take: the width between the weather and the right margin, less the chips. */
    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val width = MeasureSpec.getSize(widthMeasureSpec)
        if (homeRow.visibility == VISIBLE) {
            val unbounded = MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED)
            left.measure(unbounded, unbounded)
            chips.measure(unbounded, unbounded)
            val ring = context.dp(Tokens.RING_INSET)
            val used = context.dp(layout.margin) + left.measuredWidth + context.dp(PILLS_GAP) + chips.measuredWidth + context.dp(layout.margin)
            homeRow.fitCount((width - used + 2 * ring).coerceAtLeast(0))
        }
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
    }

    /** 24 hour or 12 hour, as set in Customize. */
    fun setClock24h(on: Boolean) {
        val format = if (on) CLOCK_24 else CLOCK_12
        clock.format12Hour = format
        clock.format24Hour = format
    }

    fun showWeather(now: WeatherNow?) {
        if (now == null) {
            weather.appear(false, animate)
            return
        }
        weatherIcon.setImageResource(now.icon)
        if (animating) (weatherIcon.drawable as? Animatable)?.start()
        temperature.text = context.getString(R.string.weather_temperature, now.temperature)
        high.text = context.getString(R.string.weather_max, now.high)
        low.text = context.getString(R.string.weather_min, now.low)
        weather.appear(true, animate)
    }

    /** The weather icon moves while the home screen is showing. */
    fun animateWeather(on: Boolean) {
        animating = on
        (weatherIcon.drawable as? Animatable)?.let { if (on) it.start() else it.stop() }
    }

    /** What the D-pad can reach up here, left to right: the chips showing, then the pills. */
    fun focusables(): List<View> =
        listOf<View>(inputOffer, update).filter { it.visibility == VISIBLE && it.isAttachedToWindow } + homeRow.pills()

    private companion object {
        const val CLOCK_24 = "HH:mm"
        const val CLOCK_12 = "h:mm"
        const val CLOCK_SP = 40f
        const val TEMP_SP = 30f
        const val WEATHER_BOX = 60
        const val CHIP_H = 32
        const val CHIP_GAP = 12
        /** Between the weather and the first thing on the right. */
        const val PILLS_GAP = 24
    }
}
