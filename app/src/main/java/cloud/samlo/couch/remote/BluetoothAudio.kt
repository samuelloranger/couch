package cloud.samlo.couch.remote

import android.annotation.SuppressLint
import android.bluetooth.BluetoothA2dp
import android.bluetooth.BluetoothClass
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import cloud.samlo.couch.R

/**
 * The paired Bluetooth audio devices (headphones, speakers) as quick-settings rows, and which one
 * the sound goes to. Android lets only system apps connect one, so OK opens the device's page in
 * the TV's settings, where Connect is the first choice. Needs BLUETOOTH_CONNECT on Android 12 and
 * later, which Couch grants itself over ADB (see [RemoteButtons]); without it, no rows.
 */
@SuppressLint("MissingPermission")
class BluetoothAudio(private val context: Context) {
    private val adapter = context.getSystemService(BluetoothManager::class.java)?.adapter
    @Volatile private var a2dp: BluetoothA2dp? = null
    @Volatile private var requested = false

    /** Asks Android for the A2DP profile once; its answer comes back on its own. */
    fun start() {
        if (!allowed() || requested) return
        requested = true
        runCatching {
            adapter?.getProfileProxy(context, object : BluetoothProfile.ServiceListener {
                override fun onServiceConnected(profile: Int, proxy: BluetoothProfile) {
                    a2dp = proxy as? BluetoothA2dp
                }

                override fun onServiceDisconnected(profile: Int) {
                    a2dp = null
                }
            }, BluetoothProfile.A2DP)
        }
    }

    fun release() {
        a2dp?.let { proxy -> runCatching { adapter?.closeProfileProxy(BluetoothProfile.A2DP, proxy) } }
        a2dp = null
        requested = false
    }

    @Volatile private var inUse: List<BluetoothDevice> = emptyList()
    @Volatile private var askedAt = 0L

    /**
     * The devices the sound goes to now. Asking Android is a Binder call and rows ask each time
     * they draw, so the answer holds for a second.
     */
    private fun connectedDevices(): List<BluetoothDevice> {
        if (!allowed()) return emptyList()
        val now = SystemClock.elapsedRealtime()
        if (now - askedAt < NAME_MS) return inUse
        inUse = runCatching { a2dp?.connectedDevices.orEmpty() }.getOrDefault(emptyList())
        askedAt = now
        return inUse
    }

    /** The name of the device the sound goes to now, or null for the TV's own outputs. */
    fun connectedName(): String? = connectedDevices().firstOrNull()?.name

    fun items(section: String = ""): List<PanelItem> {
        if (!allowed()) return emptyList()
        val devices = runCatching { adapter?.bondedDevices.orEmpty().filter(::isAudio).sortedBy { it.name.orEmpty() } }.getOrDefault(emptyList())
        return devices.map { device ->
            PanelItem(
                "bt:${device.address}", section, device.name ?: device.address, PanelItem.Icon.Glyph(R.drawable.qs_headphones),
                // Only the one in use says anything; four "Not connected" lines would be noise.
                detail = { if (connected(device)) context.getString(R.string.bt_connected) else null },
            ) { open(device) }
        }
    }

    private fun connected(device: BluetoothDevice) = connectedDevices().any { it.address == device.address }

    /** Headphones, speakers and sound bars, not the remote or a keyboard. */
    private fun isAudio(device: BluetoothDevice) = device.bluetoothClass?.majorDeviceClass == BluetoothClass.Device.Major.AUDIO_VIDEO

    /** The device's page in the TV's settings, the same page Settings → Remotes and accessories opens. */
    private fun open(device: BluetoothDevice) {
        val uri = Uri.withAppendedPath(Uri.parse(DEVICE_SLICE), "${device.address} ${device.name.orEmpty()}")
        val intent = Intent("android.settings.SLICE_SETTINGS").putExtra("slice_uri", uri.toString()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            context.startActivity(intent)
        } catch (e: ActivityNotFoundException) {
            // A TV without Android TV's settings slices: its Bluetooth settings at least.
            runCatching { context.startActivity(Intent(android.provider.Settings.ACTION_BLUETOOTH_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        }
    }

    private fun allowed() = adapter != null &&
        (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || context.checkSelfPermission(CONNECT) == PackageManager.PERMISSION_GRANTED)

    companion object {
        const val CONNECT = "android.permission.BLUETOOTH_CONNECT"
        private const val NAME_MS = 1_000L
        private const val DEVICE_SLICE = "content://com.android.tv.settings.accessories.sliceprovider/device"
    }
}
