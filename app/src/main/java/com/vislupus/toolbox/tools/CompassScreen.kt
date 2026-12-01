package com.vislupus.toolbox.tools

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.hardware.GeomagneticField
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.location.Location
import android.location.LocationManager
import android.os.SystemClock
import android.view.View
import android.widget.LinearLayout
import android.widget.Switch
import android.widget.TextView
import com.vislupus.toolbox.MainActivity
import com.vislupus.toolbox.R
import com.vislupus.toolbox.config.AppConfig
import com.vislupus.toolbox.domain.Angles
import com.vislupus.toolbox.ui.Screen
import com.vislupus.toolbox.ui.Ui
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Compass. Uses the fused rotation-vector sensor when present, otherwise accelerometer plus
 * magnetometer. True north needs a position for the magnetic declination; only the last known
 * location is read, so this tool never switches the GPS on by itself.
 */
class CompassScreen(host: MainActivity) : Screen(host), SensorEventListener {
    private val sensors = host.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val rotationSensor: Sensor? = sensors.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
    private val magnetSensor: Sensor? = sensors.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD)
    private val accelSensor: Sensor? = sensors.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    private val available = magnetSensor != null && (rotationSensor != null || accelSensor != null)

    private lateinit var dial: RoseView
    private lateinit var readout: TextView
    private lateinit var detail: TextView
    private lateinit var status: TextView
    private lateinit var trueSwitch: Switch
    private val winds: Array<String> = host.resources.getStringArray(R.array.wind_names)

    private val rotation = FloatArray(9)
    private val orientation = FloatArray(3)
    private val gravity = FloatArray(3)
    private val magnet = FloatArray(3)
    private var hasGravity = false
    private var hasMagnet = false
    private var heading = Float.NaN
    private var fieldStrength = Float.NaN
    private var lowAccuracy = false
    private var trueNorth = host.prefs.compassTrueNorth
    private var declination = Float.NaN
    private var lastText = 0L

    override fun createView(): View {
        if (!available) return Ui.message(host, R.string.sensor_missing)
        val col = Ui.column(host)
        val p = Ui.px(host, R.dimen.space_m)
        col.setPadding(p, p, p, p)

        readout = Ui.text(host, R.dimen.text_value_m, R.color.on_surface, bold = true, centered = true)
        readout.setText(R.string.no_value)
        detail = Ui.text(host, R.dimen.text_body, R.color.on_surface_variant, centered = true)
        status = Ui.text(host, R.dimen.text_caption, R.color.on_surface_variant, centered = true)
        dial = RoseView(host, winds)
        dial.contentDescription = str(R.string.tool_compass)
        trueSwitch = Ui.toggle(host, R.string.compass_true_north, trueNorth) { enabled ->
            trueNorth = enabled
            host.prefs.compassTrueNorth = enabled
            if (enabled && !hasLocationPermission()) {
                host.requestToolPermissions(LOCATION_PERMISSIONS)
            }
            updateDeclination()
        }

        col.addView(readout, LinearLayout.LayoutParams(Ui.MATCH, Ui.WRAP))
        col.addView(detail, LinearLayout.LayoutParams(Ui.MATCH, Ui.WRAP))
        col.addView(dial, Ui.lp(Ui.MATCH, 0, 1f, top = p))
        col.addView(status, Ui.lp(Ui.MATCH, Ui.WRAP, top = Ui.px(host, R.dimen.space_s)))
        col.addView(trueSwitch, LinearLayout.LayoutParams(Ui.MATCH, Ui.WRAP))
        return col
    }

    override fun onStart() {
        if (!available) return
        hasGravity = false
        hasMagnet = false
        updateDeclination()
        if (rotationSensor != null) {
            sensors.registerListener(this, rotationSensor, SensorManager.SENSOR_DELAY_GAME)
        } else if (accelSensor != null) {
            sensors.registerListener(this, accelSensor, SensorManager.SENSOR_DELAY_GAME)
        }
        if (magnetSensor != null) {
            sensors.registerListener(this, magnetSensor, SensorManager.SENSOR_DELAY_UI)
        }
    }

    override fun onStop() {
        sensors.unregisterListener(this)
    }

    override fun onPermissionsResult() {
        if (available) updateDeclination()
    }

    private fun hasLocationPermission(): Boolean =
        LOCATION_PERMISSIONS.any { host.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }

    private fun updateDeclination() {
        declination = Float.NaN
        if (!trueNorth || !hasLocationPermission()) return
        val location = lastKnownLocation() ?: return
        declination = GeomagneticField(
            location.latitude.toFloat(), location.longitude.toFloat(),
            location.altitude.toFloat(), System.currentTimeMillis()
        ).declination
    }

    private fun lastKnownLocation(): Location? {
        val manager = host.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        var best: Location? = null
        try {
            for (provider in manager.getProviders(true)) {
                val candidate = manager.getLastKnownLocation(provider) ?: continue
                val current = best
                if (current == null || candidate.time > current.time) best = candidate
            }
        } catch (e: SecurityException) {
            return null
        }
        return best
    }

    override fun onSensorChanged(event: SensorEvent) {
        when (event.sensor.type) {
            Sensor.TYPE_ROTATION_VECTOR -> {
                SensorManager.getRotationMatrixFromVector(rotation, event.values)
                applyRotation()
            }
            Sensor.TYPE_ACCELEROMETER -> {
                lowPass(event.values, gravity, hasGravity)
                hasGravity = true
                fuse()
            }
            Sensor.TYPE_MAGNETIC_FIELD -> {
                val x = event.values[0]
                val y = event.values[1]
                val z = event.values[2]
                fieldStrength = sqrt(x * x + y * y + z * z)
                if (rotationSensor == null) {
                    lowPass(event.values, magnet, hasMagnet)
                    hasMagnet = true
                    fuse()
                }
            }
        }
    }

    private fun lowPass(input: FloatArray, output: FloatArray, primed: Boolean) {
        val a = if (primed) AppConfig.COMPASS_FILTER_ALPHA else 1f
        for (i in 0..2) output[i] += a * (input[i] - output[i])
    }

    private fun fuse() {
        if (!hasGravity || !hasMagnet) return
        if (SensorManager.getRotationMatrix(rotation, null, gravity, magnet)) applyRotation()
    }

    private fun applyRotation() {
        SensorManager.getOrientation(rotation, orientation)
        val magnetic = Angles.normalize(Math.toDegrees(orientation[0].toDouble()).toFloat())
        val corrected = if (declination.isNaN()) magnetic else Angles.normalize(magnetic + declination)
        heading = if (heading.isNaN()) corrected else Angles.smooth(heading, corrected, AppConfig.COMPASS_FILTER_ALPHA)
        dial.heading = heading

        val now = SystemClock.elapsedRealtime()
        if (now - lastText < AppConfig.UI_TEXT_INTERVAL_MS) return
        lastText = now
        val shown = Angles.normalize(Math.round(heading).toFloat())
        readout.text = host.getString(R.string.compass_value, Ui.num(host, shown, 0), winds[Angles.windIndex(shown)])
        detail.text = when {
            !trueNorth -> str(R.string.compass_magnetic)
            declination.isNaN() -> str(R.string.compass_no_location)
            else -> host.getString(R.string.compass_true, Ui.num(host, declination, 1))
        }
        status.text = when {
            lowAccuracy -> str(R.string.compass_calibrate)
            fieldStrength.isNaN() -> ""
            else -> host.getString(R.string.compass_field, Ui.num(host, fieldStrength, 0))
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {
        if (sensor?.type == Sensor.TYPE_MAGNETIC_FIELD) {
            lowAccuracy = accuracy == SensorManager.SENSOR_STATUS_UNRELIABLE ||
                accuracy == SensorManager.SENSOR_STATUS_ACCURACY_LOW
        }
    }

    /**
     * Compass card: a dial with degree marks, numbers and cardinal letters that turns under a
     * fixed index mark at the top, with a two-tone needle whose red half points to north.
     */
    private class RoseView(context: Context, private val winds: Array<String>) : View(context) {
        var heading = 0f
            set(value) {
                field = value
                invalidate()
            }

        private val northColor = context.getColor(R.color.warn)
        private val face = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = context.getColor(R.color.surface)
        }
        private val rim = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = Ui.pxF(context, R.dimen.stroke)
            color = context.getColor(R.color.outline)
        }
        private val minor = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = Ui.pxF(context, R.dimen.stroke_thin)
            color = context.getColor(R.color.on_surface_variant)
        }
        private val major = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeWidth = Ui.pxF(context, R.dimen.stroke)
            color = context.getColor(R.color.on_surface)
        }
        private val numbers = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = Ui.pxF(context, R.dimen.text_caption)
            textAlign = Paint.Align.CENTER
            color = context.getColor(R.color.on_surface_variant)
        }
        private val letters = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = Ui.pxF(context, R.dimen.text_title)
            textAlign = Paint.Align.CENTER
            isFakeBoldText = true
            color = context.getColor(R.color.on_surface)
        }
        private val smallLetters = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = Ui.pxF(context, R.dimen.text_caption)
            textAlign = Paint.Align.CENTER
            color = context.getColor(R.color.on_surface_variant)
        }
        private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        private val accent = Ui.accent(context)
        private val southLight = context.getColor(R.color.on_surface_variant)
        private val southDark = context.getColor(R.color.outline)
        private val northDark = shade(northColor)
        private val unit = Ui.pxF(context, R.dimen.space_s)

        private val degreeLabels = Array(12) { (it * 30).toString() }
        private val index = Path()
        private val needleNorthLeft = Path()
        private val needleNorthRight = Path()
        private val needleSouthLeft = Path()
        private val needleSouthRight = Path()
        private var minorTicks = FloatArray(0)
        private var majorTicks = FloatArray(0)
        private var cx = 0f
        private var cy = 0f
        private var radius = 0f

        /** A darker variant of [color] for the shaded half of the needle. */
        private fun shade(color: Int): Int = Color.rgb(
            (Color.red(color) * SHADE).toInt(), (Color.green(color) * SHADE).toInt(), (Color.blue(color) * SHADE).toInt()
        )

        override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
            super.onSizeChanged(w, h, oldw, oldh)
            cx = w / 2f
            cy = h / 2f
            radius = min(w, h) / 2f - unit * 3f
            if (radius <= unit * 6f) {
                radius = 0f
                return
            }
            // Ticks every 5 degrees, drawn for heading 0 and rotated with the canvas:
            // long and bold every 30, medium every 10, short otherwise.
            val small = FloatArray(60 * 4)
            val big = FloatArray(12 * 4)
            var s = 0
            var b = 0
            for (i in 0 until 72) {
                val rad = Math.toRadians(i * 5.0)
                val sin = kotlin.math.sin(rad).toFloat()
                val cos = kotlin.math.cos(rad).toFloat()
                val isMajor = i % 6 == 0
                val len = if (isMajor) unit * 1.8f else if (i % 2 == 0) unit * 1.2f else unit * 0.7f
                val target = if (isMajor) big else small
                val at = if (isMajor) b else s
                target[at] = cx + sin * radius
                target[at + 1] = cy - cos * radius
                target[at + 2] = cx + sin * (radius - len)
                target[at + 3] = cy - cos * (radius - len)
                if (isMajor) b += 4 else s += 4
            }
            minorTicks = small
            majorTicks = big

            index.rewind()
            index.moveTo(cx, cy - radius + unit * 0.2f)
            index.lineTo(cx - unit, cy - radius - unit * 2f)
            index.lineTo(cx + unit, cy - radius - unit * 2f)
            index.close()

            // Needle: a slim diamond, each half split lengthwise into a light and a dark side.
            val length = radius * NEEDLE_LENGTH
            val half = unit * 1.3f
            triangle(needleNorthLeft, cx, cy - length, cx - half, cy, cx, cy)
            triangle(needleNorthRight, cx, cy - length, cx + half, cy, cx, cy)
            triangle(needleSouthLeft, cx, cy + length, cx - half, cy, cx, cy)
            triangle(needleSouthRight, cx, cy + length, cx + half, cy, cx, cy)
        }

        private fun triangle(path: Path, x1: Float, y1: Float, x2: Float, y2: Float, x3: Float, y3: Float) {
            path.rewind()
            path.moveTo(x1, y1)
            path.lineTo(x2, y2)
            path.lineTo(x3, y3)
            path.close()
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            if (radius <= 0f) return
            // Housing: outer bezel and the dial face.
            canvas.drawCircle(cx, cy, radius + unit * 1.1f, rim)
            canvas.drawCircle(cx, cy, radius, face)

            canvas.save()
            canvas.rotate(-heading, cx, cy)
            canvas.drawCircle(cx, cy, radius, rim)
            canvas.drawCircle(cx, cy, radius * INNER_RING, minor)
            canvas.drawLines(minorTicks, minor)
            canvas.drawLines(majorTicks, major)

            // Degree numbers every 30 degrees, just inside the ticks.
            val numberRadius = radius - unit * 3.2f
            for (i in 0 until 12) {
                canvas.save()
                canvas.rotate(i * 30f, cx, cy)
                canvas.drawText(degreeLabels[i], cx, cy - numberRadius + numbers.textSize / 3f, numbers)
                canvas.restore()
            }
            // Eight winds: the four cardinal letters large (north in red), the others small.
            val letterRadius = radius * LETTER_RING
            for (i in 0 until 8) {
                canvas.save()
                canvas.rotate(i * 45f, cx, cy)
                if (i % 2 == 0) {
                    letters.color = if (i == 0) northColor else major.color
                    canvas.drawText(winds[i], cx, cy - letterRadius + letters.textSize / 3f, letters)
                } else {
                    canvas.drawText(winds[i], cx, cy - letterRadius + smallLetters.textSize / 3f, smallLetters)
                }
                canvas.restore()
            }
            // Needle, red half to north.
            fill.color = northColor
            canvas.drawPath(needleNorthLeft, fill)
            fill.color = northDark
            canvas.drawPath(needleNorthRight, fill)
            fill.color = southLight
            canvas.drawPath(needleSouthLeft, fill)
            fill.color = southDark
            canvas.drawPath(needleSouthRight, fill)
            canvas.restore()

            // Fixed parts: pivot cap and the index mark that the heading is read against.
            canvas.drawCircle(cx, cy, unit * 0.9f, face)
            canvas.drawCircle(cx, cy, unit * 0.9f, rim)
            fill.color = accent
            canvas.drawCircle(cx, cy, unit * 0.35f, fill)
            canvas.drawPath(index, fill)
        }

        private companion object {
            const val SHADE = 0.72f
            const val NEEDLE_LENGTH = 0.44f
            const val INNER_RING = 0.5f
            const val LETTER_RING = 0.66f
        }
    }

    private companion object {
        val LOCATION_PERMISSIONS = arrayOf(
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION
        )
    }
}
