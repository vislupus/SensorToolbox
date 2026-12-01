package com.vislupus.toolbox.tools

import android.location.Location
import android.os.SystemClock
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import com.vislupus.toolbox.MainActivity
import com.vislupus.toolbox.R
import com.vislupus.toolbox.config.AppConfig
import com.vislupus.toolbox.domain.SpeedUnits
import com.vislupus.toolbox.domain.UnitConverter
import com.vislupus.toolbox.platform.LocationScreen
import com.vislupus.toolbox.ui.GraphView
import com.vislupus.toolbox.ui.Ui

/**
 * GPS speedometer with trip maximum, average and distance, plus a manual "distance over
 * time" stopwatch for timing an object between two points a known distance apart.
 * The trip lives only while this screen is open.
 */
class SpeedScreen(host: MainActivity) : LocationScreen(host) {
    private lateinit var value: TextView
    private lateinit var unitButton: Button
    private lateinit var note: TextView
    private lateinit var stats: List<TextView>
    private lateinit var graph: GraphView
    private lateinit var distanceInput: EditText
    private lateinit var timerButton: Button
    private lateinit var timerResult: TextView

    private var unit = host.prefs.speedUnit
    private var currentMs = Float.NaN
    private var maxMs = 0f
    private var tripMeters = 0f
    private var tripStart = 0L
    private var previous: Location? = null
    private var timerStart = 0L

    override fun buildContent(): View {
        val (scroll, col) = Ui.screenColumn(host)
        val gap = Ui.px(host, R.dimen.space_m)

        val head = Ui.card(host)
        val line = Ui.row(host)
        line.gravity = Gravity.CENTER
        value = Ui.text(host, R.dimen.text_value, R.color.on_surface, bold = true)
        value.includeFontPadding = false
        value.setText(R.string.no_value)
        unitButton = Ui.button(host, R.string.no_value) { nextUnit() }
        unitButton.contentDescription = str(R.string.setting_speed_unit)
        line.addView(value, LinearLayout.LayoutParams(Ui.WRAP, Ui.WRAP))
        line.addView(unitButton, Ui.lp(Ui.WRAP, Ui.WRAP, start = gap))
        note = Ui.text(host, R.dimen.text_body, R.color.on_surface_variant, centered = true)
        note.setText(R.string.gps_waiting)
        head.addView(line, LinearLayout.LayoutParams(Ui.MATCH, Ui.WRAP))
        head.addView(note, Ui.lp(Ui.MATCH, Ui.WRAP, top = Ui.px(host, R.dimen.space_xs)))
        col.addView(head, LinearLayout.LayoutParams(Ui.MATCH, Ui.WRAP))

        val (card, values) = Ui.statsCard(host, R.string.stat_max, R.string.stat_avg, R.string.speed_distance)
        stats = values
        col.addView(card, Ui.lp(Ui.MATCH, Ui.WRAP, top = gap))

        graph = GraphView(host)
        graph.fixedMin = 0f
        graph.minSpan = 10f
        col.addView(graph, Ui.lp(Ui.MATCH, Ui.px(host, R.dimen.graph_height), top = gap))
        col.addView(Ui.button(host, R.string.reset) { resetTrip() }, Ui.lp(Ui.MATCH, Ui.WRAP, top = gap))

        col.addView(buildTimer(), Ui.lp(Ui.MATCH, Ui.WRAP, top = gap))
        showUnit()
        return scroll
    }

    private fun buildTimer(): View {
        val card = Ui.card(host)
        val title = Ui.text(host, R.dimen.text_body, R.color.on_surface, bold = true)
        title.setText(R.string.speed_timer_title)
        val hint = Ui.text(host, R.dimen.text_caption, R.color.on_surface_variant)
        hint.setText(R.string.speed_timer_hint)

        val row = Ui.row(host)
        distanceInput = EditText(host)
        distanceInput.inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
        distanceInput.setHint(R.string.speed_timer_distance)
        distanceInput.setSingleLine()
        distanceInput.minimumHeight = Ui.px(host, R.dimen.touch_min)
        timerButton = Ui.button(host, R.string.start, primary = true) { toggleTimer() }
        row.addView(distanceInput, Ui.lp(0, Ui.WRAP, 1f))
        row.addView(timerButton, Ui.lp(Ui.WRAP, Ui.WRAP, start = Ui.px(host, R.dimen.space_s)))

        timerResult = Ui.text(host, R.dimen.text_title, R.color.on_surface, bold = true, centered = true)
        timerResult.setText(R.string.no_value)

        card.addView(title, LinearLayout.LayoutParams(Ui.MATCH, Ui.WRAP))
        card.addView(hint, LinearLayout.LayoutParams(Ui.MATCH, Ui.WRAP))
        card.addView(row, Ui.lp(Ui.MATCH, Ui.WRAP, top = Ui.px(host, R.dimen.space_s)))
        card.addView(timerResult, Ui.lp(Ui.MATCH, Ui.WRAP, top = Ui.px(host, R.dimen.space_s)))
        return card
    }

