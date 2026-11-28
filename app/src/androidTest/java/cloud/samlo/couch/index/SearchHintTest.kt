package cloud.samlo.couch.index

import android.graphics.Paint
import android.util.TypedValue
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import cloud.samlo.couch.R
import cloud.samlo.couch.ui.Fonts
import cloud.samlo.couch.ui.Type
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.Locale

/** The search field's hint is shown whole, never ellipsized, in every language the app ships. */
@RunWith(AndroidJUnit4::class)
class SearchHintTest {
    @Test
    fun theHintFitsTheFieldInEveryLanguage() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val metrics = context.resources.displayMetrics
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Fonts.hanken(context, 400)
            textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, Type.LABEL, metrics)
        }
        val available = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, SearchPanel.TEXT_W.toFloat(), metrics)
        for (tag in listOf("en", "fr-CA", "fr")) {
            val config = android.content.res.Configuration(context.resources.configuration).apply { setLocale(Locale.forLanguageTag(tag)) }
            val hint = context.createConfigurationContext(config).getString(R.string.search_hint)
            val width = paint.measureText(hint)
            assertTrue("$tag: \"$hint\" is $width px, the field gives $available", width <= available)
        }
    }
}
