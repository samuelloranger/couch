package cloud.samlo.couch.index

import android.content.Intent
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import cloud.samlo.couch.data.AppUsage
import cloud.samlo.couch.data.Tile
import cloud.samlo.couch.data.Usage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class StatsBarTest {
    private fun letters(view: View): List<TextView> =
        if (view is TextView) listOf(view).filter { it.text.length == 1 }
        else (view as? ViewGroup)?.let { g -> (0 until g.childCount).flatMap { letters(g.getChildAt(it)) } }.orEmpty()

    private fun topIn(root: View, view: View): Int {
        var y = 0
        var v: View = view
        while (v !== root) {
            y += v.top
            v = v.parent as View
        }
        return y
    }

    @Test
    fun dayLettersShareOneTopWhateverTheBarHeights() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val entry = IndexEntry(
            app = Tile("a", Tile.Kind.APP, label = "App a", intent = Intent()),
            icon = null, channels = emptyList(), preferredChannel = null,
            // The tallest bar on the fifth day, the rest small or empty.
            usage = AppUsage(longArrayOf(0, 60_000, 5 * 60_000, 0, 3_600_000, 10 * 60_000, 20 * 60_000), 3, 0L),
        )
        var tops = emptyList<Int>()
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            val bar = StatsBar(context) { }
            bar.show(entry, usageKnown = true, now = System.currentTimeMillis(), clock24h = true)
            bar.measure(View.MeasureSpec.makeMeasureSpec(1000, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED))
            bar.layout(0, 0, bar.measuredWidth, bar.measuredHeight)
            val found = letters(bar)
            assertEquals(Usage.DAYS, found.size)
            tops = found.map { topIn(bar, it) }
        }
        assertTrue("letters at $tops", tops.distinct().size == 1)
    }
}
