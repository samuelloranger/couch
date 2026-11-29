package cloud.samlo.couch.index

import android.annotation.SuppressLint
import android.content.Context
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.widget.LinearLayout
import cloud.samlo.couch.data.Config
import cloud.samlo.couch.hass.HassDevice
import cloud.samlo.couch.hass.HassDevices
import cloud.samlo.couch.hass.HassJson
import cloud.samlo.couch.hass.HomeAssistant
import cloud.samlo.couch.ui.FlatView
import cloud.samlo.couch.ui.Tokens
import cloud.samlo.couch.ui.appear
import cloud.samlo.couch.ui.dp
import cloud.samlo.couch.ui.reveal

/** How many pills of [widths] fit in [available] pixels with [gap] between them: as many as can, in order. */
object HomeRowFit {
    fun count(widths: List<Int>, gap: Int, available: Int): Int {
        var used = 0
        widths.forEachIndexed { i, w ->
            used += w + if (i > 0) gap else 0
            if (used > available) return i
        }
        return widths.size
    }
}

/**
 * The Home Assistant row: up to six devices, lights, then plugs, then appliances, each pill
 * showing its own state. [big] is the Mosaic header's form (taller pills, a plain gap, no rules,
 * and only as many pills as [fitCount] leaves room for). States are read when the home screen shows,
 * when focus comes up to the row and after each command, never on a timer; see [HassDevices].
 */
@SuppressLint("ViewConstructor")
class HomeRow(context: Context, hass: HomeAssistant, private val big: Boolean = false) : LinearLayout(context), HomePill.Actions {
    private val devices = HassDevices(hass) { apply() }
    /** Lights, plugs and appliances, each in its own group with a rule between them. */
    private val groups = List(3) { group() }
    private val dividers = List(2) { FlatView(context).apply { setBackgroundColor(0x14FFFFFF) } }
    private var names: Map<String, String> = emptyMap()
    private var lastFocused: HomePill? = null
    var dimming: HomePill? = null
        private set

