package cloud.samlo.couch.ui

import android.app.Activity
import cloud.samlo.couch.R

/**
 * Window animations between Couch's screens (res/anim, the same expo-out curve as [Tokens.ease]).
 * A [WINDOW] fades up from a slightly smaller size and leaves slightly smaller again; a [PAGE]
 * steps in from the right and, going back, leaves to the right. A screen sets its own arrival in
 * onCreate and its departure in finish, so a caller needs nothing.
 */
// overridePendingTransition is deprecated for API 34 but is the one call that works on every API Couch supports.
@Suppress("DEPRECATION")
object Transitions {
    enum class Kind { WINDOW, PAGE }

    fun enter(activity: Activity, kind: Kind) = when (kind) {
        Kind.WINDOW -> activity.overridePendingTransition(R.anim.window_in, R.anim.hold)
        Kind.PAGE -> activity.overridePendingTransition(R.anim.page_in, R.anim.page_out)
    }

    fun leave(activity: Activity, kind: Kind) = when (kind) {
        Kind.WINDOW -> activity.overridePendingTransition(R.anim.hold, R.anim.window_out)
        Kind.PAGE -> activity.overridePendingTransition(R.anim.page_back_in, R.anim.page_back_out)
    }

    /** No animation: a screen rebuilt in place for a new interface size. */
    fun none(activity: Activity) = activity.overridePendingTransition(0, 0)
}
