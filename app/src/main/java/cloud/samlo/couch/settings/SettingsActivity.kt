package cloud.samlo.couch.settings

import android.animation.ValueAnimator
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.KeyEvent
import android.view.View
import cloud.samlo.couch.R
import cloud.samlo.couch.data.Config
import cloud.samlo.couch.data.UserFiles
import cloud.samlo.couch.debloat.DebloatPage
import cloud.samlo.couch.godmode.GodmodePage
import cloud.samlo.couch.ui.Tokens
import cloud.samlo.couch.ui.Transitions
import cloud.samlo.couch.ui.UiScale

/**
 * Hosts one settings page (main, channels, apps, inputs, permissions…, chosen by an extra) in the shared
 * layout. Each change is saved at once; the home screen picks it up when it comes back.
 */
class SettingsActivity : Activity() {
    internal lateinit var page: SettingsPage
    internal lateinit var layout: SettingsLayout

    /** This instance was built by a size change: it fades in and leaves without a window animation. */
    private var soft = false
    private var rescaling = false

    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(UiScale.wrap(base))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        soft = intent.getBooleanExtra(EXTRA_SOFT, false)
        intent.removeExtra(EXTRA_SOFT)
        // Customize itself opens over the home screen; a page inside it steps in from the right.
        when {
            soft -> Transitions.none(this)
            intent.hasExtra(EXTRA_PAGE) -> Transitions.enter(this, Transitions.Kind.PAGE)
            else -> Transitions.enter(this, Transitions.Kind.WINDOW)
        }
        val files = UserFiles(this)
        val config = Config.load(files.dir)
        Tokens.applyAccent(config.accent)
        val name = intent.getStringExtra(EXTRA_PAGE)
        // Only Customize itself has the groups beside it; a page inside one is a full page with a breadcrumb.
        val group = Group.of(name)
        layout = SettingsLayout(this, withRail = name == null)
        val ctx = SettingsContext(this, files, layout, config)
        page = when (name) {
            PAGE_CHANNELS -> ChannelsPage(ctx)
            PAGE_INPUTS -> InputsPage(ctx)
            PAGE_ACCESS -> AccessPage(ctx)
            PAGE_APPS -> AppsPage(ctx)
            GodmodePage.page -> GodmodePage(ctx)
            DebloatPage.page -> DebloatPage(ctx)
            PAGE_TVS -> OtherTvsPage(ctx)
            PAGE_PHONE -> PhonePage(ctx)
            PAGE_HOME_ASSISTANT -> HomeAssistantPage(ctx)
            RemotePage.PAGE -> RemotePage(ctx)
            else -> MainPage(ctx)
        }
        setContentView(layout.root)
        page.build()
        if (!layout.withRail) {
            val parent = group?.let { getString(it.title) } ?: getString(R.string.settings_title)
            layout.breadcrumb.text = group?.let { getString(R.string.breadcrumb, getString(R.string.settings_title), parent) } ?: getString(R.string.settings_title)
            layout.keys.text = getString(R.string.keys_page, parent)
        }
        layout.list.post { if (!page.focusStart()) layout.items().firstOrNull { it.isFocusable }?.requestFocus() }
        // After a size change the rebuilt page fades back in, where the old one faded out.
        if (soft) layout.fadeIn()
    }

    /** The godmode pages paint phosphor green; put the user's accent back once they leave. */
    override fun onDestroy() {
        if (this::page.isInitialized) {
            page.onDestroy()
            if (page is GodmodePage || page is DebloatPage) {
                Tokens.applyAccent(Config.load(UserFiles(this).dir).accent)
            }
        }
        super.onDestroy()
    }

    override fun onResume() {
        super.onResume()
        if (::page.isInitialized) page.onResume()
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        Setup.onPermissionResult(this, requestCode, grantResults)
        if (::page.isInitialized) page.onResume()
    }

    /**
     * Rebuilds the page at a new interface size: the old one fades out and the new one fades in, so
     * the size change never flashes. [focus] is the row the remote was on, focused again after.
     */
    fun rescale(focus: String) {
        // A second step during the fade only changes the stored size: the rebuild reads it when it runs.
        if (rescaling) return
        rescaling = true
        intent.putExtra(EXTRA_FOCUS, focus).putExtra(EXTRA_SOFT, true)
        if (!ValueAnimator.areAnimatorsEnabled()) {
            recreate()
            return
        }
        layout.root.animate().alpha(0f).setDuration(Tokens.EXIT_MS).setInterpolator(Tokens.ease).withEndAction {
            if (!isFinishing && !isDestroyed) recreate()
        }.start()
    }

    override fun finish() {
        super.finish()
        if (!isChangingConfigurations && !rescaling) {
            Transitions.leave(this, if (intent.hasExtra(EXTRA_PAGE)) Transitions.Kind.PAGE else Transitions.Kind.WINDOW)
        }
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (page.consumesKey(event)) return true
        if (!layout.withRail && event.keyCode == KeyEvent.KEYCODE_DPAD_LEFT && event.action == KeyEvent.ACTION_DOWN) {
            // On a page Left is Back, unless a row steps its value with it or something sits to the left.
            val focus = currentFocus
            val consumed = (focus as? OptionRow)?.consumesLeft?.invoke() == true
            val neighbour = focus?.focusSearch(View.FOCUS_LEFT)?.takeIf { it !== focus }
            when (Stepping.left(consumed, neighbour != null, event.repeatCount)) {
                Stepping.Left.BACK -> finish().let { return true }
                Stepping.Left.SWALLOW -> return true
                Stepping.Left.PASS -> Unit
            }
        }
        return super.dispatchKeyEvent(event)
    }

    companion object {
        private const val EXTRA_PAGE = "page"
        /** The row to focus when the page comes back after a size change. */
        internal const val EXTRA_FOCUS = "focus"
        /** Set on the instance a size change builds: it fades in instead of stepping in. */
        internal const val EXTRA_SOFT = "soft"
        const val PAGE_CHANNELS = "channels"
        const val PAGE_INPUTS = "inputs"
        const val PAGE_TVS = "tvs"
        const val PAGE_PHONE = "phone"
        const val PAGE_HOME_ASSISTANT = "homeassistant"
        const val PAGE_ACCESS = "access"
        const val PAGE_APPS = "apps"

        fun intent(context: Context, page: String) =
            Intent(context, SettingsActivity::class.java).putExtra(EXTRA_PAGE, page)
    }
}
