package com.vislupus.toolbox.tools

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.SweepGradient
import android.graphics.Typeface
import android.location.GnssStatus
import android.os.SystemClock
import android.view.View
import com.vislupus.toolbox.R
import com.vislupus.toolbox.config.AppConfig
import com.vislupus.toolbox.ui.Ui
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/** Constellation tables shared by the satellite views. */
internal object Gnss {
    const val TYPES = 6
    val NAMES = arrayOf("GPS", "GLONASS", "Galileo", "BeiDou", "QZSS", "")
    val LETTERS = arrayOf("G", "R", "E", "C", "J", "")

    /** Maps a GnssStatus constellation constant to an index into NAMES / LETTERS / palette. */
    fun typeIndex(constellation: Int): Int = when (constellation) {
        GnssStatus.CONSTELLATION_GPS -> 0
        GnssStatus.CONSTELLATION_GLONASS -> 1
        GnssStatus.CONSTELLATION_GALILEO -> 2
        GnssStatus.CONSTELLATION_BEIDOU -> 3
        GnssStatus.CONSTELLATION_QZSS -> 4
        else -> 5
    }

    fun palette(context: Context): IntArray = intArrayOf(
        context.getColor(R.color.sat_gps), context.getColor(R.color.sat_glonass),
        context.getColor(R.color.sat_galileo), context.getColor(R.color.sat_beidou),
        context.getColor(R.color.sat_qzss), context.getColor(R.color.sat_other)
    )
}

/** How many satellites of each constellation are visible and how many are used for the fix. */
internal class GnssCounts {
    val inView = IntArray(Gnss.TYPES)
    val inUse = IntArray(Gnss.TYPES)
    var totalInView = 0
        private set
    var totalInUse = 0
        private set

    /** Satellites received strongly enough to contribute to a fix. */
    var usable = 0
        private set

    fun update(status: GnssStatus) {
        inView.fill(0)
        inUse.fill(0)
        totalInUse = 0
        usable = 0
        totalInView = status.satelliteCount
        for (i in 0 until totalInView) {
            val type = Gnss.typeIndex(status.getConstellationType(i))
            inView[type]++
            if (status.getCn0DbHz(i) >= AppConfig.GNSS_USABLE_CN0) usable++
            if (status.usedInFix(i)) {
                inUse[type]++
                totalInUse++
            }
        }
    }
}

/**
 * Two rows of tiles: all satellites, then GPS, GLONASS, Galileo, BeiDou and QZSS (and "other"
 * when present). Each tile shows the number used for the position in large digits, the number
 * in view after a slash, and the name under a bar in the constellation's colour. The tiles
 * are always there, so the layout does not jump while satellites come and go.
 */
internal class ConstellationStrip(context: Context) : View(context) {
    private val colors = Gnss.palette(context)
    private val accent = Ui.accent(context)
    private val totalName = context.getString(R.string.sat_total)
    private val otherName = context.getString(R.string.sat_other)
    private val corner = Ui.pxF(context, R.dimen.corner)
    private val gap = Ui.pxF(context, R.dimen.space_s)
    private val bar = Ui.pxF(context, R.dimen.bar_thin)

    // Slot 0 is the total; slots 1..TYPES are the constellations.
    private val used = Array(Gnss.TYPES + 1) { "0" }
    private val seen = Array(Gnss.TYPES + 1) { "/0" }
    private val active = BooleanArray(Gnss.TYPES + 1)
    private var showOther = false
    private val box = RectF()

