package com.vislupus.toolbox.domain

import java.util.Locale
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.roundToLong
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/** WGS84 coordinate formatting. All functions are pure and locale-independent. */
object Geo {
    data class Utm(val zone: Int, val band: Char, val easting: Double, val northing: Double) {
        override fun toString(): String =
            String.format(Locale.ROOT, "%d%c %d %d", zone, band, easting.roundToLong(), northing.roundToLong())
    }

    fun isValid(lat: Double, lon: Double): Boolean =
        !lat.isNaN() && !lon.isNaN() && lat in -90.0..90.0 && lon in -180.0..180.0

    /** Decimal degrees, e.g. "42.697708, 23.321868". */
    fun dd(lat: Double, lon: Double): String =
        String.format(Locale.ROOT, "%.6f, %.6f", lat, lon)

    /** Degrees and decimal minutes, e.g. "42° 41.862' N, 23° 19.312' E". */
    fun dmm(lat: Double, lon: Double): String =
        dmmPart(lat, 'N', 'S') + ", " + dmmPart(lon, 'E', 'W')

    /** Degrees, minutes, seconds, e.g. "42° 41' 51.7\" N, 23° 19' 18.7\" E". */
    fun dms(lat: Double, lon: Double): String =
        dmsPart(lat, 'N', 'S') + ", " + dmsPart(lon, 'E', 'W')

    private fun dmmPart(v: Double, pos: Char, neg: Char): String {
        // Work in thousandths of a minute so rounding can never print 60.000'.
        val total = (abs(v) * 60000.0).roundToLong()
        val d = total / 60000
        val m = total % 60000
        return String.format(
            Locale.ROOT, "%d° %02d.%03d' %c", d, m / 1000, m % 1000, if (v < 0) neg else pos
        )
    }

    private fun dmsPart(v: Double, pos: Char, neg: Char): String {
        // Work in tenths of a second so rounding can never print 60.0".
        val total = (abs(v) * 36000.0).roundToLong()
        val d = total / 36000
        val m = (total % 36000) / 600
        val s = total % 600
        return String.format(
            Locale.ROOT, "%d° %02d' %02d.%d\" %c", d, m, s / 10, s % 10, if (v < 0) neg else pos
        )
    }

    private const val A = 6378137.0
    private const val F = 1.0 / 298.257223563
    private const val K0 = 0.9996
    private const val BANDS = "CDEFGHJKLMNPQRSTUVWXX"

    /** UTM zone number including the Norway and Svalbard exceptions. */
    fun utmZone(lat: Double, lon: Double): Int {
        var zone = (floor((lon + 180.0) / 6.0).toInt() + 1).coerceIn(1, 60)
        if (lat >= 56.0 && lat < 64.0 && lon >= 3.0 && lon < 12.0) zone = 32
        if (lat >= 72.0 && lat <= 84.0) {
            zone = when {
                lon >= 0.0 && lon < 9.0 -> 31
                lon >= 9.0 && lon < 21.0 -> 33
                lon >= 21.0 && lon < 33.0 -> 35
                lon >= 33.0 && lon < 42.0 -> 37
                else -> zone
            }
        }
        return zone
    }

    /** Universal Transverse Mercator; null outside the UTM latitude range 80°S..84°N. */
    fun utm(lat: Double, lon: Double): Utm? {
        if (!isValid(lat, lon) || lat < -80.0 || lat > 84.0) return null
        val zone = utmZone(lat, lon)
        val lon0 = Math.toRadians((zone - 1) * 6.0 - 180.0 + 3.0)
        val phi = Math.toRadians(lat)
        val lam = Math.toRadians(lon)

        val e2 = F * (2.0 - F)
        val ep2 = e2 / (1.0 - e2)
        val sinPhi = sin(phi)
        val cosPhi = cos(phi)
        val tanPhi = tan(phi)

        val n = A / sqrt(1.0 - e2 * sinPhi * sinPhi)
        val t = tanPhi * tanPhi
        val c = ep2 * cosPhi * cosPhi
        val a = cosPhi * (lam - lon0)

        val e4 = e2 * e2
        val e6 = e4 * e2
        val m = A * ((1.0 - e2 / 4.0 - 3.0 * e4 / 64.0 - 5.0 * e6 / 256.0) * phi
            - (3.0 * e2 / 8.0 + 3.0 * e4 / 32.0 + 45.0 * e6 / 1024.0) * sin(2.0 * phi)
            + (15.0 * e4 / 256.0 + 45.0 * e6 / 1024.0) * sin(4.0 * phi)
            - (35.0 * e6 / 3072.0) * sin(6.0 * phi))

        val a2 = a * a
        val a3 = a2 * a
        val a4 = a3 * a
        val a5 = a4 * a
        val a6 = a5 * a

        val easting = K0 * n * (a + (1.0 - t + c) * a3 / 6.0
            + (5.0 - 18.0 * t + t * t + 72.0 * c - 58.0 * ep2) * a5 / 120.0) + 500000.0
        var northing = K0 * (m + n * tanPhi * (a2 / 2.0
            + (5.0 - t + 9.0 * c + 4.0 * c * c) * a4 / 24.0
            + (61.0 - 58.0 * t + t * t + 600.0 * c - 330.0 * ep2) * a6 / 720.0))
        if (lat < 0.0) northing += 10000000.0

        val bandIndex = floor((lat + 80.0) / 8.0).toInt().coerceIn(0, BANDS.length - 1)
        return Utm(zone, BANDS[bandIndex], easting, northing)
    }
}
