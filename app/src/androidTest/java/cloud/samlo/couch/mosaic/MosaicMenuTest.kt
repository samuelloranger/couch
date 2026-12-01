package cloud.samlo.couch.mosaic

import android.view.KeyEvent
import android.view.View
import androidx.test.ext.junit.rules.ActivityScenarioRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import cloud.samlo.couch.index.AppSheet
import cloud.samlo.couch.ui.Card
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The long-press panel: it opens over the Mosaic with focus inside, and closes with focus back on its tile. */
@RunWith(AndroidJUnit4::class)
class MosaicMenuTest {
    @get:Rule
    val activityRule = ActivityScenarioRule(MosaicTestActivity::class.java)

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private lateinit var activity: MosaicTestActivity
    private lateinit var tile: View

    @Before
    fun setUp() {
        activityRule.scenario.onActivity { activity = it }
        instrumentation.waitForIdleSync()
        // Onto the first big tile, then long-press it.
        instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_RIGHT)
        tile = activity.currentFocus ?: error("nothing has focus")
        assertTrue(tile is Card)
    }

    private fun openMenu() {
        instrumentation.runOnMainSync { tile.performLongClick() }
        instrumentation.waitForIdleSync()
    }

    private fun consumes(code: Int, action: Int): Boolean {
        var used = false
        instrumentation.runOnMainSync { used = activity.consumes(code, action) }
        instrumentation.waitForIdleSync()
        return used
    }

    @Test
    fun longPressOpensThePanelWithFocusInsideIt() {
        assertFalse(activity.mosaic.menuOpen)
        openMenu()
        assertTrue(activity.mosaic.menuOpen)
        val inside = activity.currentFocus
        assertTrue(inside != null && inside !== tile && inside !is Card)
    }

    @Test
    fun backClosesThePanelAndFocusReturnsToTheTile() {
        openMenu()
        consumes(KeyEvent.KEYCODE_BACK, KeyEvent.ACTION_DOWN)
        assertTrue(consumes(KeyEvent.KEYCODE_BACK, KeyEvent.ACTION_UP))
        assertFalse(activity.mosaic.menuOpen)
        assertSame(tile, activity.currentFocus)
    }

    @Test
    fun leftFromTheSheetsEdgeClosesIt() {
        openMenu()
        assertTrue(consumes(KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.ACTION_DOWN))
        assertFalse(activity.mosaic.menuOpen)
        assertSame(tile, activity.currentFocus)
    }

    @Test
    fun theMenuKeyOpensItToo() {
        assertTrue(consumes(KeyEvent.KEYCODE_MENU, KeyEvent.ACTION_DOWN))
        assertTrue(activity.mosaic.menuOpen)
    }

    @Test
    fun focusStaysInsideWhileItIsOpen() {
        openMenu()
        repeat(AppSheet.MAX_TILES - 1) { instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_RIGHT) }
        val lastTile = activity.currentFocus
        // Right at the sheet's edge has nowhere to go: focus never leaks to the tiles beneath.
        instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_RIGHT)
        assertEquals(lastTile, activity.currentFocus)
        assertTrue(activity.mosaic.menuOpen)
    }

    @Test
    fun everyArrangeTileFitsOnScreen() {
        openMenu()
        repeat(AppSheet.MAX_TILES - 1) { instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_RIGHT) }
        val lastTile = activity.currentFocus ?: error("nothing has focus")
        // Laid-out position, summed up to the window: the panel's slide-in translation doesn't count.
        var right = lastTile.width
        var view: View = lastTile
        while (true) {
            right += view.left
            view = view.parent as? View ?: break
        }
        val screen = activity.window.decorView.width
        assertTrue("last tile ends at $right px, past the screen's $screen", right <= screen)
    }
}
