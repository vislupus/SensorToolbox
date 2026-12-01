package com.vislupus.toolbox.tools

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.SystemClock
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import com.vislupus.toolbox.MainActivity
import com.vislupus.toolbox.R
import com.vislupus.toolbox.config.AppConfig
import com.vislupus.toolbox.domain.LevelMath
import com.vislupus.toolbox.ui.Screen
import com.vislupus.toolbox.ui.Ui
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Spirit level. Lying flat it shows a two-axis bull's-eye vial; standing on an edge it
 * shows a single tube. Each mode has its own zero calibration.
 */
class LevelScreen(host: MainActivity) : Screen(host), SensorEventListener {
    private val sensors = host.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val sensor: Sensor? = sensors.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    private var vial: VialView? = null
    private var readout: TextView? = null
    private var hint: TextView? = null

    private var fx = 0f
    private var fy = 0f
    private var fz = 0f
    private var primed = false
    private var lastText = 0L

    // Latest uncalibrated readings, kept so "Set zero" can capture them.
    private var flat = true
    private var rawX = 0f
    private var rawY = 0f
    private var rawEdge = 0f

    // Zero offsets, cached so the sensor callback never touches preference storage.
    private var zeroX = host.prefs.levelZeroX
    private var zeroY = host.prefs.levelZeroY
    private var zeroEdge = host.prefs.levelZeroEdge

    override fun createView(): View {
        if (sensor == null) return Ui.message(host, R.string.sensor_missing)
        val col = Ui.column(host)
        val p = Ui.px(host, R.dimen.space_m)
        col.setPadding(p, p, p, p)

        val value = Ui.text(host, R.dimen.text_value_m, R.color.on_surface, bold = true, centered = true)
        value.setText(R.string.no_value)
        val mode = Ui.text(host, R.dimen.text_body, R.color.on_surface_variant, centered = true)
        val view = VialView(host)
        view.contentDescription = str(R.string.tool_level)

        val buttons = Ui.row(host)
        val zero = Ui.button(host, R.string.level_set_zero, primary = true) { setZero() }
        val clear = Ui.button(host, R.string.level_clear_zero) { clearZero() }
        buttons.addView(zero, Ui.lp(0, Ui.WRAP, 1f))
        buttons.addView(clear, Ui.lp(0, Ui.WRAP, 1f, start = Ui.px(host, R.dimen.space_s)))

        col.addView(value, LinearLayout.LayoutParams(Ui.MATCH, Ui.WRAP))
        col.addView(mode, LinearLayout.LayoutParams(Ui.MATCH, Ui.WRAP))
        col.addView(view, Ui.lp(Ui.MATCH, 0, 1f, top = p))
        col.addView(buttons, Ui.lp(Ui.MATCH, Ui.WRAP, top = p))
        readout = value
        hint = mode
        vial = view
        return col
    }

    override fun onStart() {
        val s = sensor ?: return
        primed = false
        sensors.registerListener(this, s, SensorManager.SENSOR_DELAY_GAME)
    }

    override fun onStop() {
        sensors.unregisterListener(this)
    }

    private fun setZero() {
        if (!primed) return
        val limit = AppConfig.LEVEL_ZERO_LIMIT_DEG
        if (flat) {
            if (abs(rawX) > limit || abs(rawY) > limit) return tooTilted()
            zeroX = rawX
            zeroY = rawY
        } else {
            if (abs(rawEdge) > limit) return tooTilted()
            zeroEdge = rawEdge
        }
        saveZero()
    }

    private fun tooTilted() {
        Toast.makeText(host, R.string.level_zero_too_tilted, Toast.LENGTH_SHORT).show()
    }

    private fun clearZero() {
        zeroX = 0f
        zeroY = 0f
        zeroEdge = 0f
        saveZero()
    }

    private fun saveZero() {
        host.prefs.levelZeroX = zeroX
        host.prefs.levelZeroY = zeroY
        host.prefs.levelZeroEdge = zeroEdge
    }

