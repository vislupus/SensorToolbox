package com.vislupus.toolbox.tools

import android.Manifest
import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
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
import com.vislupus.toolbox.domain.StepDetector
import com.vislupus.toolbox.domain.StepMath
import com.vislupus.toolbox.domain.snapToStep
import com.vislupus.toolbox.ui.GaugeView
import com.vislupus.toolbox.ui.PermissionGate
import com.vislupus.toolbox.ui.Screen
import com.vislupus.toolbox.ui.Stepper
import com.vislupus.toolbox.ui.Ui
import kotlin.math.sqrt

/**
 * Pedometer with two sources.
 *
 * 1. The phone's hardware step counter. It keeps counting while the app is closed, so the
 *    steps since the last reset are right whenever the tool is opened again. Android 10+
 *    delivers it only with the "physical activity" permission, and many phones report it
 *    late or in batches.
 * 2. The accelerometer, counted by the app itself. It works at once and without permission,
 *    but only while this screen is open.
 *
 * The tool starts with the accelerometer and switches to the hardware counter as soon as that
 * reports, so there is always a number that moves. The line under the gauge says which source
 * is in use.
 */
class PedometerScreen(host: MainActivity) : Screen(host), SensorEventListener {
    private val sensors = host.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val counterSensor: Sensor? = sensors.getDefaultSensor(Sensor.TYPE_STEP_COUNTER)
    private val motionSensor: Sensor? = sensors.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    private val handler = Handler(Looper.getMainLooper())
    private val tick = Runnable { onPaceTick() }
    private val detector = StepDetector(
        AppConfig.STEP_SWING_UP, AppConfig.STEP_SWING_DOWN, AppConfig.STEP_MIN_INTERVAL_MS
    )

    /** Android 10+ asks for the "physical activity" permission before delivering hardware steps. */
    private val needsPermission = counterSensor != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
    private var gate: PermissionGate? = null
    private lateinit var gauge: GaugeView
    private lateinit var note: TextView
    private lateinit var stats: List<TextView>
    private lateinit var goalView: TextView
    private lateinit var strideView: TextView

    private var goal = host.prefs.stepGoal
    private var stride = host.prefs.strideCm
    private var base = host.prefs.stepBase

    /** Latest value of the hardware counter; NaN until it reports for the first time. */
    private var counter = Float.NaN

    /** Steps counted from the accelerometer since this screen was opened or reset. */
    private var sessionSteps = 0
    private var paceFrom = 0L
    private var paceSteps = 0
    private var pace = 0f
    private var visible = false
    private var counterRegistered = false
    private var motionRegistered = false

    override fun createView(): View {
        if (counterSensor == null && motionSensor == null) return Ui.message(host, R.string.pedometer_missing)
        val (scroll, col) = Ui.screenColumn(host)
        val gap = Ui.px(host, R.dimen.space_m)

        val head = Ui.card(host)
        gauge = GaugeView(host, str(R.string.pedometer_steps))
        note = Ui.text(host, R.dimen.text_body, R.color.on_surface_variant, centered = true)
        head.addView(gauge, LinearLayout.LayoutParams(Ui.MATCH, Ui.px(host, R.dimen.gauge_height)))
        head.addView(note, Ui.lp(Ui.MATCH, Ui.WRAP, top = Ui.px(host, R.dimen.space_xs)))
        col.addView(head, LinearLayout.LayoutParams(Ui.MATCH, Ui.WRAP))

        if (needsPermission) {
            val permission = PermissionGate(
                host, arrayOf(Manifest.permission.ACTIVITY_RECOGNITION), R.string.pedometer_permission_reason
            )
            permission.view.background = Ui.rounded(host, host.getColor(R.color.surface))
            gate = permission
            col.addView(permission.view, Ui.lp(Ui.MATCH, Ui.WRAP, top = gap))
        }

        val (card, values) = Ui.statsCard(host, R.string.pedometer_distance, R.string.pedometer_pace, R.string.pedometer_goal)
        stats = values
        col.addView(card, Ui.lp(Ui.MATCH, Ui.WRAP, top = gap))

        val goalStepper = Stepper(host, R.string.pedometer_goal) { direction ->
            goal = snapToStep(
                goal + direction * AppConfig.STEP_GOAL_STEP, AppConfig.STEP_GOAL_STEP,
                AppConfig.STEP_GOAL_MIN, AppConfig.STEP_GOAL_MAX
            )
            host.prefs.stepGoal = goal
            render()
        }
        goalView = goalStepper.value
        col.addView(goalStepper.view, Ui.lp(Ui.MATCH, Ui.WRAP, top = gap))
        val strideStepper = Stepper(host, R.string.pedometer_stride) { direction ->
            stride = snapToStep(
                stride + direction * AppConfig.STRIDE_STEP_CM, AppConfig.STRIDE_STEP_CM,
                AppConfig.STRIDE_MIN_CM, AppConfig.STRIDE_MAX_CM
            )
            host.prefs.strideCm = stride
            render()
        }
        strideView = strideStepper.value
        col.addView(strideStepper.view, LinearLayout.LayoutParams(Ui.MATCH, Ui.WRAP))

        col.addView(Ui.button(host, R.string.pedometer_reset) { reset() }, Ui.lp(Ui.MATCH, Ui.WRAP, top = gap))
        val hint = Ui.text(host, R.dimen.text_caption, R.color.on_surface_variant, centered = true)
        hint.setText(R.string.pedometer_note)
        col.addView(hint, Ui.lp(Ui.MATCH, Ui.WRAP, top = gap))
        render()
        return scroll
    }

