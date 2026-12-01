package com.vislupus.toolbox.tools

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.SystemClock
import android.view.View
import android.widget.TextView
import com.vislupus.toolbox.MainActivity
import com.vislupus.toolbox.R
import com.vislupus.toolbox.config.AppConfig
import com.vislupus.toolbox.domain.Axis
import com.vislupus.toolbox.domain.LightUnits
import com.vislupus.toolbox.domain.Stats
import com.vislupus.toolbox.domain.snapToStep
import com.vislupus.toolbox.ui.InfoTable
import com.vislupus.toolbox.ui.MeterPanel
import com.vislupus.toolbox.ui.Screen
import com.vislupus.toolbox.ui.Stepper
import com.vislupus.toolbox.ui.Ui

/**
 * Illuminance from the ambient light sensor in lux, with a user calibration factor, also shown
 * as foot-candles, photographic EV and daylight estimates of irradiance and PPFD.
 */
class LuxScreen(host: MainActivity) : Screen(host), SensorEventListener {
    private val sensors = host.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val sensor: Sensor? = sensors.getDefaultSensor(Sensor.TYPE_LIGHT)
    private val stats = Stats()
    private var panel: MeterPanel? = null
    private var factor = host.prefs.luxFactor
    private var factorView: TextView? = null
    private var lastText = 0L
    private var footCandles: TextView? = null
    private var exposure: TextView? = null
    private var irradiance: TextView? = null
    private var photons: TextView? = null

    override fun createView(): View {
        if (sensor == null) return Ui.message(host, R.string.sensor_missing)
        val p = MeterPanel(host, str(R.string.unit_lux))
        p.note.setText(R.string.lux_note)
        p.graph.fixedMin = 0f
        p.graph.minSpan = 50f

        // The same reading in other units; see LightUnits for which are exact and which estimated.
        val units = InfoTable(host, UNITS_LABEL_WEIGHT)
        footCandles = units.row(R.string.lux_fc)
        exposure = units.row(R.string.lux_ev)
        irradiance = units.row(R.string.lux_irradiance)
        photons = units.row(R.string.lux_ppfd)
        p.add(units.view)
        val unitsNote = Ui.text(host, R.dimen.text_caption, R.color.on_surface_variant, centered = true)
        unitsNote.setText(R.string.lux_units_note)
        p.add(unitsNote)

        val stepper = Stepper(host, R.string.calibration_factor) { direction ->
            factor = snapToStep(
                factor + direction * AppConfig.LUX_FACTOR_STEP, AppConfig.LUX_FACTOR_STEP,
                AppConfig.LUX_FACTOR_MIN, AppConfig.LUX_FACTOR_MAX
            )
            host.prefs.luxFactor = factor
            showFactor()
            // Old readings used the previous factor; start the statistics again.
            stats.reset()
            p.graph.clear()
        }
        factorView = stepper.value
        showFactor()
        p.add(stepper.view)
        p.add(Ui.button(host, R.string.reset) {
            stats.reset()
            p.graph.clear()
        })
        panel = p
        return p.root
    }

    private fun showFactor() {
        factorView?.text = str(R.string.times) + Ui.num(host, factor, 2)
    }

    override fun onStart() {
        val s = sensor ?: return
        sensors.registerListener(this, s, SensorManager.SENSOR_DELAY_UI)
    }

    override fun onStop() {
        sensors.unregisterListener(this)
    }

    override fun onSensorChanged(event: SensorEvent) {
        val p = panel ?: return
        val lux = event.values[0] * factor
        stats.add(lux)
        p.graph.push(lux)
        val now = SystemClock.elapsedRealtime()
        // Light sensors report only on change, so never skip the very first reading.
        if (stats.count > 1 && now - lastText < AppConfig.UI_TEXT_INTERVAL_MS) return
        lastText = now
        p.show(Ui.num(host, lux, 0), Axis.logFraction(lux, AppConfig.LUX_GAUGE_MAX))
        p.showStats(Ui.num(host, stats.min, 0), Ui.num(host, stats.mean, 0), Ui.num(host, stats.max, 0))
        p.note.setText(describe(lux))
        showUnits(lux)
    }

    private fun showUnits(lux: Float) {
        val approx = str(R.string.approx)
        footCandles?.text = Ui.num(host, LightUnits.footCandles(lux), 1) + " " + str(R.string.unit_fc)
        val ev = LightUnits.ev100(lux)
        exposure?.text = if (ev.isNaN()) str(R.string.no_value) else Ui.num(host, ev, 1) + " " + str(R.string.unit_ev)
        irradiance?.text = approx + Ui.num(host, LightUnits.irradiance(lux, AppConfig.LUX_PER_WM2_SUNLIGHT), 1) +
            " " + str(R.string.unit_wm2)
        photons?.text = approx + Ui.num(host, LightUnits.ppfd(lux, AppConfig.LUX_PER_PPFD_SUNLIGHT), 1) +
            " " + str(R.string.unit_ppfd)
    }

    private fun describe(lux: Float): Int = when {
        lux < 10f -> R.string.lux_dark
        lux < 100f -> R.string.lux_dim
        lux < 1000f -> R.string.lux_indoor
        lux < 10000f -> R.string.lux_bright
        else -> R.string.lux_daylight
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {
    }

    private companion object {
        /** The unit names are long and the values short, so the labels get most of the row. */
        const val UNITS_LABEL_WEIGHT = 0.64f
    }
}
