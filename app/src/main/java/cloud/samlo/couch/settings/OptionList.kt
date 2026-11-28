package cloud.samlo.couch.settings

import android.app.Activity
import android.graphics.Color
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.LinearLayout
import android.widget.TextView
import cloud.samlo.couch.R
import cloud.samlo.couch.data.Config
import cloud.samlo.couch.data.UserFiles
import cloud.samlo.couch.ui.Fonts
import cloud.samlo.couch.ui.Tokens
import cloud.samlo.couch.ui.Type
import cloud.samlo.couch.ui.dp

/** A value a [OptionList.choice] row can take: what it shows, and what is stored. */
class Option(val label: String, val value: String)

/**
 * Builds the rows of a settings page. Every change is saved at once (the home screen picks it
 * up when it comes back), and [config] is read on each use so a reloaded config is honoured.
 */
class OptionList(
    private val activity: Activity,
    private val screen: SettingsLayout,
    private val config: () -> Config,
    private val files: UserFiles,
) {
    fun rows(): List<OptionRow> = screen.items().filterIsInstance<OptionRow>()

    /** Re-applies the focus highlight and redraws the switches, e.g. after the accent changed. */
    fun restyle() = rows().forEach {
        it.background = optionBackground(activity)
        it.refresh()
    }

    /** Godmode's headers: `// SECTION` in phosphor green monospace, its one structural cue. */
    var mono = false

    fun header(text: String) {
        screen.list.addView(TextView(activity).apply {
            this.text = if (mono) "// ${text.uppercase()}" else text
            textSize = Type.LABEL
            letterSpacing = 0.06f
            typeface = if (mono) android.graphics.Typeface.create(android.graphics.Typeface.MONOSPACE, android.graphics.Typeface.BOLD) else Fonts.hanken(activity, 600)
            setTextColor(if (mono) Tokens.GODMODE_COLOR else Tokens.textMuted)
            setPadding(activity.dp(inset()), activity.dp(if (screen.list.childCount == 0) 0 else 22), 0, activity.dp(8))
        })
    }

    /** A quiet line under a header, for what a list says when it is empty. */
    fun note(text: String) {
        screen.list.addView(TextView(activity).apply {
            this.text = text
            textSize = Type.LABEL
            typeface = Fonts.hanken(activity, 500)
            setTextColor(Tokens.textMuted)
            setPadding(activity.dp(inset()), 0, 0, activity.dp(10))
        })
    }

    private fun inset() = if (screen.withRail) 12 else 20

    fun add(title: String, help: String, valueOf: () -> String): OptionRow {
        val row = OptionRow(activity, help, valueOf, screen, compact = screen.withRail)
        row.id = View.generateViewId()
        row.label.text = title
        val parent = container ?: screen.list
        val height = activity.dp(if (screen.withRail) COMPACT_H else ROW_H)
        // Every row keeps this height whatever has focus, so nothing below it can move.
        val params = if (parent.orientation == LinearLayout.HORIZONTAL) LinearLayout.LayoutParams(0, height, 1f) else LinearLayout.LayoutParams(MATCH_PARENT, height)
        params.bottomMargin = activity.dp(4)
        if (nesting) params.marginStart = activity.dp(NEST)
        parent.addView(row, params)
        return row
    }

    /** Where [add] puts the next rows: a line of a two-column grid, instead of the list. */
    private var container: LinearLayout? = null

    /** Rows added in [block] go side by side in one line of a grid, [gap] dp apart. */
    fun line(gap: Int, block: () -> Unit) {
        val line = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            tag = SettingsLayout.PAIR
        }
        screen.list.addView(line, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        container = line
        try {
            block()
        } finally {
            container = null
        }
        // The gap sits between the two rows; a lone row keeps its half of the line, an empty one beside it.
        if (line.childCount == 1) line.addView(View(activity), LinearLayout.LayoutParams(0, 0, 1f))
        (0 until line.childCount - 1).forEach { (line.getChildAt(it).layoutParams as LinearLayout.LayoutParams).marginEnd = activity.dp(gap) }
    }

    private var nesting = false

    /** Rows added in [block] sit indented, under the option they depend on. */
    fun nested(block: () -> Unit) {
        nesting = true
        try {
            block()
        } finally {
            nesting = false
        }
    }

    /** Called after every saved change, e.g. to update a summary elsewhere on screen. */
    var onSave: (() -> Unit)? = null

    fun save(row: OptionRow) {
        config().save(files.dir)
        row.refresh()
        onSave?.invoke()
    }

    /**
     * Left/right step through [options] without wrapping; OK steps forward and comes round again.
     * Short lists show every option at once, on Customize in its detail column.
     * [shown] may swap the label for a warning; stepping still starts from the stored value.
     */
    fun choice(title: String, help: String, options: List<Option>, get: () -> String, shown: (String) -> String = { it }, set: (String) -> Unit) {
        val labelOf = { options.firstOrNull { it.value == get() }?.label ?: get() }
        val compact = screen.withRail
        val row = add(title, help) { if (compact) shown(labelOf()) else "$PREV  ${shown(labelOf())}  $NEXT" }
        val index = { options.indexOfFirst { it.value == get() }.coerceAtLeast(0) }
        val labels = options.map { it.label }
        if (compact) row.detail(OptionChips(activity, labels), R.string.keys_step) { it.select(index()) }
        else if (Segments.fit(labels)) row.use(Segments(activity, labels)) { it.select(index()) }
        stepper(row, options.size, index) { set(options[it].value) }
    }

    /** The accent colours, named, in the detail column; left/right and OK step through them like a choice. */
    fun swatches(title: String, help: String, colors: List<String>, names: List<String>, get: () -> String, set: (String) -> Unit) {
        val index = { colors.indexOf(get()).coerceAtLeast(0) }
        val row = add(title, help) { names[index()] }
        row.detail(NamedSwatches(activity, colors.map { Color.parseColor(it) }, names), R.string.keys_step) { it.select(index()) }
        stepper(row, colors.size, index) { set(colors[it]) }
    }

    /** Left and right move to the value before or after, and stop at the ends; OK goes on round. */
    private fun stepper(row: OptionRow, count: Int, index: () -> Int, set: (Int) -> Unit) {
        row.ends = { (index() == 0) to (index() == count - 1) }
        row.consumesLeft = { index() > 0 }
        row.refresh()
        val move = { to: Int ->
            set(to)
            save(row)
        }
        row.setOnClickListener { move(Stepping.cycle(index(), count)) }
        row.setOnKeyListener { _, keyCode, event ->
            val by = when (keyCode) {
                KeyEvent.KEYCODE_DPAD_LEFT -> -1
                KeyEvent.KEYCODE_DPAD_RIGHT -> 1
                else -> return@setOnKeyListener false
            }
            val to = Stepping.next(index(), by, count)
            when {
                event.action != KeyEvent.ACTION_DOWN -> false
                to != null -> move(to).let { true }
                // Past the last value nothing happens; past the first, a fresh Left leaves for the groups.
                by > 0 || event.repeatCount > 0 -> true
                else -> false
            }
        }
    }

    fun toggle(title: String, help: String, get: () -> Boolean, set: (Boolean) -> Unit): OptionRow {
        val row = add(title, help) { activity.getString(if (get()) R.string.yes else R.string.no) }
        if (screen.withRail) row.detail(ValueDetail(activity, withSwitch = true), R.string.keys_switch) { it.show(activity.getString(if (get()) R.string.yes else R.string.no), get()) }
        else row.use(SwitchView(activity)) { it.on = get() }
        row.setOnClickListener {
            set(!get())
            save(row)
        }
        return row
    }

    /** OK opens a text field beside the row; [placeholder] is what an empty value shows and what the field hints. */
    fun text(title: String, help: String, placeholder: String, valueOf: () -> String, set: (String) -> Unit) {
        val row = add(title, help, valueOf)
        if (screen.withRail) {
            row.detail(ValueDetail(activity, withSwitch = false), R.string.keys_edit) { it.show(valueOf()) }
        } else {
            row.value.background = underline(activity)
            row.value.setPadding(0, 0, 0, activity.dp(3))
        }
        row.setOnClickListener {
            val current = valueOf().let { if (it == placeholder) "" else it.removePrefix("r/") }
            Dialogs.text(activity, row, current, placeholder) {
                set(it)
                save(row)
            }
        }
    }

    /** Does something here, on this screen; shows [valueOf] and no arrow. */
    fun link(title: String, help: String, valueOf: () -> String = { "" }, onClick: () -> Unit): OptionRow = action(title, help, valueOf, null, onClick)

    /** Opens another page of settings. */
    fun page(title: String, help: String, valueOf: () -> String = { "" }, onClick: () -> Unit) = action(title, help, valueOf, "›", onClick)

    /** Leaves settings: for Android's own screens, or back to the home screen. */
    fun leaves(title: String, help: String, valueOf: () -> String = { "" }, onClick: () -> Unit) = action(title, help, valueOf, LEAVES, onClick)

    private fun action(title: String, help: String, valueOf: () -> String, mark: String?, onClick: () -> Unit): OptionRow {
        val row = add(title, help) { if (mark == null) valueOf() else withMark(valueOf(), mark) }
        if (screen.withRail) row.detail(ValueDetail(activity, withSwitch = false), R.string.keys_open) { it.show(valueOf()) }
        row.setOnClickListener { onClick() }
        return row
    }

    private fun withMark(value: String, mark: String) = if (value.isEmpty()) mark else "$value  $mark"

    private companion object {
        const val NEST = 14
        const val ROW_H = 52
        const val COMPACT_H = 36
    }
}
