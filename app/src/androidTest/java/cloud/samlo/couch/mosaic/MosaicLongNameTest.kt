package cloud.samlo.couch.mosaic

import android.content.Context
import android.content.Intent
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import cloud.samlo.couch.data.Tile
import cloud.samlo.couch.index.Hero
import cloud.samlo.couch.index.IndexData
import cloud.samlo.couch.index.IndexEntry
import cloud.samlo.couch.index.IndexText
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** A custom app name longer than its line ends in an ellipsis instead of being cut mid-word (#82). */
@RunWith(AndroidJUnit4::class)
class MosaicLongNameTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()

    @After
    fun tearDown() {
        MosaicTestActivity.data = null
    }

    private fun texts(view: View): List<TextView> = when (view) {
        is TextView -> listOf(view)
        is ViewGroup -> (0 until view.childCount).flatMap { texts(view.getChildAt(it)) }
        else -> emptyList()
    }

    private fun assertEllipsized(activity: MosaicTestActivity, count: Int) {
        // The screen's own lines; tiles without artwork draw their label in another view.
        val long = texts(activity.mosaic).filterIsInstance<IndexText>().filter { it.text.startsWith(LONG) }
        assertEquals(count, long.size)
        long.forEach { assertTrue("cut without an ellipsis at ${it.width} px", it.layout.getEllipsisCount(0) > 0) }
    }

    @Test
    fun longNamesEndInAnEllipsis() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val layout = context.mosaicLayout()
        MosaicTestActivity.data = IndexData(
            ('a'..'p').map { key ->
                IndexEntry(
                    app = Tile("$key", Tile.Kind.APP, label = LONG, intent = Intent()),
                    icon = null, channels = emptyList(), preferredChannel = null, usage = null,
                )
            },
            layout.bigCount, usageKnown = false, inputs = emptyList(),
            // Without progress the hero's line is the app's name.
            hero = Hero(Tile("p1", Tile.Kind.PROGRAM, "A program", Intent(), packageName = "a"), "a", LONG, null, program = true),
            layout = layout,
        )
        ActivityScenario.launch(MosaicTestActivity::class.java).use { scenario ->
            instrumentation.waitForIdleSync()
            // The hero's line.
            scenario.onActivity { assertEllipsized(it, 1) }
            instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_RIGHT)
            instrumentation.waitForIdleSync()
            // The caption under the main block, on a big tile.
            scenario.onActivity { assertEllipsized(it, 2) }
            repeat(2) { instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_DOWN) }
            instrumentation.waitForIdleSync()
            // And the focused tile's name under it.
            scenario.onActivity { assertEllipsized(it, 3) }
        }
    }

    private companion object {
        val LONG = "A very long application name ".repeat(12).trim()
    }
}