    init {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        visibility = GONE
        // Room for a focused pill's scale and ring: drawn past the pill, never cut by this row.
        val inset = context.dp(Tokens.RING_INSET)
        setPadding(inset, inset, inset, inset)
        clipChildren = false
        clipToPadding = false
        groups.forEachIndexed { i, group ->
            if (i > 0) {
                addView(dividers[i - 1], LayoutParams(context.dp(1), context.dp(13)).apply {
                    marginStart = context.dp(DIVIDER_SPACE)
                    marginEnd = context.dp(DIVIDER_SPACE)
                })
            }
            addView(group, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.MATCH_PARENT))
        }
    }

    /**
     * Fits the row in [available] pixels, padding included, cutting the longest names to a common
     * width. Worked out from the full widths, so every layout pass lands on the same answer.
     */
    fun fit(available: Int) {
        val pills = pills()
        if (pills.isEmpty()) return
        val excess = naturalWidth() - available
        val cap = if (excess <= 0) Int.MAX_VALUE else labelCap(pills.map { it.labelWidth() }, excess)
        pills.forEach { it.labelLimit = cap }
    }

    /** The row with every name and status whole, padding included. */
    fun naturalWidth(): Int {
        val pills = pills()
        if (pills.isEmpty()) return 0
        val rules = dividers.count { it.visibility == VISIBLE } * context.dp(1 + 2 * DIVIDER_SPACE)
        val gaps = if (big) (pills.size - 1) * context.dp(BIG_GAP) else groups.sumOf { (it.childCount - 1).coerceAtLeast(0) } * context.dp(GAP)
        return paddingLeft + paddingRight + rules + gaps + pills.sumOf { it.naturalWidth() }
    }

    /** The pills showing, in order; the ones [fitCount] left out are gone. */
    fun pills(): List<HomePill> = everyPill().filter { it.visibility == VISIBLE }

    private fun everyPill(): List<HomePill> = groups.flatMap { g -> (0 until g.childCount).map { g.getChildAt(it) as HomePill } }

    /**
     * Shows as many pills as fit in [available] pixels (padding included), each name cut to
     * [BIG_MAX_LABEL] dp; the rest are left out. Worked out from the full widths, so every layout
     * pass lands on the same answer.
     */
    fun fitCount(available: Int) {
        val all = everyPill()
        all.forEach { it.labelLimit = context.dp(BIG_MAX_LABEL) }
        val room = available - paddingLeft - paddingRight
        val shown = HomeRowFit.count(all.map { it.naturalWidthWith(context.dp(BIG_MAX_LABEL)) }, context.dp(BIG_GAP), room)
        // Only a changed visibility asks for another layout pass, so a settled row stays settled.
        all.forEachIndexed { i, pill -> pill.visibility = if (i < shown) VISIBLE else GONE }
    }

    /** Where focus lands coming up from the apps: the pill last used, else the first. */
    fun entry(): View? = lastFocused?.takeIf { it.parent != null } ?: pills().firstOrNull()

    /** Streams changes while the Index shows; see [HassDevices.live]. */
    fun live(on: Boolean) = devices.live(on)

    /** The last pill, where left from the top chips lands. */
    fun lastPill(): View? = pills().lastOrNull()

    /** With [animate] the row, or its pills when it was already showing, fade in. */
    fun bind(config: Config, animate: Boolean) {
        val shown = visibility == VISIBLE
        if (devices.use(config.homeAssistantUrl, config.homeDevices) || config.homeNames != names) {
            names = config.homeNames
            rebuild()
            if (animate && shown) pills().forEach { it.reveal() }
        }
        appear(devices.ids.isNotEmpty(), animate)
        devices.refresh()
    }

    override fun press(pill: HomePill) {
        if (dimming === pill) return stopDimming()
        devices.toggle(pill.entityId)
    }

    override fun hold(pill: HomePill) {
        if (!devices.canDim(pill.entityId)) return
        dimming = pill
        pill.dimming = true
        devices.startDimming(pill.entityId)
        apply()
    }

    override fun step(pill: HomePill, direction: Int) = devices.step(pill.entityId, direction)

    /** Leaves dimming, sending the last level at once. */
    fun stopDimming() {
        val pill = dimming ?: return
        dimming = null
        pill.dimming = false
        devices.stopDimming()
        apply()
    }

    /** Back ends dimming (OK does too, through [press]); true when the key was used for that. */
    fun consumesKey(event: KeyEvent): Boolean {
        if (dimming == null || event.keyCode != KeyEvent.KEYCODE_BACK) return false
        if (event.action == KeyEvent.ACTION_UP) stopDimming()
        return true
    }

    private fun rebuild() {
        groups.forEach { it.removeAllViews() }
        lastFocused = null
        devices.ids.forEach { id ->
            val pill = HomePill(context, id, this, big).apply {
                setOnFocusChangeListener { v, has ->
                    if (has) {
                        lastFocused = v as HomePill
                        devices.refresh()
                    } else if (this@HomeRow.dimming === v) {
                        stopDimming()
                    }
                }
            }
            val into = groups[HassDevice.order(id)]
            into.addView(pill, LayoutParams(LayoutParams.WRAP_CONTENT, context.dp(pillHeight)).apply {
                if (into.childCount > 0) marginStart = context.dp(if (big) BIG_GAP else GAP)
            })
        }
        // A rule only between two groups that both have pills; the big form uses a plain gap instead.
        val filled = groups.map { it.childCount > 0 }
        dividers.forEachIndexed { i, rule ->
            val before = filled.take(i + 1).any { it }
            rule.visibility = if (before && filled[i + 1] && !big) VISIBLE else GONE
        }
        if (big) {
            groups.forEachIndexed { i, group ->
                (group.layoutParams as LayoutParams).marginStart = if (i > 0 && group.childCount > 0 && filled.take(i).any { it }) context.dp(BIG_GAP) else 0
            }
        }
        apply()
    }

    private fun apply() {
        everyPill().forEach { pill ->
            val d = devices[pill.entityId]
            pill.label = names[pill.entityId]?.takeIf { it.isNotBlank() }
                ?: HassJson.shortName(d?.name ?: pill.entityId.substringAfter('.'))
            pill.device = d
            pill.reachable = devices.reachable
            val failed = devices.failed == pill.entityId
            pill.status = HomeStatus.text(context, d, devices.reachable, failed, dimming === pill, devices.finish(pill.entityId))
            pill.statusColor = HomeStatus.color(d, devices.reachable, failed, dimming === pill)
        }
    }

    /** The widest name width that saves [excess] pixels across names of [widths]. */
    private fun labelCap(widths: List<Int>, excess: Int): Int {
        var lo = 0
        var hi = widths.maxOrNull() ?: 0
        while (lo < hi) {
            val mid = (lo + hi + 1) / 2
            if (widths.sumOf { (it - mid).coerceAtLeast(0) } >= excess) lo = mid else hi = mid - 1
        }
        return lo
    }

    private fun group() = LinearLayout(context).apply {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        clipChildren = false
        clipToPadding = false
    }

    private val pillHeight = if (big) BIG_PILL_H else PILL_H

    private companion object {
        const val PILL_H = IndexTokens.HOME_ROW_H
        const val BIG_PILL_H = 46
        const val GAP = 6
        const val BIG_GAP = 12
        /** The widest a big pill's name or status draws, in dp, before it ends in an ellipsis. */
        const val BIG_MAX_LABEL = 130
        const val DIVIDER_SPACE = 9
    }
}