    private fun toggleTimer() {
        if (timerStart == 0L) {
            val meters = UnitConverter.parse(distanceInput.text.toString())
            if (meters == null || meters <= 0.0) {
                timerResult.setText(R.string.speed_timer_need_distance)
                return
            }
            timerStart = SystemClock.elapsedRealtimeNanos()
            timerButton.setText(R.string.stop)
            timerResult.setText(R.string.speed_timer_running)
        } else {
            val seconds = (SystemClock.elapsedRealtimeNanos() - timerStart) / 1e9
            timerStart = 0L
            timerButton.setText(R.string.start)
            val meters = UnitConverter.parse(distanceInput.text.toString())
            if (meters == null || meters <= 0.0 || seconds <= 0.0) {
                timerResult.setText(R.string.speed_timer_need_distance)
                return
            }
            val ms = (meters / seconds).toFloat()
            timerResult.text = host.getString(
                R.string.speed_timer_value,
                Ui.num(host, seconds.toFloat(), 2),
                Ui.num(host, SpeedUnits.fromMetersPerSecond(ms, unit), 1),
                SpeedUnits.symbol(unit)
            )
        }
    }

    private fun nextUnit() {
        val units = AppConfig.SPEED_UNITS
        unit = units[(units.indexOf(unit) + 1) % units.size]
        host.prefs.speedUnit = unit
        showUnit()
    }

    private fun showUnit() {
        unitButton.text = SpeedUnits.symbol(unit)
        graph.clear()
        render()
    }

    private fun resetTrip() {
        maxMs = 0f
        tripMeters = 0f
        tripStart = 0L
        previous = null
        graph.clear()
        render()
    }

    override fun onUpdatesStopped() {
        // A gap in fixes must not be bridged with a straight line when the screen returns.
        previous = null
    }

    override fun onFix(location: Location) {
        val now = SystemClock.elapsedRealtime()
        if (tripStart == 0L) tripStart = now
        currentMs = if (location.hasSpeed()) location.speed else Float.NaN
        if (!currentMs.isNaN() && currentMs > maxMs) maxMs = currentMs

        val accurate = location.hasAccuracy() && location.accuracy <= AppConfig.SPEED_MAX_ACCURACY_M
        val moving = !currentMs.isNaN() && currentMs >= AppConfig.SPEED_MIN_MOVING_MS
        val before = previous
        if (accurate) {
            if (before != null && moving) tripMeters += before.distanceTo(location)
            previous = location
        }
        note.text = if (location.hasAccuracy()) {
            host.getString(R.string.gps_accuracy_value, Ui.num(host, location.accuracy, 0))
        } else str(R.string.gps_fixed)
        if (!currentMs.isNaN()) graph.push(SpeedUnits.fromMetersPerSecond(currentMs, unit))
        render()
    }

    private fun render() {
        value.text = if (currentMs.isNaN()) str(R.string.no_value)
        else Ui.num(host, SpeedUnits.fromMetersPerSecond(currentMs, unit), 0)
        val elapsedSeconds = if (tripStart == 0L) 0f else (SystemClock.elapsedRealtime() - tripStart) / 1000f
        val averageMs = if (elapsedSeconds > 0f) tripMeters / elapsedSeconds else Float.NaN
        stats[0].text = Ui.num(host, SpeedUnits.fromMetersPerSecond(maxMs, unit), 0)
        stats[1].text = if (averageMs.isNaN()) str(R.string.no_value)
        else Ui.num(host, SpeedUnits.fromMetersPerSecond(averageMs, unit), 0)
        stats[2].text = Ui.num(host, SpeedUnits.distance(tripMeters, unit), 2) + " " + SpeedUnits.distanceSymbol(unit)
    }
}
