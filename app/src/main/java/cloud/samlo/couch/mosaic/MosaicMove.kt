package cloud.samlo.couch.mosaic

import android.animation.ValueAnimator
import android.view.KeyEvent
import cloud.samlo.couch.data.AppOrder
import cloud.samlo.couch.data.Folders
import cloud.samlo.couch.index.IndexEntry
import cloud.samlo.couch.ui.Card
import cloud.samlo.couch.ui.Focus
import cloud.samlo.couch.ui.Tokens
import cloud.samlo.couch.ui.dp

/**
 * Move mode: the focused big tile lifts (scale 1.1) and the D-pad takes it through the big tiles,
 * the others gliding aside by translation. OK drops it (the order is saved), Back puts it back. A
 * pinned app moves among pinned apps and the others among themselves; a folder in the way is
 * stepped over. Only the big tiles move: the others stay A to Z.
 */
class MosaicMove(
    private val layout: MosaicLayout,
    /** The big tiles' cards, in order. */
    private val tiles: () -> List<Card>,
    private val entries: () -> List<IndexEntry>,
    private val pinned: () -> List<String>,
    private val dp: (Int) -> Int,
    private val onSaved: (List<String>, String, Int) -> Unit,
    private val onChange: () -> Unit,
) {
    /** The app being moved; null when no move is on. */
    var key: String? = null
        private set
    private var order = mutableListOf<IndexEntry>()

    val active: Boolean get() = key != null

    /** Lifts [key] when it is an app among the big tiles with a place to go; true when the move began. */
    fun start(key: String): Boolean {
        if (active) return false
        val big = entries().take(layout.bigCount)
        val entry = big.firstOrNull { it.key == key } ?: return false
        if (entry.isFolder || group(big, key).count() < 2) return false
        this.key = key
        order = big.toMutableList()
        card(key)?.let { lift(it, true) }
        onChange()
        return true
    }

    /** While a tile is lifted the remote moves it; the keys that are not its own return false. */
    fun consumes(event: KeyEvent): Boolean {
        val down = event.action == KeyEvent.ACTION_DOWN
        when (event.keyCode) {
            KeyEvent.KEYCODE_DPAD_LEFT -> if (down) step(-1)
            KeyEvent.KEYCODE_DPAD_RIGHT -> if (down) step(1)
            KeyEvent.KEYCODE_DPAD_UP -> if (down) step(-layout.bigCols)
            KeyEvent.KEYCODE_DPAD_DOWN -> if (down) step(layout.bigCols)
            // On release, so the press's other half doesn't open the app.
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER -> if (!down) drop()
            KeyEvent.KEYCODE_BACK -> if (down) cancel(animate = true)
            // Volume and the rest still work; the move owns only the D-pad.
            else -> return false
        }
        return true
    }

    /** Ends a move without saving: the tiles go back where they were. */
    fun cancel(animate: Boolean) {
        val moving = key ?: return
        key = null
        tiles().forEach { glide(it, 0f, 0f, animate) }
        card(moving)?.let { lift(it, false) }
        order = mutableListOf()
        onChange()
    }

    private fun step(delta: Int) {
        val moving = key ?: return
        val at = order.indexOfFirst { it.key == moving }
        val movingPinned = moving in pinned()
        var to = at + delta
        // A folder, or an app of the other group, in the way is stepped over.
        while (to in order.indices && (order[to].isFolder || (order[to].key in pinned()) != movingPinned)) to += delta
        if (at < 0 || to !in order.indices) return
        order.add(to, order.removeAt(at))
        val cards = tiles()
        // Every tile glides to where the new order puts it, by translation from its own place.
        entriesAtStart().forEachIndexed { from, entry ->
            val card = cards.firstOrNull { it.tile.key == entry.key } ?: return@forEachIndexed
            val now = order.indexOfFirst { it.key == entry.key }
            val a = layout.bigBox(from)
            val b = layout.bigBox(now)
            glide(card, dp(b.x - a.x).toFloat(), dp(b.y - a.y).toFloat(), animate = true)
        }
    }

    private fun entriesAtStart(): List<IndexEntry> = entries().take(layout.bigCount)

    /** Drops the tile where it is: the new order is saved, and the reload brings it in. */
    private fun drop() {
        val moving = key ?: return
        val rows = (order + entries().drop(layout.bigCount)).map { entry ->
            if (entry.isFolder) Folders.Row.Group(entry.folderApps.map { it.key }) else Folders.Row.App(entry.key)
        }
        val saved = Folders.drop(rows, pinned(), moving)
        key = null
        card(moving)?.let { lift(it, false) }
        order = mutableListOf()
        onChange()
        // The tiles stay where they were put until the reload lays them out again.
        if (saved != null) onSaved(saved.order, moving, saved.position)
    }

    /** The apps [key] can be moved through: its own group among [list], folders left out. */
    private fun group(list: List<IndexEntry>, key: String): IntRange =
        AppOrder.group(list.filterNot { it.isFolder }.map { it.key }, pinned(), key)

    private fun card(key: String): Card? = tiles().firstOrNull { it.tile.key == key }

    private fun lift(card: Card, on: Boolean) {
        val scale = if (on) LIFT else Focus.scale(layout.bigW)
        card.animate().scaleX(scale).scaleY(scale).setDuration(Tokens.FOCUS_IN_MS).setInterpolator(Tokens.ease).start()
    }

    private fun glide(card: Card, x: Float, y: Float, animate: Boolean) {
        // Not cancelled first: the card's own focus and lift animations share this animator.
        val ms = if (animate && ValueAnimator.areAnimatorsEnabled()) Tokens.GLIDE_MS else 0L
        card.animate().translationX(x).translationY(y).setDuration(ms).setInterpolator(Tokens.ease).start()
    }

    private companion object {
        const val LIFT = 1.1f
    }
}
