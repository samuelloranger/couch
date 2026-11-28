package cloud.samlo.couch.settings

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.InsetDrawable
import android.graphics.drawable.StateListDrawable
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import cloud.samlo.couch.index.IndexTokens
import cloud.samlo.couch.ui.Focus
import cloud.samlo.couch.ui.FlatView
import cloud.samlo.couch.ui.Tokens
import cloud.samlo.couch.ui.dp

/**
 * The groups of Customize as an icon strip down the left edge, like the Index's rail: the open
 * group has the accent bar, and an amber dot says a group needs attention. Right or OK steps into
 * the group's list; the group's name and how it is set head the list.
 */
class Rail(private val ctx: SettingsContext) {
    private val items = LinkedHashMap<Group, RailItem>()
    var selected: Group = Group.LOOK
        private set

    /** Fills the rail with every group, [selected] marked. */
    fun build(selected: Group) {
        val rail = ctx.layout.rail
        rail.removeAllViews()
        items.clear()
        for (group in Group.entries) {
            val item = RailItem(ctx.activity, group.icon, ctx.str(group.title))
            items[group] = item
            rail.addView(item, LinearLayout.LayoutParams(ctx.activity.dp(ITEM_W), ctx.activity.dp(ITEM_H)).apply { bottomMargin = ctx.activity.dp(GAP) })
        }
        val all = items.values.toList()
        // The rail is a column of its own: up past the top or down past the bottom stays put.
        all.first().nextFocusUpId = all.first().id
        all.last().nextFocusDownId = all.last().id
        all.forEach { it.nextFocusLeftId = it.id }
        select(selected)
    }

    fun item(group: Group): RailItem = items.getValue(group)

    fun select(group: Group) {
        selected = group
        items.forEach { (g, item) -> item.isSelected = g == group }
    }

    /** An amber dot on [group]'s icon while something in it needs the user. */
    fun badge(group: Group, on: Boolean) = item(group).badge(on)

    /** After the accent changed: the open group's bar and icon take the new colour. */
    fun restyle() = items.values.forEach { it.restyle() }

    /** Lets [onFocus] follow the focus down the rail, and [onEnter] step into the list on the right. */
    fun listen(onFocus: (Group) -> Unit, onEnter: () -> Unit) = items.forEach { (group, item) ->
        item.setOnFocusChangeListener { _, focused -> if (focused) onFocus(group) }
        item.setOnClickListener { onEnter() }
        item.setOnKeyListener { _, keyCode, event ->
            if (keyCode != KeyEvent.KEYCODE_DPAD_RIGHT) return@setOnKeyListener false
            if (event.action == KeyEvent.ACTION_DOWN) onEnter()
            true
        }
    }

    private companion object {
        const val ITEM_W = 60
        const val ITEM_H = 48
        const val GAP = 8
    }
}

/** One group of the [Rail]: an icon in a plate, with the accent bar at the edge while open. */
@SuppressLint("ViewConstructor")
class RailItem(context: Context, icon: Int, title: String) : FrameLayout(context) {
    private val image = ImageView(context).apply { setImageResource(icon) }
    private val bar = FlatView(context)
    private val dot = FlatView(context).apply {
        background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(Tokens.warning)
            setStroke(context.dp(2), Tokens.background)
        }
        visibility = GONE
    }

    init {
        id = View.generateViewId()
        isFocusable = true
        isClickable = true
        contentDescription = title
        addView(bar, LayoutParams(context.dp(Focus.MARKER_W), context.dp(Focus.MARKER_H), Gravity.CENTER_VERTICAL))
        addView(image, LayoutParams(context.dp(22), context.dp(22), Gravity.CENTER_VERTICAL).apply { marginStart = context.dp(6 + (PLATE - 22) / 2) })
        addView(dot, LayoutParams(context.dp(DOT), context.dp(DOT), Gravity.CENTER_VERTICAL).apply { marginStart = context.dp(6 + PLATE - DOT - 4); bottomMargin = context.dp(14) })
        restyle()
    }

    /** The amber dot: this group holds something that needs attention. */
    fun badge(on: Boolean) {
        dot.visibility = if (on) VISIBLE else GONE
    }

    fun restyle() {
        // The ring sits on the 48 dp plate, 6 dp in from the strip's edge, like the Index's rail items.
        background = StateListDrawable().apply {
            addState(intArrayOf(android.R.attr.state_focused), InsetDrawable(Focus.tileRing(context, 10f, Focus.PLATE), context.dp(6), 0, context.dp(6), 0))
            addState(intArrayOf(), GradientDrawable())
        }
        (bar.background as? GradientDrawable ?: GradientDrawable().also { bar.background = it }).apply {
            cornerRadius = context.dp(1).toFloat()
            setColor(Tokens.accent)
        }
        tint()
    }

    override fun setSelected(selected: Boolean) {
        super.setSelected(selected)
        bar.visibility = if (selected) VISIBLE else INVISIBLE
        tint()
    }

    override fun onFocusChanged(gainFocus: Boolean, direction: Int, previouslyFocusedRect: android.graphics.Rect?) {
        super.onFocusChanged(gainFocus, direction, previouslyFocusedRect)
        val scale = if (gainFocus) Tokens.FOCUS_SCALE else 1f
        animate().scaleX(scale).scaleY(scale)
            .setDuration(if (gainFocus) Tokens.FOCUS_IN_MS else Tokens.FOCUS_OUT_MS).setInterpolator(Tokens.ease).start()
        tint()
    }

    private fun tint() {
        image.imageTintList = ColorStateList.valueOf(if (isSelected || isFocused) IndexTokens.railActive else IndexTokens.railIdle)
    }

    private companion object {
        const val PLATE = 48
        const val DOT = 10
    }
}
