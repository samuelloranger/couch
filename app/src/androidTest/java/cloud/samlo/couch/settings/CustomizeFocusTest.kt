package cloud.samlo.couch.settings

import android.content.Context
import android.view.KeyEvent
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import cloud.samlo.couch.R
import cloud.samlo.couch.data.Config
import cloud.samlo.couch.data.UserFiles
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The Customize focus paths behind #81 and #83, driven with the D-pad exactly as the QA repros
 * press it: toggling Weather must keep the Clock group on screen (no Appearance rows stacked
 * above it, rail still on Clock, focus back on Weather), and flipping godmode in another
 * activity must add or drop the Godmode row when Customize resumes.
 */
@RunWith(AndroidJUnit4::class)
class CustomizeFocusTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val files = UserFiles(context)
    private var weatherBefore = true
    private var godmodeBefore = false

    @Before
    fun setUp() {
        val config = Config.load(files.dir)
        weatherBefore = config.weather
        godmodeBefore = config.godmode
        config.weather = true
        config.godmode = false
        config.save(files.dir)
    }

    @After
    fun tearDown() {
        val config = Config.load(files.dir)
        config.weather = weatherBefore
        config.godmode = godmodeBefore
        config.save(files.dir)
    }

    private fun key(code: Int) = instrumentation.sendKeyDownUpSync(code)

    private fun labels(activity: SettingsActivity): List<String> =
        activity.layout.items().filterIsInstance<OptionRow>().map { it.label.text.toString() }

    private fun focusedLabel(activity: SettingsActivity): String =
        (activity.currentFocus as? OptionRow)?.label?.text?.toString() ?: error("focus is not on a row: ${activity.currentFocus}")

    private fun selectedGroup(activity: SettingsActivity): Int {
        val rail = activity.layout.rail
        for (i in 0 until rail.childCount) if (rail.getChildAt(i).isSelected) return i
        error("no rail item is selected")
    }

    /** From the rail's first group, down [downs] groups and into the list. */
    private fun openGroup(downs: Int) {
        repeat(downs) { key(KeyEvent.KEYCODE_DPAD_DOWN) }
        instrumentation.waitForIdleSync()
        key(KeyEvent.KEYCODE_DPAD_RIGHT)
        instrumentation.waitForIdleSync()
    }

    @Test
    fun weatherToggleKeepsTheClockGroup() {
        ActivityScenario.launch(SettingsActivity::class.java).use { scenario ->
            instrumentation.waitForIdleSync()
            openGroup(Group.CLOCK.ordinal)
            scenario.onActivity { activity ->
                assertEquals(context.getString(R.string.clock24h), focusedLabel(activity))
            }
            key(KeyEvent.KEYCODE_DPAD_DOWN) // onto Weather
            instrumentation.waitForIdleSync()
            key(KeyEvent.KEYCODE_DPAD_CENTER) // Weather off: the list rebuilds under the focus
            instrumentation.waitForIdleSync()
            scenario.onActivity { activity ->
                val rows = labels(activity)
                assertTrue(rows.contains(context.getString(R.string.weather)))
                assertFalse(rows.contains(context.getString(R.string.accent)))
                assertFalse(rows.contains(context.getString(R.string.city)))
                assertTrue(activity.layout.hint.text.contains(context.getString(R.string.summary_weather_off)))
                assertEquals(Group.CLOCK.ordinal, selectedGroup(activity))
                assertEquals(context.getString(R.string.weather), focusedLabel(activity))
            }
            key(KeyEvent.KEYCODE_DPAD_CENTER) // Weather back on
            instrumentation.waitForIdleSync()
            scenario.onActivity { activity ->
                val rows = labels(activity)
                assertTrue(rows.contains(context.getString(R.string.city)))
                assertFalse(rows.contains(context.getString(R.string.accent)))
                assertEquals(Group.CLOCK.ordinal, selectedGroup(activity))
                assertEquals(context.getString(R.string.weather), focusedLabel(activity))
            }
        }
    }

    @Test
    fun godmodeRowFollowsTheFlipOnResume() {
        ActivityScenario.launch(SettingsActivity::class.java).use { scenario ->
            instrumentation.waitForIdleSync()
            openGroup(Group.COUCH.ordinal)
            scenario.onActivity { activity ->
                assertFalse(labels(activity).contains(context.getString(R.string.godmode)))
            }
            // What the Godmode page does under Customize: flip the flag, save, come back.
            flipGodmode(true)
            scenario.moveToState(androidx.lifecycle.Lifecycle.State.CREATED)
            scenario.moveToState(androidx.lifecycle.Lifecycle.State.RESUMED)
            instrumentation.waitForIdleSync()
            scenario.onActivity { activity ->
                assertTrue(labels(activity).contains(context.getString(R.string.godmode)))
                assertEquals(context.getString(R.string.godmode), focusedLabel(activity))
            }
            flipGodmode(false)
            scenario.moveToState(androidx.lifecycle.Lifecycle.State.CREATED)
            scenario.moveToState(androidx.lifecycle.Lifecycle.State.RESUMED)
            instrumentation.waitForIdleSync()
            scenario.onActivity { activity ->
                assertFalse(labels(activity).contains(context.getString(R.string.godmode)))
                assertEquals(context.getString(R.string.about), focusedLabel(activity))
            }
        }
    }

    private fun flipGodmode(on: Boolean) {
        val config = Config.load(files.dir)
        config.godmode = on
        config.save(files.dir)
    }
}
