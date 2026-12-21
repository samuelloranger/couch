package cloud.samlo.couch.settings

import android.content.Intent
import android.view.KeyEvent
import android.view.View
import android.provider.Settings
import android.text.format.DateFormat
import android.widget.Toast
import cloud.samlo.couch.R
import cloud.samlo.couch.data.Accents
import cloud.samlo.couch.data.Config
import cloud.samlo.couch.data.Fetcher
import cloud.samlo.couch.data.InputSource
import cloud.samlo.couch.data.WallpaperLibrary
import cloud.samlo.couch.data.startSafely
import cloud.samlo.couch.godmode.GodmodePage
import cloud.samlo.couch.godmode.PRESSES
import cloud.samlo.couch.godmode.Unlock
import cloud.samlo.couch.sync.Sync
import cloud.samlo.couch.ui.Tokens
import cloud.samlo.couch.ui.UiScale
import cloud.samlo.couch.update.Installer
import cloud.samlo.couch.update.UpdateCheck
import cloud.samlo.couch.update.Versions
import kotlin.concurrent.thread

/**
 * "Customize": the groups as icons down the left, the focused group's options as a list, and the
 * focused option drawn large in a detail column. Up and down the rail switch groups, Right or OK
 * steps into the list, and Back or Left (on a row whose value Left doesn't step) returns to the
 * group. Left/right changes a value in place without wrapping, OK cycles or opens it, and the
 * focused row explains itself in the detail column. Rows that only matter for another setting sit
 * indented under it and show only when they apply.
 */
class MainPage(private val ctx: SettingsContext) : SettingsPage {
    private val o = ctx.options
    private val config get() = ctx.config
    private val rail = Rail(ctx)
    private val gate = ShowGate(Group.LOOK)
    private val current get() = gate.current

    override fun build() {
        rail.build(current)
        rail.listen(onFocus = {
            if (gate.shouldShowOnRailFocus(it)) show(it)
            // After show: describing the group's first option writes that row's keys, which are not the rail's.
            ctx.layout.keys.setText(R.string.keys_rail)
        }, onEnter = ::enter)
        ctx.layout.keys.setText(R.string.keys_rail)
        loadGalleryCount()
        // A saved change shows at once in its group's line; the other lines can't have changed.
        o.onSave = ::summarize
        show(current)
        warnings()
    }

    override fun focusStart(): Boolean {
        // After an interface size change the page comes back on the row that was changed.
        val title = ctx.activity.intent.getStringExtra(SettingsActivity.EXTRA_FOCUS)
        ctx.activity.intent.removeExtra(SettingsActivity.EXTRA_FOCUS)
        if (title != null) return o.rows().firstOrNull { it.label.text == title }?.requestFocus() == true
        return rail.item(current).requestFocus()
    }

    /** Back from another screen: show what changed, including a permission granted meanwhile. */
    override fun onResume() {
        // The page just closed saved its own copy; saving this one as it was would undo that.
        ctx.config = Config.load(ctx.files.dir)
        if (current == Group.COUCH && gate.godmodeToggled(config.godmode)) {
            // The unlock (or hide) page flipped godmode under us: the Couch row set changed, so
            // refresh() on the existing rows is not enough — rebuild, landing on the Godmode row
            // after an unlock and back on About after a hide.
            rebuild(ctx.str(if (config.godmode) R.string.godmode else R.string.about))
            warnings()
            loadGalleryCount()
            return
        }
        o.rows().forEach { it.refresh() }
        if (current == Group.COUCH) showUpdate?.invoke()
        summarize()
        warnings()
        loadGalleryCount()
    }

    /** The image count is read off the UI thread and kept: rows read the kept text, so a restyle never touches disk. */
    private var galleryText = ""

    private fun loadGalleryCount() {
        val activity = ctx.activity
        val dir = ctx.files.dir ?: return
        thread(name = "gallery-count") {
            val n = runCatching { WallpaperLibrary(dir).entries().size }.getOrDefault(0)
            val text = if (n == 0) "" else activity.resources.getQuantityString(R.plurals.gallery_count, n, n)
            activity.runOnUiThread {
                if (activity.isDestroyed || text == galleryText) return@runOnUiThread
                galleryText = text
                o.rows().forEach { it.refresh() }
            }
        }
    }

