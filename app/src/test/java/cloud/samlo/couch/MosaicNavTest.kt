package cloud.samlo.couch

import cloud.samlo.couch.mosaic.Box
import cloud.samlo.couch.mosaic.MosaicLayout
import cloud.samlo.couch.mosaic.MosaicNav
import org.junit.Assert.assertEquals
import org.junit.Test

class MosaicNavTest {
    private val l = MosaicLayout(1129, 635, 56, 31)

    /** Header pill, hero, six big tiles, then six others and two utility tiles in rows of six. */
    private val pill = Box(900, l.headerY, 120, 46)
    private val hero = l.heroBox
    private val big = List(l.bigCount) { l.bigBox(it) }
    private val others = List(8) { l.otherBox(it) }
    private val all = listOf(pill, hero) + big + others

    private fun go(from: Box, dir: Int): Box? = MosaicNav.pick(from, dir, all).let { if (it < 0) null else all[it] }

    @Test
    fun heroReachesTheUpperTileRowAndBack() {
        assertEquals(big[0], go(hero, MosaicNav.RIGHT))
        assertEquals(hero, go(big[0], MosaicNav.LEFT))
        assertEquals(hero, go(big[3], MosaicNav.LEFT))
    }

    @Test
    fun rowsStopAtTheirEnds() {
        assertEquals(null, go(big[2], MosaicNav.RIGHT))
        assertEquals(null, go(others[5], MosaicNav.RIGHT))
        assertEquals(null, go(others[0], MosaicNav.LEFT))
        assertEquals(null, go(hero, MosaicNav.LEFT))
        assertEquals(null, go(others[6], MosaicNav.DOWN))
    }

    @Test
    fun verticalMovesPickTheNearestRowAndColumn() {
        assertEquals(big[3], go(big[0], MosaicNav.DOWN))
        assertEquals(big[0], go(big[3], MosaicNav.UP))
        assertEquals(others[4], go(big[4], MosaicNav.DOWN))
        assertEquals(others[6], go(others[0], MosaicNav.DOWN))
    }

    @Test
    fun theHeaderIsAboveTheMainBlock() {
        assertEquals(pill, go(big[2], MosaicNav.UP))
        assertEquals(pill, go(hero, MosaicNav.UP))
        assertEquals(big[2], go(pill, MosaicNav.DOWN))
    }
}
