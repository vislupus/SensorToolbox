package com.vislupus.toolbox.domain

import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Radix-2 fast Fourier transform for real input of a fixed [size] (a power of two).
 * Tables and work arrays are allocated once, so repeated transforms create no garbage.
 */
class Fft(val size: Int) {
    private val cosTable = FloatArray(size / 2)
    private val sinTable = FloatArray(size / 2)
    private val reversed = IntArray(size)
    private val re = FloatArray(size)
    private val im = FloatArray(size)

    init {
        require(size >= 2 && size and (size - 1) == 0) { "size must be a power of two" }
        for (i in 0 until size / 2) {
            val angle = 2.0 * Math.PI * i / size
            cosTable[i] = cos(angle).toFloat()
            sinTable[i] = sin(angle).toFloat()
        }
        var bits = 0
        while (1 shl bits < size) bits++
        for (i in 0 until size) {
            var r = 0
            for (b in 0 until bits) if (i and (1 shl b) != 0) r = r or (1 shl (bits - 1 - b))
            reversed[i] = r
        }
    }

    /**
     * Writes the magnitude of each frequency bin 0..size/2-1 of [input] into [out].
     * A full-scale sine of amplitude A that falls exactly on a bin gives A * size / 2.
     */
    fun magnitudes(input: FloatArray, out: FloatArray) {
        for (i in 0 until size) {
            re[reversed[i]] = input[i]
            im[i] = 0f
        }
        var half = 1
        while (half < size) {
            val step = size / (half * 2)
            var start = 0
            while (start < size) {
                for (k in 0 until half) {
                    val wr = cosTable[k * step]
                    val wi = -sinTable[k * step]
                    val a = start + k
                    val b = a + half
                    val tr = re[b] * wr - im[b] * wi
                    val ti = re[b] * wi + im[b] * wr
                    re[b] = re[a] - tr
                    im[b] = im[a] - ti
                    re[a] += tr
                    im[a] += ti
                }
                start += half * 2
            }
            half *= 2
        }
        for (i in 0 until size / 2) out[i] = sqrt(re[i] * re[i] + im[i] * im[i])
    }
}

/** Helpers for turning FFT output into a displayed spectrum. */
object Spectrum {
    /** Hann window of length [n]; its mean value (coherent gain) is 0.5. */
    fun hann(n: Int): FloatArray = FloatArray(n) { (0.5 - 0.5 * cos(2.0 * Math.PI * it / n)).toFloat() }

    /** Centre frequency of FFT bin [bin]. */
    fun binFrequency(bin: Float, sampleRate: Int, fftSize: Int): Float = bin * sampleRate / fftSize

    /** [count] + 1 logarithmically spaced band edges from [minHz] to [maxHz]. */
    fun bandEdges(count: Int, minHz: Float, maxHz: Float): FloatArray {
        val ratio = (maxHz / minHz).toDouble()
        return FloatArray(count + 1) { (minHz * ratio.pow(it.toDouble() / count)).toFloat() }
    }

    /**
     * Level of each band in dB relative to a full-scale sine: the strongest bin inside the band,
     * or the nearest bin for bands narrower than one bin. [magnitudes] are from a Hann-windowed
     * block of 16-bit samples.
     */
    fun bandLevels(magnitudes: FloatArray, edges: FloatArray, sampleRate: Int, fftSize: Int, out: FloatArray) {
        // Full-scale sine through a Hann window peaks at 32768 * size / 2 * 0.5.
        val reference = 32768.0 * fftSize / 4.0
        val last = magnitudes.size - 1
        for (band in 0 until edges.size - 1) {
            var from = Math.ceil(edges[band].toDouble() * fftSize / sampleRate).toInt()
            var to = floor(edges[band + 1].toDouble() * fftSize / sampleRate).toInt()
            if (to < from) {
                val centre = (edges[band] + edges[band + 1]) / 2f * fftSize / sampleRate
                from = centre.roundToInt()
                to = from
            }
            from = from.coerceIn(1, last)
            to = to.coerceIn(from, last)
            var peak = 0f
            for (i in from..to) if (magnitudes[i] > peak) peak = magnitudes[i]
            out[band] = if (peak <= 0f) FLOOR_DB else maxOf(FLOOR_DB, (20.0 * log10(peak / reference)).toFloat())
        }
    }

    /** Index of the strongest bin between the two frequencies, or -1 when the range is empty. */
    fun strongestBin(magnitudes: FloatArray, minHz: Float, maxHz: Float, sampleRate: Int, fftSize: Int): Int {
        val from = Math.ceil(minHz.toDouble() * fftSize / sampleRate).toInt().coerceAtLeast(1)
        val to = floor(maxHz.toDouble() * fftSize / sampleRate).toInt().coerceAtMost(magnitudes.size - 2)
        var best = -1
        var peak = 0f
        for (i in from..to) {
            if (magnitudes[i] > peak) {
                peak = magnitudes[i]
                best = i
            }
        }
        return best
    }

    /**
     * Refines a peak at [bin] by fitting a parabola through it and its neighbours; returns
     * the fractional bin position.
     */
    fun refinePeak(magnitudes: FloatArray, bin: Int): Float {
        if (bin <= 0 || bin >= magnitudes.size - 1) return bin.toFloat()
        val a = magnitudes[bin - 1]
        val b = magnitudes[bin]
        val c = magnitudes[bin + 1]
        val denominator = a - 2f * b + c
        if (denominator == 0f) return bin.toFloat()
        return bin + (0.5f * (a - c) / denominator).coerceIn(-0.5f, 0.5f)
    }

    /** Level in dB relative to a full-scale sine for one Hann-windowed bin magnitude. */
    fun levelDb(magnitude: Float, fftSize: Int): Float =
        if (magnitude <= 0f) FLOOR_DB else maxOf(FLOOR_DB, (20.0 * log10(magnitude / (32768.0 * fftSize / 4.0))).toFloat())

    const val FLOOR_DB = -120f
}

/** Musical pitch nearest to a frequency (equal temperament, A4 = 440 Hz). */
object Pitch {
    private val NAMES = arrayOf("C", "C♯", "D", "D♯", "E", "F", "F♯", "G", "G♯", "A", "A♯", "B")

    class Note(val name: String, val octave: Int, val cents: Int) {
        override fun toString(): String = name + octave
    }

    fun nearest(frequencyHz: Float): Note? {
        if (frequencyHz.isNaN() || frequencyHz < 16f || frequencyHz > 20000f) return null
        val midi = 69.0 + 12.0 * Math.log(frequencyHz / 440.0) / Math.log(2.0)
        val rounded = Math.round(midi).toInt()
        val cents = Math.round((midi - rounded) * 100.0).toInt()
        return Note(NAMES[Math.floorMod(rounded, 12)], Math.floorDiv(rounded, 12) - 1, cents)
    }
}
