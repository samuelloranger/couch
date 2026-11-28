package cloud.samlo.couch.settings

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

/**
 * Hosts one settings page (main, channels, apps, inputs, permissions…, chosen by an extra) in the shared
 * layout. Each change is saved at once; the home screen picks it up when it comes back.
 */
class SettingsActivity : Activity() {
    private lateinit var page: SettingsPage
    private lateinit var layout: SettingsLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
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
