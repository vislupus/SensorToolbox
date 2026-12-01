package com.vislupus.toolbox.tools

import android.Manifest
import android.annotation.TargetApi
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.telephony.CellIdentityNr
import android.telephony.CellInfo
import android.telephony.CellInfoCdma
import android.telephony.CellInfoGsm
import android.telephony.CellInfoLte
import android.telephony.CellInfoNr
import android.telephony.CellInfoWcdma
import android.telephony.CellSignalStrengthNr
import android.telephony.SignalStrength
import android.telephony.TelephonyManager
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import com.vislupus.toolbox.MainActivity
import com.vislupus.toolbox.R
import com.vislupus.toolbox.config.AppConfig
import com.vislupus.toolbox.domain.Axis
import com.vislupus.toolbox.domain.RangeMath
import com.vislupus.toolbox.domain.SignalMath
import com.vislupus.toolbox.domain.Stats
import com.vislupus.toolbox.ui.MeterPanel
import com.vislupus.toolbox.ui.PermissionGate
import com.vislupus.toolbox.ui.RadarMemory
import com.vislupus.toolbox.ui.RadarView
import com.vislupus.toolbox.ui.Screen
import com.vislupus.toolbox.ui.Ui

/**
 * Mobile network signal. Without any permission it shows the signal strength Android
 * reports for the default SIM (Android 9+). With precise location permission it also shows
 * every connected cell (dual SIM, LTE + 5G) with its identifiers and radio measurements,
 * the neighbouring cells, a signal "radar" and, when the modem reports a timing advance,
 * the approximate distance to the tower. Nothing is logged or sent anywhere.
 */
class CellScreen(host: MainActivity) : Screen(host) {
    private val telephony = host.getSystemService(Context.TELEPHONY_SERVICE) as TelephonyManager
    private val hasRadio = host.packageManager.hasSystemFeature(PackageManager.FEATURE_TELEPHONY)
    private val handler = Handler(Looper.getMainLooper())
    private val tick = Runnable { poll() }
    private val stats = Stats()
    private val levels: Array<String> = host.resources.getStringArray(R.array.signal_levels)
    private lateinit var panel: MeterPanel
    private lateinit var gate: PermissionGate
    private lateinit var radar: RadarView
    private lateinit var serving: TextView
    private lateinit var neighbours: TextView
    private var running = false
    private val memory = RadarMemory(AppConfig.RADAR_HOLD_MS)
    private var lastCellsAt = 0L

    override fun createView(): View {
        if (!hasRadio) return Ui.message(host, R.string.cell_no_radio)
        panel = MeterPanel(host, str(R.string.unit_dbm))
        panel.note.setText(R.string.cell_waiting)
        panel.setHint(R.string.dbm_hint)
        panel.graph.fixedMin = AppConfig.CELL_GRAPH_MIN_DBM
        panel.graph.fixedMax = AppConfig.CELL_GRAPH_MAX_DBM

        gate = PermissionGate(host, PERMISSIONS, R.string.cell_permission_reason)
        gate.view.background = Ui.rounded(host, host.getColor(R.color.surface))
        panel.add(gate.view)

        radar = RadarView(host)
        radar.contentDescription = str(R.string.cell_radar_note)
        val strong = AppConfig.CELL_RADAR_STRONG_DBM
        val weak = AppConfig.CELL_RADAR_WEAK_DBM
        radar.setRings(Array(RADAR_RINGS) { i ->
            val dbm = strong - (i + 1) * (strong - weak) / RADAR_RINGS
            if (i == RADAR_RINGS - 1) Ui.num(host, dbm, 0) + " " + str(R.string.unit_dbm) else Ui.num(host, dbm, 0)
        })
        panel.add(radar)
        val radarNote = Ui.text(host, R.dimen.text_caption, R.color.on_surface_variant, centered = true)
        radarNote.setText(R.string.cell_radar_note)
        panel.addClose(radarNote)

        serving = textCard(R.string.cell_serving)
        neighbours = textCard(R.string.cell_neighbours)
        panel.add(Ui.button(host, R.string.reset) {
            stats.reset()
            panel.graph.clear()
        })
        return panel.root
    }

    /** Adds a titled card to the panel and returns its body text view. */
    private fun textCard(titleRes: Int): TextView {
        val card = Ui.card(host)
        val title = Ui.text(host, R.dimen.text_caption, R.color.on_surface_variant)
        title.setText(titleRes)
        val body = Ui.text(host, R.dimen.text_body, R.color.on_surface)
        body.setTextIsSelectable(true)
        card.addView(title, LinearLayout.LayoutParams(Ui.MATCH, Ui.WRAP))
        card.addView(body, Ui.lp(Ui.MATCH, Ui.WRAP, top = Ui.px(host, R.dimen.space_xs)))
        panel.add(card)
        return body
    }

