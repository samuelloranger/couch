package cloud.samlo.couch.ui

import android.content.Context
import android.content.res.Configuration
import cloud.samlo.couch.data.Prefs
import kotlin.math.roundToInt

/**
 * The interface size: Couch draws its whole UI at a lower density than the TV's, so more fits on
 * screen without touching the TV's resolution. It is per TV (screens differ in size), so it lives
 * in preferences rather than in the config shared between TVs, and it can be read before any view
 * exists.
 *
 * At 85% on a 1080p TV at 320 dpi the density becomes 272 dpi and the canvas grows from 960x540dp
 * to about 1129x635dp; every dp and sp draws smaller by the same factor, text included.
 */
object UiScale {
    const val DEFAULT = 85

    /** The choices, largest interface first. */
    val CHOICES = listOf(100, 90, 85)

    const val KEY = "ui:scale"

    /** The stored percentage; anything unknown falls back to [DEFAULT]. */
    fun percent(context: Context): Int = normalize(Prefs.of(context).getInt(KEY, DEFAULT))

    fun set(context: Context, percent: Int) {
        Prefs.of(context).edit().putInt(KEY, normalize(percent)).apply()
    }

    /** [percent] when it is one of the choices, [DEFAULT] otherwise. */
    fun normalize(percent: Int): Int = if (percent in CHOICES) percent else DEFAULT

    /**
     * [base] with its density lowered to the chosen size: the canvas grows in dp by the same factor
     * while the pixels stay the TV's. 100% returns [base] untouched, so the default interface looks
     * exactly as it did.
     */
    fun wrap(base: Context): Context {
        val percent = percent(base)
        if (percent == 100) return base
        val metrics = base.resources.displayMetrics
        val conf = Configuration(base.resources.configuration)
        conf.densityDpi = density(metrics.densityDpi, percent)
        conf.screenWidthDp = widthDp(metrics.widthPixels, conf.densityDpi)
        conf.screenHeightDp = widthDp(metrics.heightPixels, conf.densityDpi)
        // A TV is wide: the smaller side is what Android calls the smallest width.
        conf.smallestScreenWidthDp = minOf(conf.screenWidthDp, conf.screenHeightDp)
        return base.createConfigurationContext(conf)
    }

    /** The density, in dpi, [baseDpi] draws at [percent]. */
    fun density(baseDpi: Int, percent: Int): Int = (baseDpi * normalize(percent) / 100f).roundToInt().coerceAtLeast(1)

    /** How many dp [px] pixels hold at [density] dpi (a width or a height). */
    fun widthDp(widthPx: Int, density: Int): Int = (widthPx * 160f / density).roundToInt()
}