    /** A Back press that started in the options; its repeats and release are swallowed too. */
    private var backToRail = false

    /**
     * Back from the options returns to their group in the rail, instead of leaving Customize.
     * The whole press is kept, so holding Back doesn't go on to close the page from the rail.
     */
    override fun consumesKey(event: KeyEvent): Boolean {
        if (event.keyCode != KeyEvent.KEYCODE_BACK) return false
        val first = event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0
        if (first) backToRail = inPage()
        if (!backToRail) return false
        if (first) rail.item(current).requestFocus()
        if (event.action == KeyEvent.ACTION_UP) backToRail = false
        return true
    }

    private fun inPage() = ctx.layout.list.hasFocus()

    private fun enter() {
        o.rows().firstOrNull()?.requestFocus()
    }

    /** Fills the list on the right with [group]'s options. */
    private fun show(group: Group) {
        val direction = group.ordinal.compareTo(current.ordinal)
        // A show already building drops re-entrant calls: clearing the list detaches the focused
        // row and the focus fallback would otherwise talk the rail into a nested show (#81).
        if (!gate.beginShow(group)) return
        try {
            rail.select(group)
            // Park focus on the target rail item before its rows go, so the fallback never fires;
            // only when focus is in the list, so rail navigation keeps its own focus.
            if (inPage()) rail.item(group).requestFocus()
            ctx.layout.clear()
            ctx.layout.title.text = ctx.str(group.title)
            summarize()
            when (group) {
                Group.LOOK -> look()
                Group.HOME -> home()
                Group.CLOCK -> clock()
                Group.CONNECTIONS -> connections()
                Group.COUCH -> system()
            }
            // Left from a row that doesn't use it goes back to this group, not to whichever is nearest.
            val back = rail.item(group).id
            val all = o.rows()
            all.forEach { it.nextFocusLeftId = back }
            all.firstOrNull()?.let {
                it.nextFocusUpId = it.id
                // The detail column starts on the group's first option, so it never sits empty.
                ctx.layout.describe(it, direction)
            }
            all.lastOrNull()?.let { if (it.nextFocusDownId == View.NO_ID) it.nextFocusDownId = it.id }
        } finally {
            gate.endShow()
        }
    }

    /** How the open group is set, under its name; amber while a permission it holds is off. */
    private fun summarize() {
        ctx.layout.hint.text = current.summary(ctx)
        ctx.layout.hint.setTextColor(if (current == Group.CONNECTIONS && permissionsOff() > 0) Tokens.warning else Tokens.textMuted)
    }

    /** The amber dot on the group that holds the permissions. */
    private fun warnings() = rail.badge(Group.CONNECTIONS, permissionsOff() > 0)

    private fun permissionsOff() = Setup.items.count { !it.isOn(ctx.activity) }

    /** The accent, and ambient mode with the wallpaper it shows: Index has no other wallpaper. */
    private fun look() {
        o.swatches(
            ctx.str(R.string.accent), ctx.str(R.string.accent_help),
            Accents.all.map { it.hex },
            Accents.all.map { ctx.str(it.label) },
            { config.accent },
            {
                config.accent = it
                Tokens.applyAccent(it)
                // The focus rings here follow the new colour right away.
                o.restyle()
                rail.restyle()
            },
        )
        o.choice(
            ctx.str(R.string.ui_scale), ctx.str(R.string.ui_scale_help),
            UiScale.CHOICES.map { Option(ctx.activity.getString(R.string.ui_scale_percent, it), it.toString()) },
            { UiScale.percent(ctx.activity).toString() },
            set = {
                UiScale.set(ctx.activity, it.toInt())
                // Every screen is built at the size in force when it opens: this one builds again, faded.
                (ctx.activity as? SettingsActivity)?.rescale(ctx.str(R.string.ui_scale))
            },
        )
        val minutes = listOf(2, 5, 10, 20).map { Option(ctx.activity.getString(R.string.minutes_short, it), it.toString()) }
        o.choice(
            ctx.str(R.string.ambient), ctx.str(R.string.ambient_help),
            listOf(Option(ctx.str(R.string.ambient_never), "0")) + minutes,
            { config.ambientMinutes.toString() },
            set = {
                val was = config.ambientMinutes > 0
                config.ambientMinutes = it.toInt()
                // The wallpaper rows come and go with ambient mode; other steps keep the page as it is.
                if (was != (config.ambientMinutes > 0)) rebuild(ctx.str(R.string.ambient))
            },
        )
        if (config.ambientMinutes > 0) o.nested(::wallpaper)
    }

