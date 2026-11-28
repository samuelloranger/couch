package cloud.samlo.couch

import cloud.samlo.couch.godmode.Gating
import org.junit.Assert.assertEquals
import org.junit.Test

class GatingTest {
    @Test fun markerOnlyStandsInForAnEmptyValue() {
        assertEquals("needs", Gating.value(false, "", "needs"))
        assertEquals("", Gating.value(true, "", "needs"))
        assertEquals("Press OK again", Gating.value(false, "Press OK again", "needs"))
        assertEquals("On", Gating.value(true, "On", "needs"))
    }
}
