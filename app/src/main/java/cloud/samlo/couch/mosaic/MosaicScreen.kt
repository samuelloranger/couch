package cloud.samlo.couch.mosaic

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.app.Activity
import android.app.ActivityOptions
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewTreeObserver
import android.widget.FrameLayout
import cloud.samlo.couch.R
import cloud.samlo.couch.data.Config
import cloud.samlo.couch.data.Images
import cloud.samlo.couch.data.Tile
import cloud.samlo.couch.index.AppSheet
import cloud.samlo.couch.index.Formats
import cloud.samlo.couch.index.IndexData
import cloud.samlo.couch.index.IndexEntry
import cloud.samlo.couch.index.IndexText
import cloud.samlo.couch.index.InputMenu
import cloud.samlo.couch.ui.Card
import cloud.samlo.couch.ui.FlatView
import cloud.samlo.couch.ui.Tokens
import cloud.samlo.couch.ui.Type
import cloud.samlo.couch.ui.dp
import cloud.samlo.couch.ui.dpf
import cloud.samlo.couch.ui.reveal

/**
 * The home screen, the Mosaic: a header (clock, weather, Home Assistant pills), the "Resume" hero
 * beside the big tiles, the other apps A to Z below with Inputs and Settings after them.
 *
 * Everything sits at fixed boxes from [MosaicLayout], placed when the data binds; a focus move only
 * changes render properties (the cards' scale and ring, the page's translationY as it glides, a
 * caption's alpha) and never lays out. The D-pad is spatial ([MosaicNav]): focus moves to the
 * nearest tile that way, and stops at an edge. Focus in the others' rows glides the whole page up;
 * focus back among the big tiles, the hero or the header glides it down.
 */
