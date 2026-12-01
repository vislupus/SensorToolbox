package com.vislupus.toolbox.tools

import android.annotation.TargetApi
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.View
import android.widget.TextView
import com.vislupus.toolbox.MainActivity
import com.vislupus.toolbox.R
import com.vislupus.toolbox.config.AppConfig
import com.vislupus.toolbox.domain.BatteryMath
import com.vislupus.toolbox.ui.InfoTable
import com.vislupus.toolbox.ui.MeterPanel
import com.vislupus.toolbox.ui.Screen
import com.vislupus.toolbox.ui.Ui

/**
 * Battery state from the system: level, temperature, voltage, current and power, charging
 * status and health. No permission is needed; values are whatever the phone's fuel gauge reports.
 */
class BatteryScreen(host: MainActivity) : Screen(host) {
    private val battery = host.getSystemService(Context.BATTERY_SERVICE) as BatteryManager
    private val handler = Handler(Looper.getMainLooper())
    private val tick = Runnable { poll() }
    private val filter = IntentFilter(Intent.ACTION_BATTERY_CHANGED)
    private lateinit var panel: MeterPanel
    private lateinit var status: TextView
    private lateinit var source: TextView
    private lateinit var health: TextView
    private lateinit var power: TextView
    private lateinit var charge: TextView
    private lateinit var remaining: TextView
    private lateinit var technology: TextView
    private var running = false
    private var lastLevel = -1
    private var lastLevelAt = 0L
    private var millisPerPercent = 0L

    override fun createView(): View {
        panel = MeterPanel(
            host, str(R.string.unit_percent), R.string.battery_current, R.string.battery_temperature,
            R.string.battery_voltage
        )
        panel.graph.unit = str(R.string.unit_milliamp)
        panel.graph.minSpan = 100f
        val table = InfoTable(host)
        status = table.row(R.string.battery_status)
        source = table.row(R.string.battery_source)
        power = table.row(R.string.battery_power)
        remaining = table.row(R.string.battery_time_to_full)
        charge = table.row(R.string.battery_charge)
        health = table.row(R.string.battery_health)
        technology = table.row(R.string.battery_technology)
        panel.add(table.view)
        val note = Ui.text(host, R.dimen.text_caption, R.color.on_surface_variant, centered = true)
        note.setText(R.string.battery_note)
        panel.add(note)
        return panel.root
    }

    override fun onStart() {
        if (running) return
        running = true
        poll()
    }

    override fun onStop() {
        running = false
        handler.removeCallbacks(tick)
    }

