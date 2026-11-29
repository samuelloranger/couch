package cloud.samlo.couch.mosaic

import android.content.Context
import cloud.samlo.couch.ui.canvasH
import cloud.samlo.couch.ui.canvasW
import cloud.samlo.couch.ui.safeH
import cloud.samlo.couch.ui.safeV

/** The layout for this display's canvas. */
fun Context.mosaicLayout(): MosaicLayout = MosaicLayout(canvasW(), canvasH(), safeH(), safeV())

/** Which program the hero resumes; plain lists, so the rule is testable on a JVM. */
object HeroPick {
    /**
     * The first Watch Next program; else the first program with playback progress ([started]) among
     * the apps' channels, apps in screen-time order; else the most used app's first program that
     * has any. Null when no app has a program at all.
     */
    fun <T : Any> pick(watchNext: List<T>, byApp: List<List<T>>, started: (T) -> Boolean): T? =
        watchNext.firstOrNull()
            ?: byApp.flatten().firstOrNull(started)
            ?: byApp.firstOrNull { it.isNotEmpty() }?.first()
}
