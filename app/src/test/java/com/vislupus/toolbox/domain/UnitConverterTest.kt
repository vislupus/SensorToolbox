package com.vislupus.toolbox.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UnitConverterTest {
    private fun unit(category: String, symbol: String): UnitConverter.UnitDef =
        UnitConverter.category(category).units.first { it.symbol == symbol }

    private fun convert(value: Double, category: String, from: String, to: String): Double =
        UnitConverter.convert(value, unit(category, from), unit(category, to))

    @Test
    fun lengthUsesExactDefinitions() {
        assertEquals(2.54, convert(1.0, "length", "in", "cm"), 1e-12)
        assertEquals(1.609344, convert(1.0, "length", "mi", "km"), 1e-12)
        assertEquals(1852.0, convert(1.0, "length", "nmi", "m"), 1e-9)
        assertEquals(3.0, convert(1.0, "length", "yd", "ft"), 1e-12)
    }

    @Test
    fun temperatureHandlesOffsets() {
        assertEquals(212.0, convert(100.0, "temperature", "°C", "°F"), 1e-9)
        assertEquals(32.0, convert(0.0, "temperature", "°C", "°F"), 1e-9)
        assertEquals(-40.0, convert(-40.0, "temperature", "°F", "°C"), 1e-9)
        assertEquals(273.15, convert(0.0, "temperature", "°C", "K"), 1e-9)
        assertEquals(0.0, convert(0.0, "temperature", "K", "K"), 0.0)
    }

    @Test
    fun otherCategories() {
        assertEquals(1000.0, convert(1.0, "area", "daa", "m²"), 1e-9)
        assertEquals(10.0, convert(1.0, "area", "ha", "daa"), 1e-9)
        assertEquals(3.785411784, convert(1.0, "volume", "gal (US)", "L"), 1e-12)
        assertEquals(453.59237, convert(1.0, "mass", "lb", "g"), 1e-9)
        assertEquals(36.0, convert(10.0, "speed", "m/s", "km/h"), 1e-9)
        assertEquals(1013.25, convert(1.0, "pressure", "atm", "hPa"), 1e-9)
        assertEquals(3.6e6, convert(1.0, "energy", "kWh", "J"), 1e-3)
        assertEquals(8.0, convert(1.0, "data", "B", "bit"), 1e-12)
        assertEquals(1024.0, convert(1.0, "data", "MiB", "KiB"), 1e-9)
        assertEquals(180.0, convert(Math.PI, "angle", "rad", "°"), 1e-9)
        assertEquals(6400.0, convert(1.0, "angle", "turn", "mil"), 1e-6)
        assertEquals(7.0, convert(1.0, "time", "wk", "d"), 1e-12)
    }

    @Test
    fun everyUnitRoundTripsThroughItsBase() {
        for (category in UnitConverter.categories) {
            val base = category.units[0]
            for (u in category.units) {
                val there = UnitConverter.convert(12.5, base, u)
                val back = UnitConverter.convert(there, u, base)
                assertEquals(category.id + " " + u.symbol, 12.5, back, 1e-9)
                assertTrue(category.id + " " + u.symbol, u.factor > 0.0)
            }
            assertEquals(category.id, category.units.size, category.units.map { it.symbol }.toSet().size)
        }
        assertEquals(UnitConverter.categories.size, UnitConverter.categories.map { it.id }.toSet().size)
    }

    @Test
    fun unknownCategoryFallsBackToTheFirst() {
        assertEquals("length", UnitConverter.category("no-such-category").id)
    }

    @Test
    fun parseAcceptsCommaAndPoint() {
        assertEquals(1.5, UnitConverter.parse("1,5")!!, 0.0)
        assertEquals(-2.25, UnitConverter.parse(" -2.25 ")!!, 0.0)
        assertNotNull(UnitConverter.parse("1e3"))
        assertNull(UnitConverter.parse(""))
        assertNull(UnitConverter.parse("-"))
        assertNull(UnitConverter.parse("abc"))
        assertNull(UnitConverter.parse("NaN"))
        assertNull(UnitConverter.parse("Infinity"))
    }

    @Test
    fun largeNumbersAreGroupedInThrees() {
        val sp = UnitConverter.GROUP_SEPARATOR
        assertEquals("1${sp}000${sp}000", UnitConverter.formatGrouped(1_000_000.0))
        assertEquals("1${sp}609.344", UnitConverter.formatGrouped(1609.344))
        assertEquals("-12${sp}345.5", UnitConverter.formatGrouped(-12345.5))
        assertEquals("999", UnitConverter.formatGrouped(999.0))
        assertEquals("1${sp}000", UnitConverter.formatGrouped(1000.0))
        assertEquals("0.000035314667", UnitConverter.formatGrouped(0.000035314667))
        assertEquals("1e12", UnitConverter.formatGrouped(1e12))
        assertEquals("0", UnitConverter.formatGrouped(0.0))
        assertEquals("—", UnitConverter.formatGrouped(Double.NaN))
        assertEquals("100${sp}000${sp}000", UnitConverter.group("100000000"))
        assertEquals("1609.344", UnitConverter.ungroup(UnitConverter.formatGrouped(1609.344)))
        // The separator is a non-breaking space, so a number never wraps in the middle.
        assertEquals(0x00A0, sp.code)
    }

    @Test
    fun formatIsCompact() {
        assertEquals("0", UnitConverter.format(0.0))
        assertEquals("212", UnitConverter.format(212.00000000000006))
        assertEquals("2.54", UnitConverter.format(2.54))
        assertEquals("0.3048", UnitConverter.format(0.3048))
        assertEquals("1609.344", UnitConverter.format(1609.344))
        assertEquals("-40", UnitConverter.format(-40.0))
        assertEquals("0.33333333", UnitConverter.format(1.0 / 3.0))
        assertEquals("100000000", UnitConverter.format(1e8))
        assertEquals("1e12", UnitConverter.format(1e12))
        assertEquals("1.5e-7", UnitConverter.format(1.5e-7))
        assertEquals("-2.5e15", UnitConverter.format(-2.5e15))
        assertEquals("—", UnitConverter.format(Double.NaN))
    }
}
