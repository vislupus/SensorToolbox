package com.vislupus.toolbox.domain

import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode
import kotlin.math.abs

/**
 * Unit conversion through a base unit per category.
 * toBase(v) = (v + offset) * factor, fromBase(b) = b / factor - offset.
 * The offset is only non-zero for temperature scales.
 */
object UnitConverter {
    class UnitDef(val symbol: String, val factor: Double, val offset: Double = 0.0)

    class Category(val id: String, val units: List<UnitDef>)

    private const val PI = Math.PI

    val categories: List<Category> = listOf(
        Category(
            "length", listOf(
                UnitDef("mm", 0.001), UnitDef("cm", 0.01), UnitDef("m", 1.0), UnitDef("km", 1000.0),
                UnitDef("in", 0.0254), UnitDef("ft", 0.3048), UnitDef("yd", 0.9144),
                UnitDef("mi", 1609.344), UnitDef("nmi", 1852.0)
            )
        ),
        Category(
            "area", listOf(
                UnitDef("mm²", 1e-6), UnitDef("cm²", 1e-4), UnitDef("m²", 1.0), UnitDef("daa", 1000.0),
                UnitDef("ha", 1e4), UnitDef("km²", 1e6), UnitDef("in²", 0.00064516),
                UnitDef("ft²", 0.09290304), UnitDef("yd²", 0.83612736), UnitDef("ac", 4046.8564224),
                UnitDef("mi²", 2589988.110336)
            )
        ),
        Category(
            "volume", listOf(
                UnitDef("mL", 0.001), UnitDef("L", 1.0), UnitDef("m³", 1000.0), UnitDef("in³", 0.016387064),
                UnitDef("ft³", 28.316846592), UnitDef("tsp (US)", 0.00492892159375),
                UnitDef("tbsp (US)", 0.01478676478125), UnitDef("fl oz (US)", 0.0295735295625),
                UnitDef("cup (US)", 0.2365882365), UnitDef("pt (US)", 0.473176473),
                UnitDef("qt (US)", 0.946352946), UnitDef("gal (US)", 3.785411784),
                UnitDef("gal (UK)", 4.54609)
            )
        ),
        Category(
            "mass", listOf(
                UnitDef("mg", 1e-6), UnitDef("g", 0.001), UnitDef("kg", 1.0), UnitDef("t", 1000.0),
                UnitDef("ct", 0.0002), UnitDef("oz", 0.028349523125), UnitDef("lb", 0.45359237),
                UnitDef("st", 6.35029318)
            )
        ),
        Category(
            "temperature", listOf(
                UnitDef("°C", 1.0, 273.15), UnitDef("°F", 5.0 / 9.0, 459.67), UnitDef("K", 1.0)
            )
        ),
        Category(
            "speed", listOf(
                UnitDef("m/s", 1.0), UnitDef("km/h", 1.0 / 3.6), UnitDef("mph", 0.44704),
                UnitDef("kn", 1852.0 / 3600.0), UnitDef("ft/s", 0.3048)
            )
        ),
        Category(
            "pressure", listOf(
                UnitDef("Pa", 1.0), UnitDef("hPa", 100.0), UnitDef("kPa", 1000.0), UnitDef("bar", 1e5),
                UnitDef("atm", 101325.0), UnitDef("mmHg", 133.322387415), UnitDef("inHg", 3386.389),
                UnitDef("psi", 6894.757293168)
            )
        ),
        Category(
            "energy", listOf(
                UnitDef("J", 1.0), UnitDef("kJ", 1000.0), UnitDef("cal", 4.184), UnitDef("kcal", 4184.0),
                UnitDef("Wh", 3600.0), UnitDef("kWh", 3.6e6), UnitDef("BTU", 1055.05585262),
                UnitDef("ft·lbf", 1.3558179483314)
            )
        ),
        Category(
            "power", listOf(
                UnitDef("W", 1.0), UnitDef("kW", 1000.0), UnitDef("MW", 1e6), UnitDef("PS", 735.49875),
                UnitDef("hp", 745.69987158227), UnitDef("BTU/h", 0.29307107017)
            )
        ),
        Category(
            "time", listOf(
                UnitDef("ms", 0.001), UnitDef("s", 1.0), UnitDef("min", 60.0), UnitDef("h", 3600.0),
                UnitDef("d", 86400.0), UnitDef("wk", 604800.0), UnitDef("yr", 31557600.0)
            )
        ),
        Category(
            "data", listOf(
                UnitDef("bit", 0.125), UnitDef("B", 1.0), UnitDef("kB", 1e3), UnitDef("MB", 1e6),
                UnitDef("GB", 1e9), UnitDef("TB", 1e12), UnitDef("KiB", 1024.0), UnitDef("MiB", 1048576.0),
                UnitDef("GiB", 1073741824.0), UnitDef("TiB", 1099511627776.0)
            )
        ),
        Category(
            "angle", listOf(
                UnitDef("°", PI / 180.0), UnitDef("′", PI / 10800.0), UnitDef("″", PI / 648000.0),
                UnitDef("rad", 1.0), UnitDef("grad", PI / 200.0), UnitDef("mil", PI / 3200.0),
                UnitDef("turn", 2.0 * PI)
            )
        )
    )

