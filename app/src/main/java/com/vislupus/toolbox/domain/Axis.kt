package com.vislupus.toolbox.domain

import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow

/** Helpers for chart axes and gauges. */
object Axis {
    /** A "nice" tick distance (1, 2 or 5 times a power of ten) giving at most [maxTicks] intervals. */
    fun niceStep(span: Float, maxTicks: Int): Float {
        if (span <= 0f || span.isNaN() || span.isInfinite() || maxTicks < 1) return 1f
        val raw = span / maxTicks
        val magnitude = 10.0.pow(floor(log10(raw.toDouble())))
        val normalized = raw / magnitude
        val nice = when {
            // The small tolerance absorbs float rounding, e.g. 1 / 5 landing just above 2 x 0.1.
            normalized <= 1.0 + 1e-4 -> 1.0
            normalized <= 2.0 + 1e-4 -> 2.0
            normalized <= 5.0 + 1e-4 -> 5.0
            else -> 10.0
        }
        return (nice * magnitude).toFloat()
    }

    /** Decimals needed to print multiples of [step] without losing the step. */
    fun decimals(step: Float): Int {
        if (step >= 1f || step <= 0f) return 0
        return ceil(-log10(step.toDouble()) - 1e-6).toInt().coerceIn(0, 3)
    }

    /** Largest multiple of [step] that is not above [value]. */
    fun floorTo(value: Float, step: Float): Float = (floor((value / step).toDouble() + 1e-6) * step).toFloat()

    /** Smallest multiple of [step] that is not below [value]. */
    fun ceilTo(value: Float, step: Float): Float = (ceil((value / step).toDouble() - 1e-6) * step).toFloat()

    /** Position of [value] between [min] and [max] as 0..1. */
    fun fraction(value: Float, min: Float, max: Float): Float {
        if (value.isNaN() || max <= min) return 0f
        return ((value - min) / (max - min)).coerceIn(0f, 1f)
    }

    /** Logarithmic position of [value] between 1 and [max] as 0..1; values below 1 give 0. */
    fun logFraction(value: Float, max: Float): Float {
        if (value.isNaN() || value <= 1f || max <= 1f) return 0f
        return (log10(value.toDouble()) / log10(max.toDouble())).toFloat().coerceIn(0f, 1f)
    }
}
