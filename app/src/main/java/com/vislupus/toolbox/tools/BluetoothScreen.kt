package com.vislupus.toolbox.tools

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import com.vislupus.toolbox.MainActivity
import com.vislupus.toolbox.R
import com.vislupus.toolbox.config.AppConfig
import com.vislupus.toolbox.domain.RangeMath
import com.vislupus.toolbox.ui.PermissionGate
import com.vislupus.toolbox.ui.RadarView
import com.vislupus.toolbox.ui.Screen
import com.vislupus.toolbox.ui.Ui

/**
 * Bluetooth radar: Bluetooth Low Energy devices that are advertising nearby, with signal
 * strength and a rough distance. It only listens to what devices broadcast; it never connects
 * to them and keeps nothing after the screen is closed.
 */
class BluetoothScreen(host: MainActivity) : Screen(host) {
    private val adapter: BluetoothAdapter? =
        (host.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager).adapter
    private val supported = adapter != null && host.packageManager.hasSystemFeature(PackageManager.FEATURE_BLUETOOTH_LE)
    private val handler = Handler(Looper.getMainLooper())
    private val tick = Runnable { refresh() }
    private val devices = HashMap<String, Device>()
    private lateinit var gate: PermissionGate
    private lateinit var status: TextView
    private lateinit var settings: Button
    private lateinit var radar: RadarView
    private lateinit var list: TextView
    private var visible = false
    private var scanning = false
    private var failed = false

    private class Device(var name: String, var rssi: Int, var seen: Long)

