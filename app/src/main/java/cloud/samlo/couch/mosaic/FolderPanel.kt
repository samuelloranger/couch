package cloud.samlo.couch.mosaic

import android.annotation.SuppressLint
import android.app.Activity
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import cloud.samlo.couch.data.Tile
import cloud.samlo.couch.index.FolderGrid
import cloud.samlo.couch.index.IndexEntry
import cloud.samlo.couch.index.IndexText
import cloud.samlo.couch.ui.Card
import cloud.samlo.couch.ui.FlatView
import cloud.samlo.couch.ui.Tokens
import cloud.samlo.couch.ui.Type
import cloud.samlo.couch.ui.dp
import cloud.samlo.couch.ui.fadeIn
import cloud.samlo.couch.ui.fadeOut

/**
 * A folder opened over the home screen: its name over the existing [FolderGrid] of app cards, on a
 * dim scrim. The grid routes its own D-pad moves ([next]); Back closes it.
 */
@SuppressLint("ViewConstructor")
class FolderPanel(activity: Activity, makeCard: (Tile) -> Card) : FrameLayout(activity) {
    private val grid = FolderGrid(activity, makeCard)
    private val title = IndexText(activity, Type.HEADING, 700, Tokens.textPrimary)
    /** The folder shown, and the look its cards were drawn with. */
    var folder: String? = null
        private set

    val isOpen: Boolean get() = visibility == VISIBLE && folder != null

    init {
        visibility = GONE
        addView(FlatView(activity).apply { setBackgroundColor(SCRIM) }, LayoutParams(-1, -1))
        val box = FrameLayout(activity)
        box.addView(title, LayoutParams(-2, -2, Gravity.TOP or Gravity.START).apply { leftMargin = activity.dp(Tokens.RING_INSET) })
        box.addView(grid, LayoutParams(activity.dp(FolderGrid.W), activity.dp(FolderGrid.H)).apply { topMargin = activity.dp(TITLE_ROOM) })
        addView(box, LayoutParams(activity.dp(FolderGrid.W), activity.dp(FolderGrid.H + TITLE_ROOM), Gravity.CENTER))
    }

    /** Shows [entry]'s apps, or refreshes them when it is already open. Focus goes to the first app. */
    fun show(entry: IndexEntry, look: String) {
        val wasOpen = isOpen
        title.text = entry.app.label
        folder = entry.key
        grid.show(entry.key, entry.folderApps, look)
        if (!wasOpen) {
            fadeIn()
            grid.first()?.requestFocus()
        }
    }

    /** Closes the panel. */
    fun hide() {
        if (!isOpen) return
        folder = null
        fadeOut()
    }

    fun first(): View? = grid.first()

    /** The tile [direction] leads to, or [focused] itself at the grid's edge: focus never leaves the panel. */
    fun next(focused: View, direction: Int): View = grid.next(focused, direction) ?: focused

    private companion object {
        const val SCRIM = 0xB3000000.toInt()
        const val TITLE_ROOM = 34
    }
}
