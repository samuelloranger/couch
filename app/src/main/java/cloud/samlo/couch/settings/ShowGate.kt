package cloud.samlo.couch.settings

/**
 * The Customize show/rebuild state machine, pure so tests can drive it without a D-pad.
 *
 * [beginShow] refuses re-entry while a show is building: clearing the list detaches the focused
 * row, Android's focus fallback lands on the rail, and the rail's focus listener would otherwise
 * start a second show inside the first, stacking two groups' rows (#81). [godmodeToggled] says
 * the Couch row set changed since it was built — the unlock and hide pages flip `godmode` in
 * another activity, so the open page must rebuild to add or drop the Godmode row (#83).
 */
class ShowGate<G>(initial: G) {
    /** The group whose rows are on screen (or being built). */
    var current: G = initial
        private set

    /** True while [beginShow]'s caller is building rows. */
    var showing = false
        private set

    /** The godmode the Couch rows were built with. */
    private var builtGodmode = false

    /** Whether a rail focus change to [group] should show it: not mid-build, not the open group. */
    fun shouldShowOnRailFocus(group: G): Boolean = !showing && group != current

    /** Starts showing [group]; false when a show is already building (re-entrant calls are dropped). */
    fun beginShow(group: G): Boolean {
        if (showing) return false
        showing = true
        current = group
        return true
    }

    fun endShow() {
        showing = false
    }

    /** Records the godmode the Couch rows were just built with. */
    fun noteCouchBuilt(godmode: Boolean) {
        builtGodmode = godmode
    }

    /** Whether [godmode] differs from the one the Couch rows were built with. */
    fun godmodeToggled(godmode: Boolean): Boolean = godmode != builtGodmode
}
