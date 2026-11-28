package cloud.samlo.couch.remote

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings
import cloud.samlo.couch.R
import cloud.samlo.couch.godmode.Sleep

/**
 * What the Settings button lists, in three pages the panel shows as tabs, so none scrolls:
 * **Quick** is what is changed while watching (the TV's picture and sound settings on a paired
 * Bravia, the sleep timer, Bluetooth audio), **Settings** the screens Couch can open for Android's
 * settings and the paired audio devices, and **TV** the TV's own screens. A row only appears when
 * this TV has what it opens, so a TV without Sony's screens simply shows fewer. [tvMenu] opens the
 * TV's own quick settings, for what only the TV can change; it's null when no Settings button is
 * set up to replay, and the row is left out when the picture and sound rows already cover it.
 *
 * Building asks the package manager about each screen, so call it from a worker.
 */
object QuickItems {
    private val SLEEP_STEPS = listOf(0, 15, 30, 45, 60, 90, 120)

    /**
     * [tvItems] are the paired TV's picture and sound rows (the last one, picture off, is put
     * after the rest), [audio] the paired Bluetooth audio devices' rows and [connected] the name of
     * the one the sound goes to.
     */
    fun build(
        context: Context,
        tvMenu: (() -> Unit)?,
        tvItems: List<PanelItem> = emptyList(),
        audio: List<PanelItem> = emptyList(),
        connected: () -> String? = { null },
    ): List<PanelItem> {
        val quick = context.getString(R.string.quick_page_quick)
        val settings = context.getString(R.string.quick_section_settings)
        val tv = context.getString(R.string.quick_section_tv)
        val first = mutableListOf<PanelItem>()
        val second = mutableListOf<PanelItem>()
        val third = mutableListOf<PanelItem>()
        fun open(to: MutableList<PanelItem>, key: String, section: String, label: Int, glyph: Int, intent: Intent) {
            if (!context.opens(intent)) return
            to += PanelItem(key, section, context.getString(label), PanelItem.Icon.Glyph(glyph)) { it.launch(intent) }
        }
        val bluetooth = slice("content://com.android.tv.settings.accessories.sliceprovider/general")

        first += tvItems.filterNot { it.key == TvQuick.PICTURE_OFF }
        first += PanelItem(
            "sleep", quick, context.getString(R.string.quick_sleep), PanelItem.Icon.Glyph(R.drawable.qs_sleep),
            detail = { sleepLabel(context, Sleep.minutes(context)) },
            adjust = { c, by -> Sleep.set(c, nextSleep(Sleep.minutes(c), by)) },
        )
        // One line for the sound's destination; OK opens the TV's own list, where Connect is.
        val summary = audio.isNotEmpty() && context.opens(bluetooth)
        if (summary) {
            first += PanelItem(
                "bluetooth", quick, context.getString(R.string.quick_section_bluetooth), PanelItem.Icon.Glyph(R.drawable.qs_headphones),
                detail = { (connected() ?: context.getString(R.string.bt_none_connected)) + "  ›" },
            ) { it.launch(bluetooth) }
        }
        first += tvItems.filter { it.key == TvQuick.PICTURE_OFF }

        open(second, "settings", settings, R.string.quick_settings, R.drawable.ic_settings, Intent(Settings.ACTION_SETTINGS))
        open(second, "network", settings, R.string.quick_network, R.drawable.qs_network, Intent(Settings.ACTION_WIFI_SETTINGS))
        if (!summary) open(second, "bluetooth", settings, R.string.quick_bluetooth, R.drawable.qs_bluetooth, bluetooth)
        open(second, "accessibility", settings, R.string.quick_accessibility, R.drawable.qs_accessibility, Intent("android.settings.ACCESSIBILITY_TV_OEM_LINK"))
        open(second, "parental", settings, R.string.quick_parental, R.drawable.qs_lock, slice("content://com.sony.dtv.parentalcontrolsettings.slice/device/parental_controls"))
        // Each paired device has its own page in the TV's settings; they follow the other links.
        second += audio.map { PanelItem(it.key, settings, it.label, it.icon, detail = it.detail, action = it.action) }

        if (tvMenu != null && tvItems.isEmpty()) {
            third += PanelItem("tv-menu", tv, context.getString(R.string.quick_tv_menu), PanelItem.Icon.Glyph(R.drawable.qs_tune)) { tvMenu() }
        }
        open(third, "picture", tv, R.string.quick_picture, R.drawable.qs_picture, Intent("com.sony.dtv.base.picturesettings"))
        open(third, "sound", tv, R.string.quick_sound, R.drawable.qs_sound, Intent("com.sony.dtv.base.soundsettings"))
        open(third, "notifications", tv, R.string.quick_notifications, R.drawable.qs_bell, Intent("com.sony.dtv.intent.action.SHOW_NOTIFICATIONCENTER").putExtra("trigger", "QuickSettings"))
        open(third, "eco", tv, R.string.quick_eco, R.drawable.qs_eco, Intent().setClassName("com.sony.dtv.ecodashboard", "com.sony.dtv.ecodashboard.presentation.activity.EcoDashboardActivity"))
        open(third, "timers", tv, R.string.quick_timers, R.drawable.qs_timer, timers().putExtra("launch_ontimer", true))
        open(third, "alarm", tv, R.string.quick_alarm, R.drawable.qs_alarm, timers().putExtra("launch_point", "alarm"))
        open(third, "theatre", tv, R.string.quick_theatre, R.drawable.ic_speaker, Intent().setClassName("com.sony.dtv.HomeTheatreControl", "com.sony.dtv.HomeTheatreControl.HomeTheatreControlActivity"))
        open(third, "power-on", tv, R.string.quick_power_on, R.drawable.qs_power, slice("content://com.google.android.apps.tv.launcherx.sliceprovider/power_boot_resume"))
        return first + second + third
    }

    /** The sleep timer step after [minutes] ([by] 1) or before it (-1), wrapping around off. */
    fun nextSleep(minutes: Int, by: Int = 1): Int {
        val at = SLEEP_STEPS.indexOfLast { it <= minutes }.coerceAtLeast(0)
        return SLEEP_STEPS[(at + by + SLEEP_STEPS.size) % SLEEP_STEPS.size]
    }

    private fun sleepLabel(context: Context, minutes: Int) =
        if (minutes == 0) context.getString(R.string.no) else context.getString(R.string.quick_sleep_minutes, minutes)

    private fun slice(uri: String) = Intent("android.settings.SLICE_SETTINGS").putExtra("slice_uri", uri)

    private fun timers() = Intent().setClassName("com.sony.dtv.timers", "com.sony.dtv.activity.TimersMainActivity")

    private fun Context.opens(intent: Intent): Boolean {
        val found = packageManager.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY) ?: return false
        // A slice screen exists everywhere; the slice it shows only exists where its app does.
        val slice = intent.getStringExtra("slice_uri") ?: return found.activityInfo.exported
        val authority = slice.removePrefix("content://").substringBefore('/')
        return packageManager.resolveContentProvider(authority, 0) != null
    }

    private fun Context.launch(intent: Intent) {
        try {
            startActivity(Intent(intent).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (e: ActivityNotFoundException) {
            // Gone since the list was built (an app was disabled): nothing to open.
        } catch (e: SecurityException) {
            // Not exported to other apps after all.
        }
    }
}