    private fun wallpaper() {
        o.choice(
            ctx.str(R.string.wallpaper_source), ctx.str(R.string.wallpaper_source_help),
            listOf(
                Option(ctx.str(R.string.wallpaper_daily), "daily"),
                Option(ctx.str(R.string.wallpaper_reddit), REDDIT),
                Option(ctx.str(R.string.wallpaper_gradient), "gradient"),
                Option(ctx.str(R.string.wallpaper_custom), "custom"),
            ),
            { config.wallpaper },
            set = {
                val was = config.wallpaper == REDDIT
                config.wallpaper = it
                // The subreddit rows come and go with Reddit; other steps keep the page as it is.
                if (was != (it == REDDIT)) rebuild(ctx.str(R.string.wallpaper_source))
            },
        )
        o.page(ctx.str(R.string.gallery_title), ctx.str(R.string.gallery_help), { galleryText }) {
            ctx.activity.startActivity(android.content.Intent(ctx.activity, WallpaperGalleryActivity::class.java))
        }
        if (config.wallpaper != REDDIT) return
        o.text(
            ctx.str(R.string.subreddit), ctx.str(R.string.subreddit_help), Config.DEFAULT_SUBREDDIT,
            { "r/" + config.subreddit }, { config.subreddit = it.removePrefix("r/").ifEmpty { Config.DEFAULT_SUBREDDIT } },
        )
        o.choice(
            ctx.str(R.string.wallpaper_hours), ctx.str(R.string.wallpaper_hours_help),
            listOf(
                Option(ctx.str(R.string.hours_1), "1"),
                Option(ctx.str(R.string.hours_3), "3"),
                Option(ctx.str(R.string.hours_6), "6"),
                Option(ctx.str(R.string.hours_24), "24"),
            ),
            { config.wallpaperHours.toString() }, set = { config.wallpaperHours = it.toInt() },
        )
    }

    private fun home() {
        o.choice(
            ctx.str(R.string.app_sort), ctx.str(R.string.app_sort_help),
            listOf(Option(ctx.str(R.string.sort_usage), "usage"), Option(ctx.str(R.string.sort_manual), "manual"), Option(ctx.str(R.string.sort_alphabetical), "alphabetical")),
            { config.appSort }, set = { config.appSort = it },
        )
        o.toggle(ctx.str(R.string.continue_watching), ctx.str(R.string.continue_watching_help), { config.continueWatching }, { config.continueWatching = it })
        o.page(ctx.str(R.string.settings_channels), ctx.str(R.string.settings_channels_help)) { open(SettingsActivity.PAGE_CHANNELS) }
        o.page(ctx.str(R.string.settings_visibility), ctx.str(R.string.settings_visibility_help)) { open(SettingsActivity.PAGE_APPS) }
        o.page(ctx.str(R.string.settings_inputs), ctx.str(R.string.settings_inputs_help), { inputsValue() }) { open(SettingsActivity.PAGE_INPUTS) }
        o.page(ctx.str(R.string.hass_title), ctx.str(R.string.hass_help), { homeAssistantValue() }) { open(SettingsActivity.PAGE_HOME_ASSISTANT) }
    }

    private fun inputsValue(): String =
        if (InputSource.all(ctx.activity, config).isEmpty()) ctx.str(R.string.inputs_none) else ""

