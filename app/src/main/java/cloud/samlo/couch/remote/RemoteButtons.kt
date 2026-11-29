package cloud.samlo.couch.remote

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import cloud.samlo.couch.R
import cloud.samlo.couch.adb.AdbShell
import cloud.samlo.couch.data.Config
import cloud.samlo.couch.data.Prefs
import cloud.samlo.couch.data.Usage
import cloud.samlo.couch.data.UserFiles
import cloud.samlo.couch.hass.HassDevices
import cloud.samlo.couch.hass.HomeAssistant
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/**
 * The remote's Input and Settings buttons opening Couch's panels instead of the TV's menus. The
 * relay (`src/main/native/relay.c`), started over the TV's own ADB, holds those two keys back and
 * reports them here; every other key reaches Android untouched. Off unless turned on in
 * Customize, and only while Couch's accessibility service runs, since its panels are drawn by it.
 */
class RemoteButtons(private val context: Context) {
    enum class State { OFF, STARTING, RUNNING, NO_DEBUGGING, NOT_ALLOWED, FAILED }

    private val main = Handler(Looper.getMainLooper())
    private val worker = Executors.newSingleThreadExecutor()
    // Every input and app at once, in a grid, with the Home Assistant row's lights and plugs on top.
    private val inputs = OverlayPanel(context, context.getString(R.string.remote_input_hint), grid = true)
    private val home = HassDevices(HomeAssistant(Prefs.of(context))) { inputs.refreshRows() }
    // Settings opens on the right, like the TV's own panel sits apart from the inputs.
    private val quick = OverlayPanel(context, context.getString(R.string.remote_quick_hint), end = true)
    private val bluetooth = BluetoothAudio(context)
    private val tv = TvQuick(context, bluetooth::connectedName) {
        // The TV's values arrived: a list that has the picture and sound rows replaces the one
        // shown, open or not.
        prepareQuick()
        quick.refreshRows()
    }
    @Volatile private var config = Config()
    @Volatile private var link: RelayLink? = null
    @Volatile private var stopped = false
    /** One start at a time: a second one would kill the first's relay on its way up. */
    private val connecting = AtomicBoolean()
    private var pad: PinPad? = null
    private var learner: ((Int?) -> Unit)? = null
    private var failures = 0
    private val retry = Runnable { connect(prompt = false) }

    /** Reads the settings again and starts or stops the relay to match. [prompt] may ask to allow debugging. */
    fun reload(prompt: Boolean = false) {
        if (stopped) return
        config = Config.load(UserFiles(context).dir)
        main.removeCallbacks(retry)
        if (!config.remoteButtons) {
            link?.close()
            link = null
            state = State.OFF
            return
        }
        bluetooth.start()
        prepareQuick()
        tv.refresh()
        loadInputs()
        val live = link
        if (live != null) live.send(RelayProtocol.keys(wanted())) else connect(prompt)
    }

    /**
     * Waits for the next button pressed on the remote; [done] gets its code, or null on Back. The
     * relay holds back every key meanwhile, so it gives up on its own after a while too.
     */
    fun learn(done: (Int?) -> Unit) {
        val live = link ?: return done(null)
        learner = done
        live.send(RelayProtocol.learn(true))
    }

    /** Sends [line] to the relay when one is running; false when not. For the phone app's keys. */
    fun relay(line: String): Boolean {
        val live = link ?: return false
        live.send(line)
        return true
    }

    /** Stops waiting for a button, when the screen that asked goes away. */
    fun cancelLearn() {
        if (learner == null) return
        learner = null
        link?.send(RelayProtocol.learn(false))
    }

    /** Asks for the PIN the TV shows while pairing, above the TV's own PIN window. */
    fun askPin(done: (String?) -> Unit) {
        pad = PinPad.show(context) {
            pad = null
            done(it)
        }
    }

    fun stop() {
        stopped = true
        main.removeCallbacks(retry)
        link?.close()
        pad?.dismiss()
        inputs.release()
        quick.release()
        tv.release()
        bluetooth.release()
        worker.shutdownNow()
        state = State.OFF
    }

