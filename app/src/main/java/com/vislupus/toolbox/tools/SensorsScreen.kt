package com.vislupus.toolbox.tools

import android.content.Context
import android.graphics.Typeface
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.SystemClock
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import com.vislupus.toolbox.MainActivity
import com.vislupus.toolbox.R
import com.vislupus.toolbox.config.AppConfig
import com.vislupus.toolbox.ui.Screen
import com.vislupus.toolbox.ui.Ui

/**
 * Every standard sensor this phone has, with its live raw readings. Useful both as a
 * diagnostic and to see what the hardware could support (for example a barometer).
 * One sensor per type is shown; vendor-private types are left out.
 */
class SensorsScreen(host: MainActivity) : Screen(host), SensorEventListener {
    private val manager = host.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val sensors: List<Sensor> = manager.getSensorList(Sensor.TYPE_ALL)
        .map { it.type }.distinct()
        .filter { it < Sensor.TYPE_DEVICE_PRIVATE_BASE }
        .mapNotNull { manager.getDefaultSensor(it) }
        .filter { it.reportingMode != Sensor.REPORTING_MODE_ONE_SHOT }
        .sortedBy { it.type }
    private val rows = HashMap<Sensor, Row>()

    private class Row(val value: TextView, val unit: String, val count: Int) {
        var last = 0L
    }

    override fun createView(): View {
        if (sensors.isEmpty()) return Ui.message(host, R.string.sensor_missing)
        val (scroll, col) = Ui.screenColumn(host)
        val summary = Ui.text(host, R.dimen.text_caption, R.color.on_surface_variant, centered = true)
        summary.text = host.getString(R.string.sensors_summary, sensors.size, manager.getSensorList(Sensor.TYPE_ALL).size)
        col.addView(summary, LinearLayout.LayoutParams(Ui.MATCH, Ui.WRAP))

        val card = Ui.card(host)
        val p = Ui.px(host, R.dimen.space_m)
        card.setPadding(p, Ui.px(host, R.dimen.space_xs), p, Ui.px(host, R.dimen.space_xs))
        for (sensor in sensors) {
            val row = Ui.row(host)
            row.minimumHeight = Ui.px(host, R.dimen.touch_min)
            val names = Ui.column(host)
            val name = Ui.text(host, R.dimen.text_body, R.color.on_surface)
            name.text = typeName(sensor)
            val detail = Ui.text(host, R.dimen.text_caption, R.color.on_surface_variant)
            detail.text = sensor.name
            detail.maxLines = 1
            names.addView(name, LinearLayout.LayoutParams(Ui.MATCH, Ui.WRAP))
            names.addView(detail, LinearLayout.LayoutParams(Ui.MATCH, Ui.WRAP))
            val value = Ui.text(host, R.dimen.text_caption, R.color.on_surface, bold = true)
            value.typeface = Typeface.MONOSPACE
            value.gravity = Gravity.END
            value.setText(R.string.no_value)
            row.addView(names, LinearLayout.LayoutParams(0, Ui.WRAP, NAME_WEIGHT))
            row.addView(value, LinearLayout.LayoutParams(0, Ui.WRAP, VALUE_WEIGHT))
            card.addView(row, LinearLayout.LayoutParams(Ui.MATCH, Ui.WRAP))
            rows[sensor] = Row(value, unitOf(sensor.type), valueCount(sensor.type))
        }
        col.addView(card, Ui.lp(Ui.MATCH, Ui.WRAP, top = Ui.px(host, R.dimen.space_s)))
        val note = Ui.text(host, R.dimen.text_caption, R.color.on_surface_variant, centered = true)
        note.setText(R.string.sensors_note)
        col.addView(note, Ui.lp(Ui.MATCH, Ui.WRAP, top = Ui.px(host, R.dimen.space_m)))
        return scroll
    }

    override fun onStart() {
        // The slowest standard rate is plenty for reading numbers and keeps the load low.
        for (sensor in sensors) manager.registerListener(this, sensor, SensorManager.SENSOR_DELAY_NORMAL)
    }

    override fun onStop() {
        manager.unregisterListener(this)
    }

    override fun onSensorChanged(event: SensorEvent) {
        val row = rows[event.sensor] ?: return
        val now = SystemClock.elapsedRealtime()
        if (row.last != 0L && now - row.last < AppConfig.SENSOR_ROW_INTERVAL_MS) return
        row.last = now
        val text = StringBuilder()
        val n = minOf(row.count, event.values.size)
        for (i in 0 until n) {
            if (i > 0) text.append("  ")
            text.append(Ui.num(host, event.values[i], if (n == 1) 1 else 2))
        }
        if (row.unit.isNotEmpty()) text.append(' ').append(row.unit)
        row.value.text = text
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {
    }

    /** "android.sensor.magnetic_field" becomes "magnetic field". */
    private fun typeName(sensor: Sensor): String {
        val type = sensor.stringType ?: return sensor.name
        return type.substringAfterLast('.').replace('_', ' ')
    }

    private fun valueCount(type: Int): Int = when (type) {
        Sensor.TYPE_LIGHT, Sensor.TYPE_PRESSURE, Sensor.TYPE_PROXIMITY, Sensor.TYPE_AMBIENT_TEMPERATURE,
        Sensor.TYPE_RELATIVE_HUMIDITY, Sensor.TYPE_STEP_COUNTER, Sensor.TYPE_STEP_DETECTOR,
        Sensor.TYPE_HEART_RATE -> 1
        else -> 3
    }

    private fun unitOf(type: Int): String = when (type) {
        Sensor.TYPE_ACCELEROMETER, Sensor.TYPE_GRAVITY, Sensor.TYPE_LINEAR_ACCELERATION,
        Sensor.TYPE_ACCELEROMETER_UNCALIBRATED -> "m/s²"
        Sensor.TYPE_GYROSCOPE, Sensor.TYPE_GYROSCOPE_UNCALIBRATED -> "rad/s"
        Sensor.TYPE_MAGNETIC_FIELD, Sensor.TYPE_MAGNETIC_FIELD_UNCALIBRATED -> "µT"
        Sensor.TYPE_LIGHT -> "lx"
        Sensor.TYPE_PRESSURE -> "hPa"
        Sensor.TYPE_PROXIMITY -> "cm"
        Sensor.TYPE_AMBIENT_TEMPERATURE -> "°C"
        Sensor.TYPE_RELATIVE_HUMIDITY -> "%"
        Sensor.TYPE_HEART_RATE -> "bpm"
        else -> ""
    }

    private companion object {
        const val NAME_WEIGHT = 0.5f
        const val VALUE_WEIGHT = 0.5f
    }
}
