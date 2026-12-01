package com.vislupus.toolbox.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MeasureTest {
    @Test
    fun statsTrackMinMeanMaxAndIgnoreInvalidValues() {
        val s = Stats()
        assertTrue(s.mean.isNaN())
        s.add(2f)
        s.add(Float.NaN)
        s.add(Float.POSITIVE_INFINITY)
        s.add(-4f)
        s.add(8f)
        assertEquals(3, s.count)
        assertEquals(-4f, s.min, 0f)
        assertEquals(8f, s.max, 0f)
        assertEquals(2f, s.mean, 1e-6f)
        s.reset()
        assertEquals(0, s.count)
        assertTrue(s.min.isNaN() && s.max.isNaN())
    }

    @Test
    fun rmsOfKnownSignals() {
        assertEquals(0.0, SoundMath.rms(ShortArray(8), 8), 0.0)
        assertEquals(1000.0, SoundMath.rms(shortArrayOf(1000, -1000, 1000, -1000), 4), 1e-9)
        assertEquals(1000.0, SoundMath.rms(shortArrayOf(1000, -1000, 0, 0), 2), 1e-9)
        assertEquals(0.0, SoundMath.rms(shortArrayOf(5), 0), 0.0)
        assertEquals(5.0, SoundMath.rms(shortArrayOf(5), 99), 0.0)
    }

    @Test
    fun dbfsScale() {
        assertEquals(0f, SoundMath.dbfs(32768.0), 1e-4f)
        assertEquals(-6.0206f, SoundMath.dbfs(16384.0), 1e-3f)
        assertEquals(-20f, SoundMath.dbfs(3276.8), 1e-3f)
        assertEquals(SoundMath.FLOOR_DBFS, SoundMath.dbfs(0.0), 0f)
        assertEquals(SoundMath.FLOOR_DBFS, SoundMath.dbfs(1e-9), 0f)
    }

    @Test
    fun leqIsAnEnergyAverage() {
        val leq = SoundMath.Leq()
        assertTrue(leq.value.isNaN())
        leq.add(60f)
        leq.add(60f)
        assertEquals(60f, leq.value, 1e-4f)
        leq.reset()
        // One loud and one quiet interval: dominated by the loud one (70 dB - 3 dB).
        leq.add(70f)
        leq.add(0f)
        assertEquals(66.99f, leq.value, 0.01f)
    }

    @Test
    fun mmiClassesFollowTheTable() {
        fun cls(percentG: Float) = Mmi.classOf(percentG / 100f * Mmi.G)
        assertEquals("I", Mmi.LABELS[cls(0.1f)])
        assertEquals("II–III", Mmi.LABELS[cls(1.0f)])
        assertEquals("IV", Mmi.LABELS[cls(2.0f)])
        assertEquals("V", Mmi.LABELS[cls(5.0f)])
        assertEquals("VI", Mmi.LABELS[cls(10f)])
        assertEquals("VII", Mmi.LABELS[cls(20f)])
        assertEquals("VIII", Mmi.LABELS[cls(50f)])
        assertEquals("IX", Mmi.LABELS[cls(100f)])
        assertEquals("X+", Mmi.LABELS[cls(200f)])
        assertEquals(Mmi.classOf(3f), Mmi.classOf(-3f))
    }

    @Test
    fun anglesWrapCorrectly() {
        assertEquals(350f, Angles.normalize(-10f), 1e-4f)
        assertEquals(0f, Angles.normalize(360f), 1e-4f)
        assertEquals(10f, Angles.normalize(730f), 1e-4f)
        assertEquals(20f, Angles.difference(350f, 10f), 1e-4f)
        assertEquals(-20f, Angles.difference(10f, 350f), 1e-4f)
        assertEquals(180f, Angles.difference(0f, 180f), 1e-4f)
        assertEquals(180f, Angles.back(0f), 1e-4f)
        assertEquals(90f, Angles.back(270f), 1e-4f)
    }

    @Test
    fun smoothingCrossesNorthTheShortWay() {
        assertEquals(0f, Angles.smooth(350f, 10f, 0.5f), 1e-3f)
        assertEquals(355f, Angles.smooth(10f, 340f, 0.5f), 1e-3f)
        assertEquals(100f, Angles.smooth(100f, 200f, 0f), 1e-4f)
        assertEquals(200f, Angles.smooth(100f, 200f, 1f), 1e-3f)
    }

    @Test
    fun windRoseIndex() {
        assertEquals(0, Angles.windIndex(0f))
        assertEquals(0, Angles.windIndex(22.4f))
        assertEquals(1, Angles.windIndex(22.6f))
        assertEquals(2, Angles.windIndex(90f))
        assertEquals(4, Angles.windIndex(180f))
        assertEquals(7, Angles.windIndex(315f))
        assertEquals(0, Angles.windIndex(359f))
        assertEquals(0, Angles.windIndex(-5f))
    }

    @Test
    fun levelGeometry() {
        val g = 9.81f
        assertTrue(LevelMath.isFlat(0f, 0f, g, 0.75f))
        assertTrue(LevelMath.isFlat(0f, 0f, -g, 0.75f))
        assertFalse(LevelMath.isFlat(0f, g, 0f, 0.75f))
        assertFalse(LevelMath.isFlat(0f, 0f, 0f, 0.75f))
        assertEquals(0f, LevelMath.tiltX(0f, 0f, g), 1e-4f)
        assertEquals(45f, LevelMath.tiltX(g, 0f, g), 1e-3f)
        assertEquals(-45f, LevelMath.tiltY(0f, -g, g), 1e-3f)
        // Upright portrait, leaning 10 degrees: x = g sin(10), y = g cos(10).
        val x = (g * Math.sin(Math.toRadians(10.0))).toFloat()
        val y = (g * Math.cos(Math.toRadians(10.0))).toFloat()
        assertTrue(LevelMath.isPortraitEdge(x, y))
        assertEquals(10f, LevelMath.edgeDeviation(x, y), 1e-3f)
        assertEquals(10f, LevelMath.edgeDeviation(x, -y), 1e-3f)
        // Landscape, long edge down, leaning 10 degrees.
        assertFalse(LevelMath.isPortraitEdge(y, x))
        assertEquals(10f, LevelMath.edgeDeviation(y, x), 1e-3f)
        assertEquals(100f, LevelMath.slopePercent(45f), 1e-3f)
        assertEquals(0f, LevelMath.slopePercent(0f), 0f)
    }

    @Test
    fun speedUnits() {
        assertEquals(36f, SpeedUnits.fromMetersPerSecond(10f, "kmh"), 1e-4f)
        assertEquals(22.369f, SpeedUnits.fromMetersPerSecond(10f, "mph"), 1e-3f)
        assertEquals(19.438f, SpeedUnits.fromMetersPerSecond(10f, "kn"), 1e-3f)
        assertEquals(10f, SpeedUnits.fromMetersPerSecond(10f, "ms"), 0f)
        assertEquals(36f, SpeedUnits.fromMetersPerSecond(10f, "unknown"), 1e-4f)
        for (unit in listOf("kmh", "mph", "kn", "ms")) {
            val back = SpeedUnits.toMetersPerSecond(SpeedUnits.fromMetersPerSecond(7f, unit), unit)
            assertEquals(unit, 7f, back, 1e-4f)
        }
        assertEquals(1f, SpeedUnits.distance(1609.344f, "mph"), 1e-5f)
        assertEquals(1f, SpeedUnits.distance(1852f, "kn"), 1e-5f)
        assertEquals(1.5f, SpeedUnits.distance(1500f, "kmh"), 1e-5f)
        assertEquals("mi", SpeedUnits.distanceSymbol("mph"))
        assertEquals("ft", SpeedUnits.altitudeSymbol("mph"))
        assertEquals(328.084f, SpeedUnits.altitude(100f, "mph"), 1e-2f)
    }

    @Test
    fun lightUnits() {
        assertEquals(1f, LightUnits.footCandles(10.76391f), 1e-5f)
        assertEquals(92.903f, LightUnits.footCandles(1000f), 1e-2f)
        // EV 0 is 2.5 lx, and every doubling of light adds one EV.
        assertEquals(0f, LightUnits.ev100(2.5f), 1e-5f)
        assertEquals(1f, LightUnits.ev100(5f), 1e-5f)
        assertEquals(15f, LightUnits.ev100(81920f), 1e-4f)
        assertEquals(-1f, LightUnits.ev100(1.25f), 1e-5f)
        assertTrue(LightUnits.ev100(0f).isNaN())
        assertEquals(1000f, LightUnits.irradiance(120000f, 120f), 1e-3f)
        assertEquals(2000f, LightUnits.ppfd(108000f, 54f), 1e-3f)
        assertEquals(0f, LightUnits.ppfd(0f, 54f), 0f)
    }

    @Test
    fun wifiSignalMaths() {
        assertEquals(100, SignalMath.wifiQualityPercent(-50))
        assertEquals(100, SignalMath.wifiQualityPercent(-30))
        assertEquals(50, SignalMath.wifiQualityPercent(-75))
        assertEquals(0, SignalMath.wifiQualityPercent(-100))
        assertEquals(0, SignalMath.wifiQualityPercent(-127))
        assertEquals(4, SignalMath.wifiLevel(-55))
        assertEquals(3, SignalMath.wifiLevel(-65))
        assertEquals(2, SignalMath.wifiLevel(-75))
        assertEquals(1, SignalMath.wifiLevel(-90))
        assertEquals(0, SignalMath.wifiLevel(-100))
    }

    @Test
    fun wifiChannelsAndBands() {
        assertEquals(1, SignalMath.wifiChannel(2412))
        assertEquals(6, SignalMath.wifiChannel(2437))
        assertEquals(13, SignalMath.wifiChannel(2472))
        assertEquals(14, SignalMath.wifiChannel(2484))
        assertEquals(36, SignalMath.wifiChannel(5180))
        assertEquals(100, SignalMath.wifiChannel(5500))
        assertEquals(165, SignalMath.wifiChannel(5825))
        assertEquals(1, SignalMath.wifiChannel(5955))
        assertEquals(37, SignalMath.wifiChannel(6135))
        assertEquals(-1, SignalMath.wifiChannel(0))
        assertEquals(-1, SignalMath.wifiChannel(900))
        assertEquals("2.4", SignalMath.wifiBand(2437))
        assertEquals("5", SignalMath.wifiBand(5180))
        assertEquals("6", SignalMath.wifiBand(6135))
        assertEquals("", SignalMath.wifiBand(60480))
    }

    @Test
    fun signalHelpers() {
        // 192.168.1.10 as Android reports it (least significant byte first).
        assertEquals("192.168.1.10", SignalMath.ipv4(0x0A01A8C0))
        assertEquals("10.0.0.255", SignalMath.ipv4((255 shl 24) or 10))
        assertEquals("", SignalMath.ipv4(0))
        assertEquals("Home", SignalMath.cleanSsid("\"Home\""))
        assertEquals("Home", SignalMath.cleanSsid("Home"))
        assertEquals("", SignalMath.cleanSsid("<unknown ssid>"))
        assertEquals("", SignalMath.cleanSsid(null))
        assertEquals("\"", SignalMath.cleanSsid("\""))
        assertTrue(SignalMath.isValid(-95))
        assertFalse(SignalMath.isValid(Int.MAX_VALUE))
        assertFalse(SignalMath.isValid(Int.MIN_VALUE))
    }

    @Test
    fun mobileGenerations() {
        assertEquals("2G", SignalMath.generation(2))    // EDGE
        assertEquals("2G", SignalMath.generation(16))   // GSM
        assertEquals("3G", SignalMath.generation(3))    // UMTS
        assertEquals("3G", SignalMath.generation(15))   // HSPA+
        assertEquals("4G", SignalMath.generation(13))   // LTE
        assertEquals("5G", SignalMath.generation(20))   // NR
        assertEquals("", SignalMath.generation(0))      // unknown
        assertEquals("", SignalMath.generation(18))     // Wi-Fi calling
    }

    @Test
    fun batteryReadings() {
        // Microamperes on most phones, milliamperes on some.
        assertEquals(-350f, BatteryMath.currentMilliamps(-350000, 20000), 1e-3f)
        assertEquals(1200f, BatteryMath.currentMilliamps(1200000, 20000), 1e-3f)
        assertEquals(-350f, BatteryMath.currentMilliamps(-350, 20000), 0f)
        assertTrue(BatteryMath.currentMilliamps(Int.MIN_VALUE, 20000).isNaN())
        assertEquals(4.2f, BatteryMath.powerWatts(-1000f, 4200), 1e-5f)
        assertEquals(4.2f, BatteryMath.powerWatts(1000f, 4200), 1e-5f)
        assertTrue(BatteryMath.powerWatts(Float.NaN, 4200).isNaN())
        assertTrue(BatteryMath.powerWatts(500f, 0).isNaN())
    }

    @Test
    fun bluetoothDistance() {
        assertEquals(1f, RangeMath.bluetoothDistanceMeters(-59), 1e-4f)
        assertEquals(10f, RangeMath.bluetoothDistanceMeters(-79), 1e-3f)
        assertEquals(0.1f, RangeMath.bluetoothDistanceMeters(-39), 1e-4f)
        assertTrue(RangeMath.bluetoothDistanceMeters(-90) > RangeMath.bluetoothDistanceMeters(-70))
    }

    @Test
    fun stepCounting() {
        // First reading: the counter itself becomes the baseline.
        assertEquals(5000f, StepMath.baseline(5000f, StepMath.NO_BASE), 0f)
        // Later readings keep the stored baseline.
        assertEquals(5000f, StepMath.baseline(5400f, 5000f), 0f)
        assertEquals(400, StepMath.steps(5400f, 5000f))
        // After a restart the hardware counter begins again below the old baseline.
        assertEquals(0f, StepMath.baseline(120f, 5000f), 0f)
        assertEquals(120, StepMath.steps(120f, 0f))
        assertEquals(0, StepMath.steps(10f, 50f))
        assertEquals(750f, StepMath.distanceMeters(1000, 75f), 1e-3f)
        assertEquals(120f, StepMath.cadence(40f, 20000L), 1e-3f)
        assertEquals(0f, StepMath.cadence(40f, 0L), 0f)
    }

    @Test
    fun stepDetectorCountsWalkingAndIgnoresStillness() {
        // 50 Hz samples. Walking: gravity plus a 2 Hz swing of 3 m/s², i.e. two steps a second.
        var detector = StepDetector(1.2f, 0.4f, 280L)
        var steps = 0
        for (i in 0 until 500) {
            val t = i * 20L
            val magnitude = 9.81f + 3f * Math.sin(2.0 * Math.PI * 2.0 * t / 1000.0).toFloat()
            if (detector.onSample(magnitude, t)) steps++
        }
        assertTrue("walking steps = $steps", steps in 18..21)

        // Lying still with a little sensor noise: no steps.
        detector = StepDetector(1.2f, 0.4f, 280L)
        steps = 0
        for (i in 0 until 500) {
            val noise = if (i % 2 == 0) 0.05f else -0.05f
            if (detector.onSample(9.81f + noise, i * 20L)) steps++
        }
        assertEquals(0, steps)

        // Fast shaking (8 Hz) is limited by the minimum interval, not counted swing for swing.
        detector = StepDetector(1.2f, 0.4f, 280L)
        steps = 0
        for (i in 0 until 500) {
            val t = i * 20L
            if (detector.onSample(9.81f + 6f * Math.sin(2.0 * Math.PI * 8.0 * t / 1000.0).toFloat(), t)) steps++
        }
        assertTrue("shaking steps = $steps", steps <= 36)
        assertFalse(detector.onSample(Float.NaN, 0L))
    }

    @Test
    fun timeToFullEstimates() {
        // 2000 mAh in the battery at 50 % means 4000 mAh when full; 2000 mAh to go at 1 A is 2 h.
        assertEquals(120f, BatteryMath.minutesToFull(2_000_000, 50f, 1000f), 1e-3f)
        // The sign of the current differs between phones and must not matter.
        assertEquals(120f, BatteryMath.minutesToFull(2_000_000, 50f, -1000f), 1e-3f)
        assertEquals(30f, BatteryMath.minutesToFull(3_600_000, 90f, 800f), 1e-3f)
        assertTrue(BatteryMath.minutesToFull(0, 50f, 1000f).isNaN())
        assertTrue(BatteryMath.minutesToFull(Int.MIN_VALUE, 50f, 1000f).isNaN())
        assertTrue(BatteryMath.minutesToFull(2_000_000, 100f, 1000f).isNaN())
        assertTrue(BatteryMath.minutesToFull(2_000_000, 50f, 5f).isNaN())
        assertTrue(BatteryMath.minutesToFull(2_000_000, 50f, Float.NaN).isNaN())
        // One percent every two minutes, 40 % to go.
        assertEquals(80f, BatteryMath.minutesToFullFromRate(60f, 120_000L), 1e-3f)
        assertTrue(BatteryMath.minutesToFullFromRate(60f, 0L).isNaN())
        assertTrue(BatteryMath.minutesToFullFromRate(100f, 120_000L).isNaN())
    }

    @Test
    fun snapToStepRemovesDriftAndClamps() {
        var v = 1.0f
        repeat(7) { v = snapToStep(v + 0.05f, 0.05f, 0.5f, 2.0f) }
        assertEquals(1.35f, v, 1e-5f)
        assertEquals(2.0f, snapToStep(5f, 0.05f, 0.5f, 2.0f), 0f)
        assertEquals(0.5f, snapToStep(-5f, 0.05f, 0.5f, 2.0f), 0f)
        assertEquals(80f, snapToStep(84f, 10f, 40f, 400f), 0f)
    }
}
