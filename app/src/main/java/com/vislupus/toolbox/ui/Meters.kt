package com.vislupus.toolbox.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.view.View
import com.vislupus.toolbox.R
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/** Arc gauge with the reading in its centre. [show] takes the text and the fill as 0..1. */
class GaugeView(context: Context, private val unit: String) : View(context) {
    private var text = context.getString(R.string.no_value)
    private var fraction = 0f

    private val stroke = Ui.pxF(context, R.dimen.gauge_stroke)
    private val track = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeWidth = stroke
        color = context.getColor(R.color.surface_variant)
    }
    private val progress = Paint(track).apply { color = Ui.accent(context) }
    private val valuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.DEFAULT_BOLD
        textSize = Ui.pxF(context, R.dimen.text_gauge)
        color = context.getColor(R.color.on_surface)
    }
    private val unitPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        textSize = Ui.pxF(context, R.dimen.text_body)
        color = context.getColor(R.color.on_surface_variant)
    }
    private val oval = RectF()

    /** Colour of the reading and of the filled arc, e.g. to signal an alert. */
    fun setColors(valueColor: Int, arcColor: Int) {
        if (valuePaint.color == valueColor && progress.color == arcColor) return
        valuePaint.color = valueColor
        progress.color = arcColor
        invalidate()
    }

    fun show(text: String, fraction: Float) {
        val clamped = if (fraction.isNaN()) 0f else fraction.coerceIn(0f, 1f)
        if (text == this.text && clamped == this.fraction) return
        this.text = text
        this.fraction = clamped
        contentDescription = "$text $unit"
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        // The arc spans 240 degrees, so it needs 1.5 radii of height.
        val radius = min((height - stroke) / 1.5f, (width - stroke) / 2f)
        if (radius <= stroke) return
        val cx = width / 2f
        val cy = stroke / 2f + radius
        oval.set(cx - radius, cy - radius, cx + radius, cy + radius)
        canvas.drawArc(oval, START_ANGLE, SWEEP_ANGLE, false, track)
        if (fraction > 0f) canvas.drawArc(oval, START_ANGLE, SWEEP_ANGLE * fraction, false, progress)

        val room = (radius - stroke) * 1.7f
        val wide = valuePaint.measureText(text)
        val baseline = cy + valuePaint.textSize * 0.3f
        if (wide > room) {
            val scale = room / wide
            canvas.save()
            canvas.scale(scale, scale, cx, cy)
            canvas.drawText(text, cx, baseline, valuePaint)
            canvas.restore()
        } else {
            canvas.drawText(text, cx, baseline, valuePaint)
        }
        canvas.drawText(unit, cx, baseline + unitPaint.textSize * 1.5f, unitPaint)
    }

    private companion object {
        const val START_ANGLE = 150f
        const val SWEEP_ANGLE = 240f
    }
}

/**
 * Radar-style plot: labelled rings around the phone in the centre and one dot per item.
 * The view is always square (as tall as it is wide), with rounded corners. Only the distance from the centre
 * carries information; the direction of a transmitter is not known, so each item gets a
 * fixed angle of its own, nudged where needed so that captions do not overlap.
 */
class RadarView(context: Context) : View(context) {
    /** [radius] is 0..1 of the outer ring, [angle] in degrees clockwise from the top. */
    class Blip(val radius: Float, val angle: Float, val label: String, val strong: Boolean)

    /** A blip with its final position; [labelX] is NaN when no free spot was found for the caption. */
    private class Placed(val blip: Blip, val x: Float, val y: Float, val labelX: Float, val labelY: Float)

    private var blips: List<Blip> = emptyList()
    private var rings: Array<String> = emptyArray()
    private val placed = ArrayList<Placed>()
    private val taken = ArrayList<RectF>()
    private var dirty = true

