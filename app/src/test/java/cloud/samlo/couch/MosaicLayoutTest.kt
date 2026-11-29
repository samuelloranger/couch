package cloud.samlo.couch

import cloud.samlo.couch.mosaic.MosaicLayout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MosaicLayoutTest {
    private val small = MosaicLayout(960, 540, 960 * 5 / 100, 540 * 5 / 100)
    private val large = MosaicLayout(1129, 635, 1129 * 5 / 100, 635 * 5 / 100)

    @Test
    fun columnsFollowTheCanvas() {
        assertEquals(2, small.bigCols)
        assertEquals(4, small.bigCount)
        assertEquals(5, small.otherCols)
        assertEquals(3, large.bigCols)
        assertEquals(6, large.bigCount)
        assertEquals(6, large.otherCols)
    }

    @Test
    fun tilesAreSixteenByNine() {
        for (l in listOf(small, large)) {
            assertEquals(l.bigW * 9 / 16, l.bigH)
            assertEquals(l.otherW * 9 / 16, l.otherH)
            assertEquals(2 * l.bigH + MosaicLayout.INNER_GAP, l.heroH)
        }
        assertTrue(large.bigW in 170..200)
    }

    @Test
    fun theMainBlockEndsAtTheRightMargin() {
        for (l in listOf(small, large)) {
            val last = l.bigBox(l.bigCols - 1)
            assertTrue(l.width - l.margin - last.right in 0..1)
            assertEquals(l.margin, l.heroBox.x)
            assertEquals(l.heroBox.right + MosaicLayout.GAP, l.bigBox(0).x)
            assertEquals(l.bigBox(0).y + l.bigH + MosaicLayout.INNER_GAP, l.bigBox(l.bigCols).y)
        }
    }

    @Test
    fun othersStartBelowTheCaptionAndLabel() {
        for (l in listOf(small, large)) {
            assertTrue(l.captionY > l.mainY + l.heroH)
            assertTrue(l.labelY > l.captionY)
            assertTrue(l.gridY > l.labelY)
            assertEquals(l.gridY + l.rowPitch, l.otherBox(l.otherCols).y)
            assertEquals(l.margin, l.otherBox(0).x)
        }
        // The first row of others peeks above the bottom edge on both canvases.
        assertTrue(small.gridY < small.height)
        assertTrue(large.gridY + large.otherH < large.height)
    }

    @Test
    fun glideOnlyAsFarAsTheFocusedRowNeeds() {
        // On the larger canvas the first row of others fits under the main block: focusing it moves nothing.
        assertEquals(0, large.scrollForRow(0))
        for (l in listOf(small, large)) {
            assertTrue(l.scrollForRow(0) >= 0)
            // Further down, each row brings the page up by one row pitch, and the row clears the margin.
            val deep = 5
            assertEquals(l.scrollForRow(deep - 1) + l.rowPitch, l.scrollForRow(deep))
            assertTrue(l.gridY + deep * l.rowPitch + l.otherH + MosaicLayout.NAME_ROOM - l.scrollForRow(deep) <= l.height - l.safeV)
        }
    }

    @Test
    fun rowCounts() {
        assertEquals(3, large.otherRows(13))
        assertEquals(1, large.otherRows(6))
        assertEquals(0, large.otherRows(0))
    }
}
