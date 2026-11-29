package cloud.samlo.couch.index

import android.graphics.Color

/**
 * What the menus, panels and pills still share with the home screen: a few measurements in dp and
 * the colours they add to [cloud.samlo.couch.ui.Tokens]. The Mosaic's own measurements are in
 * [cloud.samlo.couch.mosaic.MosaicLayout].
 */
object IndexTokens {
    /** The small app icon in lists and the hero, and its corner radius. */
    const val LIST_ICON = 22
    const val ICON_RADIUS = 5f

    // The menus and panels that set their rows alike (Inputs, the remote's panels).
    const val ROW_H = 46
    const val ROW_PITCH = 49
    const val ICON = 29

    /** Meta text (hours, hints, section labels, state words): 6.6:1 on the background, 5.6:1 on a surface. */
    val hours = Color.parseColor("#8E9894")
    /** A folder's tile: a shade darker than an app's own icon square. */
    val folderIcon = Color.parseColor("#2A3330")
    val railIdle = Color.parseColor("#7D8784")
    val railActive = Color.parseColor("#F4F6F5")
    val pillText = Color.parseColor("#C4CCC9")
    /** Tokens.surface at 70%. */
    val pill = Color.parseColor("#B31A201E")
}