    private val callback = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, result: ScanResult) = record(result)

        override fun onBatchScanResults(results: MutableList<ScanResult>) {
            for (result in results) record(result)
        }

        override fun onScanFailed(errorCode: Int) {
            failed = true
            scanning = false
        }
    }

    override fun createView(): View {
        if (!supported) return Ui.message(host, R.string.bluetooth_missing)
        val (scroll, col) = Ui.screenColumn(host)
        val gap = Ui.px(host, R.dimen.space_m)
        status = Ui.text(host, R.dimen.text_body, R.color.on_surface, centered = true)
        col.addView(status, LinearLayout.LayoutParams(Ui.MATCH, Ui.WRAP))
        settings = Ui.button(host, R.string.bluetooth_open_settings, primary = true) {
            host.startActivitySafely(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
        }
        col.addView(settings, Ui.lp(Ui.MATCH, Ui.WRAP, top = gap))

        gate = PermissionGate(host, permissions(), R.string.bluetooth_permission_reason)
        gate.view.background = Ui.rounded(host, host.getColor(R.color.surface))
        col.addView(gate.view, Ui.lp(Ui.MATCH, Ui.WRAP, top = gap))

        radar = RadarView(host)
        radar.contentDescription = str(R.string.bluetooth_radar_note)
        val meter = str(R.string.unit_meter)
        radar.setRings(arrayOf("1 $meter", "10 $meter", "100 $meter"))
        col.addView(radar, Ui.lp(Ui.MATCH, Ui.WRAP, top = gap))
        val note = Ui.text(host, R.dimen.text_caption, R.color.on_surface_variant, centered = true)
        note.setText(R.string.bluetooth_radar_note)
        col.addView(note, Ui.lp(Ui.MATCH, Ui.WRAP, top = Ui.px(host, R.dimen.space_xs)))

        val card = Ui.card(host)
        val title = Ui.text(host, R.dimen.text_caption, R.color.on_surface_variant)
        title.setText(R.string.bluetooth_devices)
        list = Ui.text(host, R.dimen.text_body, R.color.on_surface)
        list.setText(R.string.no_value)
        card.addView(title, LinearLayout.LayoutParams(Ui.MATCH, Ui.WRAP))
        card.addView(list, Ui.lp(Ui.MATCH, Ui.WRAP, top = Ui.px(host, R.dimen.space_xs)))
        col.addView(card, Ui.lp(Ui.MATCH, Ui.WRAP, top = gap))
        return scroll
    }

    /**
     * Android 12+ has a dedicated "nearby devices" permission. Older versions tie Bluetooth
     * scanning to the location permission (and need location switched on).
     */
    private fun permissions(): Array<String> =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) arrayOf(Manifest.permission.BLUETOOTH_SCAN)
        else arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)

    override fun onStart() {
        if (!supported) return
        visible = true
        refresh()
    }

    override fun onStop() {
        visible = false
        handler.removeCallbacks(tick)
        stopScan()
    }

    override fun onPermissionsResult() {
        if (supported) gate.afterResult()
    }

    private fun startScan() {
        if (scanning) return
        val scanner = adapter?.bluetoothLeScanner ?: return
        try {
            val mode = ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_BALANCED).build()
            scanner.startScan(null, mode, callback)
            scanning = true
            failed = false
        } catch (e: SecurityException) {
            scanning = false
        } catch (e: IllegalStateException) {
            // Bluetooth was switched off between the check and the call.
            scanning = false
        }
    }

    private fun stopScan() {
        if (!scanning) return
        scanning = false
        try {
            adapter?.bluetoothLeScanner?.stopScan(callback)
        } catch (e: SecurityException) {
            // Permission was withdrawn while scanning; the system has stopped the scan itself.
        } catch (e: IllegalStateException) {
            // Bluetooth is already off.
        }
    }

    private fun record(result: ScanResult) {
        val address = result.device?.address ?: return
        val name = result.scanRecord?.deviceName ?: ""
        val known = devices[address]
        val now = SystemClock.elapsedRealtime()
        if (known == null) {
            devices[address] = Device(name, result.rssi, now)
        } else {
            if (name.isNotEmpty()) known.name = name
            known.rssi = result.rssi
            known.seen = now
        }
    }

    /** Once a second: checks the state, forgets devices not heard for a while and redraws. */
    private fun refresh() {
        if (!visible) return
        handler.removeCallbacks(tick)
        handler.postDelayed(tick, AppConfig.BLUETOOTH_INTERVAL_MS)

        val granted = gate.granted()
        val enabled = isEnabled()
        gate.view.visibility = if (granted) View.GONE else View.VISIBLE
        settings.visibility = if (granted && !enabled) View.VISIBLE else View.GONE
        if (!granted || !enabled) {
            stopScan()
            devices.clear()
            radar.show(emptyList())
            list.setText(R.string.no_value)
            status.setText(if (!granted) R.string.bluetooth_need_permission else R.string.bluetooth_off)
            return
        }
        startScan()

        val now = SystemClock.elapsedRealtime()
        val iterator = devices.values.iterator()
        while (iterator.hasNext()) if (now - iterator.next().seen > AppConfig.RADAR_HOLD_MS) iterator.remove()

        val sorted = devices.entries.sortedByDescending { it.value.rssi }
        val blips = ArrayList<RadarView.Blip>()
        val text = StringBuilder()
        var shown = 0
        for ((address, device) in sorted) {
            val meters = RangeMath.bluetoothDistanceMeters(device.rssi, AppConfig.BLUETOOTH_DBM_AT_1M)
            val label = device.name.ifEmpty { address.takeLast(SHORT_ADDRESS) }
            if (blips.size < AppConfig.RADAR_MAX_ITEMS) {
                blips.add(RadarView.Blip(RangeMath.wifiRadius(meters), RangeMath.stableAngle(address), shorten(label), device.name.isNotEmpty()))
            }
            if (shown < AppConfig.BLUETOOTH_MAX_ROWS) {
                if (text.isNotEmpty()) text.append('\n')
                text.append(device.rssi).append(' ').append(str(R.string.unit_dbm))
                    .append(SEP).append(str(R.string.approx)).append(Ui.distance(host, meters))
                    .append(SEP).append(device.name.ifEmpty { str(R.string.bluetooth_unnamed) })
                    .append(" (").append(address).append(')')
                shown++
            }
        }
        radar.show(blips)
        list.text = if (text.isEmpty()) str(R.string.no_value) else text
        status.text = when {
            failed -> str(R.string.bluetooth_failed)
            devices.isEmpty() -> str(R.string.bluetooth_searching)
            else -> host.getString(R.string.bluetooth_found, devices.size)
        }
    }

    private fun isEnabled(): Boolean =
        try {
            adapter?.isEnabled == true
        } catch (e: SecurityException) {
            false
        }

    private fun shorten(name: String): String =
        if (name.length <= AppConfig.RADAR_LABEL_CHARS) name else name.substring(0, AppConfig.RADAR_LABEL_CHARS - 1) + "…"

    private companion object {
        const val SEP = " · "
        const val SHORT_ADDRESS = 5
    }
}