    private fun homeAssistantValue(): String = when {
        config.homeAssistantUrl.isBlank() -> ctx.str(R.string.hass_not_connected)
        else -> ctx.activity.getString(R.string.hass_in_row_count, config.homeDevices.size, Config.MAX_HOME_DEVICES)
    }

    private fun clock() {
        o.toggle(ctx.str(R.string.clock24h), ctx.str(R.string.clock24h_help), { config.clock24h }, { config.clock24h = it })
        o.toggle(ctx.str(R.string.weather), ctx.str(R.string.weather_help), { config.weather }) {
            config.weather = it
            rebuild(ctx.str(R.string.weather))
        }
        if (config.weather) o.nested {
            val auto = ctx.str(R.string.city_auto)
            o.text(
                ctx.str(R.string.city), ctx.str(R.string.city_help), auto,
                { config.weatherCity.ifEmpty { auto } }, { config.weatherCity = it },
            )
            o.choice(
                ctx.str(R.string.units), ctx.str(R.string.units_help), listOf(Option("°C", "c"), Option("°F", "f")),
                { if (config.fahrenheit) "f" else "c" }, set = { config.fahrenheit = it == "f" },
            )
        }
    }

    /** Where Couch is allowed things and what it talks to. */
    private fun connections() {
        o.page(ctx.str(R.string.group_setup), ctx.str(R.string.setup_page_help), { accessValue() }) { open(SettingsActivity.PAGE_ACCESS) }
        o.page(ctx.str(R.string.settings_tvs), ctx.str(R.string.settings_tvs_help), { ctx.str(if (config.syncEnabled) R.string.yes else R.string.no) }) {
            open(SettingsActivity.PAGE_TVS)
        }
        o.page(ctx.str(R.string.settings_phone), ctx.str(R.string.settings_phone_help), { phoneValue() }) { open(SettingsActivity.PAGE_PHONE) }
        o.page(ctx.str(R.string.remote_title), ctx.str(R.string.remote_link_help), { ctx.str(if (config.remoteButtons) R.string.yes else R.string.no) }) {
            open(RemotePage.PAGE)
        }
    }

