package com.vislupus.toolbox.tools

import android.os.Handler
import android.os.Looper
import android.view.View
import android.widget.Button
import android.widget.TextView
import com.vislupus.toolbox.MainActivity
import com.vislupus.toolbox.R
import com.vislupus.toolbox.config.AppConfig
import com.vislupus.toolbox.domain.Axis
import com.vislupus.toolbox.domain.NetTest
import com.vislupus.toolbox.platform.ConnectionInfo
import com.vislupus.toolbox.ui.InfoTable
import com.vislupus.toolbox.ui.MeterPanel
import com.vislupus.toolbox.ui.Screen
import com.vislupus.toolbox.ui.Ui
import java.net.URI

/**
 * Internet connection test: latency and jitter, download and upload speed, plus what Android
 * itself reports about the connection. This is the only tool that uses the network, and only
 * after Start is pressed. It exchanges meaningless test data with the server named on the
 * screen; nothing about the user or the phone is sent beyond what any web request reveals.
 */
class NetScreen(host: MainActivity) : Screen(host) {
    private val main = Handler(Looper.getMainLooper())
    private val tick = Runnable { refreshConnection(true) }
    private lateinit var panel: MeterPanel
    private lateinit var button: Button
    private lateinit var connection: TextView
    private lateinit var jitter: TextView
    private lateinit var estimate: TextView
    private lateinit var server: TextView
    private lateinit var usage: TextView
    private var visible = false
    private var info = ConnectionInfo(ConnectionInfo.NONE, false, false, "", 0, 0)

    private var test: NetTest? = null
    private var runId = 0
    private var download = Float.NaN
    private var upload = Float.NaN
    private var ping = Float.NaN

    override fun createView(): View {
        panel = MeterPanel(
            host, str(R.string.unit_mbps), R.string.net_ping, R.string.net_download, R.string.net_upload
        )
        panel.note.setText(R.string.net_idle)
        panel.graph.fixedMin = 0f
        panel.graph.minSpan = 10f
        // Speed samples exist only while a test runs; do not extend the line afterwards.
        panel.graph.autoAdvance = false

        button = Ui.button(host, R.string.start, primary = true) { toggle() }
        panel.add(button)
        usage = Ui.text(host, R.dimen.text_caption, R.color.on_surface_variant, centered = true)
        panel.addClose(usage)

        val table = InfoTable(host)
        connection = table.row(R.string.net_connection)
        jitter = table.row(R.string.net_jitter)
        estimate = table.row(R.string.net_estimate)
        server = table.row(R.string.net_server)
        server.text = serverHost()
        panel.add(table.view)
        return panel.root
    }

    private fun serverHost(): String =
        try {
            URI(AppConfig.NET_TEST_BASE_URL).host ?: AppConfig.NET_TEST_BASE_URL
        } catch (e: java.net.URISyntaxException) {
            AppConfig.NET_TEST_BASE_URL
        }

    override fun onStart() {
        visible = true
        refreshConnection(true)
    }

    override fun onStop() {
        visible = false
        main.removeCallbacks(tick)
        stop()
    }

    /** Re-reads the connection state; cheap, so it simply repeats while the screen is open. */
    private fun refreshConnection(reschedule: Boolean) {
        info = ConnectionInfo.read(host)
        val name = when (info.transport) {
            ConnectionInfo.WIFI -> str(R.string.net_wifi)
            ConnectionInfo.MOBILE ->
                if (info.generation.isEmpty()) str(R.string.net_mobile) else str(R.string.net_mobile) + " " + info.generation
            ConnectionInfo.ETHERNET -> str(R.string.net_ethernet)
            ConnectionInfo.OTHER -> str(R.string.net_other)
            else -> str(R.string.net_none)
        }
        connection.text = when {
            info.transport == ConnectionInfo.NONE -> name
            !info.validated -> name + SEP + str(R.string.net_no_internet)
            info.metered -> name + SEP + str(R.string.net_metered)
            else -> name
        }
        estimate.text = if (info.downKbps > 0 && info.upKbps > 0) {
            host.getString(
                R.string.net_estimate_value, Ui.num(host, info.downKbps / 1000f, 1), Ui.num(host, info.upKbps / 1000f, 1)
            )
        } else str(R.string.no_value)
        val megabytes = (downloadLimit() + uploadLimit()) / 1_000_000L
        usage.text = host.getString(R.string.net_usage, megabytes.toInt())
        if (reschedule && visible) {
            main.removeCallbacks(tick)
            main.postDelayed(tick, AppConfig.CELL_INTERVAL_MS)
        }
    }