    override fun onStart() {
        if (!hasRadio || running) return
        running = true
        poll()
    }

    override fun onStop() {
        running = false
        handler.removeCallbacks(tick)
    }

    override fun onPermissionsResult() {
        if (hasRadio) gate.afterResult()
    }

    private fun poll() {
        if (!running) return
        handler.removeCallbacks(tick)
        handler.postDelayed(tick, AppConfig.CELL_INTERVAL_MS)
        val granted = gate.granted()
        gate.view.visibility = if (granted) View.GONE else View.VISIBLE
        when {
            !granted -> {
                showBasic()
                memory.clear()
                radar.show(emptyList())
                serving.setText(R.string.cell_details_need_permission)
                neighbours.setText(R.string.no_value)
            }
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q ->
                Api29Cell.request(host, telephony) { cells -> if (running) showCells(cells) }
            else -> showCells(cachedCells())
        }
    }

    private fun cachedCells(): List<CellInfo> =
        try {
            telephony.allCellInfo ?: emptyList()
        } catch (e: SecurityException) {
            emptyList()
        }

    /** Signal of the default SIM as the status bar sees it; needs no permission. */
    private fun showBasic() {
        var dbm = SignalMath.UNAVAILABLE
        var level = -1
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val strength = telephony.signalStrength
            if (strength != null) {
                level = strength.level
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) dbm = Api29Cell.dbm(strength)
            }
        }
        showHeader(dbm, level, "")
    }

    private fun showCells(cells: List<CellInfo>) {
        // Modems now and then answer with an empty list; keep the last picture for a while
        // instead of blanking the screen.
        val now = SystemClock.elapsedRealtime()
        if (cells.isEmpty() && lastCellsAt != 0L && now - lastCellsAt < AppConfig.RADAR_HOLD_MS) return
        if (cells.isNotEmpty()) lastCellsAt = now
        val rows = cells.map { describe(it) }
        val connected = rows.filter { it.registered }
        val others = rows.filter { !it.registered }.take(AppConfig.CELL_MAX_NEIGHBOURS)
        val primary = connected.firstOrNull { SignalMath.isValid(it.dbm) }
        if (primary != null) showHeader(primary.dbm, primary.level, primary.type) else showBasic()
        showRadar(connected, others)

        if (connected.isEmpty()) {
            serving.setText(R.string.cell_no_info)
        } else {
            val text = StringBuilder()
            for (cell in connected) {
                if (text.isNotEmpty()) text.append("\n\n")
                text.append(cell.type)
                if (SignalMath.isValid(cell.dbm)) text.append(SEP).append(cell.dbm).append(' ').append(str(R.string.unit_dbm))
                text.append(SEP).append(levelName(cell.level))
                if (cell.identity.isNotEmpty()) text.append('\n').append(cell.identity)
                if (cell.signal.isNotEmpty()) text.append('\n').append(cell.signal)
                text.append('\n').append(
                    if (cell.distance.isNaN()) str(R.string.cell_distance_unknown)
                    else host.getString(R.string.cell_distance, Ui.distance(host, cell.distance))
                )
            }
            serving.text = text
        }
        if (others.isEmpty()) {
            neighbours.setText(R.string.cell_no_neighbours)
        } else {
            val text = StringBuilder()
            for (cell in others) {
                if (text.isNotEmpty()) text.append('\n')
                text.append(cell.type)
                if (SignalMath.isValid(cell.dbm)) text.append(SEP).append(cell.dbm).append(' ').append(str(R.string.unit_dbm))
                if (cell.identity.isNotEmpty()) text.append(SEP).append(cell.identity)
            }
            neighbours.text = text
        }
    }

    /** One dot per cell: the stronger the signal, the closer to the centre. */
    private fun showRadar(connected: List<Cell>, others: List<Cell>) {
        val keys = ArrayList<String>()
        val blips = ArrayList<RadarView.Blip>()
        for (cell in connected + others) {
            if (!SignalMath.isValid(cell.dbm)) continue
            keys.add(cell.key)
            blips.add(
                RadarView.Blip(
                    RangeMath.signalRadius(cell.dbm, AppConfig.CELL_RADAR_STRONG_DBM, AppConfig.CELL_RADAR_WEAK_DBM),
                    RangeMath.stableAngle(cell.key), cell.label, cell.registered
                )
            )
        }
        // Neighbours come and go between reports; the memory keeps each for a few seconds.
        radar.show(memory.update(SystemClock.elapsedRealtime(), keys, blips, AppConfig.RADAR_MAX_ITEMS))
    }

    private fun showHeader(dbm: Int, level: Int, type: String) {
        val note = StringBuilder()
        val operator = telephony.networkOperatorName
        if (!operator.isNullOrEmpty()) note.append(operator)
        if (type.isNotEmpty()) {
            if (note.isNotEmpty()) note.append(SEP)
            note.append(type)
        }
        if (level >= 0) {
            if (note.isNotEmpty()) note.append(SEP)
            note.append(levelName(level))
        }
        if (note.isEmpty()) note.append(str(R.string.cell_waiting))
        panel.note.text = note
        if (!SignalMath.isValid(dbm)) {
            panel.showNone()
            return
        }
        stats.add(dbm.toFloat())
        panel.graph.push(dbm.toFloat())
        panel.show(
            dbm.toString(),
            Axis.fraction(dbm.toFloat(), AppConfig.CELL_GRAPH_MIN_DBM, AppConfig.CELL_GRAPH_MAX_DBM)
        )
        panel.showStats(Ui.num(host, stats.min, 0), Ui.num(host, stats.mean, 0), Ui.num(host, stats.max, 0))
    }

    private fun levelName(level: Int): String = levels[level.coerceIn(0, levels.size - 1)]

    private fun describe(info: CellInfo): Cell {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && Api29Cell.isNr(info)) return Api29Cell.nr(info)
        return when (info) {
            is CellInfoLte -> {
                val id = info.cellIdentity
                val s = info.cellSignalStrength
                val identity = Fields().add("PCI", id.pci).add("TAC", id.tac).add("CI", id.ci).add("EARFCN", id.earfcn)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) identity.bands(Api30Cell.lteBands(info))
                val signal = Fields().add("RSRP", s.rsrp, " dBm").add("RSRQ", s.rsrq, " dB")
                    .add("SNR", s.rssnr, " dB").add("TA", s.timingAdvance)
                Cell(
                    info.isRegistered, "LTE", s.dbm, s.level, identity.toString(), signal.toString(),
                    "L" + id.pci + "/" + id.earfcn + "/" + id.ci, shortLabel("LTE", id.pci),
                    RangeMath.lteDistanceMeters(s.timingAdvance)
                )
            }
            is CellInfoWcdma -> {
                val id = info.cellIdentity
                val s = info.cellSignalStrength
                val identity = Fields().add("PSC", id.psc).add("LAC", id.lac).add("CID", id.cid).add("UARFCN", id.uarfcn)
                Cell(
                    info.isRegistered, "UMTS", s.dbm, s.level, identity.toString(), "",
                    "W" + id.psc + "/" + id.uarfcn + "/" + id.cid, shortLabel("UMTS", id.psc), Float.NaN
                )
            }
            is CellInfoGsm -> {
                val id = info.cellIdentity
                val s = info.cellSignalStrength
                val identity = Fields().add("LAC", id.lac).add("CID", id.cid).add("ARFCN", id.arfcn).add("BSIC", id.bsic)
                Cell(
                    info.isRegistered, "GSM", s.dbm, s.level, identity.toString(),
                    Fields().add("TA", s.timingAdvance).toString(),
                    "G" + id.arfcn + "/" + id.bsic + "/" + id.cid, shortLabel("GSM", id.arfcn),
                    RangeMath.gsmDistanceMeters(s.timingAdvance)
                )
            }
            is CellInfoCdma -> {
                val id = info.cellIdentity
                val s = info.cellSignalStrength
                val identity = Fields().add("BID", id.basestationId).add("NID", id.networkId).add("SID", id.systemId)
                Cell(
                    info.isRegistered, "CDMA", s.dbm, s.level, identity.toString(), "",
                    "C" + id.basestationId + "/" + id.networkId, shortLabel("CDMA", id.basestationId), Float.NaN
                )
            }
            else ->
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) Api30Cell.generic(info)
                else Cell(info.isRegistered, OTHER, SignalMath.UNAVAILABLE, 0, "", "", OTHER, OTHER, Float.NaN)
        }
    }

    private companion object {
        const val SEP = " · "
        const val RADAR_RINGS = 4
        val PERMISSIONS = arrayOf(
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION
        )
    }
}

