package cloud.samlo.couch.settings

/** How a value row moves through its values, and what the Left key means on a page. */
object Stepping {
    /** The index after moving [by] from [index] among [count] values; null past either end, because values do not wrap. */
    fun next(index: Int, by: Int, count: Int): Int? = (index + by).takeIf { it in 0 until count }

    /** OK: the next value, and the first again after the last, so a lone OK still reaches every value. */
    fun cycle(index: Int, count: Int): Int = (index + 1) % count

    /** What Left does on a page without groups beside it. */
    enum class Left { PASS, BACK, SWALLOW }

    /**
     * Left on a page: a row that edits with Left keeps it ([consumed]); otherwise it moves focus
     * left when something is there, and goes Back when nothing is. A held key never goes Back: only a fresh
     * press leaves, so running a value to its end can't carry on out of the page.
     */
    fun left(consumed: Boolean, hasNeighbour: Boolean, repeat: Int): Left = when {
        consumed || hasNeighbour -> Left.PASS
        repeat > 0 -> Left.SWALLOW
        else -> Left.BACK
    }
}
