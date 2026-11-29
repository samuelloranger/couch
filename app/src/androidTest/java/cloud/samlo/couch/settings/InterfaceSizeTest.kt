package cloud.samlo.couch.settings

import android.content.Context
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import cloud.samlo.couch.ui.UiScale
import cloud.samlo.couch.ui.canvasW
import cloud.samlo.couch.ui.safeHPx
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Customize drawn at the default interface size: a canvas wider than 960 dp, content inside the safe margins. */
@RunWith(AndroidJUnit4::class)
class InterfaceSizeTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private var before = UiScale.DEFAULT

    @Before
    fun setUp() {
        before = UiScale.percent(context)
        UiScale.set(context, 85)
    }

    @After
    fun tearDown() = UiScale.set(context, before)

    @Test
    fun canvasIsWiderAndTheColumnsStayInsideTheSafeMargins() {
        ActivityScenario.launch(SettingsActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                // A 1080p screen at 85 % is about 1129 dp wide.
                assertTrue(activity.canvasW() > 1100)
                val root = activity.layout.root
                val margin = activity.safeHPx()
                val width = activity.resources.displayMetrics.widthPixels
                for (i in 0 until root.childCount) {
                    val params = root.getChildAt(i).layoutParams as android.widget.FrameLayout.LayoutParams
                    if (params.width > 0) assertTrue(params.leftMargin + params.width <= width - margin + 1)
                }
            }
        }
    }
}