private const val OTHER = "?"

/** Radar caption such as "LTE 231": the technology and the cell's short identifier. */
private fun shortLabel(type: String, id: Int): String = if (SignalMath.isValid(id)) "$type $id" else type

/** One reported cell, already reduced to display text. */
private class Cell(
    val registered: Boolean,
    val type: String,
    val dbm: Int,
    val level: Int,
    val identity: String,
    val signal: String,
    /** Stable identity used to keep the radar dot in place. */
    val key: String,
    val label: String,
    /** Distance to the tower in metres from the timing advance, NaN when not reported. */
    val distance: Float
)

/** Builds "LABEL value · LABEL value" lines, leaving out values the modem did not report. */
private class Fields {
    private val text = StringBuilder()

    fun add(label: String, value: Int, unit: String = ""): Fields {
        if (!SignalMath.isValid(value)) return this
        separator()
        text.append(label).append(' ').append(value).append(unit)
        return this
    }

    fun add(label: String, value: Long): Fields {
        if (value == Long.MAX_VALUE || value == Long.MIN_VALUE) return this
        separator()
        text.append(label).append(' ').append(value)
        return this
    }

    fun bands(bands: IntArray, prefix: String = "B"): Fields {
        for (band in bands) {
            separator()
            text.append(prefix).append(band)
        }
        return this
    }

