package com.vislupus.toolbox.tools

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.view.MotionEvent
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import com.vislupus.toolbox.MainActivity
import com.vislupus.toolbox.R
import com.vislupus.toolbox.config.AppConfig
import com.vislupus.toolbox.domain.snapToStep
import com.vislupus.toolbox.ui.Screen
import com.vislupus.toolbox.ui.Stepper
import com.vislupus.toolbox.ui.Ui

/**
 * On-screen ruler: millimetres on the left edge, inches on the right. Drag the marker to
 * read a length. The scale relies on the density the display reports, so a calibration
 * factor is provided for checking against a real ruler or a bank card (85.6 mm).
 */
class RulerScreen(host: MainActivity) : Screen(host) {
    private var factor = host.prefs.rulerFactor
    private lateinit var ruler: RulerView
    private lateinit var readout: TextView
    private lateinit var factorView: TextView

    override fun createView(): View {
        val col = Ui.column(host)
        val p = Ui.px(host, R.dimen.space_m)
        col.setPadding(p, p, p, p)

        readout = Ui.text(host, R.dimen.text_value_m, R.color.on_surface, bold = true, centered = true)
        ruler = RulerView(host) { mm -> showLength(mm) }
        ruler.contentDescription = str(R.string.ruler_hint)
        ruler.factor = factor

        val stepper = Stepper(host, R.string.calibration_factor) { direction ->
            factor = snapToStep(
                factor + direction * AppConfig.RULER_FACTOR_STEP, AppConfig.RULER_FACTOR_STEP,
                AppConfig.RULER_FACTOR_MIN, AppConfig.RULER_FACTOR_MAX
            )
            host.prefs.rulerFactor = factor
            ruler.factor = factor
            showFactor()
        }
        factorView = stepper.value
        showFactor()
        val hint = Ui.text(host, R.dimen.text_caption, R.color.on_surface_variant, centered = true)
        hint.setText(R.string.ruler_hint)

        col.addView(readout, LinearLayout.LayoutParams(Ui.MATCH, Ui.WRAP))
        col.addView(ruler, Ui.lp(Ui.MATCH, 0, 1f, top = Ui.px(host, R.dimen.space_s)))
        col.addView(stepper.view, Ui.lp(Ui.MATCH, Ui.WRAP, top = Ui.px(host, R.dimen.space_s)))
        col.addView(hint, LinearLayout.LayoutParams(Ui.MATCH, Ui.WRAP))
        showLength(0f)
        return col
    }

    private fun showFactor() {
        factorView.text = str(R.string.times) + Ui.num(host, factor, 3)
    }

    private fun showLength(mm: Float) {
        readout.text = host.getString(
            R.string.ruler_value, Ui.num(host, mm, 1), Ui.num(host, mm / MM_PER_INCH, 2)
        )
    }

    private class RulerView(context: Context, private val onLength: (Float) -> Unit) : View(context) {
        var factor = 1f
            set(value) {
                field = value
                notifyLength()
                invalidate()
            }

        private val origin = Ui.pxF(context, R.dimen.space_m)
        private var marker = origin
        private val tick = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            strokeWidth = Ui.pxF(context, R.dimen.stroke_thin)
            color = context.getColor(R.color.on_surface)
        }
        private val label = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = Ui.pxF(context, R.dimen.text_caption)
            color = context.getColor(R.color.on_surface_variant)
        }
        private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            strokeWidth = Ui.pxF(context, R.dimen.stroke)
            color = Ui.accent(context)
        }
        private val band = Paint().apply {
            style = Paint.Style.FILL
            color = Ui.accentSoft(context)
        }
        private val unit = Ui.pxF(context, R.dimen.space_s)

        init {
            background = Ui.rounded(context, context.getColor(R.color.surface))
        }

        private fun pxPerMm(): Float = resources.displayMetrics.ydpi / MM_PER_INCH * factor

        private fun notifyLength() {
            val scale = pxPerMm()
            if (scale > 0f) onLength(((marker - origin) / scale).coerceAtLeast(0f))
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val mm = pxPerMm()
            if (mm <= 0f) return
            val w = width.toFloat()
            val h = height.toFloat()

            // A very faint band from zero to the marker shows the length being read.
            if (marker > origin) canvas.drawRect(0f, origin, w, marker, band)

            // Millimetres, left edge.
            var i = 0
            while (true) {
                val y = origin + i * mm
                if (y > h) break
                val len = when {
                    i % 10 == 0 -> unit * 3f
                    i % 5 == 0 -> unit * 2f
                    else -> unit
                }
                canvas.drawLine(0f, y, len, y, tick)
                if (i % 10 == 0) canvas.drawText((i / 10).toString(), len + unit / 2f, y + label.textSize / 3f, label)
                i++
            }
            // Sixteenths of an inch, right edge.
            val sixteenth = mm * MM_PER_INCH / 16f
            i = 0
            while (true) {
                val y = origin + i * sixteenth
                if (y > h) break
                val len = when {
                    i % 16 == 0 -> unit * 3f
                    i % 8 == 0 -> unit * 2.25f
                    i % 4 == 0 -> unit * 1.5f
                    else -> unit * 0.75f
                }
                canvas.drawLine(w - len, y, w, y, tick)
                if (i % 16 == 0) {
                    val text = (i / 16).toString()
                    canvas.drawText(text, w - len - unit / 2f - label.measureText(text), y + label.textSize / 3f, label)
                }
                i++
            }
            canvas.drawLine(0f, marker, w, marker, line)
        }

        // The marker is also reported through the readout text, so TalkBack users get the value.
        @SuppressLint("ClickableViewAccessibility")
        override fun onTouchEvent(event: MotionEvent): Boolean {
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> {
                    parent?.requestDisallowInterceptTouchEvent(true)
                    marker = event.y.coerceIn(origin, height.toFloat())
                    notifyLength()
                    invalidate()
                    return true
                }
            }
            return super.onTouchEvent(event)
        }
    }

    private companion object {
        const val MM_PER_INCH = 25.4f
    }
}
