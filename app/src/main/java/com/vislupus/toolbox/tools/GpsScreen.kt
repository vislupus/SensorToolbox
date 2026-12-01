package com.vislupus.toolbox.tools

import android.content.Context
import android.content.Intent
import android.hardware.GeomagneticField
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.location.GnssStatus
import android.location.Location
import android.location.LocationManager
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.View
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import com.vislupus.toolbox.MainActivity
import com.vislupus.toolbox.R
import com.vislupus.toolbox.config.AppConfig
import com.vislupus.toolbox.domain.Angles
import com.vislupus.toolbox.domain.Geo
import com.vislupus.toolbox.domain.SpeedUnits
import com.vislupus.toolbox.platform.LocationScreen
import com.vislupus.toolbox.ui.InfoTable
import com.vislupus.toolbox.ui.Ui
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * GPS in one tool, from top to bottom: status, the sky plot with signal bars, satellites per
 * constellation, the position in four coordinate formats, then altitude, accuracy, speed,
 * course, compass heading and tilt.
 *
 * While the receiver is still searching, the tool says so, counts the seconds, shows how many
 * satellites already have a usable signal out of the four a fix needs, and displays the last
 * known position (clearly marked as old) so the screen is never empty.
 */
class GpsScreen(host: MainActivity) : LocationScreen(host), SensorEventListener {
    private val sensors = host.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val rotationSensor: Sensor? = sensors.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
    private val winds: Array<String> = host.resources.getStringArray(R.array.wind_names)
    private val handler = Handler(Looper.getMainLooper())
    private val tick = Runnable { onSearchTick() }
    private val rotation = FloatArray(9)
    private val orientation = FloatArray(3)
    private var heading = Float.NaN
    private var declination = Float.NaN
    private var lastText = 0L

    private lateinit var status: TextView
    private lateinit var statusDot: View
    private lateinit var statusTitle: TextView
    private lateinit var statusTime: TextView
    private val dot = GradientDrawable()
    private lateinit var progress: ProgressBar
    private lateinit var strip: ConstellationStrip
    private lateinit var dd: TextView
    private lateinit var dmm: TextView
    private lateinit var dms: TextView
    private lateinit var utm: TextView
    private lateinit var altitude: TextView
    private lateinit var accuracy: TextView
    private lateinit var speed: TextView
    private lateinit var course: TextView
    private lateinit var headingLabel: TextView
    private lateinit var headingValue: TextView
    private lateinit var tilt: TextView
    private lateinit var sky: SkyView
    private lateinit var bars: BarsView