    private fun poll() {
        if (!running) return
        handler.removeCallbacks(tick)
        handler.postDelayed(tick, AppConfig.BATTERY_INTERVAL_MS)
        // ACTION_BATTERY_CHANGED is sticky: a null receiver just returns the latest state.
        val state = host.registerReceiver(null, filter) ?: return

        val level = state.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = state.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
        val percent = if (level >= 0 && scale > 0) level * 100f / scale else Float.NaN
        if (percent.isNaN()) panel.showNone() else panel.show(Ui.num(host, percent, 0), percent / 100f)

        val millivolts = state.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0)
        val tenths = state.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE)
        val milliamps = BatteryMath.currentMilliamps(
            battery.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW), AppConfig.BATTERY_MICROAMP_THRESHOLD
        )
        if (!milliamps.isNaN()) panel.graph.push(milliamps)
        panel.showStats(
            if (tenths == Int.MIN_VALUE) str(R.string.no_value) else Ui.num(host, tenths / 10f, 1) + " " + str(R.string.unit_celsius),
            if (milliamps.isNaN()) str(R.string.no_value) else Ui.num(host, milliamps, 0) + " " + str(R.string.unit_milliamp),
            if (millivolts <= 0) str(R.string.no_value) else Ui.num(host, millivolts / 1000f, 2) + " " + str(R.string.unit_volt)
        )

        val statusCode = state.getIntExtra(BatteryManager.EXTRA_STATUS, BatteryManager.BATTERY_STATUS_UNKNOWN)
        val statusText = str(statusName(statusCode))
        status.text = statusText
        panel.note.text = statusText
        source.setText(sourceName(state.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0)))
        health.setText(healthName(state.getIntExtra(BatteryManager.EXTRA_HEALTH, BatteryManager.BATTERY_HEALTH_UNKNOWN)))
        technology.text = state.getStringExtra(BatteryManager.EXTRA_TECHNOLOGY)?.takeIf { it.isNotEmpty() } ?: str(R.string.no_value)

        val watts = BatteryMath.powerWatts(milliamps, millivolts)
        power.text = if (watts.isNaN()) str(R.string.no_value) else Ui.num(host, watts, 2) + " " + str(R.string.unit_watt)
        val microampHours = battery.getIntProperty(BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER)
        charge.text = if (microampHours == Int.MIN_VALUE || microampHours <= 0) str(R.string.no_value)
        else Ui.num(host, microampHours / 1000f, 0) + " " + str(R.string.unit_milliamp_hour)
        trackLevel(percent)
        remaining.text = timeToFull(statusCode, percent, microampHours, milliamps)
    }

    /** Remembers how long the last whole percent took, as a second way to estimate the time. */
    private fun trackLevel(percent: Float) {
        if (percent.isNaN()) return
        val level = percent.toInt()
        val now = SystemClock.elapsedRealtime()
        if (lastLevel < 0 || level < lastLevel) {
            lastLevel = level
            lastLevelAt = 0L
            millisPerPercent = 0L
        } else if (level > lastLevel) {
            // Only a full percent that was watched from its start gives a valid duration.
            if (lastLevelAt != 0L) millisPerPercent = (now - lastLevelAt) / (level - lastLevel)
            lastLevel = level
            lastLevelAt = now
        }
    }

    /**
     * Time until the battery is full. Android's own figure is used when the phone provides one;
     * many phones do not, so the time is then estimated from the charge counter and the
     * charging current, or failing that from how fast the level rises. Estimates are marked.
     */
    private fun timeToFull(statusCode: Int, percent: Float, microampHours: Int, milliamps: Float): String {
        if (statusCode == BatteryManager.BATTERY_STATUS_FULL) return str(R.string.battery_full)
        if (statusCode != BatteryManager.BATTERY_STATUS_CHARGING) return str(R.string.no_value)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val millis = Api28Battery.chargeTimeRemaining(battery)
            if (millis > 0L) return duration((millis / 60000L).toInt())
        }
        var minutes = BatteryMath.minutesToFull(microampHours, percent, milliamps)
        if (minutes.isNaN()) minutes = BatteryMath.minutesToFullFromRate(percent, millisPerPercent)
        if (minutes.isNaN() || minutes > MAX_SENSIBLE_MINUTES) return str(R.string.battery_estimating)
        return str(R.string.approx) + duration(minutes.toInt())
    }

    private fun duration(minutes: Int): String =
        host.getString(R.string.battery_time_value, minutes / 60, minutes % 60)

    private fun statusName(code: Int): Int = when (code) {
        BatteryManager.BATTERY_STATUS_CHARGING -> R.string.battery_charging
        BatteryManager.BATTERY_STATUS_DISCHARGING -> R.string.battery_discharging
        BatteryManager.BATTERY_STATUS_FULL -> R.string.battery_full
        BatteryManager.BATTERY_STATUS_NOT_CHARGING -> R.string.battery_not_charging
        else -> R.string.no_value
    }

    private fun sourceName(plugged: Int): Int = when (plugged) {
        BatteryManager.BATTERY_PLUGGED_AC -> R.string.battery_source_ac
        BatteryManager.BATTERY_PLUGGED_USB -> R.string.battery_source_usb
        BatteryManager.BATTERY_PLUGGED_WIRELESS -> R.string.battery_source_wireless
        0 -> R.string.battery_source_battery
        else -> R.string.battery_source_other
    }

    private fun healthName(code: Int): Int = when (code) {
        BatteryManager.BATTERY_HEALTH_GOOD -> R.string.battery_health_good
        BatteryManager.BATTERY_HEALTH_OVERHEAT -> R.string.battery_health_overheat
        BatteryManager.BATTERY_HEALTH_COLD -> R.string.battery_health_cold
        BatteryManager.BATTERY_HEALTH_DEAD -> R.string.battery_health_dead
        BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE -> R.string.battery_health_over_voltage
        BatteryManager.BATTERY_HEALTH_UNSPECIFIED_FAILURE -> R.string.battery_health_failure
        else -> R.string.no_value
    }
}

/** Estimates beyond this are noise from a near-zero current, not information. */
private const val MAX_SENSIBLE_MINUTES = 24f * 60f

@TargetApi(28)
private object Api28Battery {
    fun chargeTimeRemaining(battery: BatteryManager): Long = battery.computeChargeTimeRemaining()
}
