package cloud.samlo.couch.home

import android.app.Activity
import android.graphics.drawable.ColorDrawable
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.widget.FrameLayout
import cloud.samlo.couch.data.Images
import cloud.samlo.couch.data.Tile
import cloud.samlo.couch.index.IndexEntry
import cloud.samlo.couch.mosaic.MosaicScreen
import cloud.samlo.couch.ui.Ambient
import cloud.samlo.couch.ui.Tokens

/** The home screen's view tree, bottom to top: the Mosaic, then the ambient overlay. */
class HomeViews(
    activity: Activity,
    images: Images,
    onSettings: () -> Unit,
    onUpdate: () -> Unit,
    onAppMenu: (Tile, View) -> Unit,
    onFolderMenu: (IndexEntry, View) -> Unit,
    onProgramMenu: (Tile, View) -> Unit,
    onMoved: (List<String>, String, Int) -> Unit,
) {
    val mosaic = MosaicScreen(activity, images, onSettings, onUpdate, onAppMenu, onFolderMenu, onProgramMenu, onMoved)
    val ambient = Ambient(activity, images)

    val root = FrameLayout(activity).apply {
        addView(mosaic, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        addView(ambient, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
    }

    init {
        // The Mosaic sits on a flat colour; painting it as the window background avoids a full-screen layer.
        activity.window.setBackgroundDrawable(ColorDrawable(Tokens.background))
    }
}