    private val tile = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = context.getColor(R.color.surface)
    }
    private val stripe = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val big = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.DEFAULT_BOLD
        textSize = Ui.pxF(context, R.dimen.text_value_m)
    }
    private val small = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = Ui.pxF(context, R.dimen.text_body)
        color = context.getColor(R.color.on_surface_variant)
    }
    private val caption = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        textSize = Ui.pxF(context, R.dimen.text_caption)
        color = context.getColor(R.color.on_surface_variant)
    }
    private val strong = context.getColor(R.color.on_surface)
    private val faint = context.getColor(R.color.outline)

    fun show(counts: GnssCounts) {
        val description = StringBuilder()
        showOther = counts.inView[Gnss.TYPES - 1] > 0
        for (slot in 0..Gnss.TYPES) {
            val inUse = if (slot == 0) counts.totalInUse else counts.inUse[slot - 1]
            val inView = if (slot == 0) counts.totalInView else counts.inView[slot - 1]
            active[slot] = inView > 0
            used[slot] = inUse.toString()
            seen[slot] = "/$inView"
            if (slot == Gnss.TYPES && !showOther) continue
            if (description.isNotEmpty()) description.append(", ")
            description.append(nameOf(slot)).append(' ').append(inUse).append('/').append(inView)
        }
        contentDescription = description
        invalidate()
    }

    private fun nameOf(slot: Int): String = when {
        slot == 0 -> totalName
        Gnss.NAMES[slot - 1].isEmpty() -> otherName
        else -> Gnss.NAMES[slot - 1]
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val total = if (showOther) Gnss.TYPES + 1 else Gnss.TYPES
        val firstRow = (total + 1) / 2
        val rowHeight = (height - gap) / 2f
        for (slot in 0 until total) {
            val row = if (slot < firstRow) 0 else 1
            val inRow = if (row == 0) firstRow else total - firstRow
            val column = if (row == 0) slot else slot - firstRow
            val tileWidth = (width - gap * (inRow - 1)) / inRow
            val left = column * (tileWidth + gap)
            val top = row * (rowHeight + gap)
            drawTile(canvas, slot, left, top, tileWidth, rowHeight)
        }
    }

    private fun drawTile(canvas: Canvas, slot: Int, left: Float, top: Float, tileWidth: Float, tileHeight: Float) {
        box.set(left, top, left + tileWidth, top + tileHeight)
        canvas.drawRoundRect(box, corner, corner, tile)
        val centre = left + tileWidth / 2f

        // Constellations with nothing in view yet stay visible but greyed out.
        stripe.color = if (!active[slot]) faint else if (slot == 0) accent else colors[slot - 1]
        val stripeHalf = tileWidth * 0.3f
        box.set(centre - stripeHalf, top + gap, centre + stripeHalf, top + gap + bar)
        canvas.drawRoundRect(box, bar, bar, stripe)

        // "8" large and "/10" small, centred together; shrink if a narrow tile needs it.
        big.color = if (active[slot]) strong else faint
        val wide = big.measureText(used[slot]) + small.measureText(seen[slot])
        val room = tileWidth - gap * 2f
        val scale = if (wide > room) room / wide else 1f
        val baseline = top + gap + bar + big.textSize * 1.05f
        canvas.save()
        canvas.scale(scale, scale, centre, baseline)
        val start = centre - wide / 2f
        canvas.drawText(used[slot], start, baseline, big)
        canvas.drawText(seen[slot], start + big.measureText(used[slot]), baseline, small)
        canvas.restore()

        canvas.drawText(nameOf(slot), centre, top + tileHeight - gap, caption)
    }
}

/** Snapshot of the last status report, held in reusable arrays. */
internal class SatData {
    var count = 0
    var svid = IntArray(0)
    var type = IntArray(0)
    var azimuth = FloatArray(0)
    var elevation = FloatArray(0)
    var cn0 = FloatArray(0)
    var used = BooleanArray(0)

    fun copyFrom(status: GnssStatus) {
        val n = status.satelliteCount
        if (svid.size < n) {
            svid = IntArray(n)
            type = IntArray(n)
            azimuth = FloatArray(n)
            elevation = FloatArray(n)
            cn0 = FloatArray(n)
            used = BooleanArray(n)
        }
        for (i in 0 until n) {
            svid[i] = status.getSvid(i)
            type[i] = status.getConstellationType(i)
            azimuth[i] = status.getAzimuthDegrees(i)
            elevation[i] = status.getElevationDegrees(i)
            cn0[i] = status.getCn0DbHz(i)
            used[i] = status.usedInFix(i)
        }
        count = n
    }
}

