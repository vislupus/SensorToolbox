package com.vislupus.toolbox.tools

import android.Manifest
import android.annotation.TargetApi
import android.content.Context
import android.content.pm.PackageManager
import android.net.wifi.ScanResult
import android.net.wifi.SupplicantState
import android.net.wifi.WifiInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import com.vislupus.toolbox.MainActivity
import com.vislupus.toolbox.R
import com.vislupus.toolbox.config.AppConfig
import com.vislupus.toolbox.domain.Axis
import com.vislupus.toolbox.domain.RangeMath
import com.vislupus.toolbox.domain.SignalMath
import com.vislupus.toolbox.domain.Stats
import com.vislupus.toolbox.ui.InfoTable
import com.vislupus.toolbox.ui.MeterPanel
import com.vislupus.toolbox.ui.PermissionGate
import com.vislupus.toolbox.ui.RadarMemory
import com.vislupus.toolbox.ui.RadarView
import com.vislupus.toolbox.ui.Screen
import com.vislupus.toolbox.ui.Ui

/**
 * Wi-Fi signal of the connected network (RSSI, channel, link speed) and, with precise
 * location permission, the names, strengths and estimated distances of the networks nearby,
 * drawn on a distance "radar".
 */
class WifiScreen(host: MainActivity) : Screen(host) {
    private val wifi = host.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
    private val hasWifi = host.packageManager.hasSystemFeature(PackageManager.FEATURE_WIFI)
    private val handler = Handler(Looper.getMainLooper())
    private val tick = Runnable { poll() }
    private val stats = Stats()
    private val levels: Array<String> = host.resources.getStringArray(R.array.signal_levels)
    private lateinit var panel: MeterPanel
    private lateinit var gate: PermissionGate
    private lateinit var radar: RadarView
    private lateinit var network: TextView
    private lateinit var accessPoint: TextView
    private lateinit var channel: TextView
    private lateinit var distance: TextView
    private lateinit var speed: TextView
    private lateinit var standard: TextView
    private lateinit var address: TextView
    private lateinit var nearby: TextView
    private var running = false
    private var lastScan = 0L
    private var lastNearby = 0L
    private var nearbyGranted = false
    private val memory = RadarMemory(AppConfig.RADAR_HOLD_MS)
    private var memoryGranted = false
    private var lastResultsAt = 0L

    override fun createView(): View {
        if (!hasWifi) return Ui.message(host, R.string.wifi_no_hardware)
        panel = MeterPanel(host, str(R.string.unit_dbm))
        panel.note.setText(R.string.wifi_not_connected)
        panel.setHint(R.string.dbm_hint)
        panel.graph.fixedMin = AppConfig.WIFI_GRAPH_MIN_DBM
        panel.graph.fixedMax = AppConfig.WIFI_GRAPH_MAX_DBM

        val table = InfoTable(host)
        network = table.row(R.string.wifi_network)
        accessPoint = table.row(R.string.wifi_bssid)
        channel = table.row(R.string.wifi_channel)
        distance = table.row(R.string.wifi_distance)
        speed = table.row(R.string.wifi_speed)
        standard = table.row(R.string.wifi_standard)
        address = table.row(R.string.wifi_ip)
        panel.add(table.view)

        gate = PermissionGate(host, PERMISSIONS, R.string.wifi_permission_reason)
        gate.view.background = Ui.rounded(host, host.getColor(R.color.surface))
        panel.add(gate.view)

        radar = RadarView(host)
        radar.contentDescription = str(R.string.wifi_radar_note)
        val meter = str(R.string.unit_meter)
        radar.setRings(arrayOf("1 $meter", "10 $meter", "100 $meter"))
        panel.add(radar)
        val radarNote = Ui.text(host, R.dimen.text_caption, R.color.on_surface_variant, centered = true)
        radarNote.setText(R.string.wifi_radar_note)
        panel.addClose(radarNote)

        val card = Ui.card(host)
        val title = Ui.text(host, R.dimen.text_caption, R.color.on_surface_variant)
        title.setText(R.string.wifi_nearby)
        nearby = Ui.text(host, R.dimen.text_body, R.color.on_surface)
        card.addView(title, LinearLayout.LayoutParams(Ui.MATCH, Ui.WRAP))
        card.addView(nearby, Ui.lp(Ui.MATCH, Ui.WRAP, top = Ui.px(host, R.dimen.space_xs)))
        panel.add(card)
        panel.add(Ui.button(host, R.string.reset) {
            stats.reset()
            panel.graph.clear()
        })
        return panel.root
    }

