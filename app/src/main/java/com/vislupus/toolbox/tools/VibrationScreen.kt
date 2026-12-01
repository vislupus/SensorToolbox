package com.vislupus.toolbox.tools

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.SystemClock
import android.view.View
import com.vislupus.toolbox.MainActivity
import com.vislupus.toolbox.R
import com.vislupus.toolbox.config.AppConfig
import com.vislupus.toolbox.domain.Axis
import com.vislupus.toolbox.domain.Mmi
import com.vislupus.toolbox.domain.Stats
import com.vislupus.toolbox.ui.MeterPanel
import com.vislupus.toolbox.ui.Screen
import com.vislupus.toolbox.ui.Ui
import kotlin.math.sqrt

/**
 * Vibration strength: magnitude of acceleration with gravity removed, in m/s², plus a rough
 * Mercalli-style intensity class derived from the recent peak.
 */
class VibrationScreen(host: MainActivity) : Screen(host), SensorEventListener {
    private val sensors = host.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val linear: Sensor? = sensors.getDefaultSensor(Sensor.TYPE_LINEAR_ACCELERATION)
    private val sensor: Sensor? = linear ?: sensors.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    private val stats = Stats()
    private var panel: MeterPanel? = null
    private val gravity = FloatArray(3)
    private var gravityPrimed = false
    private var heldPeak = 0f
    private var heldPeakAt = 0L
    private var lastText = 0L

    override fun createView(): View {
        if (sensor == null) return Ui.message(host, R.string.sensor_missing)
        val p = MeterPanel(host, str(R.string.unit_ms2), R.string.stat_avg)
        p.note.setText(R.string.vibration_note)
        p.graph.fixedMin = 0f
        p.graph.minSpan = 1f
        val hint = Ui.text(host, R.dimen.text_caption, R.color.on_surface_variant, centered = true)
        hint.setText(R.string.vibration_disclaimer)
        p.add(hint)
        p.add(Ui.button(host, R.string.reset) {
            stats.reset()
            heldPeak = 0f
            p.graph.clear()
        })
        panel = p
        return p.root
    }

    override fun onStart() {
        val s = sensor ?: return
        gravityPrimed = false
        sensors.registerListener(this, s, SensorManager.SENSOR_DELAY_GAME)
    }

    override fun onStop() {
        sensors.unregisterListener(this)
    }

    override fun onSensorChanged(event: SensorEvent) {
        val p = panel ?: return
        var x = event.values[0]
        var y = event.values[1]
        var z = event.values[2]
        if (linear == null) {
            // No fused sensor: isolate gravity with a low-pass filter and subtract it.
            if (!gravityPrimed) {
                gravity[0] = x
                gravity[1] = y
                gravity[2] = z
                gravityPrimed = true
            }
            val a = AppConfig.VIBRATION_GRAVITY_ALPHA
            gravity[0] = a * gravity[0] + (1f - a) * x
            gravity[1] = a * gravity[1] + (1f - a) * y
            gravity[2] = a * gravity[2] + (1f - a) * z
            x -= gravity[0]
            y -= gravity[1]
            z -= gravity[2]
        }
        val magnitude = sqrt(x * x + y * y + z * z)
        stats.add(magnitude)
        p.graph.push(magnitude)

        val now = SystemClock.elapsedRealtime()
        if (magnitude >= heldPeak || now - heldPeakAt > AppConfig.VIBRATION_PEAK_HOLD_MS) {
            heldPeak = magnitude
            heldPeakAt = now
        }
        if (now - lastText < AppConfig.UI_TEXT_INTERVAL_MS) return
        lastText = now
        p.show(Ui.num(host, heldPeak, 2), Axis.fraction(heldPeak, 0f, AppConfig.VIBRATION_GAUGE_MAX))
        p.showStats(Ui.num(host, stats.min, 2), Ui.num(host, stats.mean, 2), Ui.num(host, stats.max, 2))
        p.note.text = host.getString(R.string.vibration_intensity, Mmi.LABELS[Mmi.classOf(heldPeak)])
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {
    }
}
