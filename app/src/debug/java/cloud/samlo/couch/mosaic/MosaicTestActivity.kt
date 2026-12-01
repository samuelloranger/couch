package cloud.samlo.couch.mosaic

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.view.KeyEvent
import cloud.samlo.couch.data.Config
import cloud.samlo.couch.data.Fetcher
import cloud.samlo.couch.data.Images
import cloud.samlo.couch.data.Tile
import cloud.samlo.couch.index.AppSheet
import cloud.samlo.couch.index.Hero
import cloud.samlo.couch.index.IndexData
import cloud.samlo.couch.index.IndexEntry
import cloud.samlo.couch.ui.Popover

/**
 * A [MosaicScreen] bound to crafted data, so its D-pad map can be tested without a TV's apps,
 * channels or usage figures. The test sets [data] before launching; the screen binds it in
 * `onCreate` the way the home screen would.
 *
 * Keys that go through the framework (the arrows) are sent with
 * `Instrumentation.sendKeyDownUpSync`, which exercises the real focus search. Keys that
 * `MainActivity.dispatchKeyEvent` would route through [MosaicScreen.consumesKey] (Back, the
 * move's keys) are handed to [consumes] directly.
 */
class MosaicTestActivity : Activity() {
    lateinit var mosaic: MosaicScreen
        private set

    /** What the screen's onMoved callback received: the visible order, the key and its place. */
    val moves = mutableListOf<Triple<List<String>, String, Int>>()
    var settingsOpened = 0
        private set

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        mosaic = MosaicScreen(
            this, Images(this, Fetcher(this)),
            onSettings = { settingsOpened++ }, onUpdate = {},
            onAppMenu = { tile, view -> mosaic.showMenu(menuSpec(tile.label), view) },
            onFolderMenu = { _, _ -> }, onProgramMenu = { _, _ -> },
            onMoved = { order, key, at -> moves.add(Triple(order, key, at)) },
        )
        setContentView(mosaic)
        mosaic.bind(data ?: defaultData(this), Config())
    }

    /** An app menu for the tests: the most arrange tiles a page has, and a Manage row. */
    private fun menuSpec(name: String): AppSheet.Spec = AppSheet.Spec(
        name = name, subtitle = "", iconPkg = null, iconDp = 56,
        tiles = List(AppSheet.MAX_TILES) { Popover.Item(0, "Tile $it") {} },
        sections = listOf(AppSheet.Section("Manage", listOf(Popover.Item(0, "Rename") {}))),
    )

    /** The keys the activity would route through the screen. */
    fun consumes(keyCode: Int, action: Int): Boolean = mosaic.consumesKey(KeyEvent(action, keyCode))

    companion object {
        /** What the launched activity binds; the test sets it before launching. */
        var data: IndexData? = null

        /** Apps a to p in order (the first of them big), a program in the hero, one input. */
        fun defaultData(context: android.content.Context): IndexData {
            val layout = context.mosaicLayout()
            val apps = ('a'..'p').map { key ->
                IndexEntry(
                    app = Tile("$key", Tile.Kind.APP, label = "App $key", intent = Intent()),
                    icon = null, channels = emptyList(), preferredChannel = null, usage = null,
                )
            }
            val program = Tile("p1", Tile.Kind.PROGRAM, "A program", Intent(), progress = 0.4f, durationMs = 3_600_000L, packageName = "a")
            return IndexData(
                apps, layout.bigCount, usageKnown = false,
                inputs = listOf(Tile("hdmi1", Tile.Kind.INPUT, "HDMI 1", Intent(), inputId = "x")),
                hero = Hero(program, "a", "App a", null, program = true),
                layout = layout,
            )
        }
    }
}