    /** The app itself: its version, updates, and the way out to Android. */
    private fun system() {
        gate.noteCouchBuilt(config.godmode)
        about()
        if (config.godmode) godmodeRow()
        o.leaves(ctx.str(R.string.android_settings), ctx.str(R.string.android_settings_help)) {
            ctx.activity.startSafely(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
        updates()
    }

    private fun phoneValue(): String {
        val count = Sync.peers(ctx.activity).phones().size
        return if (count == 0) ctx.str(R.string.no) else count.toString()
    }

    private fun accessValue(): String {
        val off = Setup.items.count { !it.isOn(ctx.activity) }
        return if (off == 0) ctx.str(R.string.setup_all_on) else ctx.activity.resources.getQuantityString(R.plurals.setup_off, off, off)
    }

    /** The hidden page, once seven OKs on About found it. */
    private fun godmodeRow() {
        o.page(ctx.str(R.string.godmode), ctx.str(R.string.godmode_help)) { open(GodmodePage.page) }
    }

    /** True while the manual check runs; kept here so the status says so after switching groups. */
    private var checking = false

    /** Brings the update status and rows up to date; null until the Couch group was shown. */
    private var showUpdate: (() -> Unit)? = null

    /** The daily check, Check now (its status is what the detail column says), and Install once one is found. */
    private fun updates() {
        o.header(ctx.str(R.string.updates_header))
        val activity = ctx.activity
        val fetcher = Fetcher(activity)
        val check = UpdateCheck(activity, fetcher)
        lateinit var checkNow: OptionRow
        lateinit var install: OptionRow
        val status = {
            val found = check.found()
            val date = { DateFormat.getMediumDateFormat(activity).format(check.checkedAt) }
            when {
                checking -> ctx.str(R.string.update_checking)
                Installer.running -> ctx.str(R.string.update_downloading)
                found != null -> activity.getString(R.string.update_available, found.version)
                check.checkedAt == 0L -> ctx.str(R.string.update_never)
                check.failed -> activity.getString(R.string.update_unreachable, date())
                else -> activity.getString(R.string.update_current, date())
            }
        }
        checkNow = o.link(ctx.str(R.string.update_check_now), status()) {
            if (checking || Installer.running) return@link
            checking = true
            showUpdate?.invoke()
            thread(name = "update-check") {
                try {
                    check.refresh(config, force = true)
                } finally {
                    activity.runOnUiThread {
                        checking = false
                        if (!activity.isDestroyed) showUpdate?.invoke()
                    }
                }
            }
        }
        o.toggle(ctx.str(R.string.check_updates), ctx.str(R.string.check_updates_help), { config.checkUpdates }, { config.checkUpdates = it })
        install = o.link(activity.getString(R.string.update_install, check.found()?.version.orEmpty()), "") {
            val found = check.found() ?: return@link
            Installer(activity, fetcher).install(found) { message ->
                message?.let { Toast.makeText(activity, it, Toast.LENGTH_LONG).show() }
                if (!activity.isDestroyed) showUpdate?.invoke()
            }
            showUpdate?.invoke()
        }
        val show = {
            val found = check.found()
            checkNow.helpText = status()
            val offer = found != null && !Installer.running
            // Focus would otherwise fall to whatever Android finds once the row is gone.
            if (!offer && install.hasFocus()) checkNow.requestFocus()
            install.visibility = if (offer) View.VISIBLE else View.GONE
            found?.let { install.label.text = activity.getString(R.string.update_install, it.version) }
            install.helpText = ""
            checkNow.refresh()
            summarize()
        }
        showUpdate = show
        show()
    }

    /** The installed version; OK installs a newer one when the last daily check found it. */
    private fun about() {
        val fetcher = Fetcher(ctx.activity)
        val update = UpdateCheck(ctx.activity, fetcher).pending(config)
        val help = update?.let { ctx.activity.getString(R.string.about_update, it.version) } ?: ctx.str(R.string.about_help)
        o.link(ctx.str(R.string.about), help, { Versions.installed(ctx.activity) }) {
            if (update != null && !Installer.running) {
                Toast.makeText(ctx.activity, R.string.update_downloading, Toast.LENGTH_SHORT).show()
                Installer(ctx.activity, fetcher).install(update) { message ->
                    message?.let { Toast.makeText(ctx.activity, it, Toast.LENGTH_LONG).show() }
                }
                return@link
            }
            // The hidden second route in: seven OKs agree on a version that is current.
            when (val result = if (config.godmode) Unlock.Outcome.Nothing else unlock.ok(update != null)) {
                is Unlock.Outcome.Progress -> {
                    // One toast at a time: queued toasts would lag behind fast presses.
                    countdown?.cancel()
                    countdown = Toast.makeText(
                        ctx.activity,
                        ctx.activity.resources.getQuantityString(R.plurals.unlock_countdown, result.pressesLeft, result.pressesLeft) + " " +
                            "●".repeat(result.dots) + "○".repeat(PRESSES - result.dots),
                        Toast.LENGTH_SHORT,
                    ).apply { show() }
                }
                is Unlock.Outcome.Unlocked -> {
                    countdown?.cancel()
                    config.godmode = true
                    config.save(ctx.files.dir)
                    open(GodmodePage.page)
                }
                else -> {}
            }
        }
    }

    private val unlock = Unlock()
    private var countdown: Toast? = null

    private fun open(page: String) = ctx.activity.startActivity(SettingsActivity.intent(ctx.activity, page))

    /** The group's options again, after a change that adds or removes rows; focus back on [focus]. */
    private fun rebuild(focus: String) = ctx.layout.list.post {
        show(current)
        refocus(focus)
    }

    private fun refocus(title: String?) {
        (o.rows().firstOrNull { it.label.text == title } ?: o.rows().firstOrNull())?.requestFocus()
    }

    private companion object {
        const val REDDIT = "reddit"
    }
}
