package cloud.samlo.couch.mosaic

/** A box in dp, on the home screen's own canvas. */
class Box(val x: Int, val y: Int, val w: Int, val h: Int) {
    val right: Int get() = x + w
    val bottom: Int get() = y + h
}

/**
 * Where everything on the Mosaic sits, in dp, worked out once from the canvas. Nothing here knows
 * about views: the screen places its children from these numbers when it binds or the size
 * changes, so a focus move never lays out. [margin] and [safeV] are the overscan-safe margins.
 */
class MosaicLayout(val width: Int, val height: Int, val margin: Int, val safeV: Int) {
    val contentW = width - 2 * margin

    val headerY = safeV + 2
    val headerH = HEADER_H
    val mainY = headerY + HEADER_H + 24

    /** The big tiles: as many 16:9 columns as fit at about [MIN_BIG_W], two rows, beside the hero. */
    val bigCols: Int
    val bigW: Int
    val bigH: Int
    val heroW: Int
    val heroH: Int
    val bigCount: Int

    init {
        val room = contentW - (contentW * HERO_SHARE / 100) - GAP
        bigCols = ((room + INNER_GAP) / (MIN_BIG_W + INNER_GAP)).coerceAtLeast(1)
        bigW = (room - INNER_GAP * (bigCols - 1)) / bigCols
        bigH = bigW * 9 / 16
        heroH = 2 * bigH + INNER_GAP
        // The hero takes what the tiles leave, so the block always ends at the right margin.
        heroW = contentW - GAP - (bigCols * bigW + INNER_GAP * (bigCols - 1))
        bigCount = bigCols * BIG_ROWS
    }

    val heroBox = Box(margin, mainY, heroW, heroH)

    /** The i-th big tile, row by row. */
    fun bigBox(i: Int): Box =
        Box(margin + heroW + GAP + (i % bigCols) * (bigW + INNER_GAP), mainY + (i / bigCols) * (bigH + INNER_GAP), bigW, bigH)

    val captionY = mainY + heroH + 16
    val labelY = mainY + heroH + 62
    val gridY = mainY + heroH + 90

    /** The others: 16:9 tiles at about [MIN_OTHER_W], a row pitch with room for the focused name. */
    val otherCols = ((contentW + GAP) / (MIN_OTHER_W + GAP)).coerceAtLeast(1)
    val otherW = (contentW - GAP * (otherCols - 1)) / otherCols
    val otherH = otherW * 9 / 16
    val rowPitch = otherH + NAME_ROOM

    fun otherBox(i: Int): Box = Box(margin + (i % otherCols) * (otherW + GAP), gridY + (i / otherCols) * rowPitch, otherW, otherH)

    fun otherRows(count: Int): Int = (count + otherCols - 1) / otherCols

    /**
     * How far the page has glided up while focus is in the others' row [row]: the first two rows
     * sit under the label near the top; past them the focused row stays the second one shown.
     */
    fun scrollForRow(row: Int): Int =
        gridY - (safeV + LABEL_FROM_TOP + LABEL_TO_GRID) + (row.coerceAtLeast(1) - 1) * rowPitch

    companion object {
        const val HEADER_H = 46
        const val GAP = 20
        const val INNER_GAP = 16
        const val BIG_ROWS = 2
        const val HERO_SHARE = 43
        const val MIN_BIG_W = 175
        const val MIN_OTHER_W = 150
        const val NAME_ROOM = 34
        const val LABEL_FROM_TOP = 65
        const val LABEL_TO_GRID = 30
        const val HERO_RADIUS = 16f
        const val BIG_RADIUS = 12f
        const val OTHER_RADIUS = 10f
    }
}
