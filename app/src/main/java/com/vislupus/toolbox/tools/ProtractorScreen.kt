package com.vislupus.toolbox.tools

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import com.vislupus.toolbox.MainActivity
import com.vislupus.toolbox.R
import com.vislupus.toolbox.config.AppConfig
import com.vislupus.toolbox.domain.LevelMath
import com.vislupus.toolbox.ui.Screen
import com.vislupus.toolbox.ui.Ui
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Protractor with two modes. Touch: lay an object on the screen and drag the arm to read
 * its angle against the bottom baseline. Plumb: hold the phone upright; a plumb line shows
 * how far its edge is from vertical.
 */
class ProtractorScreen(host: MainActivity) : Screen(host), SensorEventListener {
    private val sensors = host.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val sensor: Sensor? = sensors.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    private lateinit var dial: DialView
    private lateinit var readout: TextView
    private lateinit var hint: TextView
    private lateinit var touchButton: Button
    private lateinit var plumbButton: Button

    private var plumb = false
    private var started = false
    private var fx = 0f
    private var fy = 0f
    private var fz = 0f
    private var primed = false
    private var lastText = 0L

    override fun createView(): View {
        val col = Ui.column(host)
        val p = Ui.px(host, R.dimen.space_m)
        col.setPadding(p, p, p, p)

        val modes = Ui.row(host)
        touchButton = Ui.button(host, R.string.protractor_touch) { setMode(false) }
        plumbButton = Ui.button(host, R.string.protractor_plumb) { setMode(true) }
        modes.addView(touchButton, Ui.lp(0, Ui.WRAP, 1f))
        modes.addView(plumbButton, Ui.lp(0, Ui.WRAP, 1f, start = Ui.px(host, R.dimen.space_s)))
        if (sensor == null) plumbButton.visibility = View.GONE

        readout = Ui.text(host, R.dimen.text_value_m, R.color.on_surface, bold = true, centered = true)
        hint = Ui.text(host, R.dimen.text_body, R.color.on_surface_variant, centered = true)
        dial = DialView(host) { angle -> showTouchAngle(angle) }
        dial.contentDescription = str(R.string.protractor_touch_hint)

        col.addView(modes, LinearLayout.LayoutParams(Ui.MATCH, Ui.WRAP))
        col.addView(readout, Ui.lp(Ui.MATCH, Ui.WRAP, top = p))
        col.addView(hint, LinearLayout.LayoutParams(Ui.MATCH, Ui.WRAP))
        col.addView(dial, Ui.lp(Ui.MATCH, 0, 1f, top = p))
        setMode(false)
        return col
    }

    private fun setMode(plumbMode: Boolean) {
        plumb = plumbMode && sensor != null
        Ui.styleButton(touchButton, !plumb)
        Ui.styleButton(plumbButton, plumb)
        dial.plumb = plumb
        if (plumb) {
            readout.setText(R.string.no_value)
            hint.setText(R.string.protractor_plumb_hint)
        } else {
            showTouchAngle(dial.armAngle)
            hint.setText(R.string.protractor_touch_hint)
        }
        syncSensor()
    }

    private fun showTouchAngle(angle: Float) {
        if (plumb) return
        readout.text = host.getString(R.string.protractor_touch_value, Ui.num(host, angle, 1), Ui.num(host, 180f - angle, 1))
    }

    override fun onStart() {
        started = true
        syncSensor()
    }

    override fun onStop() {
        started = false
        sensors.unregisterListener(this)
    }

    /** The accelerometer runs only in plumb mode while the screen is visible. */
    private fun syncSensor() {
        sensors.unregisterListener(this)
        val s = sensor ?: return
        if (started && plumb) {
            primed = false
            sensors.registerListener(this, s, SensorManager.SENSOR_DELAY_GAME)
        }
    }

