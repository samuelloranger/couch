package cloud.samlo.couch

import cloud.samlo.couch.ui.UiScale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class UiScaleTest {
    @Test
    fun defaultIsOneOfTheChoices() {
        assertEquals(85, UiScale.DEFAULT)
        assertTrue(UiScale.DEFAULT in UiScale.CHOICES)
        assertEquals(listOf(100, 90, 85), UiScale.CHOICES)
    }

    @Test
    fun anUnknownStoredValueFallsBackToTheDefault() {
        assertEquals(UiScale.DEFAULT, UiScale.normalize(0))
        assertEquals(UiScale.DEFAULT, UiScale.normalize(-5))
        assertEquals(UiScale.DEFAULT, UiScale.normalize(87))
        assertEquals(UiScale.DEFAULT, UiScale.normalize(1000))
        UiScale.CHOICES.forEach { assertEquals(it, UiScale.normalize(it)) }
    }

    @Test
    fun densityScalesAndRounds() {
        assertEquals(320, UiScale.density(320, 100))
        assertEquals(288, UiScale.density(320, 90))
        assertEquals(272, UiScale.density(320, 85))
        // 213 dpi (a 720p TV): 181.05 rounds down, 191.7 rounds up.
        assertEquals(181, UiScale.density(213, 85))
        assertEquals(192, UiScale.density(213, 90))
        // An invalid percentage behaves as the default, never as zero.
        assertEquals(272, UiScale.density(320, 0))
        assertTrue(UiScale.density(1, 85) >= 1)
    }

    @Test
    fun theCanvasGrowsInDpAsTheDensityDrops() {
        assertEquals(960, UiScale.widthDp(1920, 320))
        assertEquals(540, UiScale.widthDp(1080, 320))
        assertEquals(1129, UiScale.widthDp(1920, UiScale.density(320, 85)))
        assertEquals(635, UiScale.widthDp(1080, UiScale.density(320, 85)))
        assertEquals(1067, UiScale.widthDp(1920, UiScale.density(320, 90)))
    }
}