    override fun onSensorChanged(event: SensorEvent) {
        val view = vial ?: return
        val a = AppConfig.TILT_FILTER_ALPHA
        if (!primed) {
            fx = event.values[0]
            fy = event.values[1]
            fz = event.values[2]
            primed = true
        } else {
            fx += a * (event.values[0] - fx)
            fy += a * (event.values[1] - fy)
            fz += a * (event.values[2] - fz)
        }
        flat = LevelMath.isFlat(fx, fy, fz, AppConfig.LEVEL_FLAT_Z_FRACTION)
        val now = SystemClock.elapsedRealtime()
        val showText = now - lastText >= AppConfig.UI_TEXT_INTERVAL_MS
        if (showText) lastText = now

        if (flat) {
            rawX = LevelMath.tiltX(fx, fy, fz)
            rawY = LevelMath.tiltY(fx, fy, fz)
            val x = rawX - zeroX
            val y = rawY - zeroY
            val total = sqrt(x * x + y * y)
            view.show(VialView.MODE_FLAT, x, y, total <= AppConfig.LEVEL_TOLERANCE_DEG)
            if (showText) {
                readout?.text = host.getString(R.string.level_flat_value, Ui.num(host, x, 1), Ui.num(host, y, 1))
                hint?.setText(R.string.level_mode_flat)
            }
        } else {
            rawEdge = LevelMath.edgeDeviation(fx, fy)
            val d = rawEdge - zeroEdge
            val portrait = LevelMath.isPortraitEdge(fx, fy)
            view.show(
                if (portrait) VialView.MODE_EDGE_PORTRAIT else VialView.MODE_EDGE_LANDSCAPE,
                d, d, abs(d) <= AppConfig.LEVEL_TOLERANCE_DEG
            )
            if (showText) {
                readout?.text = host.getString(
                    R.string.level_edge_value, Ui.num(host, d, 1), Ui.num(host, LevelMath.slopePercent(d), 1)
                )
                hint?.setText(R.string.level_mode_edge)
            }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {
    }

    /** Draws the vial and bubble. Angles are in degrees, already calibrated. */
    private class VialView(context: Context) : View(context) {
        private var mode = MODE_FLAT
        private var ax = 0f
        private var ay = 0f
        private var level = false

        private val outline = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = Ui.pxF(context, R.dimen.stroke)
            color = context.getColor(R.color.outline)
        }
        private val body = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = context.getColor(R.color.surface)
        }
        private val bubble = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        private val accent = Ui.accent(context)
        private val ok = context.getColor(R.color.level_ok)
        private val tube = Ui.pxF(context, R.dimen.level_tube)

        fun show(mode: Int, ax: Float, ay: Float, level: Boolean) {
            this.mode = mode
            this.ax = ax
            this.ay = ay
            this.level = level
            invalidate()
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val cx = width / 2f
            val cy = height / 2f
            val range = AppConfig.LEVEL_RANGE_DEG
            bubble.color = if (level) ok else accent
            when (mode) {
                MODE_FLAT -> {
                    val radius = min(width, height) / 2f - outline.strokeWidth
                    if (radius <= 0f) return
                    val r = radius * BUBBLE_FRACTION
                    canvas.drawCircle(cx, cy, radius, body)
                    canvas.drawCircle(cx, cy, radius, outline)
                    canvas.drawCircle(cx, cy, r * 1.25f, outline)
                    canvas.drawLine(cx - radius, cy, cx + radius, cy, outline)
                    canvas.drawLine(cx, cy - radius, cx, cy + radius, outline)
                    // The bubble rises towards the higher side: right for +x, up the screen for +y.
                    var dx = ax / range * (radius - r)
                    var dy = -ay / range * (radius - r)
                    val d = sqrt(dx * dx + dy * dy)
                    if (d > radius - r) {
                        dx *= (radius - r) / d
                        dy *= (radius - r) / d
                    }
                    canvas.drawCircle(cx + dx, cy + dy, r, bubble)
                }
                MODE_EDGE_PORTRAIT -> {
                    val half = width / 2f - outline.strokeWidth
                    val r = tube / 2f
                    if (half <= r) return
                    canvas.drawRoundRect(cx - half, cy - r, cx + half, cy + r, r, r, body)
                    canvas.drawRoundRect(cx - half, cy - r, cx + half, cy + r, r, r, outline)
                    canvas.drawLine(cx - r * 1.25f, cy - r, cx - r * 1.25f, cy + r, outline)
                    canvas.drawLine(cx + r * 1.25f, cy - r, cx + r * 1.25f, cy + r, outline)
                    val dx = (ax / range).coerceIn(-1f, 1f) * (half - r)
                    canvas.drawCircle(cx + dx, cy, r * 0.9f, bubble)
                }
                else -> {
                    val half = height / 2f - outline.strokeWidth
                    val r = tube / 2f
                    if (half <= r) return
                    canvas.drawRoundRect(cx - r, cy - half, cx + r, cy + half, r, r, body)
                    canvas.drawRoundRect(cx - r, cy - half, cx + r, cy + half, r, r, outline)
                    canvas.drawLine(cx - r, cy - r * 1.25f, cx + r, cy - r * 1.25f, outline)
                    canvas.drawLine(cx - r, cy + r * 1.25f, cx + r, cy + r * 1.25f, outline)
                    val dy = -(ay / range).coerceIn(-1f, 1f) * (half - r)
                    canvas.drawCircle(cx, cy + dy, r * 0.9f, bubble)
                }
            }
        }

        companion object {
            const val MODE_FLAT = 0
            const val MODE_EDGE_PORTRAIT = 1
            const val MODE_EDGE_LANDSCAPE = 2
            private const val BUBBLE_FRACTION = 0.16f
        }
    }
}
