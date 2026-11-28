package cloud.samlo.couch

import cloud.samlo.couch.settings.Stepping
import cloud.samlo.couch.settings.Stepping.Left
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SteppingTest {
    @Test fun valuesDoNotWrap() {
        assertNull(Stepping.next(0, -1, 5))
        assertNull(Stepping.next(4, 1, 5))
        assertEquals(1, Stepping.next(0, 1, 5))
        assertEquals(3, Stepping.next(4, -1, 5))
    }

    @Test fun okCyclesBackToTheFirst() {
        assertEquals(0, Stepping.cycle(4, 5))
        assertEquals(3, Stepping.cycle(2, 5))
    }

    @Test fun leftIsBackOnlyWhenNothingElseTakesIt() {
        assertEquals(Left.PASS, Stepping.left(consumed = true, hasNeighbour = false, repeat = 0))
        assertEquals(Left.PASS, Stepping.left(consumed = false, hasNeighbour = true, repeat = 0))
        assertEquals(Left.BACK, Stepping.left(consumed = false, hasNeighbour = false, repeat = 0))
        assertEquals(Left.SWALLOW, Stepping.left(consumed = false, hasNeighbour = false, repeat = 3))
    }
}