    private val counts = GnssCounts()
    private val satellites = SatData()
    private var last: Location? = null
    private var fixed = false
    private var searchStarted = 0L
    private var firstFixMs = -1
    private var gnssRegistered = false
    private val clock = SimpleDateFormat("HH:mm:ss", Locale.ROOT)
    private val dated = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.ROOT)

    private val gnssCallback = object : GnssStatus.Callback() {
        override fun onSatelliteStatusChanged(status: GnssStatus) {
            counts.update(status)
            satellites.copyFrom(status)
            strip.show(counts)
            sky.invalidate()
            bars.invalidate()
            if (!fixed) showSearch()
        }

        override fun onFirstFix(ttffMillis: Int) {
            firstFixMs = ttffMillis
        }
    }

    override fun buildContent(): View {
        val (scroll, col) = Ui.screenColumn(host)
        val gap = Ui.px(host, R.dimen.space_s)

        // Status card: a coloured dot, what is happening, a timer or the fix time, details,
        // and while searching a bar that fills as usable satellites are found.
        val statusCard = Ui.card(host)
        val headline = Ui.row(host)
        statusDot = View(host)
        dot.shape = GradientDrawable.OVAL
        dot.setColor(host.getColor(R.color.status_busy))
        statusDot.background = dot
        val dotSize = Ui.px(host, R.dimen.status_dot)
        statusTitle = Ui.text(host, R.dimen.text_title, R.color.on_surface, bold = true)
        statusTitle.setText(R.string.gps_search_title)
        statusTime = Ui.text(host, R.dimen.text_title, R.color.on_surface_variant, bold = true)
        headline.addView(statusDot, LinearLayout.LayoutParams(dotSize, dotSize))
        headline.addView(statusTitle, Ui.lp(0, Ui.WRAP, 1f, start = gap))
        headline.addView(statusTime, LinearLayout.LayoutParams(Ui.WRAP, Ui.WRAP))
        status = Ui.text(host, R.dimen.text_body, R.color.on_surface_variant)
        // Fills up as satellites with a usable signal are found: four are needed for a fix.
        progress = ProgressBar(host, null, android.R.attr.progressBarStyleHorizontal)
        progress.max = AppConfig.GNSS_NEEDED
        progress.progress = 0
        progress.contentDescription = str(R.string.gps_progress)
        statusCard.addView(headline, LinearLayout.LayoutParams(Ui.MATCH, Ui.WRAP))
        statusCard.addView(status, Ui.lp(Ui.MATCH, Ui.WRAP, top = Ui.px(host, R.dimen.space_xs)))
        statusCard.addView(progress, Ui.lp(Ui.MATCH, Ui.WRAP, top = Ui.px(host, R.dimen.space_xs)))
        col.addView(statusCard, LinearLayout.LayoutParams(Ui.MATCH, Ui.WRAP))

        // Where the satellites are and how strong each one is. A beam sweeps the sky while searching.
        sky = SkyView(host, satellites, winds)
        sky.contentDescription = str(R.string.sat_sky)
        sky.searching = true
        col.addView(sky, Ui.lp(Ui.MATCH, Ui.WRAP, top = gap))
        bars = BarsView(host, satellites)
        bars.contentDescription = str(R.string.sat_signal)
        col.addView(bars, Ui.lp(Ui.MATCH, Ui.px(host, R.dimen.bars_height), top = gap))
        val legend = Ui.text(host, R.dimen.text_caption, R.color.on_surface_variant, centered = true)
        legend.setText(R.string.sat_legend)
        col.addView(legend, Ui.lp(Ui.MATCH, Ui.WRAP, top = Ui.px(host, R.dimen.space_xs)))

        strip = ConstellationStrip(host)
        strip.show(counts)
        col.addView(strip, Ui.lp(Ui.MATCH, Ui.px(host, R.dimen.strip_height), top = gap))

        val position = InfoTable(host)
        dd = position.row(R.string.gps_dd, compact = true)
        dmm = position.row(R.string.gps_dmm, compact = true)
        dms = position.row(R.string.gps_dms, compact = true)
        utm = position.row(R.string.gps_utm, compact = true)
        col.addView(position.view, Ui.lp(Ui.MATCH, Ui.WRAP, top = gap))

        val grid = Ui.card(host)
        val fix = pair(grid, R.string.gps_altitude, R.string.gps_accuracy, first = true)
        altitude = fix.first
        accuracy = fix.second
        val motion = pair(grid, R.string.gps_speed, R.string.gps_bearing, first = false)
        speed = motion.first
        course = motion.second
        val (headingBox, headingCaption, headingText) = Ui.statWithLabel(host, R.string.gps_heading_magnetic)
        headingLabel = headingCaption
        headingValue = headingText
        val (tiltBox, tiltText) = Ui.stat(host, R.string.gps_tilt)
        tilt = tiltText
        val row = Ui.row(host)
        row.addView(headingBox, LinearLayout.LayoutParams(0, Ui.WRAP, 1f))
        row.addView(tiltBox, LinearLayout.LayoutParams(0, Ui.WRAP, 1f))
        grid.addView(row, Ui.lp(Ui.MATCH, Ui.WRAP, top = Ui.px(host, R.dimen.space_m)))
        col.addView(grid, Ui.lp(Ui.MATCH, Ui.WRAP, top = gap))

        val actions = Ui.row(host)
        actions.addView(Ui.button(host, R.string.copy, primary = true) { copy() }, Ui.lp(0, Ui.WRAP, 1f))
        actions.addView(Ui.button(host, R.string.share) { share() }, Ui.lp(0, Ui.WRAP, 1f, start = gap))
        actions.addView(Ui.button(host, R.string.gps_map) { openMap() }, Ui.lp(0, Ui.WRAP, 1f, start = gap))
        col.addView(actions, Ui.lp(Ui.MATCH, Ui.WRAP, top = gap))
        return scroll
    }

    /** Adds a row of two captioned values to [grid] and returns the two value views. */
    private fun pair(grid: LinearLayout, leftRes: Int, rightRes: Int, first: Boolean): Pair<TextView, TextView> {
        val (leftBox, leftValue) = Ui.stat(host, leftRes)
        val (rightBox, rightValue) = Ui.stat(host, rightRes)
        val row = Ui.row(host)
        row.addView(leftBox, LinearLayout.LayoutParams(0, Ui.WRAP, 1f))
        row.addView(rightBox, LinearLayout.LayoutParams(0, Ui.WRAP, 1f))
        grid.addView(row, Ui.lp(Ui.MATCH, Ui.WRAP, top = if (first) 0 else Ui.px(host, R.dimen.space_m)))
        return Pair(leftValue, rightValue)
    }

    override fun onUpdatesStarted() {
        fixed = false
        searchStarted = SystemClock.elapsedRealtime()
        progress.visibility = View.VISIBLE
        sky.searching = true
        dot.setColor(host.getColor(R.color.status_busy))
        statusTitle.setText(R.string.gps_search_title)
        try {
            gnssRegistered = locationManager.registerGnssStatusCallback(gnssCallback, Handler(Looper.getMainLooper()))
            // Something to look at straight away: the last position the phone remembers.
            val remembered = locationManager.getLastKnownLocation(LocationManager.GPS_PROVIDER)
            if (remembered != null && last == null) showPosition(remembered)
        } catch (e: SecurityException) {
            gnssRegistered = false
        }
        rotationSensor?.let { sensors.registerListener(this, it, SensorManager.SENSOR_DELAY_UI) }
        showSearch()
        handler.removeCallbacks(tick)
        handler.postDelayed(tick, SEARCH_TICK_MS)
    }

    override fun onUpdatesStopped() {
        handler.removeCallbacks(tick)
        if (gnssRegistered) locationManager.unregisterGnssStatusCallback(gnssCallback)
        gnssRegistered = false
        sensors.unregisterListener(this)
    }

    /** Keeps the seconds counter moving even when the receiver reports nothing yet. */
    private fun onSearchTick() {
        if (fixed) return
        showSearch()
        handler.postDelayed(tick, SEARCH_TICK_MS)
    }

    private fun showSearch() {
        val seconds = ((SystemClock.elapsedRealtime() - searchStarted) / 1000L).toInt()
        statusTime.text = host.getString(R.string.gps_seconds, seconds)
        val text = StringBuilder(
            host.getString(R.string.gps_search_detail, counts.usable, AppConfig.GNSS_NEEDED)
        )
        val remembered = last
        if (remembered != null) {
            text.append('\n').append(host.getString(R.string.gps_last_known, dated.format(Date(remembered.time))))
        }
        status.text = text
        progress.progress = counts.usable.coerceAtMost(AppConfig.GNSS_NEEDED)
    }

    override fun onFix(location: Location) {
        fixed = true
        handler.removeCallbacks(tick)
        progress.visibility = View.GONE
        sky.searching = false
        dot.setColor(host.getColor(R.color.level_ok))
        statusTitle.setText(R.string.gps_fix_title)
        statusTime.text = clock.format(Date(location.time))
        status.text = if (firstFixMs >= 0) {
            host.getString(R.string.gps_fix_detail, Ui.num(host, firstFixMs / 1000f, 0), counts.totalInUse)
        } else host.getString(R.string.gps_fix_detail_short, counts.totalInUse)
        showPosition(location)
    }

    private fun showPosition(location: Location) {
        last = location
        val lat = location.latitude
        val lon = location.longitude
        val unit = host.prefs.speedUnit
        declination = GeomagneticField(
            lat.toFloat(), lon.toFloat(), location.altitude.toFloat(), System.currentTimeMillis()
        ).declination
        dd.text = Geo.dd(lat, lon)
        dmm.text = Geo.dmm(lat, lon)
        dms.text = Geo.dms(lat, lon)
        utm.text = Geo.utm(lat, lon)?.toString() ?: str(R.string.no_value)
        altitude.text = if (location.hasAltitude()) {
            Ui.num(host, SpeedUnits.altitude(location.altitude.toFloat(), unit), 0) + " " + SpeedUnits.altitudeSymbol(unit)
        } else str(R.string.no_value)
        accuracy.text = if (location.hasAccuracy()) {
            host.getString(R.string.gps_accuracy_value, Ui.num(host, location.accuracy, 0))
        } else str(R.string.no_value)
        speed.text = if (location.hasSpeed()) {
            Ui.num(host, SpeedUnits.fromMetersPerSecond(location.speed, unit), 1) + " " + SpeedUnits.symbol(unit)
        } else str(R.string.no_value)
        course.text = if (location.hasBearing() && location.hasSpeed() && location.speed >= AppConfig.SPEED_MIN_MOVING_MS) {
            compassText(location.bearing)
        } else str(R.string.no_value)
    }

    private fun compassText(degrees: Float): String {
        val shown = Angles.normalize(Math.round(degrees).toFloat())
        return host.getString(R.string.compass_value, Ui.num(host, shown, 0), winds[Angles.windIndex(shown)])
    }

    override fun onSensorChanged(event: SensorEvent) {
        if (event.sensor.type != Sensor.TYPE_ROTATION_VECTOR) return
        SensorManager.getRotationMatrixFromVector(rotation, event.values)
        SensorManager.getOrientation(rotation, orientation)
        val magnetic = Angles.normalize(Math.toDegrees(orientation[0].toDouble()).toFloat())
        val corrected = if (declination.isNaN()) magnetic else Angles.normalize(magnetic + declination)
        heading = if (heading.isNaN()) corrected else Angles.smooth(heading, corrected, AppConfig.COMPASS_FILTER_ALPHA)

        val now = SystemClock.elapsedRealtime()
        if (now - lastText < AppConfig.UI_TEXT_INTERVAL_MS) return
        lastText = now
        headingLabel.setText(if (declination.isNaN()) R.string.gps_heading_magnetic else R.string.gps_heading_true)
        headingValue.text = compassText(heading)
        // Pitch: positive when the top edge is raised. Roll: positive when the left edge is raised.
        val pitch = -Math.toDegrees(orientation[1].toDouble()).toFloat()
        val roll = Math.toDegrees(orientation[2].toDouble()).toFloat()
        tilt.text = host.getString(R.string.gps_tilt_value, Ui.num(host, pitch, 0), Ui.num(host, roll, 0))
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {
    }

    private fun copy() {
        val l = last ?: return noFix()
        Ui.copy(host, Geo.dd(l.latitude, l.longitude))
    }

    private fun share() {
        val l = last ?: return noFix()
        val text = Geo.dd(l.latitude, l.longitude) + "\n" + geoUri(l)
        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
        host.startActivitySafely(Intent.createChooser(send, str(R.string.share)))
    }

    private fun openMap() {
        val l = last ?: return noFix()
        host.startActivitySafely(Intent(Intent.ACTION_VIEW, Uri.parse(geoUri(l) + "?q=" + coordinates(l))))
    }

    private fun coordinates(l: Location): String =
        String.format(Locale.ROOT, "%.6f,%.6f", l.latitude, l.longitude)

    private fun geoUri(l: Location): String = "geo:" + coordinates(l)

    private fun noFix() {
        Toast.makeText(host, R.string.gps_waiting, Toast.LENGTH_SHORT).show()
    }

    private companion object {
        const val SEARCH_TICK_MS = 1000L
    }
}