    override fun onStart() {
        if (!hasWifi || running) return
        running = true
        lastNearby = 0L
        poll()
    }

    override fun onStop() {
        running = false
        handler.removeCallbacks(tick)
    }

    override fun onPermissionsResult() {
        if (hasWifi) gate.afterResult()
    }

    private fun poll() {
        if (!running) return
        handler.removeCallbacks(tick)
        handler.postDelayed(tick, AppConfig.WIFI_INTERVAL_MS)
        val granted = gate.granted()
        gate.view.visibility = if (granted) View.GONE else View.VISIBLE
        val info = connection()
        showConnection(info, granted)
        val now = SystemClock.elapsedRealtime()
        if (granted != nearbyGranted || lastNearby == 0L || now - lastNearby >= AppConfig.WIFI_NEARBY_INTERVAL_MS) {
            nearbyGranted = granted
            lastNearby = now
            showNearby(info, granted)
        }
    }

    @Suppress("DEPRECATION") // WifiManager.getConnectionInfo still works and avoids a network callback.
    private fun connection(): WifiInfo? {
        if (!wifi.isWifiEnabled) return null
        val info = wifi.connectionInfo ?: return null
        val connected = info.supplicantState == SupplicantState.COMPLETED && info.rssi > NO_SIGNAL_DBM
        return if (connected) info else null
    }

