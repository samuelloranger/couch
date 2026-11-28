package cloud.samlo.couch

import cloud.samlo.couch.remote.OverlayPanel
import cloud.samlo.couch.remote.PanelCursor
import cloud.samlo.couch.remote.PanelRow
import cloud.samlo.couch.remote.PanelView
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PanelGridTest {
    @Test
    fun sectionsAreRunsInOrder() {
        assertEquals(listOf(0 until 2, 2 until 3, 3 until 6), PanelView.sections(listOf("h", "h", "i", "a", "a", "a")))
        assertEquals(emptyList<IntRange>(), PanelView.sections(emptyList()))
    }

    @Test
    fun verticalMovesLandOnTheNearestCellNotTheSameColumnNumber() {
        // Four input cards under three pills: Down from the rightmost pill reaches the card under it.
        val cards = listOf(84f, 264f, 444f, 624f)
        assertEquals(3, PanelView.nearest(cards, 700f))
        assertEquals(1, PanelView.nearest(cards, 250f))
        // Equally close: the first.
        assertEquals(0, PanelView.nearest(listOf(0f, 100f), 50f))
    }

    @Test
    fun everyKindOfCellFitsItsLineAcrossTheSafeWidth() {
        // 960dp less the title-safe margins.
        val width = 960 - 2 * 48
        PanelRow.Style.entries.filter { it.w > 0 }.forEach {
            assertTrue("${it.name} cols", it.cols * it.w + (it.cols - 1) * it.gapX <= width)
        }
        // The default Input panel (pills, four cards, two lines of tiles) stays inside the safe height.
        val tall = 540 - 2 * 27
        val titles = 3 * 20 + 2 * 14
        val body = 2 * PanelRow.Style.PILL.pitch + PanelRow.Style.CARD.pitch + 2 * PanelRow.Style.TILE.pitch
        assertTrue(titles + body + 30 <= tall)
    }

    @Test
    fun aPanelOpenedBeforeItsValuesArrivedGetsThemWhileOpen() {
        // The Settings panel used to keep the list it opened with, so rows read a moment later
        // (picture and sound) only showed on the next opening.
        assertEquals(OverlayPanel.Plan.REPLACE_OPEN, OverlayPanel.plan(empty = false, open = true, same = false))
        assertEquals(OverlayPanel.Plan.BUILD, OverlayPanel.plan(empty = false, open = false, same = false))
        assertEquals(OverlayPanel.Plan.SKIP, OverlayPanel.plan(empty = false, open = true, same = true))
        assertEquals(OverlayPanel.Plan.SKIP, OverlayPanel.plan(empty = true, open = true, same = false))
    }

    @Test
    fun tabsTakeFocusFromTheFirstRowAndSwitchPages() {
        val pages = listOf(0..2, 3..4, 5..9)
        val c = PanelCursor(pages, tabs = true)
        c.go(1)
        assertTrue(c.up())
        assertFalse(c.onTabs)
        assertEquals(0, c.row)
        assertTrue(c.up())
        assertTrue(c.onTabs)
        // Up on the strip goes nowhere; Left before the first page doesn't either.
        assertFalse(c.up())
        assertFalse(c.across(-1))
        assertTrue(c.across(1))
        assertEquals(3, c.row)
        assertTrue(c.across(1))
        assertFalse(c.across(1))
        // Down goes into the page's first row, then through it and stops at its last.
        assertTrue(c.down())
        assertEquals(5, c.row)
        repeat(10) { c.down() }
        assertEquals(9, c.row)
        assertFalse(c.down())
        // On a row Left and Right are not moves: they adjust the value.
        assertFalse(c.across(1))
    }

    @Test
    fun withoutTabsUpStopsAtTheFirstRow() {
        val c = PanelCursor(listOf(0..3), tabs = false)
        c.go(1)
        assertTrue(c.up())
        assertFalse(c.up())
        assertFalse(c.onTabs)
    }
}
