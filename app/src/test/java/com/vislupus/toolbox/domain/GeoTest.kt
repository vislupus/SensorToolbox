package com.vislupus.toolbox.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GeoTest {
    @Test
    fun decimalDegrees() {
        assertEquals("42.697708, 23.321868", Geo.dd(42.697708, 23.321868))
        assertEquals("-33.856800, 151.215300", Geo.dd(-33.8568, 151.2153))
    }

    @Test
    fun degreesMinutesSeconds() {
        assertEquals("42° 30' 00.0\" N, 23° 15' 00.0\" E", Geo.dms(42.5, 23.25))
        assertEquals("33° 51' 24.5\" S, 151° 12' 55.1\" E", Geo.dms(-33.8568, 151.2153))
        assertEquals("0° 00' 00.0\" N, 0° 00' 00.0\" E", Geo.dms(0.0, 0.0))
    }

    @Test
    fun secondsNeverRoundToSixty() {
        // 9.9999999 degrees must carry into the next degree, not print 59' 60.0".
        assertEquals("10° 00' 00.0\" N, 10° 00' 00.0\" W", Geo.dms(9.9999999, -9.9999999))
        assertEquals("10° 00.000' N, 10° 00.000' W", Geo.dmm(9.9999999, -9.9999999))
    }

    @Test
    fun degreesDecimalMinutes() {
        assertEquals("42° 30.000' N, 23° 15.000' E", Geo.dmm(42.5, 23.25))
        assertEquals("33° 51.408' S, 151° 12.918' E", Geo.dmm(-33.8568, 151.2153))
    }

    @Test
    fun utmMatchesPublishedReferencePoint() {
        // CN Tower, Toronto: the worked example commonly quoted for UTM, 17T 630084 4833438.
        val utm = Geo.utm(43.642566, -79.387139)
        assertNotNull(utm)
        utm!!
        assertEquals(17, utm.zone)
        assertEquals('T', utm.band)
        assertEquals(630084.0, utm.easting, 2.0)
        assertEquals(4833438.0, utm.northing, 2.0)
    }

    @Test
    fun utmOnCentralMeridianAndEquator() {
        val utm = Geo.utm(0.0, 3.0)!!
        assertEquals(31, utm.zone)
        assertEquals('N', utm.band)
        assertEquals(500000.0, utm.easting, 1e-6)
        assertEquals(0.0, utm.northing, 1e-6)
        assertEquals("31N 500000 0", utm.toString())
    }

    @Test
    fun utmSouthernHemisphereUsesFalseNorthing() {
        val utm = Geo.utm(-33.8568, 151.2153)!!
        assertEquals(56, utm.zone)
        assertEquals('H', utm.band)
        assertTrue(utm.northing > 6_000_000.0 && utm.northing < 10_000_000.0)
        assertTrue(utm.easting > 300_000.0 && utm.easting < 400_000.0)
    }

    @Test
    fun utmZonesIncludingExceptions() {
        assertEquals(34, Geo.utmZone(42.6977, 23.3219))   // Sofia
        assertEquals(35, Geo.utmZone(43.2141, 27.9147))   // Varna
        assertEquals(32, Geo.utmZone(60.39, 5.32))        // Bergen: Norway exception
        assertEquals(33, Geo.utmZone(78.22, 15.65))       // Longyearbyen: Svalbard exception
        assertEquals(1, Geo.utmZone(0.0, -180.0))
        assertEquals(60, Geo.utmZone(0.0, 180.0))
    }

    @Test
    fun utmIsUndefinedNearThePolesAndForBadInput() {
        assertNull(Geo.utm(85.0, 0.0))
        assertNull(Geo.utm(-81.0, 0.0))
        assertNull(Geo.utm(Double.NaN, 0.0))
        assertFalse(Geo.isValid(91.0, 0.0))
        assertFalse(Geo.isValid(0.0, 181.0))
        assertTrue(Geo.isValid(-90.0, 180.0))
    }
}