    override fun onStart() {
        visible = true
        paceFrom = 0L
        refresh()
        handler.removeCallbacks(tick)
        handler.postDelayed(tick, PACE_TICK_MS)
    }

    override fun onStop() {
        visible = false
        handler.removeCallbacks(tick)
        sensors.unregisterListener(this)
        counterRegistered = false
        motionRegistered = false
    }

    override fun onPermissionsResult() {
        gate?.afterResult()
        refresh()
    }

    /** Registers whatever can be used right now. */
    private fun refresh() {
        if (!visible) return
        val granted = gate?.granted() ?: true
        gate?.view?.visibility = if (granted) View.GONE else View.VISIBLE
        if (granted && counterSensor != null && !counterRegistered) {
            counterRegistered = sensors.registerListener(this, counterSensor, SensorManager.SENSOR_DELAY_UI)
        }
        // The accelerometer bridges the time until (or replaces) the hardware counter.
        if (counter.isNaN() && motionSensor != null && !motionRegistered) {
            motionRegistered = sensors.registerListener(this, motionSensor, SensorManager.SENSOR_DELAY_GAME)
        }
        render()
    }

    private fun usingHardware(): Boolean = !counter.isNaN()

    private fun steps(): Int = if (usingHardware()) StepMath.steps(counter, base) else sessionSteps

    private fun reset() {
        if (usingHardware()) {
            base = counter
            host.prefs.stepBase = base
        }
        sessionSteps = 0
        paceFrom = 0L
        pace = 0f
        render()
    }

    override fun onSensorChanged(event: SensorEvent) {
        when (event.sensor.type) {
            Sensor.TYPE_STEP_COUNTER -> onHardwareCount(event.values[0])
            Sensor.TYPE_ACCELEROMETER -> {
                val x = event.values[0]
                val y = event.values[1]
                val z = event.values[2]
                if (detector.onSample(sqrt(x * x + y * y + z * z), SystemClock.elapsedRealtime())) {
                    sessionSteps++
                    if (!usingHardware()) render()
                }
            }
        }
    }

    private fun onHardwareCount(value: Float) {
        val first = counter.isNaN()
        counter = value
        if (first) {
            if (base < 0f) {
                // First use ever: the steps already counted by the accelerometer on this screen
                // are part of the hardware total, so start the baseline before them.
                base = maxOf(0f, value - sessionSteps)
                host.prefs.stepBase = base
            }
            // From here on the hardware counter is the source; the accelerometer can rest.
            if (motionRegistered && motionSensor != null) sensors.unregisterListener(this, motionSensor)
            motionRegistered = false
            paceFrom = 0L
        }
        val valid = StepMath.baseline(counter, base)
        if (valid != base) {
            base = valid
            host.prefs.stepBase = base
        }
        render()
    }

    /** Recomputes the steps per minute over the last window. */
    private fun onPaceTick() {
        if (!visible) return
        val now = SystemClock.elapsedRealtime()
        val current = steps()
        if (paceFrom == 0L) {
            paceFrom = now
            paceSteps = current
        } else if (now - paceFrom >= AppConfig.STEP_PACE_WINDOW_MS) {
            pace = StepMath.cadence((current - paceSteps).toFloat(), now - paceFrom)
            paceFrom = now
            paceSteps = current
            render()
        }
        handler.postDelayed(tick, PACE_TICK_MS)
    }

    private fun render() {
        goalView.text = Ui.num(host, goal, 0)
        strideView.text = Ui.num(host, stride, 0) + " " + str(R.string.unit_centimeter)
        val steps = steps()
        gauge.show(steps.toString(), steps / goal)
        note.setText(
            when {
                usingHardware() -> R.string.pedometer_source_hardware
                gate?.granted() == false -> R.string.pedometer_source_motion_no_permission
                counterSensor == null -> R.string.pedometer_source_motion_only
                else -> R.string.pedometer_source_motion_waiting
            }
        )
        stats[0].text = Ui.distance(host, StepMath.distanceMeters(steps, stride))
        stats[1].text = Ui.num(host, pace, 0)
        stats[2].text = host.getString(R.string.pedometer_goal_value, (steps * 100f / goal).toInt().coerceAtMost(999))
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {
    }

    private companion object {
        const val PACE_TICK_MS = 2000L
    }
}
