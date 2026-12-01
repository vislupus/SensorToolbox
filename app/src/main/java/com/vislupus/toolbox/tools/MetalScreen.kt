package com.vislupus.toolbox.tools

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.SystemClock
import android.view.View
import android.widget.TextView
import com.vislupus.toolbox.MainActivity
import com.vislupus.toolbox.R
import com.vislupus.toolbox.config.AppConfig
import com.vislupus.toolbox.domain.Axis
import com.vislupus.toolbox.domain.Stats
import com.vislupus.toolbox.domain.snapToStep
import com.vislupus.toolbox.ui.MeterPanel
import com.vislupus.toolbox.ui.Screen
import com.vislupus.toolbox.ui.Stepper
import com.vislupus.toolbox.ui.Ui
import kotlin.math.sqrt

/**
 * Magnetic field strength in microtesla with its X / Y / Z components and an optional beep
 * above a threshold.
 */
class MetalScreen(host: MainActivity) : Screen(host), SensorEventListener {
    private val sensors = host.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val sensor: Sensor? = sensors.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD)
    private val stats = Stats()
    private var panel: MeterPanel? = null
    private var threshold = host.prefs.metalThreshold
    private var sound = host.prefs.metalSound
    private var tone: ToneGenerator? = null
    private var thresholdView: TextView? = null
    private var axes: List<TextView> = emptyList()
    private val accentColor = Ui.accent(host)
    private var lastText = 0L
    private var lastBeep = 0L
    private val normalColor = host.getColor(R.color.on_surface)
    private val alertColor = host.getColor(R.color.warn)

    override fun createView(): View {
        if (sensor == null) return Ui.message(host, R.string.sensor_missing)
        val p = MeterPanel(host, str(R.string.unit_microtesla))
        p.note.setText(R.string.metal_note)
        p.graph.fixedMin = 0f
        p.graph.minSpan = 100f

        // The three components of the field along the phone's axes.
        val (axesCard, axesViews) = Ui.statsCard(host, R.string.axis_x, R.string.axis_y, R.string.axis_z)
        axes = axesViews
        p.add(axesCard)

        val stepper = Stepper(host, R.string.metal_threshold) { direction ->
            threshold = snapToStep(
                threshold + direction * AppConfig.METAL_THRESHOLD_STEP, AppConfig.METAL_THRESHOLD_STEP,
                AppConfig.METAL_THRESHOLD_MIN, AppConfig.METAL_THRESHOLD_MAX
            )
            host.prefs.metalThreshold = threshold
            showThreshold()
        }
        thresholdView = stepper.value
        showThreshold()
        p.add(stepper.view)
        p.add(Ui.toggle(host, R.string.metal_sound, sound) { enabled ->
            sound = enabled
            host.prefs.metalSound = enabled
            if (enabled) openTone() else closeTone()
        })
        p.add(Ui.button(host, R.string.reset) {
            stats.reset()
            p.graph.clear()
        })
        panel = p
        return p.root
    }

    private fun showThreshold() {
        thresholdView?.text = Ui.num(host, threshold, 0)
    }

    override fun onStart() {
        val s = sensor ?: return
        sensors.registerListener(this, s, SensorManager.SENSOR_DELAY_UI)
        if (sound) openTone()
    }

    override fun onStop() {
        sensors.unregisterListener(this)
        closeTone()
    }

    private fun openTone() {
        if (tone != null) return
        tone = try {
            ToneGenerator(AudioManager.STREAM_MUSIC, AppConfig.BEEP_VOLUME)
        } catch (e: RuntimeException) {
            // The audio service can refuse a new tone track; the tool stays usable without sound.
            null
        }
    }

    private fun closeTone() {
        tone?.release()
        tone = null
    }

    override fun onSensorChanged(event: SensorEvent) {
        val p = panel ?: return
        val x = event.values[0]
        val y = event.values[1]
        val z = event.values[2]
        val field = sqrt(x * x + y * y + z * z)
        stats.add(field)
        p.graph.push(field)

        val now = SystemClock.elapsedRealtime()
        val over = field >= threshold
        if (now - lastText >= AppConfig.UI_TEXT_INTERVAL_MS) {
            lastText = now
            p.show(Ui.num(host, field, 0), Axis.fraction(field, 0f, AppConfig.METAL_GAUGE_MAX_UT))
            p.gauge.setColors(if (over) alertColor else normalColor, if (over) alertColor else accentColor)
            if (axes.size == 3) {
                axes[0].text = Ui.num(host, x, 0)
                axes[1].text = Ui.num(host, y, 0)
                axes[2].text = Ui.num(host, z, 0)
            }
            p.showStats(Ui.num(host, stats.min, 0), Ui.num(host, stats.mean, 0), Ui.num(host, stats.max, 0))
        }
        if (over && sound) beep(field, now)
    }

    /** Beeps faster the further the field is above the threshold. */
    private fun beep(field: Float, now: Long) {
        val excess = ((field - threshold) / threshold).coerceIn(0f, 1f)
        val interval = AppConfig.BEEP_INTERVAL_SLOW_MS -
            ((AppConfig.BEEP_INTERVAL_SLOW_MS - AppConfig.BEEP_INTERVAL_FAST_MS) * excess).toLong()
        if (now - lastBeep < interval) return
        lastBeep = now
        tone?.startTone(ToneGenerator.TONE_PROP_BEEP, AppConfig.BEEP_DURATION_MS)
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {
    }
}
