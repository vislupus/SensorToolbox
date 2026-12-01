package com.vislupus.toolbox.platform

import android.Manifest
import android.content.Context
import android.content.Intent
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import com.vislupus.toolbox.MainActivity
import com.vislupus.toolbox.R
import com.vislupus.toolbox.config.AppConfig
import com.vislupus.toolbox.ui.PermissionGate
import com.vislupus.toolbox.ui.Screen
import com.vislupus.toolbox.ui.Ui

/**
 * Base for the GPS-driven tools. Owns the permission prompt, the "location is off" and
 * "no GPS hardware" states and the location subscription, which only runs while the
 * screen is visible. Subclasses build their content and react to fixes.
 */
abstract class LocationScreen(host: MainActivity) : Screen(host), LocationListener {
    protected val locationManager: LocationManager =
        host.getSystemService(Context.LOCATION_SERVICE) as LocationManager

    private lateinit var gate: PermissionGate
    private lateinit var content: View
    private lateinit var blocked: LinearLayout
    private lateinit var blockedText: TextView
    private lateinit var blockedButton: View
    private var running = false

    protected abstract fun buildContent(): View

    protected abstract fun onFix(location: Location)

    /** Called right after / before the location subscription starts / stops. */
    protected open fun onUpdatesStarted() {}

    protected open fun onUpdatesStopped() {}

    final override fun createView(): View {
        val frame = FrameLayout(host)
        content = buildContent()
        gate = PermissionGate(host, PERMISSIONS, R.string.location_permission_reason)

        blocked = Ui.column(host)
        blocked.gravity = Gravity.CENTER
        blockedText = Ui.message(host, R.string.location_off)
        blockedButton = Ui.button(host, R.string.location_open_settings, primary = true) {
            host.startActivitySafely(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
        }
        blocked.addView(blockedText, LinearLayout.LayoutParams(Ui.MATCH, Ui.WRAP))
        blocked.addView(blockedButton, LinearLayout.LayoutParams(Ui.WRAP, Ui.WRAP))

        val full = FrameLayout.LayoutParams(Ui.MATCH, Ui.MATCH)
        frame.addView(content, full)
        frame.addView(gate.view, FrameLayout.LayoutParams(full))
        frame.addView(blocked, FrameLayout.LayoutParams(full))
        return frame
    }

    override fun onStart() = refresh()

    override fun onStop() = stopUpdates()

    override fun onPermissionsResult() {
        gate.afterResult()
        refresh()
    }

    private fun refresh() {
        val hasGps = locationManager.allProviders.contains(LocationManager.GPS_PROVIDER)
        val granted = gate.granted()
        val enabled = hasGps && locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER)
        val ready = hasGps && granted && enabled

        content.visibility = if (ready) View.VISIBLE else View.GONE
        gate.view.visibility = if (hasGps && !granted) View.VISIBLE else View.GONE
        blocked.visibility = if (!hasGps || (granted && !enabled)) View.VISIBLE else View.GONE
        blockedText.setText(if (hasGps) R.string.location_off else R.string.location_no_gps)
        blockedButton.visibility = if (hasGps) View.VISIBLE else View.GONE

        if (ready) startUpdates() else stopUpdates()
    }

    private fun startUpdates() {
        if (running) return
        try {
            locationManager.requestLocationUpdates(
                LocationManager.GPS_PROVIDER, AppConfig.GPS_INTERVAL_MS, 0f, this, Looper.getMainLooper()
            )
            running = true
            onUpdatesStarted()
        } catch (e: SecurityException) {
            // Permission was revoked between the check and the call; show the prompt again.
            running = false
            content.visibility = View.GONE
            gate.view.visibility = View.VISIBLE
        }
    }

    private fun stopUpdates() {
        if (!running) return
        running = false
        onUpdatesStopped()
        locationManager.removeUpdates(this)
    }

    final override fun onLocationChanged(location: Location) {
        if (running) onFix(location)
    }

    // The three callbacks below are abstract on Android 8-10; they must stay implemented.
    override fun onProviderEnabled(provider: String) {
        if (provider == LocationManager.GPS_PROVIDER) refresh()
    }

    override fun onProviderDisabled(provider: String) {
        if (provider == LocationManager.GPS_PROVIDER) refresh()
    }

    @Deprecated("Deprecated in the platform; still invoked below Android 10")
    override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {
    }

    protected companion object {
        val PERMISSIONS = arrayOf(
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION
        )
    }
}