    private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = Ui.pxF(context, R.dimen.stroke_thin)
        color = context.getColor(R.color.outline)
    }
    private val dot = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeWidth = Ui.pxF(context, R.dimen.stroke) }
    private val label = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = Ui.pxF(context, R.dimen.text_axis)
        color = context.getColor(R.color.on_surface_variant)
    }
    private val name = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = Ui.pxF(context, R.dimen.text_caption)
        color = context.getColor(R.color.on_surface)
    }
    private val accent = Ui.accent(context)
    private val muted = context.getColor(R.color.on_surface_variant)
    private val unit = Ui.pxF(context, R.dimen.space_s)

    init {
        background = Ui.rounded(context, context.getColor(R.color.surface))
    }

    /** Ring captions from the innermost to the outermost; rings are evenly spaced. */
    fun setRings(labels: Array<String>) {
        rings = labels
        dirty = true
        invalidate()
    }

    fun show(items: List<Blip>) {
        blips = items
        dirty = true
        invalidate()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val side = getDefaultSize(suggestedMinimumWidth, widthMeasureSpec)
        setMeasuredDimension(side, side)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        dirty = true
    }

    private fun outerRadius(): Float = min(width, height) / 2f - unit * 2.5f

    /** Chooses a spot for every dot and caption. Runs only when the items or the size change. */
    private fun arrange() {
        dirty = false
        placed.clear()
        taken.clear()
        val cx = width / 2f
        val cy = height / 2f
        val outer = outerRadius()
        if (outer <= 0f) return
        // Reserved areas: the centre mark and the ring captions.
        taken.add(RectF(cx - unit, cy - unit, cx + unit, cy + unit))
        for (i in rings.indices) {
            val r = outer * (i + 1) / rings.size
            val top = cy - r + label.textSize * 0.2f
            taken.add(RectF(cx, top, cx + unit + label.measureText(rings[i]), top + label.textSize * 1.2f))
        }
        for (blip in blips) {
            var spot: Placed? = null
            for (offset in ANGLE_OFFSETS) {
                spot = tryPlace(blip, blip.angle + offset, cx, cy, outer)
                if (spot != null) break
            }
            if (spot == null) {
                // No room for the caption anywhere near: keep the dot where it belongs, unlabelled.
                val rad = Math.toRadians(blip.angle.toDouble())
                val r = blip.radius.coerceIn(0f, 1f) * outer
                val x = cx + sin(rad).toFloat() * r
                val y = cy - cos(rad).toFloat() * r
                taken.add(RectF(x - unit, y - unit, x + unit, y + unit))
                spot = Placed(blip, x, y, Float.NaN, Float.NaN)
            }
            placed.add(spot)
        }
    }

    private fun tryPlace(blip: Blip, angle: Float, cx: Float, cy: Float, outer: Float): Placed? {
        val rad = Math.toRadians(angle.toDouble())
        val r = blip.radius.coerceIn(0f, 1f) * outer
        val x = cx + sin(rad).toFloat() * r
        val y = cy - cos(rad).toFloat() * r
        val dotBox = RectF(x - unit, y - unit, x + unit, y + unit)
        if (!isFree(dotBox)) return null
        val wide = name.measureText(blip.label)
        val half = name.textSize * 0.65f
        // Prefer the side facing the centre, then the outer side.
        val inner = if (x > cx) x - unit * 1.3f - wide else x + unit * 1.3f
        val outerSide = if (x > cx) x + unit * 1.3f else x - unit * 1.3f - wide
        for (start in floatArrayOf(inner, outerSide)) {
            val box = RectF(start, y - half, start + wide, y + half)
            if (box.left < unit / 2f || box.right > width - unit / 2f || box.top < 0f || box.bottom > height) continue
            if (!isFree(box)) continue
            taken.add(dotBox)
            taken.add(box)
            return Placed(blip, x, y, start, y + name.textSize / 3f)
        }
        return null
    }

    private fun isFree(box: RectF): Boolean {
        for (other in taken) if (RectF.intersects(other, box)) return false
        return true
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (dirty) arrange()
        val cx = width / 2f
        val cy = height / 2f
        val outer = outerRadius()
        if (outer <= 0f || rings.isEmpty()) return

        canvas.drawLine(cx - outer, cy, cx + outer, cy, ring)
        canvas.drawLine(cx, cy - outer, cx, cy + outer, ring)
        for (i in rings.indices) {
            val r = outer * (i + 1) / rings.size
            canvas.drawCircle(cx, cy, r, ring)
            canvas.drawText(rings[i], cx + unit / 2f, cy - r + label.textSize * 1.1f, label)
        }
        dot.style = Paint.Style.FILL
        dot.color = accent
        canvas.drawCircle(cx, cy, unit * 0.5f, dot)

        for (item in placed) {
            dot.color = if (item.blip.strong) accent else muted
            dot.style = if (item.blip.strong) Paint.Style.FILL else Paint.Style.STROKE
            canvas.drawCircle(item.x, item.y, unit * 0.7f, dot)
            if (!item.labelX.isNaN()) canvas.drawText(item.blip.label, item.labelX, item.labelY, name)
        }
    }

    private companion object {
        /** Angle nudges tried in turn, in degrees, when a caption would overlap another. */
        val ANGLE_OFFSETS = floatArrayOf(0f, 20f, -20f, 40f, -40f, 60f, -60f, 85f, -85f, 110f, -110f, 140f, -140f, 180f)
    }
}

/**
 * Keeps radar items on screen for a short while after they were last reported. Radio scans
 * regularly miss a transmitter for a cycle or return nothing at all; without this the dots
 * would flicker or vanish between updates.
 */
class RadarMemory(private val holdMs: Long) {
    private class Entry(var blip: RadarView.Blip, var seen: Long)

    private val entries = LinkedHashMap<String, Entry>()

    /** Records what is visible at time [now] and returns everything still worth showing. */
    fun update(now: Long, keys: List<String>, blips: List<RadarView.Blip>, limit: Int): List<RadarView.Blip> {
        for (i in keys.indices) {
            val known = entries[keys[i]]
            if (known == null) {
                entries[keys[i]] = Entry(blips[i], now)
            } else {
                known.blip = blips[i]
                known.seen = now
            }
        }
        val result = ArrayList<RadarView.Blip>()
        val iterator = entries.values.iterator()
        while (iterator.hasNext()) {
            val entry = iterator.next()
            if (now - entry.seen > holdMs) iterator.remove() else if (result.size < limit) result.add(entry.blip)
        }
        return result
    }

    fun clear() = entries.clear()
}
