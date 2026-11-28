package cloud.samlo.couch.settings

import android.annotation.SuppressLint
import android.content.Context
import android.text.SpannableString
import android.text.Spanned
import android.text.TextUtils
import android.text.style.ForegroundColorSpan
import android.text.style.RelativeSizeSpan
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import cloud.samlo.couch.R
import cloud.samlo.couch.ui.Focus
import cloud.samlo.couch.ui.Fonts
import cloud.samlo.couch.ui.Tokens
import cloud.samlo.couch.ui.Type
import cloud.samlo.couch.ui.dp

/**
 * One focusable option at a fixed height: title on the left, and on the right either its current
 * value or a [control] that shows it. Focus never changes the row: what the row explains is written
 * into the screen's fixed description slot (or, on Customize, its detail column), see
 * [SettingsLayout.describe].
 */
@SuppressLint("ViewConstructor")
class OptionRow(
    context: Context,
    /** What the focused row says about itself. */
    var helpText: String,
    private val valueOf: () -> String,
    private val screen: SettingsLayout,
    /** In Customize's list: shorter, with the value as text, its control in the detail column. */
    val compact: Boolean = false,
) : LinearLayout(context) {
    val label = TextView(context).apply {
        textSize = Type.BODY
        typeface = Fonts.hanken(context, 500)
        setTextColor(Tokens.textPrimary)
        maxLines = 1
        ellipsize = TextUtils.TruncateAt.END
    }
    val value = TextView(context).apply {
        textSize = if (compact) Type.LABEL else Type.BODY
        typeface = Fonts.hanken(context, 500)
        setTextColor(Tokens.textMuted)
        maxLines = 1
        gravity = Gravity.END
    }
    private var control: View? = null
    private var showControl: () -> Unit = {}

    /** The view that shows this row in the detail column, with the keys it answers to; null outside Customize. */
    var detailView: View? = null
        private set
    var keys: Int = R.string.keys_open
        private set
    private var showDetail: () -> Unit = {}

    /** Whether Left edits this row's value; at the first value it doesn't, so it can leave. */
    var consumesLeft: () -> Boolean = { false }

    /** The first and last value are reached: the chevrons there are dimmed. */
    var ends: () -> Pair<Boolean, Boolean> = { false to false }

    /** True while the row waits on something it can't do yet (Godmode without its shell). */
    var dimmed: () -> Boolean = { false }
    var lockNote: String = ""

    /** A colour that says what the value means (granted, needs doing), or null for the usual one. */
    var tone: () -> Int? = { null }

    init {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        isFocusable = true
        isClickable = true
        val pad = context.dp(if (compact) 12 else 20)
        setPadding(pad, 0, pad, 0)
        background = optionBackground(context)
        addView(label, LayoutParams(0, WRAP_CONTENT, 1f))
        addView(value, LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply { marginStart = context.dp(16) })
        setOnFocusChangeListener { _, focused ->
            if (focused) screen.describe(this)
            paint(focused)
        }
        refresh()
    }

    /** What the screen's description shows while this row is focused. */
    fun description(): String = if (lockNote.isNotEmpty() && dimmed()) "$helpText\n$lockNote".trim() else helpText

    private fun paint(focused: Boolean) {
        value.setTextColor(tone() ?: if (focused) Tokens.textPrimary else Tokens.textMuted)
        label.setTextColor(if (dimmed() && !focused) Tokens.textMuted else Tokens.textPrimary)
    }

    /** A leading icon, for rows that stand for an app. */
    fun icon(view: ImageView, sizeDp: Int) {
        addView(view, 0, LayoutParams(context.dp(sizeDp), context.dp(sizeDp)).apply { marginEnd = context.dp(14) })
    }

    /** Shows the row's state with [view] instead of the value text; [show] brings it up to date. */
    fun <T : View> use(view: T, show: (T) -> Unit) {
        control = view
        showControl = { show(view) }
        addView(view, LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply { marginStart = context.dp(16) })
        refresh()
    }

    /** Shows the row in the detail column with [view]; [show] brings it up to date. */
    fun <T : View> detail(view: T, keys: Int, show: (T) -> Unit) {
        screen.addDetail(view)
        detailView = view
        this.keys = keys
        showDetail = { show(view) }
        refresh()
    }

    fun refresh() {
        val ends = ends()
        value.text = valueOf().let { text ->
            when {
                // Roboto draws the arrow small; it is the only thing saying the row leaves Couch.
                text.endsWith(LEAVES) -> SpannableString(text).apply { setSpan(RelativeSizeSpan(1.4f), text.length - 1, text.length, 0) }
                text.startsWith(PREV) && text.endsWith(NEXT) -> SpannableString(text).apply {
                    if (ends.first) setSpan(ForegroundColorSpan(Tokens.graphicIdle), 0, 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                    if (ends.second) setSpan(ForegroundColorSpan(Tokens.graphicIdle), text.length - 1, text.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                }
                else -> text
            }
        }
        paint(isFocused)
        showDetail()
        if (isFocused) screen.describe(this)
        val control = control ?: return
        value.visibility = GONE
        control.visibility = VISIBLE
        showControl()
    }
}

/** Ends the value of a row that leaves settings. */
const val LEAVES = "↗"

/** Brackets a value that Left and Right step through. */
const val PREV = "‹"
const val NEXT = "›"

/** The row focus plate and accent marker while focused; call again after the accent changes. */
fun optionBackground(context: Context) = Focus.rowBackground(context)
