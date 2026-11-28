package cloud.samlo.couch.remote

/**
 * Where the D-pad is in a list of rows split into [pages] (index ranges, in order), as the Settings
 * panel's three tabs. With [tabs], Up from a page's first row goes to the tab strip, Left and Right
 * there change the page, and Down goes back into it. Each move returns whether it did anything, so
 * the caller knows to redraw; Left and Right on a row aren't moves (they adjust it).
 */
class PanelCursor(private val pages: List<IntRange>, private val tabs: Boolean) {
    var page = 0
        private set
    var row = 0
        private set
    var onTabs = false
        private set

    /** Puts the cursor on row [index], on its page. */
    fun go(index: Int) {
        val at = pages.indexOfFirst { index in it }
        if (at < 0) return
        page = at
        row = index
        onTabs = false
    }

    fun up(): Boolean {
        if (onTabs) return false
        if (row > pages[page].first) {
            row--
            return true
        }
        if (!tabs) return false
        onTabs = true
        return true
    }

    fun down(): Boolean {
        if (onTabs) {
            onTabs = false
            row = pages[page].first
            return true
        }
        if (row >= pages[page].last) return false
        row++
        return true
    }

    /** On the tab strip, the page [by] away (never past either end); false on a row. */
    fun across(by: Int): Boolean {
        if (!onTabs) return false
        val next = (page + by).coerceIn(0, pages.lastIndex)
        if (next == page) return false
        page = next
        row = pages[next].first
        return true
    }
}