    private fun connect(prompt: Boolean) {
        if (stopped || link != null || !connecting.compareAndSet(false, true)) return
        state = State.STARTING
        worker.execute {
            var created: RelayLink? = null
            val result = try {
                created = RelayLink({ line -> RelayProtocol.parse(line)?.let { main.post { onEvent(it) } } }) { closed -> main.post { onLost(closed) } }
                start(created, prompt)
            } catch (e: Exception) {
                Log.w("Couch", "Remote relay couldn't start", e)
                State.FAILED
            }
            main.post {
                connecting.set(false)
                // Turned off, or the service went away, while it was starting: let it go.
                val wanted = result == State.RUNNING && !stopped && config.remoteButtons
                if (!wanted) created?.close() else {
                    bluetooth.start()
                    link = created
                    failures = 0
                    created?.send(RelayProtocol.keys(wanted()))
                }
                if (stopped) return@post
                state = if (result == State.RUNNING && !wanted) State.OFF else result
                if (result == State.FAILED && config.remoteButtons) scheduleRetry()
            }
        }
    }

    /** Starts the relay over ADB and waits for it to call back. Blocking. */
    private fun start(created: RelayLink, prompt: Boolean): State {
        val shell = AdbShell.create(context, prompt)
        return try {
            val out = shell.runLasting(RelayProtocol.start(context.applicationInfo.nativeLibraryDir, created.port, created.token))
            // Quick settings show the Bluetooth audio devices; Android 12 asks for this to list them.
            if (context.checkSelfPermission(BluetoothAudio.CONNECT) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                runCatching { shell.run("pm grant ${context.packageName} ${BluetoothAudio.CONNECT}") }
            }
            if (RelayProtocol.STARTED !in out) {
                Log.w("Couch", "Remote relay didn't start: ${out.trim()}")
                State.FAILED
            } else if (created.await(AWAIT_MS)) State.RUNNING else State.FAILED
        } catch (e: AdbShell.Failed.Off) {
            State.NO_DEBUGGING
        } catch (e: AdbShell.Failed.NoOk) {
            State.NOT_ALLOWED
        } catch (e: AdbShell.Failed) {
            Log.w("Couch", "Remote relay: ADB failed", e)
            State.FAILED
        } finally {
            shell.close()
        }
    }

    /** A relay ended (a crash, or killed): start it again, more slowly each time it keeps failing. */
    private fun onLost(closed: RelayLink) {
        // An older link closing late (its relay replaced) says nothing about the current one.
        if (link !== closed) return
        link = null
        learner?.invoke(null)
        learner = null
        if (stopped || !config.remoteButtons) return
        state = State.FAILED
        scheduleRetry()
    }

    private fun scheduleRetry() {
        val delay = RETRY_MS.getOrElse(failures) { RETRY_MS.last() }
        failures++
        main.removeCallbacks(retry)
        main.postDelayed(retry, delay)
    }

    private fun onEvent(event: RelayProtocol.Event) {
        when (event) {
            is RelayProtocol.Event.Seen -> {
                if (event.code in RelayProtocol.RESERVED && event.code != RelayProtocol.BACK) return
                link?.send(RelayProtocol.learn(false))
                val done = learner
                learner = null
                done?.invoke(event.code.takeIf { it != RelayProtocol.BACK })
            }
            is RelayProtocol.Event.Key -> if (event.down) pressed(event.code)
        }
    }

    private fun pressed(code: Int) {
        when (code) {
            config.remoteInputKey -> {
                quick.close()
                if (!inputs.ready) inputs.prepare(listOf(PanelItem.note(LOADING, context.getString(R.string.panel_loading))), inputHint(false))
                inputs.refit()
                // A second press steps to the next input, as the TV's own list does.
                if (inputs.isOpen) {
                    inputs.show(nextInput())
                } else {
                    val screen = onScreen()
                    inputs.now = screen.now
                    inputs.opensOn = screen.opens
                    inputs.show(screen.opens)
                }
            }
            config.remoteSettingsKey -> {
                inputs.close()
                // A second press hands over to the TV's own quick settings.
                if (quick.isOpen) {
                    quick.close()
                    tvMenu()
                } else {
                    // Built ahead (and again when the TV's values arrive, even while open): the
                    // press itself only reveals it, or says it's loading.
                    if (!quick.ready) quick.prepare(listOf(PanelItem.note(LOADING, context.getString(R.string.panel_loading))))
                    quick.refit()
                    quick.show(null)
                    // Picture mode may have changed on the TV's own menu since: read it again.
                    tv.refresh()
                }
            }
        }
    }