    fun category(id: String): Category = categories.firstOrNull { it.id == id } ?: categories[0]

    fun convert(value: Double, from: UnitDef, to: UnitDef): Double {
        val base = (value + from.offset) * from.factor
        return base / to.factor - to.offset
    }

    /**
     * Like [format], with the integer part grouped in threes by non-breaking spaces
     * ("1 000 000.5") so long numbers are easy to read. Scientific notation is left as it is.
     */
    fun formatGrouped(value: Double, digits: Int = 8): String = group(format(value, digits))

    /** Inserts non-breaking spaces between groups of three digits of the integer part. */
    fun group(plain: String): String {
        if (plain.contains('e') || plain.contains('E')) return plain
        val negative = plain.startsWith("-")
        val body = if (negative) plain.substring(1) else plain
        val dot = body.indexOf('.')
        val whole = if (dot < 0) body else body.substring(0, dot)
        if (whole.length <= 3 || !whole.all { it in '0'..'9' }) return plain
        val grouped = StringBuilder()
        for (i in whole.indices) {
            if (i > 0 && (whole.length - i) % 3 == 0) grouped.append(GROUP_SEPARATOR)
            grouped.append(whole[i])
        }
        if (dot >= 0) grouped.append(body, dot, body.length)
        return (if (negative) "-" else "") + grouped
    }

    /** Removes the grouping again, e.g. before copying a number to the clipboard. */
    fun ungroup(text: String): String = text.replace(GROUP_SEPARATOR.toString(), "")

    const val GROUP_SEPARATOR = '\u00A0'

    /** Parses user input; accepts both decimal comma and decimal point. Null when not a finite number. */
    fun parse(text: String): Double? {
        val v = text.trim().replace(',', '.').toDoubleOrNull() ?: return null
        return if (v.isNaN() || v.isInfinite()) null else v
    }

    /**
     * Compact representation with at most [digits] significant digits and no trailing zeros.
     * Very large or very small magnitudes switch to scientific notation.
     */
    fun format(value: Double, digits: Int = 8): String {
        if (value.isNaN() || value.isInfinite()) return "—"
        if (value == 0.0) return "0"
        val rounded = BigDecimal(value).round(MathContext(digits, RoundingMode.HALF_UP))
        if (rounded.signum() == 0) return "0"
        val magnitude = abs(value)
        val stripped = rounded.stripTrailingZeros()
        return if (magnitude >= 1e12 || magnitude < 1e-6) {
            val unscaled = stripped.unscaledValue().toString()
            val negative = unscaled.startsWith("-")
            val body = if (negative) unscaled.substring(1) else unscaled
            val exponent = body.length - 1 - stripped.scale()
            val mantissa = if (body.length > 1) body[0] + "." + body.substring(1) else body
            (if (negative) "-" else "") + mantissa + "e" + exponent
        } else {
            stripped.toPlainString()
        }
    }
}
