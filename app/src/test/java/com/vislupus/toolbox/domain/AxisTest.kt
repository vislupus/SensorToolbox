package com.vislupus.toolbox.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AxisTest {
    @Test
    fun niceSteps() {
        assertEquals(20f, Axis.niceStep(80f, 5), 1e-4f)   // -130..-50 dBm
        assertEquals(20f, Axis.niceStep(90f, 5), 1e-4f)   // 20..110 dB
        assertEquals(0.2f, Axis.niceStep(1f, 5), 1e-6f)
        assertEquals(50f, Axis.niceStep(200f, 5), 1e-4f)
        assertEquals(0.5f, Axis.niceStep(2.2f, 5), 1e-6f)
        assertEquals(10000f, Axis.niceStep(45000f, 5), 1e-2f)
        assertEquals(1f, Axis.niceStep(0f, 5), 0f)
        assertEquals(1f, Axis.niceStep(Float.NaN, 5), 0f)
    }

    @Test
    fun decimalsMatchTheStep() {
        assertEquals(0, Axis.decimals(20f))
        assertEquals(0, Axis.decimals(1f))
        assertEquals(1, Axis.decimals(0.5f))
        assertEquals(1, Axis.decimals(0.2f))
        assertEquals(2, Axis.decimals(0.05f))
        assertEquals(3, Axis.decimals(0.0001f))
    }

    @Test
    fun roundingToSteps() {
        assertEquals(-140f, Axis.floorTo(-130f, 20f), 1e-4f)
        assertEquals(-120f, Axis.ceilTo(-130f, 20f), 1e-4f)
        assertEquals(40f, Axis.floorTo(40f, 20f), 1e-4f)
        assertEquals(40f, Axis.ceilTo(40f, 20f), 1e-4f)
        assertEquals(0.4f, Axis.floorTo(0.47f, 0.2f), 1e-5f)
        assertEquals(0.6f, Axis.ceilTo(0.47f, 0.2f), 1e-5f)
    }

    @Test
    fun fractions() {
        assertEquals(0.5f, Axis.fraction(65f, 20f, 110f), 1e-5f)
        assertEquals(0f, Axis.fraction(-5f, 0f, 10f), 0f)
        assertEquals(1f, Axis.fraction(50f, 0f, 10f), 0f)
        assertEquals(0f, Axis.fraction(Float.NaN, 0f, 10f), 0f)
        assertEquals(0f, Axis.logFraction(0.5f, 100000f), 0f)
        assertEquals(0.6f, Axis.logFraction(1000f, 100000f), 1e-5f)
        assertEquals(1f, Axis.logFraction(1e9f, 100000f), 0f)
    }

    @Test
    fun wifiDistanceIsFreeSpacePathLoss() {
        // About 1 m at -40 dBm on channel 6, and ten times further for every 20 dB less.
        assertEquals(1f, RangeMath.wifiDistanceMeters(-40, 2437), 0.05f)
        assertEquals(10f, RangeMath.wifiDistanceMeters(-60, 2437), 0.5f)
        assertEquals(100f, RangeMath.wifiDistanceMeters(-80, 2437), 5f)
        assertTrue(RangeMath.wifiDistanceMeters(-60, 5180) < RangeMath.wifiDistanceMeters(-60, 2437))
        assertTrue(RangeMath.wifiDistanceMeters(-60, 0).isNaN())
    }

    @Test
    fun timingAdvanceDistances() {
        assertEquals(0f, RangeMath.lteDistanceMeters(0), 0f)
        assertEquals(312.48f, RangeMath.lteDistanceMeters(4), 1e-2f)
        assertEquals(781.2f, RangeMath.lteDistanceMeters(10), 1e-2f)
        assertTrue(RangeMath.lteDistanceMeters(Int.MAX_VALUE).isNaN())
        assertTrue(RangeMath.lteDistanceMeters(-1).isNaN())
        assertEquals(1107f, RangeMath.gsmDistanceMeters(2), 1e-2f)
        assertTrue(RangeMath.gsmDistanceMeters(Int.MAX_VALUE).isNaN())
    }

    @Test
    fun radarGeometry() {
        assertEquals(1f / 3f, RangeMath.wifiRadius(1f), 1e-5f)
        assertEquals(2f / 3f, RangeMath.wifiRadius(10f), 1e-5f)
        assertEquals(1f, RangeMath.wifiRadius(100f), 1e-5f)
        assertEquals(1f, RangeMath.wifiRadius(5000f), 0f)
        assertEquals(1f, RangeMath.wifiRadius(Float.NaN), 0f)
        assertEquals(0.5f, RangeMath.signalRadius(-90, -50f, -130f), 1e-5f)
        assertEquals(1f, RangeMath.signalRadius(-140, -50f, -130f), 0f)
        assertEquals(0.06f, RangeMath.signalRadius(-40, -50f, -130f), 1e-6f)
        val angle = RangeMath.stableAngle("aa:bb:cc:dd:ee:ff")
        assertTrue(angle >= 0f && angle < 360f)
        assertEquals(angle, RangeMath.stableAngle("aa:bb:cc:dd:ee:ff"), 0f)
    }
}