    private fun downloadLimit(): Long =
        if (info.metered) AppConfig.NET_DOWNLOAD_BYTES_METERED else AppConfig.NET_DOWNLOAD_BYTES

    private fun uploadLimit(): Long =
        if (info.metered) AppConfig.NET_UPLOAD_BYTES_METERED else AppConfig.NET_UPLOAD_BYTES

    private fun toggle() {
        if (test != null) {
            stop()
            panel.note.setText(R.string.net_stopped)
            return
        }
        refreshConnection(false)
        if (info.transport == ConnectionInfo.NONE) {
            panel.note.setText(R.string.net_none)
            return
        }
        download = Float.NaN
        upload = Float.NaN
        ping = Float.NaN
        jitter.setText(R.string.no_value)
        panel.graph.clear()
        panel.showNone()
        showResults()

        val id = ++runId
        val limits = NetTest.Limits(
            AppConfig.NET_LATENCY_SAMPLES, downloadLimit(), uploadLimit(), AppConfig.NET_PHASE_MS,
            AppConfig.NET_DOWNLOAD_STREAMS, AppConfig.NET_UPLOAD_STREAMS, AppConfig.NET_TIMEOUT_MS
        )
        val started = NetTest(AppConfig.NET_TEST_BASE_URL, Relay(id))
        test = started
        button.setText(R.string.stop)
        Thread({ started.run(limits) }, "net-test").start()
    }

    private fun stop() {
        val running = test ?: return
        test = null
        runId++
        // Closing network connections is itself network I/O, which Android forbids on the main thread.
        Thread({ running.cancel() }, "net-test-cancel").start()
        button.setText(R.string.start)
    }

    private fun showResults() {
        panel.showStats(Ui.num(host, download, 1), Ui.num(host, ping, 0), Ui.num(host, upload, 1))
    }

    private fun showSpeed(mbps: Float) {
        panel.show(Ui.num(host, mbps, if (mbps < 10f) 1 else 0), Axis.logFraction(mbps + 1f, AppConfig.NET_GAUGE_MAX_MBPS))
        panel.graph.push(mbps)
    }

    /** Forwards engine callbacks to the main thread and drops those of a stopped run. */
    private inner class Relay(private val id: Int) : NetTest.Listener {
        private fun onMain(action: () -> Unit) {
            main.post { if (id == runId) action() }
        }

        override fun onPhase(phase: Int) = onMain {
            panel.note.setText(
                when (phase) {
                    NetTest.PHASE_DOWNLOAD -> R.string.net_phase_download
                    NetTest.PHASE_UPLOAD -> R.string.net_phase_upload
                    else -> R.string.net_phase_latency
                }
            )
            if (phase != NetTest.PHASE_LATENCY) panel.graph.clear()
        }

        override fun onLatency(pingMs: Float, jitterMs: Float) = onMain {
            ping = pingMs
            jitter.text = host.getString(R.string.net_ms_value, Ui.num(host, jitterMs, 1))
            showResults()
        }

        override fun onSpeed(phase: Int, mbps: Float, final: Boolean) = onMain {
            showSpeed(mbps)
            if (final) {
                if (phase == NetTest.PHASE_DOWNLOAD) download = mbps else upload = mbps
                showResults()
            }
        }

        override fun onFinished(error: String?) = onMain {
            test = null
            button.setText(R.string.start)
            if (error == null) {
                panel.note.setText(R.string.net_done)
                if (!download.isNaN()) {
                    panel.show(
                        Ui.num(host, download, if (download < 10f) 1 else 0),
                        Axis.logFraction(download + 1f, AppConfig.NET_GAUGE_MAX_MBPS)
                    )
                }
            } else {
                panel.note.text = host.getString(R.string.net_failed, error)
            }
        }
    }

    private companion object {
        const val SEP = " · "
    }
}