/** Polar plot, north up: centre is the zenith, the outer ring is the horizon. Always square. */
internal class SkyView(context: Context, private val data: SatData, private val winds: Array<String>) : View(context) {
    private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = Ui.pxF(context, R.dimen.stroke_thin)
        color = context.getColor(R.color.outline)
    }
    private val dot = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeWidth = Ui.pxF(context, R.dimen.stroke) }
    private val label = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = Ui.pxF(context, R.dimen.text_caption)
        textAlign = Paint.Align.CENTER
        color = context.getColor(R.color.on_surface_variant)
    }
    private val colors = Gnss.palette(context)
    private val unit = Ui.pxF(context, R.dimen.space_s)

    /** While true a radar-style beam sweeps the sky to show that the search is running. */
    var searching = false
        set(value) {
            if (field == value) return
            field = value
            invalidate()
        }

    private val beam = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val beamEdge = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeWidth = Ui.pxF(context, R.dimen.stroke)
        color = Ui.accent(context)
    }
    private val accent = Ui.accent(context)
    private var beamFor = 0

    init {
        background = Ui.rounded(context, context.getColor(R.color.surface))
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val side = getDefaultSize(suggestedMinimumWidth, widthMeasureSpec)
        setMeasuredDimension(side, side)
    }

    /** Draws the rotating beam and schedules the next frame. Honours "animations off". */
    private fun drawBeam(canvas: Canvas, cx: Float, cy: Float, radius: Float) {
        if (beamFor != width) {
            // A fading trail behind the leading edge: transparent for most of the circle,
            // rising to a soft accent just before the edge at 360 degrees.
            beam.shader = SweepGradient(
                cx, cy, intArrayOf(Color.TRANSPARENT, Color.TRANSPARENT, (accent and 0x00FFFFFF) or BEAM_ALPHA),
                floatArrayOf(0f, 0.72f, 1f)
            )
            beamFor = width
        }
        val animated = ValueAnimator.areAnimatorsEnabled()
        val angle = if (animated) (SystemClock.uptimeMillis() % BEAM_PERIOD_MS) * 360f / BEAM_PERIOD_MS else 0f
        canvas.save()
        // The gradient ends at 3 o'clock; turn it so angle 0 points north, then sweep clockwise.
        canvas.rotate(angle - 90f, cx, cy)
        canvas.drawCircle(cx, cy, radius, beam)
        canvas.drawLine(cx, cy, cx + radius, cy, beamEdge)
        canvas.restore()
        if (animated) postInvalidateOnAnimation()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cx = width / 2f
        val cy = height / 2f
        val radius = min(width, height) / 2f - unit * 3f
        if (radius <= 0f) return
        if (searching) drawBeam(canvas, cx, cy, radius)
        canvas.drawCircle(cx, cy, radius, ring)
        canvas.drawCircle(cx, cy, radius * 2f / 3f, ring)
        canvas.drawCircle(cx, cy, radius / 3f, ring)
        canvas.drawLine(cx - radius, cy, cx + radius, cy, ring)
        canvas.drawLine(cx, cy - radius, cx, cy + radius, ring)
        val third = label.textSize / 3f
        canvas.drawText(winds[0], cx, cy - radius - unit + third, label)
        canvas.drawText(winds[4], cx, cy + radius + unit * 1.5f + third, label)
        canvas.drawText(winds[2], cx + radius + unit * 1.5f, cy + third, label)
        canvas.drawText(winds[6], cx - radius - unit * 1.5f, cy + third, label)

        for (i in 0 until data.count) {
            val elevation = data.elevation[i].coerceIn(0f, 90f)
            val r = (90f - elevation) / 90f * radius
            val rad = Math.toRadians(data.azimuth[i].toDouble())
            val x = cx + sin(rad).toFloat() * r
            val y = cy - cos(rad).toFloat() * r
            val t = Gnss.typeIndex(data.type[i])
            dot.color = colors[t]
            // Filled = used in the position fix, hollow = only tracked.
            dot.style = if (data.used[i]) Paint.Style.FILL else Paint.Style.STROKE
            canvas.drawCircle(x, y, unit * 0.6f, dot)
            canvas.drawText(Gnss.LETTERS[t] + data.svid[i].toString(), x, y - unit, label)
        }
    }
}

private const val BEAM_PERIOD_MS = 2600L
private const val BEAM_ALPHA = 0x40000000

/** One bar per satellite with a signal: carrier-to-noise density, 0..GNSS_CN0_MAX dB-Hz. */
internal class BarsView(context: Context, private val data: SatData) : View(context) {
    private val bar = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeWidth = Ui.pxF(context, R.dimen.stroke_thin) }
    private val grid = Paint().apply {
        style = Paint.Style.STROKE
        strokeWidth = Ui.pxF(context, R.dimen.stroke_thin)
        color = context.getColor(R.color.outline)
    }
    private val colors = Gnss.palette(context)
    private val unit = Ui.pxF(context, R.dimen.space_s)

    init {
        background = Ui.rounded(context, context.getColor(R.color.surface))
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val left = unit
        val right = width - unit
        val top = unit
        val bottom = height - unit
        if (right <= left || bottom <= top) return
        canvas.drawLine(left, bottom, right, bottom, grid)
        canvas.drawLine(left, (top + bottom) / 2f, right, (top + bottom) / 2f, grid)

        var visible = 0
        for (i in 0 until data.count) if (data.cn0[i] > 0f) visible++
        if (visible == 0) return
        val slot = min((right - left) / visible, unit * 3f)
        var x = left
        for (i in 0 until data.count) {
            val cn0 = data.cn0[i]
            if (cn0 <= 0f) continue
            val h = (cn0 / AppConfig.GNSS_CN0_MAX).coerceIn(0f, 1f) * (bottom - top)
            bar.color = colors[Gnss.typeIndex(data.type[i])]
            bar.style = if (data.used[i]) Paint.Style.FILL else Paint.Style.STROKE
            canvas.drawRect(x + slot * 0.15f, bottom - h, x + slot * 0.85f, bottom, bar)
            x += slot
        }
    }
}
