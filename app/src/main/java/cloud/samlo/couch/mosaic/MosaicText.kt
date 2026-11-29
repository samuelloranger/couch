package cloud.samlo.couch.mosaic

import android.content.Context
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.text.style.StyleSpan
import android.graphics.Typeface
import cloud.samlo.couch.R
import cloud.samlo.couch.data.Tile
import cloud.samlo.couch.ui.Tokens

/** The home screen's small texts: the time left on a program, the caption under the main block. */
object MosaicText {
    /** "42 min left" for a program with progress and a length; null otherwise. */
    fun remaining(context: Context, tile: Tile): String? {
        if (tile.progress < 0f || tile.durationMs <= 0L) return null
        val minutes = leftMinutes(tile.durationMs, tile.progress)
        return if (minutes < 60) context.getString(R.string.mosaic_left_min, minutes) else context.getString(R.string.mosaic_left_hours, minutes / 60, minutes % 60)
    }

    /** Whole minutes left of [durationMs] at [progress] (0..1), at least one. */
    fun leftMinutes(durationMs: Long, progress: Float): Int =
        ((durationMs * (1f - progress.coerceIn(0f, 1f)) + 59_999f) / 60_000f).toInt().coerceAtLeast(1)

    /** "**Name** · rest": the name bold in the primary colour, the rest muted; just the name when [rest] is blank. */
    fun caption(name: String, rest: String?): CharSequence {
        val out = SpannableStringBuilder(name)
        out.setSpan(StyleSpan(Typeface.BOLD), 0, name.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        if (!rest.isNullOrBlank()) {
            val from = out.length
            out.append(" · ").append(rest)
            out.setSpan(ForegroundColorSpan(Tokens.textMuted), from, out.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        return out
    }
}
