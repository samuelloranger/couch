package cloud.samlo.couch.godmode

/** What a shell-dependent row shows for its value. */
object Gating {
    /**
     * The row's own [value] when it has one; the [marker] only stands in for an empty value while the
     * shell isn't ready, so a state such as an armed confirmation is never hidden by it.
     */
    fun value(ready: Boolean, value: String, marker: String): String = if (value.isEmpty() && !ready) marker else value
}