@SuppressLint("ViewConstructor")
class MosaicScreen(
    private val activity: Activity,
    private val images: Images,
    private val onSettings: () -> Unit,
    onUpdate: () -> Unit,
    private val onAppMenu: (Tile, View) -> Unit,
    /** A folder tile is long-pressed: its entry, for the folder's own menu. */
    private val onFolderMenu: (IndexEntry, View) -> Unit,
    /** The hero is long-pressed: its program (or app) tile. */
    private val onProgramMenu: (Tile, View) -> Unit,
    /** Saves a dropped tile: every visible key in order, the app that moved and its new place in its group. */
    private val onMoved: (List<String>, String, Int) -> Unit,
) : FrameLayout(activity) {
    private val layout = activity.mosaicLayout()
    private val stage = FrameLayout(activity)
    private val content = FrameLayout(activity)
    val header = MosaicHeader(activity, layout, onUpdate)
    private val hero = MosaicHero(activity, layout, images) {}
    private val tiles = MosaicTiles(activity, images, layout, content, ::open, ::menu)
    private val caption = text(Type.BODY, 500, Tokens.textPrimary, layout.contentW, CAPTION_H)
    private val othersLabel = text(Type.LABEL, 600, LABEL_COLOR, layout.contentW, LABEL_H).apply { letterSpacing = 0.06f }
    /** The focused other tile's name, under it. */
    private val name = text(Type.LABEL, 700, Tokens.textPrimary, layout.otherW, LABEL_H).apply { alpha = 0f }
    private val fade = FlatView(activity).apply {
        background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(FADE_CLEAR, Tokens.background))
    }
    private val panel = MosaicPanel(activity) { returnTarget() }
    private val folders = FolderPanel(activity) { tile -> folderCard(tile) }
    private val intro = MosaicIntro()
    private val move = MosaicMove(
        layout, { tiles.big }, { data?.entries.orEmpty() }, { config.pinnedApps }, { activity.dp(it) }, { order, key, at -> onMoved(order, key, at) },
        { onMoveChanged() },
    )
    private val focusWatch = ViewTreeObserver.OnGlobalFocusChangeListener { _, now -> onFocusMoved(now) }

    private var data: IndexData? = null
    private var config = Config()
    private var settled = false
    private var inputMenu: InputMenu? = null
    /** An app or program was opened from a tile: coming back plays the short fade-up. */
    private var launched = false
    /** Set while [bind] places focus itself, which must not cut the entrance short. */
    private var binding = false
    private var glideTarget = 0f
    private var headerHidden = false
    private var captionShown: CharSequence = ""
    private var captionPending: CharSequence = ""
    private var captionHidden = false
    private val swapCaption = Runnable {
        caption.text = captionPending
        caption.translationY = activity.dpf(RISE_DP)
        caption.animate().alpha(1f).translationY(0f).setDuration(CAPTION_IN_MS).setInterpolator(Tokens.ease).start()
    }

    init {
        // Nothing shows until the first bind: a half-built screen with a stray focus ring reads as broken.
        stage.visibility = INVISIBLE
        clipChildren = false
        stage.clipChildren = false
        content.clipChildren = false
        addView(stage, LayoutParams(-1, -1))
        stage.addView(content, LayoutParams(-1, -1))
        content.addView(header, LayoutParams(-1, activity.dp(layout.headerH)).apply { topMargin = activity.dp(layout.headerY) })
        place(caption, layout.margin, layout.captionY)
        place(othersLabel, layout.margin, layout.labelY)
        place(name, 0, 0)
        val inset = activity.dp(Tokens.RING_INSET)
        content.addView(hero.card, LayoutParams(activity.dp(layout.heroW) + 2 * inset, activity.dp(layout.heroH) + 2 * inset).apply {
            leftMargin = activity.dp(layout.heroBox.x) - inset
            topMargin = activity.dp(layout.heroBox.y) - inset
        })
        hero.card.visibility = INVISIBLE
        hero.card.setOnClickListener { hero.current?.let { launch(it.tile, hero.card) } }
        hero.card.setOnLongClickListener {
            hero.current?.let { h -> onProgramMenu(h.tile, hero.card) }
            true
        }
        addView(fade, LayoutParams(-1, activity.dp(FADE_H), Gravity.BOTTOM))
        addView(folders, LayoutParams(-1, -1))
        addView(panel, LayoutParams(-1, -1))
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        viewTreeObserver.addOnGlobalFocusChangeListener(focusWatch)
    }

    override fun onDetachedFromWindow() {
        viewTreeObserver.removeOnGlobalFocusChangeListener(focusWatch)
        inputMenu?.dismiss()
        move.cancel(animate = false)
        super.onDetachedFromWindow()
    }

    fun bind(data: IndexData, config: Config) {
        binding = true
        // A reload can reorder the tiles under a lift: the move ends, keeping the saved order.
        move.cancel(animate = false)
        this.data = data
        this.config = config
        val animate = settled
        header.animate = animate
        header.homeRow.bind(config, animate)
        if (data.inputs.isEmpty()) inputMenu?.dismiss()
        val focus = activity.currentFocus
        val hadFocus = focus is Card && (focus === hero.card || tiles.zone(focus) != null)
        val key = (focus as? Card)?.tile?.key
        val stale = tiles.sync(data.entries, data.bigCount, data.inputs.isNotEmpty(), config.accent)
        val heroWasShown = hero.card.visibility == VISIBLE
        hero.set(data.hero, animate)
        if (animate && !heroWasShown && hero.card.visibility == VISIBLE) hero.card.reveal()
        othersLabel.text = activity.getString(R.string.mosaic_others, data.entries.size - data.bigCount)
        // Focus moves to what replaces the tile it was on, before that one is removed.
        if (hadFocus && stale.any { it === focus }) (tiles.card(key.orEmpty()) ?: fallback())?.requestFocus()
        tiles.discard(stale)
        syncFolder()
        if (!settled) first()
        settled = true
        if (!hasFocus()) fallback()?.requestFocus()
        binding = false
    }

    /** The first bind: the screen appears, with the entrance once per process. */
    private fun first() {
        stage.visibility = VISIBLE
        if (introduced) return
        introduced = true
        val rise = activity.dpf(RISE_DP * 4)
        intro.add(header, 0, HEADER_IN_MS, 0f)
        if (hero.card.visibility == VISIBLE) intro.add(hero.card, HERO_DELAY_MS, HERO_IN_MS, rise)
        tiles.big.forEachIndexed { i, card -> intro.add(card, TILE_DELAY_MS + i * STAGGER_MS, TILE_IN_MS, rise) }
        val after = TILE_DELAY_MS + tiles.big.size * STAGGER_MS
        tiles.others.plus(tiles.utility).forEachIndexed { i, card ->
            intro.add(card, after + (tiles.zone(card) ?: 0) * ROW_STAGGER_MS, TILE_IN_MS, rise)
        }
        intro.add(caption, HERO_DELAY_MS, HERO_IN_MS, 0f)
        intro.add(othersLabel, after, TILE_IN_MS, 0f)
        intro.start()
    }

    /** Back from an app: the content comes up with a short fade, no stagger. */
    fun onResume() {
        if (!launched) return
        launched = false
        if (!ValueAnimator.areAnimatorsEnabled()) return
        stage.animate().cancel()
        stage.alpha = 0f
        stage.translationY = activity.dpf(RISE_DP)
        stage.animate().alpha(1f).translationY(0f).setDuration(RETURN_MS).setInterpolator(Tokens.ease).start()
    }

    /** The Home Assistant row streams changes only while the home screen is in front. */
    fun live(on: Boolean) = header.homeRow.live(on)

    /** The apps among the big tiles, which are the ones Move can reorder. */
    fun appTiles(): List<Tile> = data?.entries?.take(data?.bigCount ?: 0).orEmpty().filterNot { it.isFolder }.map { it.app }

    /** The app's screen time this week, for the sheet's subtitle and the caption; null when there is none. */
    fun weekLabel(key: String): String? {
        val ms = data?.entries?.firstOrNull { it.key == key }?.usage?.weekMs ?: return null
        return Formats.short(activity, ms).takeIf { ms > 0 }
    }

    /** Where the page's glide is heading, in pixels (0 at the top, negative when it has gone up); for tests. */
    val scrollTargetPx: Float get() = glideTarget

    val menuOpen: Boolean get() = panel.isOpen

    val folderOpen: Boolean get() = folders.isOpen

    val moving: String? get() = move.key

    fun startMove(key: String) {
        move.start(key)
    }

    /** Opens [spec] as the long-press panel, or turns the open one to it; focus returns to [anchor]. */
    fun showMenu(spec: AppSheet.Spec, anchor: View) {
        val key = (anchor as? Card)?.tile?.key
        panel.show(spec, anchor) { key?.let { tiles.card(it) } }
    }

    fun dismissSheet(focus: Boolean = true) = panel.dismiss(focus)

    /** HOME while home: back to the top, on the hero. */
    fun reset() {
        move.cancel(animate = false)
        panel.dismiss(focus = false)
        folders.hide()
        header.homeRow.stopDimming()
        inputMenu?.dismiss()
        fallback()?.requestFocus()
        glideTo(0)
    }

    /** True when the key was consumed: a lift, the open panel or folder, Back from below the top. */
    fun consumesKey(event: KeyEvent): Boolean {
        if (move.active) return move.consumes(event)
        if (panel.isOpen) return panel.consumesKey(event)
        val focused = activity.currentFocus
        if (folders.isOpen) {
            if (event.keyCode != KeyEvent.KEYCODE_BACK) return false
            if (event.action == KeyEvent.ACTION_UP) closeFolder()
            return true
        }
        // The remote's menu key opens what long-pressing OK would.
        if (event.keyCode == KeyEvent.KEYCODE_MENU) {
            val on = focused?.takeIf { it is Card && it.isLongClickable } ?: return false
            if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) on.performLongClick()
            return true
        }
        if (header.homeRow.consumesKey(event)) return true
        if (event.keyCode != KeyEvent.KEYCODE_BACK || focused == null) return false
        // Back from below the top (the others, the header) returns to the hero; at the top there is nowhere to go.
        if (focused === hero.card || tiles.big.any { it === focused } || zoneOf(focused) == null) return false
        if (event.action == KeyEvent.ACTION_UP) fallback()?.requestFocus()
        return true
    }

    /** Spatial D-pad: the nearest tile that way, or this one at an edge. */
    override fun focusSearch(focused: View?, direction: Int): View? {
        val nav = when (direction) {
            FOCUS_UP -> MosaicNav.UP
            FOCUS_DOWN -> MosaicNav.DOWN
            FOCUS_LEFT -> MosaicNav.LEFT
            FOCUS_RIGHT -> MosaicNav.RIGHT
            else -> return super.focusSearch(focused, direction)
        }
        if (focused == null) return super.focusSearch(focused, direction)
        if (folders.isOpen) return folders.next(focused, direction)
        val reachable = reachable()
        val from = reachable.indexOf(focused)
        if (from < 0) return super.focusSearch(focused, direction)
        val boxes = reachable.map { boxOf(it) }
        val to = MosaicNav.pick(boxes[from], nav, boxes)
        return if (to < 0) focused else reachable[to]
    }

    /** Everything the D-pad can land on, in reading order. */
    private fun reachable(): List<View> = buildList {
        addAll(header.focusables())
        if (hero.card.visibility == VISIBLE) add(hero.card)
        addAll(tiles.all())
    }

    /** A view's box on the page, in pixels, from layout positions only: scale and glide don't move it. */
    private fun boxOf(view: View): Box {
        var x = 0
        var y = 0
        var at: View = view
        while (at !== content) {
            x += at.left
            y += at.top
            at = at.parent as? View ?: break
        }
        return Box(x, y, view.width, view.height)
    }

    private fun zoneOf(view: View?): Int? = when {
        view == null -> null
        view === hero.card -> MosaicTiles.TOP
        view in header.focusables() -> MosaicTiles.TOP
        else -> tiles.zone(view)
    }

    private fun onFocusMoved(now: View?) {
        // A press shouldn't wait for the entrance.
        if (!binding) intro.finish()
        val zone = zoneOf(now) ?: return
        glideTo(if (zone == MosaicTiles.TOP) 0 else layout.scrollForRow(zone))
        showName(now)
        if (!move.active) showCaption(captionFor(now))
    }

    private fun captionFor(view: View?): CharSequence? = when {
        view === hero.card -> hero.current?.let { h ->
            MosaicText.caption(h.appLabel, MosaicText.remaining(activity, h.tile) ?: weekLabel(h.appKey.orEmpty())?.let { week(it) })
        }
        view is Card && zoneOf(view) == MosaicTiles.TOP -> data?.entries?.firstOrNull { it.key == view.tile.key }?.let {
            MosaicText.caption(it.app.label, weekLabel(it.key)?.let { w -> week(w) })
        }
        else -> null
    }

    private fun week(label: String) = activity.getString(R.string.sheet_week, label)

    /** The page's glide: one animation retargeted per move, by translation; the header fades as the page leaves it. */
    private fun glideTo(scrollDp: Int) {
        val target = -activity.dp(scrollDp).toFloat()
        if (target == glideTarget) return
        glideTarget = target
        val ms = if (ValueAnimator.areAnimatorsEnabled()) Tokens.GLIDE_MS else 0L
        content.animate().translationY(target).setDuration(ms).setInterpolator(Tokens.ease).start()
        val hide = scrollDp > 0
        // Only on a change, so the entrance's own fade-in isn't fought over.
        if (hide != headerHidden) {
            headerHidden = hide
            header.animate().alpha(if (hide) 0f else 1f).setDuration(ms).setInterpolator(Tokens.ease).start()
        }
    }

    /** The focused other tile's name sits under it: moved by translation, so no layout. */
    private fun showName(view: View?) {
        val card = view as? Card
        val box = card?.let { tiles.box(it) }
        if (card == null || box == null || card !in tiles.others) {
            name.alpha = 0f
            return
        }
        name.text = card.tile.label
        name.translationX = activity.dp(box.x).toFloat()
        name.translationY = activity.dp(box.bottom + NAME_GAP).toFloat()
        name.alpha = 1f
    }

    /** The caption under the main block: out for 80 ms, the new text in for 160 ms with a short rise. */
    private fun showCaption(text: CharSequence?, force: Boolean = false) {
        // In the others' rows the focused tile's name sits under it: the caption steps aside.
        if (text == null) return hideCaption()
        if (captionHidden) {
            captionHidden = false
            captionShown = text
            caption.removeCallbacks(swapCaption)
            caption.animate().cancel()
            caption.text = text
            if (!ValueAnimator.areAnimatorsEnabled()) {
                caption.alpha = 1f
                caption.translationY = 0f
                return
            }
            caption.translationY = activity.dpf(RISE_DP)
            caption.animate().alpha(1f).translationY(0f).setDuration(CAPTION_IN_MS).setInterpolator(Tokens.ease).start()
            return
        }
        if (!force && text.toString() == captionShown.toString()) return
        val captionWas = captionShown
        captionShown = text
        captionPending = text
        caption.removeCallbacks(swapCaption)
        caption.animate().cancel()
        // The first text, or animations off: set at once (alpha is the entrance's to drive).
        if (!settled || captionWas.isEmpty() || !ValueAnimator.areAnimatorsEnabled()) {
            caption.text = text
            caption.translationY = 0f
            return
        }
        caption.animate().alpha(0f).setDuration(CAPTION_OUT_MS).setInterpolator(Tokens.ease).start()
        caption.postDelayed(swapCaption, CAPTION_OUT_MS)
    }

    private fun hideCaption() {
        if (captionHidden || captionShown.isEmpty()) return
        captionHidden = true
        caption.removeCallbacks(swapCaption)
        caption.animate().cancel()
        val ms = if (ValueAnimator.areAnimatorsEnabled()) CAPTION_OUT_MS else 0L
        caption.animate().alpha(0f).setDuration(ms).setInterpolator(Tokens.ease).start()
    }

    /** A lift or a drop: the caption carries the move's keys while one is on, and the focused tile's text again after. */
    private fun onMoveChanged() {
        if (move.active) showCaption(activity.getString(R.string.mosaic_move_hint), force = true) else showCaption(captionFor(activity.currentFocus), force = true)
    }

    /** OK on a tile: Inputs and Settings open their panels, a folder opens, anything else launches. */
    private fun open(card: Card) {
        val key = card.tile.key
        when {
            key == MosaicTiles.INPUTS -> pickInput(card)
            key == MosaicTiles.SETTINGS -> onSettings()
            IndexEntry.isFolderKey(key) -> data?.entries?.firstOrNull { it.key == key }?.let { openFolder(it) }
            else -> launch(card.tile, card)
        }
    }

    private fun menu(card: Card) {
        val entry = data?.entries?.firstOrNull { it.key == card.tile.key } ?: return
        if (entry.isFolder) onFolderMenu(entry, card) else onAppMenu(entry.app, card)
    }

    /** Opens the tile's app so it zooms out of the tile. */
    private fun launch(tile: Tile, from: View) {
        val options = ActivityOptions.makeScaleUpAnimation(from, 0, 0, from.width, from.height).toBundle()
        // Only a start that worked makes the next resume a return from an app.
        launched = tile.launch(activity, options)
    }

    private fun pickInput(anchor: View) {
        val inputs = data?.inputs.orEmpty()
        if (inputs.isEmpty() || inputMenu != null) return
        inputMenu = InputMenu(activity, inputs, anchor).apply {
            setOnDismissListener { if (inputMenu === this) inputMenu = null }
            show()
        }
    }

    private fun openFolder(entry: IndexEntry) = folders.show(entry, "folder|${config.accent}")

    private fun closeFolder() {
        val key = folders.folder
        folders.hide()
        key?.let { tiles.card(it) }?.requestFocus()
    }

    /** A reload keeps an open folder's apps current, and closes it when the folder is gone. */
    private fun syncFolder() {
        val key = folders.folder ?: return
        val entry = data?.entries?.firstOrNull { it.key == key }
        if (entry == null || entry.folderApps.isEmpty()) folders.hide() else folders.show(entry, "folder|${config.accent}")
    }

    /** One of a folder's apps: opened with OK and given the app's own long-press menu. */
    private fun folderCard(tile: Tile) = Card(
        activity, tile, Tokens.APP_W, Tokens.APP_H, images, showLabel = false, look = "folder|${config.accent}", onFocused = {},
        radiusDp = Tokens.CARD_RADIUS, thinRing = true,
    ).apply {
        setOnClickListener { launch(tile, this) }
        isLongClickable = true
        setOnLongClickListener {
            onAppMenu(tile, this)
            true
        }
    }

    /** Where focus goes when its tile is gone, and on HOME: the hero, else the first tile. */
    private fun fallback(): View? =
        hero.card.takeIf { it.visibility == VISIBLE } ?: tiles.big.firstOrNull() ?: tiles.others.firstOrNull() ?: tiles.utility.firstOrNull()

    private fun returnTarget(): View? = fallback()

    private fun text(sizeSp: Float, weight: Int, color: Int, widthDp: Int, heightDp: Int): IndexText =
        IndexText(activity, sizeSp, weight, color).apply {
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            layoutParams = LayoutParams(activity.dp(widthDp), activity.dp(heightDp))
        }

    private fun place(view: IndexText, x: Int, y: Int) {
        content.addView(view, LayoutParams(view.layoutParams.width, view.layoutParams.height).apply {
            leftMargin = activity.dp(x)
            topMargin = activity.dp(y)
        })
    }

    private companion object {
        /** The entrance plays once per process; later binds and returns don't replay it. */
        var introduced = false

        const val CAPTION_H = 22
        const val LABEL_H = 20
        const val NAME_GAP = 10
        const val FADE_H = 60
        const val RISE_DP = 4f
        const val CAPTION_OUT_MS = 80L
        const val CAPTION_IN_MS = 160L
        const val RETURN_MS = 160L
        const val HEADER_IN_MS = 220L
        const val HERO_DELAY_MS = 40L
        const val HERO_IN_MS = 280L
        const val TILE_DELAY_MS = 120L
        const val TILE_IN_MS = 240L
        const val STAGGER_MS = 30L
        const val ROW_STAGGER_MS = 60L
        const val FADE_CLEAR = 0x000A0D0C
        val LABEL_COLOR = android.graphics.Color.parseColor("#8E959D")
    }
}