    /** What [onScreen] finds: [now] is marked in the panel, [opens] is where it starts. */
    private class Screen(val now: String?, val opens: String?)

    /**
     * What is on screen, for the panel to open on: the app in front, else (an input's picture
     * belongs to the TV's own player, which isn't listed) the input last chosen here. That is what
     * is marked as on now. With neither, the panel opens on the first input with something
     * plugged in (any input when none is). Couch's own home screen counts as nothing on screen.
     */
    private fun onScreen(): Screen {
        val front = Usage.front(context)
        if (front != null && front != context.packageName && front in inputs) return Screen(front, front)
        val keys = inputs.inputKeys
        if (front != context.packageName) {
            Prefs.of(context).getString(LAST_INPUT, null)?.takeIf { it in keys }?.let { return Screen(it, it) }
        }
        return Screen(null, inputs.pluggedInputKeys.firstOrNull() ?: keys.firstOrNull())
    }

    private fun nextInput(): String? {
        val keys = inputs.inputKeys
        val at = keys.indexOf(inputs.current)
        return keys.getOrNull(at + 1) ?: keys.firstOrNull()
    }

    /**
     * Builds the Settings list on the worker (it asks the package manager about each screen and
     * Android about the Bluetooth devices) and hands it to the panel, which only rebuilds when
     * something in it changed. Nothing runs on the main thread when the button is pressed.
     */
    private fun prepareQuick() {
        if (stopped) return
        runCatching {
            worker.execute {
                val code = config.remoteSettingsKey
                val items = QuickItems.build(
                    context, if (code > 0) ::tvMenu else null,
                    tv.items(context.getString(R.string.quick_page_quick)), bluetooth.items(), bluetooth::connectedName,
                )
                main.post { if (!stopped) quick.prepare(items) }
            }
        }
    }

    /** Replays the Settings button to the TV, so its own quick settings open. */
    private fun tvMenu() {
        val code = config.remoteSettingsKey
        if (code > 0) link?.send(RelayProtocol.emit(code))
    }

    private fun wanted() = listOf(config.remoteInputKey, config.remoteSettingsKey)

    /** Apps installed or hidden, inputs renamed: read the list again, for the next opening. */
    private fun loadInputs() {
        if (stopped) return
        runCatching {
            worker.execute {
                val loaded = InputItems.load(context, home)
                main.post {
                    if (stopped) return@post
                    home.use(loaded.url, loaded.ids)
                    // Opened on the placeholder: the real list starts where a normal opening would.
                    if (inputs.isOpen) {
                        val screen = onScreen()
                        inputs.now = screen.now
                        inputs.opensOn = screen.opens
                    }
                    // Nothing to list (no apps, no inputs) says so instead of opening to nothing.
                    inputs.prepare(
                        loaded.items.ifEmpty { listOf(PanelItem.note("none", context.getString(R.string.panel_empty))) },
                        inputHint(loaded.ids.isNotEmpty()),
                    )
                }
            }
        }
    }

    private fun inputHint(withHome: Boolean) = context.getString(if (withHome) R.string.remote_input_hint_home else R.string.remote_input_hint)

    init {
        inputs.onChosen = { Prefs.of(context).edit().putString(LAST_INPUT, it).apply() }
        inputs.onClosed = {
            home.live(false)
            loadInputs()
        }
        inputs.onShown = {
            home.live(true)
            home.refresh()
        }
    }

    companion object {
        private const val LAST_INPUT = "inputs:last"
        private const val LOADING = "loading"
        private const val AWAIT_MS = 8_000
        private val RETRY_MS = listOf(3_000L, 15_000L, 60_000L, 300_000L)

        /** What the settings page shows; set on the main thread. */
        @Volatile var state = State.OFF
            private set
    }
}
