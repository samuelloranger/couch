package cloud.samlo.couch.index

import android.content.Intent
import android.view.KeyEvent
import android.view.View
import android.widget.TextView
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import cloud.samlo.couch.data.Tile
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/** The app sheet of an app with no channel: focus in, down to the usage request, left back to the list. */
class IndexSheetTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private var scenario: ActivityScenario<IndexTestActivity>? = null
    private lateinit var activity: IndexTestActivity

    private fun launch(channelsKnown: Boolean) {
        val app = IndexEntry(
            app = Tile("z", Tile.Kind.APP, label = "App z", intent = Intent()),
            icon = null, channels = emptyList(), preferredChannel = null, usage = null,
        )
        IndexTestActivity.data = IndexData(listOf(app), usageKnown = false, inputs = emptyList(), channelsKnown = channelsKnown)
        scenario = ActivityScenario.launch(IndexTestActivity::class.java).also { it.onActivity { a -> activity = a } }
        instrumentation.waitForIdleSync()
    }

    @After
    fun tearDown() {
        scenario?.close()
        IndexTestActivity.data = null
    }

    private fun key(code: Int) = instrumentation.sendKeyDownUpSync(code)

    private fun focused(): View = activity.currentFocus ?: error("nothing has focus")

    @Test
    fun rightEntersTheSheetDownReachesTheUsageRequestAndLeftReturnsToTheList() {
        launch(channelsKnown = true)
        val row = focused()
        assertTrue(row is AppRow)
        key(KeyEvent.KEYCODE_DPAD_RIGHT)
        assertEquals("Open App z", (focused() as TextView).text.toString())
        key(KeyEvent.KEYCODE_DPAD_DOWN)
        val allow = focused()
        assertTrue(allow is ActionButton)
        key(KeyEvent.KEYCODE_DPAD_UP)
        assertEquals("Open App z", (focused() as TextView).text.toString())
        key(KeyEvent.KEYCODE_DPAD_LEFT)
        assertSame(row, focused())
    }

    @Test
    fun theSheetTakesNoFocusWhileTheChannelsLoad() {
        launch(channelsKnown = false)
        val row = focused()
        key(KeyEvent.KEYCODE_DPAD_RIGHT)
        assertSame(row, focused())
    }
}
