package cloud.samlo.couch.index

import android.content.Context
import cloud.samlo.couch.R

/** Durations in the TV's language. */
object Formats {
    private const val MINUTE = 60_000L

    /** "8 h" or "23 min" beside an app's name; empty when unused. */
    fun short(context: Context, ms: Long): String {
        val minutes = ms / MINUTE
        return when {
            minutes <= 0 -> ""
            minutes < 60 -> context.getString(R.string.index_minutes, minutes.toInt())
            else -> context.getString(R.string.index_hours, ((minutes + 30) / 60).toInt())
        }
    }
}
