package cloud.samlo.couch

import cloud.samlo.couch.index.HomeRowFit
import org.junit.Assert.assertEquals
import org.junit.Test

class HomeRowFitTest {
    @Test
    fun takesPillsInOrderWhileTheyFit() {
        assertEquals(3, HomeRowFit.count(listOf(100, 100, 100, 100), gap = 10, available = 320))
        assertEquals(2, HomeRowFit.count(listOf(100, 100, 100, 100), gap = 10, available = 319))
    }

    @Test
    fun showsAllWhenThereIsRoomAndNoneWhenThereIsNot() {
        assertEquals(4, HomeRowFit.count(listOf(100, 100, 100, 100), gap = 10, available = 1000))
        assertEquals(0, HomeRowFit.count(listOf(100), gap = 10, available = 50))
        assertEquals(0, HomeRowFit.count(emptyList(), gap = 10, available = 50))
    }
}