    override fun onSensorChanged(event: SensorEvent) {
        if (!plumb) return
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
        val upright = !LevelMath.isFlat(fx, fy, fz, AppConfig.LEVEL_FLAT_Z_FRACTION)
        dial.setGravity(fx, fy, upright)
        val now = SystemClock.elapsedRealtime()
        if (now - lastText < AppConfig.UI_TEXT_INTERVAL_MS) return
        lastText = now
        if (upright) {
            val d = LevelMath.edgeDeviation(fx, fy)
            readout.text = host.getString(
                R.string.level_edge_value, Ui.num(host, d, 1), Ui.num(host, LevelMath.slopePercent(d), 1)
            )
            hint.setText(R.string.protractor_plumb_hint)
        } else {
            readout.setText(R.string.no_value)
            hint.setText(R.string.protractor_hold_upright)
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {
    }

    private class DialView(context: Context, private val onAngle: (Float) -> Unit) : View(context) {
        var plumb = false
            set(value) {
                field = value
                invalidate()
            }
        var armAngle = 45f
            private set

        private var gx = 0f
        private var gy = 1f
        private var upright = false

        private val thin = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = Ui.pxF(context, R.dimen.stroke_thin)
            color = context.getColor(R.color.on_surface_variant)
        }
        private val arm = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeWidth = Ui.pxF(context, R.dimen.stroke) * 1.5f
            color = Ui.accent(context)
        }
        private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = Ui.accent(context)
        }
        private val label = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = Ui.pxF(context, R.dimen.text_caption)
            textAlign = Paint.Align.CENTER
            color = context.getColor(R.color.on_surface_variant)
        }
        private val unit = Ui.pxF(context, R.dimen.space_s)
        private val oval = RectF()
        private var ticks = FloatArray(0)
        private var cx = 0f
        private var cy = 0f
        private var radius = 0f

        init {
            background = Ui.rounded(context, context.getColor(R.color.surface))
        }

        fun setGravity(x: Float, y: Float, upright: Boolean) {
            gx = x
            gy = y
            this.upright = upright
            invalidate()
        }

        override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
            super.onSizeChanged(w, h, oldw, oldh)
            // Touch-mode geometry: half circle standing on a baseline near the bottom edge.
            cx = w / 2f
            cy = h - unit * 2f
            radius = min(w / 2f - unit, cy - unit)
            if (radius <= 0f) {
                ticks = FloatArray(0)
                return
            }
            val lines = FloatArray(181 * 4)
            for (deg in 0..180) {
                val rad = Math.toRadians(deg.toDouble())
                val len = when {
                    deg % 10 == 0 -> unit * 2.5f
                    deg % 5 == 0 -> unit * 1.75f
                    else -> unit
                }
                val c = cos(rad).toFloat()
                val s = sin(rad).toFloat()
                lines[deg * 4] = cx + c * radius
                lines[deg * 4 + 1] = cy - s * radius
                lines[deg * 4 + 2] = cx + c * (radius - len)
                lines[deg * 4 + 3] = cy - s * (radius - len)
            }
            ticks = lines
            oval.set(cx - radius, cy - radius, cx + radius, cy + radius)
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            if (radius <= 0f) return
            if (plumb) drawPlumb(canvas) else drawTouch(canvas)
        }

        private fun drawTouch(canvas: Canvas) {
            canvas.drawArc(oval, 180f, 180f, false, thin)
            canvas.drawLine(cx - radius, cy, cx + radius, cy, thin)
            canvas.drawLines(ticks, thin)
            for (deg in 0..180 step 30) {
                val rad = Math.toRadians(deg.toDouble())
                val r = radius - unit * 4.5f
                canvas.drawText(
                    deg.toString(), cx + cos(rad).toFloat() * r,
                    cy - sin(rad).toFloat() * r + label.textSize / 3f, label
                )
            }
            val rad = Math.toRadians(armAngle.toDouble())
            canvas.drawLine(cx, cy, cx + cos(rad).toFloat() * radius, cy - sin(rad).toFloat() * radius, arm)
            canvas.drawCircle(cx, cy, unit * 0.75f, fill)
        }

        private fun drawPlumb(canvas: Canvas) {
            val px = width / 2f
            val py = unit * 3f
            val length = height - py - unit * 4f
            if (length <= 0f) return
            // Reference: straight down the screen.
            canvas.drawLine(px, py, px, py + length, thin)
            canvas.drawCircle(px, py, unit * 0.75f, fill)
            val norm = sqrt(gx * gx + gy * gy)
            if (!upright || norm <= 0f) return
            // The accelerometer reports "up"; the weight hangs the opposite way.
            // Device +x is screen right, device +y is screen up.
            val dx = -gx / norm
            val dy = gy / norm
            val ex = px + dx * length
            val ey = py + dy * length
            canvas.drawLine(px, py, ex, ey, arm)
            canvas.drawCircle(ex, ey, unit * 1.5f, fill)
        }

        // The measured angle is mirrored in the readout text above the dial for TalkBack.
        @SuppressLint("ClickableViewAccessibility")
        override fun onTouchEvent(event: MotionEvent): Boolean {
            if (plumb || radius <= 0f) return super.onTouchEvent(event)
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> {
                    parent?.requestDisallowInterceptTouchEvent(true)
                    val angle = Math.toDegrees(
                        atan2((cy - event.y).toDouble(), (event.x - cx).toDouble())
                    ).toFloat()
                    // Touches below the baseline snap to the nearer end of the scale.
                    armAngle = when {
                        angle >= 0f -> angle.coerceIn(0f, 180f)
                        angle < -90f -> 180f
                        else -> 0f
                    }
                    onAngle(armAngle)
                    invalidate()
                    return true
                }
            }
            return super.onTouchEvent(event)
        }
    }
}