    private fun separator() {
        if (text.isNotEmpty()) text.append(" · ")
    }

    override fun toString(): String = text.toString()
}

/** Android 10+ only. Callers check Build.VERSION.SDK_INT >= 29 first. */
@TargetApi(29)
private object Api29Cell {
    /** Asks the modem for fresh cell information; the result arrives on the main thread. */
    fun request(context: Context, telephony: TelephonyManager, onResult: (List<CellInfo>) -> Unit) {
        try {
            telephony.requestCellInfoUpdate(context.mainExecutor, object : TelephonyManager.CellInfoCallback() {
                override fun onCellInfo(cellInfo: MutableList<CellInfo>) = onResult(cellInfo)

                override fun onError(errorCode: Int, detail: Throwable?) = onResult(cached(telephony))
            })
        } catch (e: SecurityException) {
            onResult(emptyList())
        }
    }

    private fun cached(telephony: TelephonyManager): List<CellInfo> =
        try {
            telephony.allCellInfo ?: emptyList()
        } catch (e: SecurityException) {
            emptyList()
        }

    fun dbm(strength: SignalStrength): Int =
        strength.cellSignalStrengths.firstOrNull()?.dbm ?: SignalMath.UNAVAILABLE

    fun isNr(info: CellInfo): Boolean = info is CellInfoNr

    fun nr(info: CellInfo): Cell {
        val nr = info as CellInfoNr
        val id = nr.cellIdentity as? CellIdentityNr
        val s = nr.cellSignalStrength
        val identity = Fields()
        var key = "N"
        var label = "5G"
        if (id != null) {
            identity.add("PCI", id.pci).add("TAC", id.tac).add("NCI", id.nci).add("NR-ARFCN", id.nrarfcn)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) identity.bands(Api30Cell.nrBands(id), "n")
            key = "N" + id.pci + "/" + id.nrarfcn
            label = shortLabel("5G", id.pci)
        }
        val signal = Fields()
        var distance = Float.NaN
        if (s is CellSignalStrengthNr) {
            signal.add("SS-RSRP", s.ssRsrp, " dBm").add("SS-RSRQ", s.ssRsrq, " dB").add("SS-SINR", s.ssSinr, " dB")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) distance = Api34Cell.distance(s)
        }
        return Cell(info.isRegistered, "5G NR", s.dbm, s.level, identity.toString(), signal.toString(), key, label, distance)
    }
}

/** Android 11+ only. Callers check Build.VERSION.SDK_INT >= 30 first. */
@TargetApi(30)
private object Api30Cell {
    fun lteBands(info: CellInfoLte): IntArray = info.cellIdentity.bands

    fun nrBands(id: CellIdentityNr): IntArray = id.bands

    fun generic(info: CellInfo): Cell {
        val s = info.cellSignalStrength
        return Cell(info.isRegistered, OTHER, s.dbm, s.level, "", "", OTHER, OTHER, Float.NaN)
    }
}

/** Android 14+ only. Callers check Build.VERSION.SDK_INT >= 34 first. */
@TargetApi(34)
private object Api34Cell {
    /** 5G reports the timing advance directly in microseconds. */
    fun distance(strength: CellSignalStrengthNr): Float {
        val micros = strength.timingAdvanceMicros
        return if (SignalMath.isValid(micros) && micros >= 0) micros * RangeMath.METERS_PER_MICROSECOND else Float.NaN
    }
}
