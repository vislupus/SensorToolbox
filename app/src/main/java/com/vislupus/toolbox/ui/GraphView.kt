package com.vislupus.toolbox.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import android.os.SystemClock
import android.view.View
import com.vislupus.toolbox.R
import com.vislupus.toolbox.config.AppConfig
import com.vislupus.toolbox.domain.Axis
import kotlin.math.max
import kotlin.math.min

/**
 * Strip chart with a value axis (Y) and a time axis (X). The line starts at the left edge
 * and grows to the right; the time axis shows the seconds since the first sample. Once the
 * chart is full it scrolls and the time labels move with the data. The highest value on
 * screen is marked with a dot and written above it; room for that label is always kept
 * free above the plot, so it never has to move below its point.
 *
 * Samples are stored in fixed time buckets, so the time axis is real time whatever the
 * sensor rate. Each bucket keeps the lowest and the highest sample that fell into it and the
 * line is drawn through both, so a short spike between two slower readings stays visible and
 * a peak, once recorded, does not disappear again. While it is on screen the chart advances
 * by itself every bucket (repeating the last value), so it keeps moving even when a sensor
 * only reports changes.
 *
 * With [fixedMin]/[fixedMax] left as NaN the value range follows the data and is rounded
 * outwards to whole tick steps. Drawing allocates nothing except new labels.
 */
class GraphView(context: Context) : View(context) {
    var fixedMin = Float.NaN
    var fixedMax = Float.NaN
    var minSpan = 1f

    /** Optional unit shown in the top-left corner. */
    var unit = ""

    /** Set to false for data that is not continuous (the chart then moves only on [push]). */
    var autoAdvance = true

    // One entry per time bucket: lowest, highest and most recent sample.
    private val low = FloatArray(AppConfig.GRAPH_POINTS)
    private val high = FloatArray(AppConfig.GRAPH_POINTS)
    private val last = FloatArray(AppConfig.GRAPH_POINTS)
    private val size = AppConfig.GRAPH_POINTS
    private var head = 0
    private var count = 0
    private var startBucket = 0L
    private var lastBucket = 0L

    /** True while the newest bucket only repeats the previous value (no real sample yet). */
    private var carried = false
    private val path = Path()
    private val pad = Ui.pxF(context, R.dimen.space_s)
    private val refresher = Runnable { refresh() }

    private val tickValues = FloatArray(MAX_TICKS + 2)
    private val tickLabels = arrayOfNulls<String>(MAX_TICKS + 2)
    private var tickCount = 0
    private var axisLo = Float.NaN
    private var axisHi = Float.NaN
    private var gutter = 0f

