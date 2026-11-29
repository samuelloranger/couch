package cloud.samlo.couch.ui

import android.content.Context
import kotlin.math.roundToInt

/**
 * The canvas Couch lays out on, in dp. It is 960x540 on a 1080p TV at the default density, and
 * larger when the interface is drawn smaller (see the interface size setting), so layouts read
 * these instead of assuming 960x540.
 */
fun Context.canvasW(): Int = (resources.displayMetrics.widthPixels / resources.displayMetrics.density).roundToInt()

fun Context.canvasH(): Int = (resources.displayMetrics.heightPixels / resources.displayMetrics.density).roundToInt()

/** The overscan-safe margins: 5% of the canvas on each side (48x27 dp on the 960x540 canvas). */
fun Context.safeH(): Int = canvasW() * 5 / 100

fun Context.safeV(): Int = canvasH() * 5 / 100

/** [safeH] and [safeV] in pixels, for margins and padding. */
fun Context.safeHPx(): Int = dp(safeH())

fun Context.safeVPx(): Int = dp(safeV())
