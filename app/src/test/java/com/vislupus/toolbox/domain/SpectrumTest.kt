package com.vislupus.toolbox.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.sin

class SpectrumTest {
    private fun sine(n: Int, cyclesPerBlock: Double, amplitude: Float): FloatArray =
        FloatArray(n) { (amplitude * sin(2.0 * Math.PI * cyclesPerBlock * it / n)).toFloat() }

    @Test
    fun sineOnABinHasOnePeakOfTheExpectedHeight() {
        val n = 1024
        val out = FloatArray(n / 2)
        Fft(n).magnitudes(sine(n, 64.0, 1000f), out)
        assertEquals(1000f * n / 2, out[64], 50f)
        for (i in out.indices) if (i != 64) assertTrue("bin $i = ${out[i]}", out[i] < 5f)
    }

    @Test
    fun transformIsRepeatableAndLinear() {
        val n = 256
        val fft = Fft(n)
        val a = FloatArray(n / 2)
        val b = FloatArray(n / 2)
        val input = FloatArray(n) { sine(n, 10.0, 300f)[it] + sine(n, 40.0, 100f)[it] }
        fft.magnitudes(input, a)
        fft.magnitudes(input, b)
        for (i in a.indices) assertEquals(a[i], b[i], 0f)
        assertEquals(300f * n / 2, a[10], 20f)
        assertEquals(100f * n / 2, a[40], 20f)
        // A constant signal lands entirely in bin 0.
        fft.magnitudes(FloatArray(n) { 5f }, a)
        assertEquals(5f * n, a[0], 1f)
        assertTrue(a[1] < 0.01f)
    }

    @Test(expected = IllegalArgumentException::class)
    fun sizeMustBeAPowerOfTwo() {
        Fft(1000)
    }

    @Test
    fun peakOfAWindowedToneIsFoundBetweenBins() {
        val rate = 44100
        val n = 4096
        val frequency = 1000.0
        val window = Spectrum.hann(n)
        val input = FloatArray(n) { (20000.0 * sin(2.0 * Math.PI * frequency * it / rate)).toFloat() * window[it] }
        val out = FloatArray(n / 2)
        Fft(n).magnitudes(input, out)
        val bin = Spectrum.strongestBin(out, 40f, 16000f, rate, n)
        val refined = Spectrum.refinePeak(out, bin)
        assertEquals(1000f, Spectrum.binFrequency(refined, rate, n), 3f)
        // 20000 of 32768 full scale is about -4.3 dB.
        assertEquals(-4.3f, Spectrum.levelDb(out[bin], n), 1.5f)
        assertEquals(-1, Spectrum.strongestBin(FloatArray(n / 2), 40f, 16000f, rate, n))
    }

    @Test
    fun bandsAreLogSpacedAndPickUpTheTone() {
        val rate = 44100
        val n = 4096
        val edges = Spectrum.bandEdges(48, 40f, 16000f)
        assertEquals(49, edges.size)
        assertEquals(40f, edges[0], 1e-3f)
        assertEquals(16000f, edges[48], 1f)
        assertEquals(edges[1] / edges[0], edges[40] / edges[39], 1e-3f)

        val window = Spectrum.hann(n)
        val input = FloatArray(n) { (32767.0 * sin(2.0 * Math.PI * 1000.0 * it / rate)).toFloat() * window[it] }
        val magnitudes = FloatArray(n / 2)
        Fft(n).magnitudes(input, magnitudes)
        val levels = FloatArray(48)
        Spectrum.bandLevels(magnitudes, edges, rate, n, levels)
        val loudest = levels.indices.maxByOrNull { levels[it] }!!
        assertTrue(edges[loudest] <= 1000f && 1000f <= edges[loudest + 1])
        assertEquals(0f, levels[loudest], 1.5f)
        assertTrue(levels[0] < -60f)
        assertTrue(levels[47] < -60f)
    }

    @Test
    fun hannWindow() {
        val w = Spectrum.hann(8)
        assertEquals(0f, w[0], 1e-6f)
        assertEquals(1f, w[4], 1e-6f)
        assertEquals(0.5f, w.average().toFloat(), 1e-6f)
    }

    @Test
    fun notes() {
        assertEquals("A4", Pitch.nearest(440f).toString())
        assertEquals(0, Pitch.nearest(440f)!!.cents)
        assertEquals("C4", Pitch.nearest(261.63f).toString())
        assertEquals("E2", Pitch.nearest(82.41f).toString())
        assertEquals("A♯4", Pitch.nearest(466.16f).toString())
        assertEquals("C8", Pitch.nearest(4186f).toString())
        val sharp = Pitch.nearest(445f)!!
        assertEquals("A", sharp.name)
        assertEquals(20, sharp.cents)
        assertEquals(-20, Pitch.nearest(435f)!!.cents)
        assertNull(Pitch.nearest(5f))
        assertNull(Pitch.nearest(Float.NaN))
    }
}