    private fun showConnection(info: WifiInfo?, locationGranted: Boolean) {
        if (info == null) {
            panel.showNone()
            panel.note.setText(if (wifi.isWifiEnabled) R.string.wifi_not_connected else R.string.wifi_off)
            for (view in listOf(network, accessPoint, channel, distance, speed, standard, address)) {
                view.setText(R.string.no_value)
            }
            return
        }
        val rssi = info.rssi
        stats.add(rssi.toFloat())
        panel.graph.push(rssi.toFloat())
        panel.show(
            rssi.toString(),
            Axis.fraction(rssi.toFloat(), AppConfig.WIFI_GRAPH_MIN_DBM, AppConfig.WIFI_GRAPH_MAX_DBM)
        )
        panel.showStats(Ui.num(host, stats.min, 0), Ui.num(host, stats.mean, 0), Ui.num(host, stats.max, 0))
        panel.note.text = host.getString(
            R.string.wifi_quality, levels[SignalMath.wifiLevel(rssi)], SignalMath.wifiQualityPercent(rssi)
        )

        val name = SignalMath.cleanSsid(info.ssid)
        network.text = if (name.isNotEmpty()) name
        else str(if (locationGranted) R.string.wifi_hidden else R.string.wifi_name_needs_permission)
        val bssid = info.bssid
        accessPoint.text = if (bssid.isNullOrEmpty() || bssid == REDACTED_BSSID) str(R.string.no_value) else bssid
        channel.text = describeFrequency(info.frequency)
        distance.text = str(R.string.approx) + Ui.distance(host, RangeMath.wifiDistanceMeters(rssi, info.frequency))
        speed.text = if (info.linkSpeed > 0) host.getString(R.string.wifi_speed_value, info.linkSpeed) else str(R.string.no_value)
        standard.text =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) Api30Wifi.standard(info) else str(R.string.no_value)
        @Suppress("DEPRECATION") // IPv4 only, which is all this row is meant to show.
        val ip = SignalMath.ipv4(info.ipAddress)
        address.text = if (ip.isEmpty()) str(R.string.no_value) else ip
    }

    private fun describeFrequency(frequency: Int): String {
        val number = SignalMath.wifiChannel(frequency)
        if (number < 0) return str(R.string.no_value)
        return host.getString(R.string.wifi_channel_value, number, SignalMath.wifiBand(frequency), frequency)
    }

    /** Rebuilds the radar and the list of nearby networks. */
    private fun showNearby(info: WifiInfo?, granted: Boolean) {
        val now = SystemClock.elapsedRealtime()
        val keys = ArrayList<String>()
        val blips = ArrayList<RadarView.Blip>()
        val connectedBssid = info?.bssid
        if (granted != memoryGranted) {
            // The keys differ between the two modes; do not mix their dots.
            memory.clear()
            memoryGranted = granted
        }
        if (!granted || !wifi.isWifiEnabled) {
            // Without the permission only the connected access point is known.
            if (info != null) {
                keys.add(CONNECTED_KEY)
                blips.add(blip(CONNECTED_KEY, shorten(SignalMath.cleanSsid(info.ssid)), info.rssi, info.frequency, true))
            }
            radar.show(memory.update(now, keys, blips, AppConfig.RADAR_MAX_ITEMS))
            nearby.setText(if (granted) R.string.wifi_off else R.string.no_value)
            return
        }
        requestScan()
        val results: List<ScanResult> = try {
            wifi.scanResults ?: emptyList()
        } catch (e: SecurityException) {
            emptyList()
        }
        if (results.isEmpty()) {
            // The list is empty while a scan is running: keep the last picture for a while.
            if (lastResultsAt != 0L && now - lastResultsAt < AppConfig.RADAR_HOLD_MS) return
            radar.show(memory.update(now, keys, blips, AppConfig.RADAR_MAX_ITEMS))
            nearby.setText(R.string.wifi_no_networks)
            return
        }
        lastResultsAt = now
        val text = StringBuilder()
        for (result in results.sortedByDescending { it.level }.take(AppConfig.WIFI_MAX_NETWORKS)) {
            if (text.isNotEmpty()) text.append('\n')
            @Suppress("DEPRECATION") // ScanResult.SSID is the only name field below Android 13.
            val ssid = result.SSID
            val name = if (ssid.isNullOrEmpty()) str(R.string.wifi_hidden) else ssid
            val number = SignalMath.wifiChannel(result.frequency)
            val meters = RangeMath.wifiDistanceMeters(result.level, result.frequency)
            text.append(result.level).append(' ').append(str(R.string.unit_dbm))
            if (number >= 0) text.append(SEP).append(host.getString(R.string.wifi_channel_short, number))
            text.append(SEP).append(str(R.string.approx)).append(Ui.distance(host, meters))
            text.append(SEP).append(name)
            val key = result.BSSID ?: name
            keys.add(key)
            blips.add(blip(key, shorten(name), result.level, result.frequency, key == connectedBssid))
        }
        radar.show(memory.update(now, keys, blips, AppConfig.RADAR_MAX_ITEMS))
        nearby.text = text
    }

    private fun blip(key: String, label: String, rssi: Int, frequency: Int, connected: Boolean): RadarView.Blip =
        RadarView.Blip(
            RangeMath.wifiRadius(RangeMath.wifiDistanceMeters(rssi, frequency)),
            RangeMath.stableAngle(key), label, connected
        )

    private fun shorten(name: String): String =
        if (name.length <= AppConfig.RADAR_LABEL_CHARS) name else name.substring(0, AppConfig.RADAR_LABEL_CHARS - 1) + "…"

    /** Android throttles scans; ask rarely and rely on the cached results in between. */
    private fun requestScan() {
        val now = SystemClock.elapsedRealtime()
        if (lastScan != 0L && now - lastScan < AppConfig.WIFI_SCAN_INTERVAL_MS) return
        lastScan = now
        try {
            @Suppress("DEPRECATION") // No replacement exists; a refused scan simply returns false.
            wifi.startScan()
        } catch (e: SecurityException) {
            // Scanning not allowed right now; the cached list is still shown.
        }
    }

    private companion object {
        const val SEP = " · "
        const val NO_SIGNAL_DBM = -127
        const val REDACTED_BSSID = "02:00:00:00:00:00"
        const val CONNECTED_KEY = "connected"
        val PERMISSIONS = arrayOf(
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION
        )
    }
}

/** Android 11+ only. Callers check Build.VERSION.SDK_INT >= 30 first. */
@TargetApi(30)
private object Api30Wifi {
    fun standard(info: WifiInfo): String = when (info.wifiStandard) {
        ScanResult.WIFI_STANDARD_LEGACY -> "802.11a/b/g"
        ScanResult.WIFI_STANDARD_11N -> "Wi-Fi 4 (802.11n)"
        ScanResult.WIFI_STANDARD_11AC -> "Wi-Fi 5 (802.11ac)"
        ScanResult.WIFI_STANDARD_11AX -> "Wi-Fi 6 (802.11ax)"
        7 -> "802.11ad"
        8 -> "Wi-Fi 7 (802.11be)"
        else -> "—"
    }
}
