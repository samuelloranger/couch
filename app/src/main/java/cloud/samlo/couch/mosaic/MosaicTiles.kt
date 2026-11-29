package cloud.samlo.couch.mosaic

import android.app.Activity
import android.content.Intent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import cloud.samlo.couch.R
import cloud.samlo.couch.data.Images
import cloud.samlo.couch.data.Tile
import cloud.samlo.couch.index.IndexEntry
import cloud.samlo.couch.ui.Card
import cloud.samlo.couch.ui.Tokens
import cloud.samlo.couch.ui.dp
import java.util.IdentityHashMap

/**
 * The big tiles, the others and the two utility tiles, as [Card]s placed at the fixed boxes of a
 * [MosaicLayout]. A card whose tile, size and look are unchanged is kept across reloads (only its
 * place is updated), so focus stays on it; the caller drops [stale] cards once focus is safe.
 */
class MosaicTiles(
    private val activity: Activity,
    private val images: Images,
    private val layout: MosaicLayout,
    private val content: ViewGroup,
    private val onOpen: (Card) -> Unit,
    private val onMenu: (Card) -> Unit,
) {
    var big: List<Card> = emptyList()
        private set
    var others: List<Card> = emptyList()
        private set
    var utility: List<Card> = emptyList()
        private set

    private val byKey = HashMap<String, Card>()
    private val rows = IdentityHashMap<View, Int>()
    private val boxes = IdentityHashMap<View, Box>()

    fun all(): List<Card> = big + others + utility

    fun card(key: String): Card? = byKey[key]

    /** The others' row a card sits in; [TOP] for the big tiles. Null for a view that is not a tile. */
    fun zone(view: View?): Int? = rows[view]

    /** Where a card's box sits on the layout's canvas, in dp. */
    fun box(card: Card): Box? = boxes[card]

    /**
     * Brings the cards in line with [entries] (the first [bigCount] big, the rest others, then the
     * utility tiles) and returns the cards no longer wanted, still attached.
     */
    fun sync(entries: List<IndexEntry>, bigCount: Int, inputs: Boolean, accent: String): List<Card> {
        val before = byKey.values.toList()
        val used = HashSet<Card>()
        val wanted = HashMap<String, Card>()
        rows.clear()
        boxes.clear()
        fun take(tile: Tile, box: Box, radius: Float, row: Int): Card {
            val look = "mosaic|$accent|${box.w}x${box.h}|${tile.signature}"
            val old = byKey[tile.key]
            val card = old?.takeIf { it.look == look } ?: make(tile, box, radius, look)
            place(card, box)
            used += card
            wanted[tile.key] = card
            rows[card] = row
            boxes[card] = box
            return card
        }
        big = entries.take(bigCount).mapIndexed { i, e -> take(e.app, layout.bigBox(i), MosaicLayout.BIG_RADIUS, TOP) }
        val rest = entries.drop(bigCount)
        others = rest.mapIndexed { i, e -> take(e.app, layout.otherBox(i), MosaicLayout.OTHER_RADIUS, i / layout.otherCols) }
        val utilityTiles = buildList {
            if (inputs) add(utilityTile(INPUTS, R.string.section_inputs, R.drawable.ic_pill_inputs))
            add(utilityTile(SETTINGS, R.string.settings, R.drawable.ic_pill_settings))
        }
        utility = utilityTiles.mapIndexed { i, t ->
            val n = rest.size + i
            take(t, layout.otherBox(n), MosaicLayout.OTHER_RADIUS, n / layout.otherCols)
        }
        byKey.clear()
        byKey.putAll(wanted)
        return before.filter { it !in used }
    }

    /** Removes cards [sync] left over. */
    fun discard(stale: List<Card>) = stale.forEach { content.removeView(it) }

    private fun utilityTile(key: String, label: Int, icon: Int) =
        Tile(key = key, kind = Tile.Kind.INPUT, label = activity.getString(label), intent = Intent(), iconRes = icon)

    private fun make(tile: Tile, box: Box, radius: Float, look: String): Card = Card(
        activity, tile, box.w, box.h, images, showLabel = false, look = look, radiusDp = radius, onFocused = {},
    ).apply {
        setOnClickListener { onOpen(this) }
        if (tile.key != INPUTS && tile.key != SETTINGS) {
            isLongClickable = true
            setOnLongClickListener {
                onMenu(this)
                true
            }
        }
    }

    /** Fixed margins from the box, with the ring's room around the card; skipped when already there. */
    private fun place(card: Card, box: Box) {
        val inset = activity.dp(Tokens.RING_INSET)
        val left = activity.dp(box.x) - inset
        val top = activity.dp(box.y) - inset
        val params = card.layoutParams as? FrameLayout.LayoutParams
        // A card that moved lands in its new place at once, not where a move left it.
        card.translationX = 0f
        card.translationY = 0f
        if (params != null && card.parent === content && params.leftMargin == left && params.topMargin == top) return
        val fresh = FrameLayout.LayoutParams(activity.dp(box.w) + 2 * inset, activity.dp(box.h) + 2 * inset).apply {
            leftMargin = left
            topMargin = top
        }
        if (card.parent === content) card.layoutParams = fresh else content.addView(card, fresh)
    }

    companion object {
        const val TOP = -1
        const val INPUTS = "couch:inputs"
        const val SETTINGS = "couch:settings"
    }
}
