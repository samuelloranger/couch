package cloud.samlo.couch.settings

import android.view.Gravity
import android.view.View
import android.widget.ImageView
import android.widget.TextView
import cloud.samlo.couch.R
import cloud.samlo.couch.data.AppSource
import cloud.samlo.couch.debloat.AppIcons
import cloud.samlo.couch.ui.Fonts
import cloud.samlo.couch.ui.Tokens
import cloud.samlo.couch.ui.Type
import cloud.samlo.couch.ui.dp
import cloud.samlo.couch.ui.dpf
import cloud.samlo.couch.ui.plainChip

/**
 * Every app the TV can open, in two columns with its icon and a switch for whether the home screen
 * shows it. A counter and Show all sit at the top right; a hidden app's icon and name dim.
 */
class AppsPage(private val ctx: SettingsContext) : SettingsPage {
    private val icons = AppIcons(ctx.activity)
    private val counter = TextView(ctx.activity)
    private val images = HashMap<String, ImageView>()
    private var installed: List<String> = emptyList()

    override fun build() {
        val c = ctx.activity
        ctx.layout.title.text = ctx.str(R.string.settings_visibility)
        ctx.layout.hint.text = ctx.str(R.string.apps_hint)
        ctx.layout.columnWidth(COLUMNS_W)
        // The rows say nothing more than their names: the list takes the room the slot would.
        ctx.layout.useDescription(false)
        val pm = c.packageManager
        val apps = AppSource.launchable(pm)
            .map { it.activityInfo.packageName to (ctx.config.names[it.activityInfo.packageName] ?: it.loadLabel(pm).toString()) }
            .filter { it.first != c.packageName }
            .sortedBy { it.second.lowercase() }
        installed = apps.map { it.first }
        val px = c.dp(ICON)
        apps.chunked(2).forEach { pair ->
            ctx.options.line(GAP) {
                pair.forEach { (pkg, label) ->
                    // Hidden apps that are no longer installed stay in the set, so they stay hidden if they come back.
                    val row = ctx.options.toggle(label, "", { pkg !in ctx.config.hiddenApps }) {
                        ctx.config.hiddenApps = if (it) ctx.config.hiddenApps - pkg else ctx.config.hiddenApps + pkg
                    }
                    row.dimmed = { pkg in ctx.config.hiddenApps }
                    val image = ImageView(c)
                    images[pkg] = image
                    row.icon(image, ICON)
                    icons.load(pkg, px, c.dpf(7f)) { bitmap -> c.runOnUiThread { if (!c.isDestroyed) image.setImageBitmap(bitmap) } }
                }
            }
        }
        ctx.options.onSave = ::update
        header()
        update()
    }

    /** The counter and Show all, top right. */
    private fun header() {
        val c = ctx.activity
        counter.apply {
            textSize = Type.LABEL
            typeface = Fonts.hanken(c, 500)
            setTextColor(Tokens.textMuted)
        }
        val showAll = TextView(c).apply {
            setText(R.string.apps_show_all)
            textSize = Type.BODY
            typeface = Fonts.hanken(c, 500)
            gravity = Gravity.CENTER
            isFocusable = true
            isClickable = true
            setTextColor(Tokens.textPrimary)
            background = plainChip(c)
            setPadding(c.dp(20), 0, c.dp(20), 0)
            setOnClickListener {
                ctx.config.hiddenApps = ctx.config.hiddenApps - installed.toSet()
                ctx.config.save(ctx.files.dir)
                ctx.options.rows().forEach { it.refresh() }
                update()
            }
        }
        ctx.layout.headerActions.removeAllViews()
        ctx.layout.headerActions.addView(counter)
        ctx.layout.headerActions.addView(showAll, android.widget.LinearLayout.LayoutParams(android.view.ViewGroup.LayoutParams.WRAP_CONTENT, c.dp(40)).apply { marginStart = c.dp(16) })
    }

    /** After a switch: the counter, and each icon bright or dim. */
    private fun update() {
        val hidden = ctx.config.hiddenApps
        counter.text = ctx.activity.getString(R.string.apps_count, installed.count { it !in hidden }, installed.size)
        images.forEach { (pkg, image) -> image.alpha = if (pkg in hidden) DIM else 1f }
    }

    private companion object {
        const val COLUMNS_W = 864
        const val GAP = 16
        const val ICON = 30
        const val DIM = 0.4f
    }
}
