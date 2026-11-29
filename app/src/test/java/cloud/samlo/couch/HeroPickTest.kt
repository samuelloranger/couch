package cloud.samlo.couch

import cloud.samlo.couch.mosaic.HeroPick
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HeroPickTest {
    private val started = { s: String -> s.startsWith("s") }

    @Test
    fun watchNextComesFirst() {
        assertEquals("w1", HeroPick.pick(listOf("w1", "w2"), listOf(listOf("s1")), started))
    }

    @Test
    fun thenTheFirstProgramWithProgressInUsageOrder() {
        assertEquals("s2", HeroPick.pick(emptyList(), listOf(listOf("a1", "a2"), listOf("a3", "s2"), listOf("s9")), started))
    }

    @Test
    fun thenTheMostUsedAppsFirstProgram() {
        assertEquals("a1", HeroPick.pick(emptyList(), listOf(emptyList(), listOf("a1", "a2"), listOf("a3")), started))
    }

    @Test
    fun nothingWhenNoAppHasAny() {
        assertNull(HeroPick.pick(emptyList<String>(), listOf(emptyList(), emptyList()), started))
    }
}

class MosaicTextTest {
    @Test
    fun minutesLeftRoundUpAndNeverReachZero() {
        assertEquals(36, cloud.samlo.couch.mosaic.MosaicText.leftMinutes(3_600_000L, 0.4f))
        assertEquals(1, cloud.samlo.couch.mosaic.MosaicText.leftMinutes(3_600_000L, 1f))
        assertEquals(1, cloud.samlo.couch.mosaic.MosaicText.leftMinutes(30_000L, 0f))
        assertEquals(60, cloud.samlo.couch.mosaic.MosaicText.leftMinutes(3_600_000L, 0f))
    }
}
