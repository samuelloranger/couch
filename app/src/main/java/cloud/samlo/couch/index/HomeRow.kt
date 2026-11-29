package cloud.samlo.couch.index

import android.annotation.SuppressLint
import android.content.Context
import android.view.Gravity
import android.view.KeyEvent
import android.widget.LinearLayout
import cloud.samlo.couch.data.Config
import cloud.samlo.couch.hass.HassDevice
import cloud.samlo.couch.hass.HassDevices
import cloud.samlo.couch.hass.HassJson
import cloud.samlo.couch.hass.HomeAssistant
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
 * The Home Assistant row of the Mosaic's header: up to six devices, lights, then plugs, then
 * appliances, each pill showing its own state, a plain gap between them. Only as many pills as
 * [fitCount] leaves room for show. States are read when the home screen shows, when focus comes up
 * to the row and after each command, never on a timer; see [HassDevices].
 */
@SuppressLint("ViewConstructor")
class HomeRow(context: Context, hass: HomeAssistant) : LinearLayout(context), HomePill.Actions {
    private val devices = HassDevices(hass) { apply() }
    /** Lights, plugs and appliances, each in its own group. */
    private val groups = List(3) { group() }
    private var names: Map<String, String> = emptyMap()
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
        groups.forEach { addView(it, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.MATCH_PARENT)) }
    }

    /** The pills showing, in order; the ones [fitCount] left out are gone. */
    fun pills(): List<HomePill> = everyPill().filter { it.visibility == VISIBLE }

    private fun everyPill(): List<HomePill> = groups.flatMap { g -> (0 until g.childCount).map { g.getChildAt(it) as HomePill } }

    /**
     * Shows as many pills as fit in [available] pixels (padding included), each name cut to
     * [MAX_LABEL] dp; the rest are left out. Worked out from the full widths, so every layout
     * pass lands on the same answer.
     */
    fun fitCount(available: Int) {
        val all = everyPill()
        val limit = context.dp(MAX_LABEL)
        all.forEach { it.labelLimit = limit }
        val shown = HomeRowFit.count(all.map { it.naturalWidthWith(limit) }, context.dp(GAP), available - paddingLeft - paddingRight)
        // Only a changed visibility asks for another layout pass, so a settled row stays settled.
        all.forEachIndexed { i, pill -> pill.visibility = if (i < shown) VISIBLE else GONE }
    }

    /** Streams changes while the home screen shows; see [HassDevices.live]. */
    fun live(on: Boolean) = devices.live(on)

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
        devices.ids.forEach { id ->
            val pill = HomePill(context, id, this).apply {
                setOnFocusChangeListener { _, has ->
                    if (has) devices.refresh() else if (this@HomeRow.dimming === this) stopDimming()
                }
            }
            groups[HassDevice.order(id)].addView(pill, LayoutParams(LayoutParams.WRAP_CONTENT, context.dp(PILL_H)))
        }
        // A plain gap before every pill but the first, whichever group it is in.
        var first = true
        everyPill().forEach { pill ->
            (pill.layoutParams as LayoutParams).marginStart = if (first) 0 else context.dp(GAP)
            first = false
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

    private fun group() = LinearLayout(context).apply {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        clipChildren = false
        clipToPadding = false
    }

    private companion object {
        const val PILL_H = 46
        const val GAP = 12
        /** The widest a pill's name or status draws, in dp, before it ends in an ellipsis. */
        const val MAX_LABEL = 130
    }
}
