package cloud.samlo.couch.mosaic

import android.view.KeyEvent
import android.view.View
import androidx.test.ext.junit.rules.ActivityScenarioRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import cloud.samlo.couch.ui.Card
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The Mosaic's D-pad map over crafted data (see [MosaicTestActivity.defaultData]: sixteen apps a
 * to p, the first [MosaicLayout.bigCount] on the big tiles, a program in the hero). The arrows go
 * through the framework's focus search, exactly as a remote's presses reach [MosaicScreen.focusSearch].
 */
@RunWith(AndroidJUnit4::class)
class MosaicFocusTest {
    @get:Rule
    val activityRule = ActivityScenarioRule(MosaicTestActivity::class.java)

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private lateinit var activity: MosaicTestActivity
    private lateinit var layout: MosaicLayout

    @Before
    fun setUp() {
        activityRule.scenario.onActivity { a ->
            activity = a
            layout = a.mosaicLayout()
        }
        instrumentation.waitForIdleSync()
    }

    private fun key(code: Int) = instrumentation.sendKeyDownUpSync(code)

    private fun focused(): View = activity.currentFocus ?: error("nothing has focus")

    private fun focusedKey(): String = (focused() as Card).tile.key

    private fun presses(code: Int, times: Int) = repeat(times) { key(code) }

    @Test
    fun bindPlacesFocusOnTheHero() {
        assertEquals("couch:hero", focusedKey())
        assertEquals(0f, activity.mosaic.scrollTargetPx, 0f)
    }

    @Test
    fun heroReachesTheBigTilesAndBack() {
        key(KeyEvent.KEYCODE_DPAD_RIGHT)
        assertEquals("a", focusedKey())
        key(KeyEvent.KEYCODE_DPAD_RIGHT)
        assertEquals("b", focusedKey())
        presses(KeyEvent.KEYCODE_DPAD_LEFT, 2)
        assertEquals("couch:hero", focusedKey())
        // Left and Right stop at the edges instead of wrapping.
        key(KeyEvent.KEYCODE_DPAD_LEFT)
        assertEquals("couch:hero", focusedKey())
    }

    @Test
    fun rightStopsAtTheLastBigColumn() {
        presses(KeyEvent.KEYCODE_DPAD_RIGHT, 1 + layout.bigCols + 2)
        assertEquals(('a' + layout.bigCols - 1).toString(), focusedKey())
    }

    @Test
    fun downFromTheBigTilesReachesTheOthersAndThePageGlides() {
        key(KeyEvent.KEYCODE_DPAD_RIGHT)
        // Down through both big rows, then into the first row of the others.
        presses(KeyEvent.KEYCODE_DPAD_DOWN, 2)
        val first = ('a' + layout.bigCount)
        assertTrue(focusedKey() >= first.toString())
        assertTrue(activity.mosaic.scrollTargetPx < 0f)
    }

    @Test
    fun upFromTheFirstOthersRowReturnsToTheTop() {
        key(KeyEvent.KEYCODE_DPAD_RIGHT)
        presses(KeyEvent.KEYCODE_DPAD_DOWN, 2)
        val down = activity.mosaic.scrollTargetPx
        assertNotEquals(0f, down)
        key(KeyEvent.KEYCODE_DPAD_UP)
        assertEquals(0f, activity.mosaic.scrollTargetPx, 0f)
        // Back among the big tiles.
        assertTrue(focusedKey() < ('a' + layout.bigCount).toString())
    }

    @Test
    fun deeperRowsGlideFurther() {
        key(KeyEvent.KEYCODE_DPAD_RIGHT)
        presses(KeyEvent.KEYCODE_DPAD_DOWN, 2)
        val first = activity.mosaic.scrollTargetPx
        presses(KeyEvent.KEYCODE_DPAD_DOWN, 2)
        assertTrue(activity.mosaic.scrollTargetPx <= first)
    }

    @Test
    fun theLastRowStopsAtItsEnd() {
        key(KeyEvent.KEYCODE_DPAD_RIGHT)
        presses(KeyEvent.KEYCODE_DPAD_DOWN, 8)
        val at = focused()
        key(KeyEvent.KEYCODE_DPAD_DOWN)
        assertSame(at, focused())
    }

    @Test
    fun homeGoesBackToTheTopOnTheHero() {
        key(KeyEvent.KEYCODE_DPAD_RIGHT)
        presses(KeyEvent.KEYCODE_DPAD_DOWN, 3)
        assertNotEquals(0f, activity.mosaic.scrollTargetPx)
        instrumentation.runOnMainSync { activity.mosaic.reset() }
        instrumentation.waitForIdleSync()
        assertEquals("couch:hero", focusedKey())
        assertEquals(0f, activity.mosaic.scrollTargetPx, 0f)
    }

    @Test
    fun backFromTheOthersReturnsToTheHero() {
        key(KeyEvent.KEYCODE_DPAD_RIGHT)
        presses(KeyEvent.KEYCODE_DPAD_DOWN, 2)
        instrumentation.runOnMainSync {
            activity.consumes(KeyEvent.KEYCODE_BACK, KeyEvent.ACTION_DOWN)
            activity.consumes(KeyEvent.KEYCODE_BACK, KeyEvent.ACTION_UP)
        }
        instrumentation.waitForIdleSync()
        assertEquals("couch:hero", focusedKey())
    }

    @Test
    fun theUtilityTilesAreLastAndSettingsOpens() {
        key(KeyEvent.KEYCODE_DPAD_RIGHT)
        presses(KeyEvent.KEYCODE_DPAD_DOWN, 8)
        // The last row holds the leftover apps, then Inputs and Settings: walk right to the end.
        presses(KeyEvent.KEYCODE_DPAD_RIGHT, layout.otherCols)
        assertEquals("couch:settings", focusedKey())
        key(KeyEvent.KEYCODE_DPAD_CENTER)
        instrumentation.waitForIdleSync()
        assertEquals(1, activity.settingsOpened)
    }

    @Test
    fun moveLiftsATileAndDropSavesTheOrder() {
        key(KeyEvent.KEYCODE_DPAD_RIGHT)
        instrumentation.runOnMainSync { activity.mosaic.startMove("a") }
        assertEquals("a", activity.mosaic.moving)
        instrumentation.runOnMainSync {
            activity.consumes(KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.ACTION_DOWN)
            activity.consumes(KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.ACTION_UP)
        }
        instrumentation.waitForIdleSync()
        assertEquals(null, activity.mosaic.moving)
        val (order, key, at) = activity.moves.single()
        assertEquals("a", key)
        assertEquals(1, at)
        assertEquals(listOf("b", "a"), order.take(2))
    }

    @Test
    fun backCancelsAMove() {
        key(KeyEvent.KEYCODE_DPAD_RIGHT)
        instrumentation.runOnMainSync {
            activity.mosaic.startMove("a")
            activity.consumes(KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.ACTION_DOWN)
            activity.consumes(KeyEvent.KEYCODE_BACK, KeyEvent.ACTION_DOWN)
        }
        assertEquals(null, activity.mosaic.moving)
        assertTrue(activity.moves.isEmpty())
    }
}