    // Time labels are cached per tick so a scrolling axis creates one string per new tick.
    private val timeKeys = LongArray(TIME_CACHE) { -1L }
    private val timeTexts = arrayOfNulls<String>(TIME_CACHE)
    private val timeWidths = FloatArray(TIME_CACHE)
    private val secondsUnit = context.getString(R.string.unit_second)
    private val bucketsPerTick = TIME_TICK_SECONDS * 1000L / AppConfig.GRAPH_BUCKET_MS

    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = Ui.pxF(context, R.dimen.stroke)
        strokeJoin = Paint.Join.ROUND
        color = Ui.accent(context)
    }
    private val grid = Paint().apply {
        style = Paint.Style.STROKE
        strokeWidth = Ui.pxF(context, R.dimen.stroke_thin)
        color = context.getColor(R.color.outline)
    }
    private val label = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = Ui.pxF(context, R.dimen.text_axis)
        color = context.getColor(R.color.on_surface_variant)
    }
    private val peakLabel = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = Ui.pxF(context, R.dimen.text_caption)
        typeface = Typeface.DEFAULT_BOLD
        color = context.getColor(R.color.on_surface)
    }
    private val peakDot = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Ui.accent(context)
    }
    private var peakValue = Float.NaN
    private var peakStep = Float.NaN
    private var peakText = ""
    private var peakWidth = 0f

    init {
        background = Ui.rounded(context, context.getColor(R.color.surface))
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    private fun nowBucket(): Long = SystemClock.elapsedRealtime() / AppConfig.GRAPH_BUCKET_MS

    private fun newest(): Int = (head - 1 + size) % size

    fun push(v: Float) {
        if (v.isNaN() || v.isInfinite()) return
        val bucket = nowBucket()
        if (count == 0) {
            startBucket = bucket
            lastBucket = bucket
            append(v)
        } else if (bucket <= lastBucket) {
            val i = newest()
            if (carried) {
                // The bucket so far only repeated the previous reading; a real one replaces it.
                low[i] = v
                high[i] = v
            } else {
                low[i] = min(low[i], v)
                high[i] = max(high[i], v)
            }
            last[i] = v
        } else {
            advanceTo(bucket - 1)
            append(v)
            lastBucket = bucket
        }
        carried = false
        invalidate()
    }

    /** Fills every bucket up to [bucket] with the last value, so time keeps moving. */
    private fun advanceTo(bucket: Long) {
        if (count == 0 || bucket <= lastBucket) return
        val previous = last[newest()]
        var gap = min(bucket - lastBucket, size.toLong()).toInt()
        while (gap > 0) {
            append(previous)
            gap--
        }
        lastBucket = bucket
        carried = true
    }

    private fun append(v: Float) {
        low[head] = v
        high[head] = v
        last[head] = v
        head = (head + 1) % size
        if (count < size) count++
    }

    fun clear() {
        head = 0
        count = 0
        carried = false
        invalidate()
    }

    // ---- self refresh: only while the view is attached and its window is visible ----------------
    private fun refresh() {
        if (autoAdvance && count > 0) {
            advanceTo(nowBucket())
            invalidate()
        }
        schedule()
    }

    private fun schedule() {
        removeCallbacks(refresher)
        if (isAttachedToWindow && windowVisibility == VISIBLE) postDelayed(refresher, AppConfig.GRAPH_BUCKET_MS)
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        schedule()
    }

    override fun onDetachedFromWindow() {
        removeCallbacks(refresher)
        super.onDetachedFromWindow()
    }

    override fun onWindowVisibilityChanged(visibility: Int) {
        super.onWindowVisibilityChanged(visibility)
        schedule()
    }

    private fun rebuildAxis(lo: Float, hi: Float, step: Float) {
        axisLo = lo
        axisHi = hi
        val decimals = Axis.decimals(step)
        val first = Axis.ceilTo(lo, step)
        var n = 0
        var widest = 0f
        while (n < tickValues.size) {
            val v = first + n * step
            if (v > hi + step * 0.001f) break
            val text = Ui.num(context, v, decimals)
            tickValues[n] = v
            tickLabels[n] = text
            widest = max(widest, label.measureText(text))
            n++
        }
        tickCount = n
        gutter = widest
    }

    /** Index into the label cache for time tick [k] (k * TIME_TICK_SECONDS seconds after the start). */
    private fun timeSlot(k: Long): Int {
        val slot = (k % TIME_CACHE).toInt()
        if (timeKeys[slot] != k) {
            val seconds = k * TIME_TICK_SECONDS
            val text = if (seconds < MINUTES_FROM) "$seconds $secondsUnit"
            else (seconds / 60).toString() + ":" + (seconds % 60).toString().padStart(2, '0')
            timeKeys[slot] = k
            timeTexts[slot] = text
            timeWidths[slot] = label.measureText(text)
        }
        return slot
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        var lo = fixedMin
        var hi = fixedMax
        if (lo.isNaN() || hi.isNaN()) {
            var dataLo = Float.MAX_VALUE
            var dataHi = -Float.MAX_VALUE
            for (i in 0 until count) {
                dataLo = min(dataLo, low[i])
                dataHi = max(dataHi, high[i])
            }
            if (count == 0) {
                dataLo = if (fixedMin.isNaN()) 0f else fixedMin
                dataHi = dataLo + minSpan
            }
            if (lo.isNaN()) lo = dataLo
            if (hi.isNaN()) hi = dataHi
            if (hi - lo < minSpan) {
                if (fixedMin.isNaN() && fixedMax.isNaN()) {
                    val mid = (hi + lo) / 2f
                    lo = mid - minSpan / 2f
                    hi = mid + minSpan / 2f
                } else if (fixedMax.isNaN()) {
                    hi = lo + minSpan
                } else {
                    lo = hi - minSpan
                }
            }
        }
        if (hi <= lo) return
        val step = Axis.niceStep(hi - lo, MAX_TICKS)
        if (fixedMin.isNaN()) lo = Axis.floorTo(lo, step)
        if (fixedMax.isNaN()) hi = Axis.ceilTo(hi, step)
        if (lo != axisLo || hi != axisHi) rebuildAxis(lo, hi, step)
        val span = hi - lo

        val left = pad + gutter + pad / 2f
        val right = width - pad * 1.5f
        // Headroom above the top of the scale: the peak label always fits above its point,
        // even when the point sits on the highest grid line.
        val top = pad + peakLabel.textSize + pad
        val bottom = height - pad - label.textSize - pad / 2f
        if (right <= left || bottom <= top) return
        val stepX = (right - left) / size

        // Value axis: one grid line and label per tick.
        label.textAlign = Paint.Align.RIGHT
        for (i in 0 until tickCount) {
            val y = bottom - (tickValues[i] - lo) / span * (bottom - top)
            canvas.drawLine(left, y, right, y, grid)
            val text = tickLabels[i]
            if (text != null) canvas.drawText(text, left - pad / 2f, y + label.textSize / 3f, label)
        }

        // Time axis. Until the chart is full it shows 0..window; afterwards it scrolls.
        val firstVisible = if (count == 0) 0L else max(startBucket, lastBucket - (size - 1))
        val origin = if (count == 0) 0L else startBucket
        val labelY = height - pad
        label.textAlign = Paint.Align.LEFT
        var k = (firstVisible - origin + bucketsPerTick - 1) / bucketsPerTick
        while (true) {
            val offset = origin + k * bucketsPerTick - firstVisible
            if (offset > size) break
            val x = left + offset * stepX
            canvas.drawLine(x, top, x, bottom, grid)
            val slot = timeSlot(k)
            val text = timeTexts[slot]
            if (text != null) {
                // Centre the label under its tick but keep it inside the plot.
                val start = (x - timeWidths[slot] / 2f).coerceIn(left, max(left, right - timeWidths[slot]))
                canvas.drawText(text, start, labelY, label)
            }
            k++
        }
        if (unit.isNotEmpty()) canvas.drawText(unit, left, pad + label.textSize, label)

        if (count == 0) return
        val oldest = lastBucket - (count - 1)
        val firstX = left + (oldest - firstVisible) * stepX
        val start = (head - count + size) % size
        val scale = (bottom - top) / span
        path.rewind()
        var peak = -Float.MAX_VALUE
        var peakX = 0f
        for (i in 0 until count) {
            val index = (start + i) % size
            val x = firstX + i * stepX
            val yHigh = bottom - (high[index] - lo).coerceIn(0f, span) * scale
            val yLow = bottom - (low[index] - lo).coerceIn(0f, span) * scale
            // Draw through both extremes of the bucket, ending on the side of its latest sample.
            val endsHigh = last[index] - low[index] >= high[index] - last[index]
            val firstY = if (endsHigh) yLow else yHigh
            val secondY = if (endsHigh) yHigh else yLow
            if (i == 0) path.moveTo(x, firstY) else path.lineTo(x, firstY)
            if (secondY != firstY) path.lineTo(x, secondY)
            // ">=" picks the most recent of equal maxima.
            if (high[index] >= peak) {
                peak = high[index]
                peakX = x
            }
        }
        canvas.drawPath(path, line)

        // The highest value on screen: a dot on the line and its number above it.
        if (peak != peakValue || step != peakStep) {
            peakValue = peak
            peakStep = step
            peakText = Ui.num(context, peak, if (step >= 1f) 0 else min(Axis.decimals(step) + 1, 3))
            peakWidth = peakLabel.measureText(peakText)
        }
        val peakY = bottom - (peak - lo).coerceIn(0f, span) * scale
        canvas.drawCircle(peakX, peakY, pad * 0.45f, peakDot)
        val textX = (peakX - peakWidth / 2f).coerceIn(left, max(left, right - peakWidth))
        canvas.drawText(peakText, textX, peakY - pad * 0.8f, peakLabel)
    }

    private companion object {
        const val MAX_TICKS = 5
        const val TIME_TICK_SECONDS = 15L
        const val TIME_CACHE = 8

        /** Elapsed times from here on are shown as minutes:seconds instead of seconds. */
        const val MINUTES_FROM = 600L
    }
}
