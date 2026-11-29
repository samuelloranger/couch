package cloud.samlo.couch.godmode

import android.graphics.Typeface
import android.text.format.Formatter
import android.graphics.drawable.GradientDrawable
import android.text.SpannableString
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.view.Gravity
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.LinearLayout
import android.widget.FrameLayout
import android.widget.TextView
import cloud.samlo.couch.R
import cloud.samlo.couch.data.SystemInfo
import cloud.samlo.couch.settings.SettingsContext
import cloud.samlo.couch.settings.SettingsLayout
import cloud.samlo.couch.ui.Tokens
import cloud.samlo.couch.ui.Type
import cloud.samlo.couch.ui.canvasW
import cloud.samlo.couch.ui.dp
import cloud.samlo.couch.ui.safeH
import cloud.samlo.couch.ui.dpf

/**
 * A titled SYSTEM panel on the right of godmode: memory, storage, network rates, time since start
 * and the TV's address, in monospace at the label size. It is drawn from a reading taken as the
 * page is built, then refreshed every two seconds while the page has the screen.
 */
internal object Readouts {
    private const val EVERY_MS = 2000L
    private const val PANEL_W = 280

    /** The first columns of each line are the label; the rest is the reading. */
    private const val LABEL_CHARS = 10

    fun attach(ctx: SettingsContext) {
        val c = ctx.activity
        val info = SystemInfo(c)
        val mono = Typeface.MONOSPACE
        val title = TextView(c).apply {
            setText(R.string.readout_title)
            typeface = Typeface.create(mono, Typeface.BOLD)
            textSize = Type.LABEL
            setTextColor(Tokens.GODMODE_COLOR)
        }
        val view = TextView(c).apply {
            typeface = mono
            textSize = Type.LABEL
            setTextColor(Tokens.textPrimary)
            setLineSpacing(0f, 1.3f)
            text = text(ctx, info)
        }
        val panel = LinearLayout(c).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(c.dp(16), c.dp(14), c.dp(16), c.dp(14))
            background = GradientDrawable().apply {
                cornerRadius = c.dpf(12f)
                setStroke(c.dp(1), (Tokens.GODMODE_COLOR and 0x00FFFFFF) or 0x66000000)
            }
            addView(title)
            addView(view, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = c.dp(10) })
        }
        ctx.layout.root.addView(panel, FrameLayout.LayoutParams(c.dp(PANEL_W), WRAP_CONTENT, Gravity.TOP or Gravity.START).apply {
            // Right-anchored: on a wider canvas the panel stays at the safe edge.
            leftMargin = c.dp(c.canvasW() - c.safeH() - PANEL_W)
            topMargin = SettingsLayout.pageListTop(c)
        })
        val tick = object : Runnable {
            override fun run() {
                if (!view.isAttachedToWindow) return
                if (c.hasWindowFocus()) view.text = text(ctx, info)
                view.postDelayed(this, EVERY_MS)
            }
        }
        view.postDelayed(tick, EVERY_MS)
    }

    private fun text(ctx: SettingsContext, info: SystemInfo): CharSequence {
        val c = ctx.activity
        val r = info.read()
        val rate = { b: Long? -> b?.let { Formatter.formatShortFileSize(c, it) + "/s" } ?: "–" }
        val up = r.uptimeMs / 60_000
        val lines = listOf(
            c.getString(R.string.readout_ram, r.memoryUsedPercent),
            c.getString(R.string.readout_storage, Formatter.formatShortFileSize(c, r.storageFreeBytes)),
            c.getString(R.string.readout_net, rate(r.rxBytesPerSec), rate(r.txBytesPerSec)),
            c.getString(R.string.readout_uptime, up / (24 * 60), up / 60 % 24, up % 60),
            c.getString(R.string.readout_address, r.address ?: "–"),
        ).joinToString("\n")
        // The label dims, the reading doesn't, so a glance finds the number.
        return SpannableString(lines).apply {
            var start = 0
            for (line in lines.split("\n")) {
                setSpan(ForegroundColorSpan(Tokens.textMuted), start, start + minOf(LABEL_CHARS, line.length), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                start += line.length + 1
            }
        }
    }
}
