package cloud.samlo.couch.settings

import cloud.samlo.couch.R
import cloud.samlo.couch.data.Accents
import cloud.samlo.couch.data.AppSource
import cloud.samlo.couch.data.Fetcher
import cloud.samlo.couch.godmode.GodmodePage
import cloud.samlo.couch.update.UpdateCheck
import cloud.samlo.couch.update.Versions

/**
 * The groups of Customize, listed in the rail. Each says in one line how it is set, so the rail
 * reads as a summary of the whole page.
 */
enum class Group(val title: Int, val icon: Int) {
    LOOK(R.string.group_look, R.drawable.ic_group_look),
    HOME(R.string.group_home, R.drawable.ic_group_home),
    CLOCK(R.string.group_clock, R.drawable.ic_group_clock),
    CONNECTIONS(R.string.group_connections, R.drawable.ic_group_link),
    COUCH(R.string.group_system, R.drawable.ic_group_couch),
    ;

    fun summary(ctx: SettingsContext): String {
        val c = ctx.activity
        val config = ctx.config
        return when (this) {
            LOOK -> listOf(
                ctx.str((Accents.all.firstOrNull { it.hex.equals(config.accent, ignoreCase = true) } ?: Accents.all.first()).label),
                if (config.ambientMinutes == 0) ctx.str(R.string.summary_no_ambient) else c.getString(R.string.summary_ambient, config.ambientMinutes),
            )
            HOME -> {
                val hidden = AppSource.launchable(c.packageManager).count { it.activityInfo.packageName in config.hiddenApps }
                listOf(
                    ctx.str(when (config.appSort) { "manual" -> R.string.sort_manual; "alphabetical" -> R.string.sort_alphabetical; else -> R.string.sort_usage }),
                    if (hidden == 0) ctx.str(R.string.summary_no_hidden) else c.resources.getQuantityString(R.plurals.summary_hidden, hidden, hidden),
                )
            }
            CLOCK -> listOf(
                ctx.str(if (config.clock24h) R.string.summary_clock_24 else R.string.summary_clock_12),
                ctx.str(if (config.weather) R.string.summary_weather_on else R.string.summary_weather_off),
            )
            CONNECTIONS -> {
                val off = Setup.items.count { !it.isOn(c) }
                listOf(if (off == 0) ctx.str(R.string.summary_permissions_on) else c.resources.getQuantityString(R.plurals.setup_missing, off, off))
            }
            COUCH -> {
                val update = UpdateCheck(c, Fetcher(c)).pending(config)
                listOf(update?.let { c.getString(R.string.summary_update, it.version) } ?: c.getString(R.string.summary_version, Versions.installed(c)))
            }
        }.joinToString(", ")
    }

    companion object {
        /** The group a page of settings belongs to; null for the pages that stand on their own. */
        fun of(page: String?): Group? = when (page) {
            SettingsActivity.PAGE_CHANNELS, SettingsActivity.PAGE_APPS, SettingsActivity.PAGE_INPUTS,
            SettingsActivity.PAGE_HOME_ASSISTANT,
            -> HOME
            SettingsActivity.PAGE_ACCESS, SettingsActivity.PAGE_TVS, SettingsActivity.PAGE_PHONE, RemotePage.PAGE -> CONNECTIONS
            GodmodePage.page -> COUCH
            else -> null
        }
    }
}
