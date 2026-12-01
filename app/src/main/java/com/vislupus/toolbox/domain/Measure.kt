package com.vislupus.toolbox.domain

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt
import kotlin.math.tan

/** Running minimum / maximum / mean of a stream of readings. Not thread-safe. */
class Stats {
    var count = 0
        private set
    var min = Float.NaN
        private set
    var max = Float.NaN
        private set
    private var sum = 0.0

    val mean: Float get() = if (count == 0) Float.NaN else (sum / count).toFloat()

    fun add(v: Float) {
        if (v.isNaN() || v.isInfinite()) return
        min = if (count == 0) v else min(min, v)
        max = if (count == 0) v else max(max, v)
        sum += v
        count++
    }

    fun reset() {
        count = 0
        min = Float.NaN
        max = Float.NaN
        sum = 0.0
    }
}

object SoundMath {
    private const val FULL_SCALE = 32768.0

    /** Lowest value reported for digital silence, dBFS. */
    const val FLOOR_DBFS = -90.3f

    /** Root mean square of the first [n] 16-bit samples, in sample units. */
    fun rms(samples: ShortArray, n: Int): Double {
        val len = min(n, samples.size)
        if (len <= 0) return 0.0
        var acc = 0.0
        for (i in 0 until len) {
            val s = samples[i].toDouble()
            acc += s * s
        }
        return sqrt(acc / len)
    }

    /** Level relative to 16-bit full scale; 0 dBFS is the loudest representable signal. */
    fun dbfs(rms: Double): Float {
        if (rms <= 0.0) return FLOOR_DBFS
        return max(FLOOR_DBFS, (20.0 * log10(rms / FULL_SCALE)).toFloat())
    }

    /** Accumulates the energy-equivalent continuous level (Leq) of a series of dB readings. */
    class Leq {
        private var energy = 0.0
        private var count = 0

        val value: Float get() = if (count == 0) Float.NaN else (10.0 * log10(energy / count)).toFloat()

        fun add(db: Float) {
            if (db.isNaN() || db.isInfinite()) return
            energy += 10.0.pow(db / 10.0)
            count++
        }

        fun reset() {
            energy = 0.0
            count = 0
        }
    }
}

/**
 * Rough instrumental intensity from peak ground acceleration, after the USGS ShakeMap
 * table (Wald et al., 1999). A phone is not a seismometer: treat the result as an indication.
 */
object Mmi {
    const val G = 9.80665f

    /** Upper PGA bound of each class in %g; the last class is open-ended. */
    private val LIMITS_PERCENT_G = floatArrayOf(0.17f, 1.4f, 3.9f, 9.2f, 18f, 34f, 65f, 124f)

    /** Roman labels of the classes, index-aligned with [classOf]. */
    val LABELS = listOf("I", "II–III", "IV", "V", "VI", "VII", "VIII", "IX", "X+")

    /** Class index 0..8 for a peak acceleration in m/s². */
    fun classOf(peakMs2: Float): Int {
        val percentG = abs(peakMs2) / G * 100f
        for (i in LIMITS_PERCENT_G.indices) {
            if (percentG < LIMITS_PERCENT_G[i]) return i
        }
        return LIMITS_PERCENT_G.size
    }
}

object Angles {
    /** Wraps any angle into 0 <= a < 360. */
    fun normalize(deg: Float): Float {
        val r = deg % 360f
        return if (r < 0f) r + 360f else r
    }

    /** Signed shortest rotation from [from] to [to], in -180 < d <= 180. */
    fun difference(from: Float, to: Float): Float {
        val d = normalize(to - from)
        return if (d > 180f) d - 360f else d
    }

    /** Exponential smoothing that takes the short way around the 0/360 seam. */
    fun smooth(previous: Float, target: Float, alpha: Float): Float =
        normalize(previous + alpha * difference(previous, target))

    /** Index 0..7 of the 8-wind rose (N, NE, E, SE, S, SW, W, NW). */
    fun windIndex(headingDeg: Float): Int =
        floor(normalize(headingDeg) / 45f + 0.5f).toInt() % 8

    /** Reciprocal bearing. */
    fun back(headingDeg: Float): Float = normalize(headingDeg + 180f)
}

/** Tilt geometry from a gravity/accelerometer vector expressed in device axes. */
object LevelMath {
    private fun deg(rad: Double): Float = Math.toDegrees(rad).toFloat()

    fun isFlat(x: Float, y: Float, z: Float, zFraction: Float): Boolean {
        val g = sqrt(x * x + y * y + z * z)
        return g > 0f && abs(z) >= zFraction * g
    }

    /** Left/right tilt of a phone lying flat; positive when the right edge is higher. */
    fun tiltX(x: Float, y: Float, z: Float): Float =
        deg(atan2(x.toDouble(), sqrt((y * y + z * z).toDouble())))

    /** Forward/back tilt of a phone lying flat; positive when the top edge is higher. */
    fun tiltY(x: Float, y: Float, z: Float): Float =
        deg(atan2(y.toDouble(), sqrt((x * x + z * z).toDouble())))

    /** True when an upright phone stands on its short edge (portrait) rather than its long edge. */
    fun isPortraitEdge(x: Float, y: Float): Boolean = abs(y) >= abs(x)

    /**
     * Deviation from the nearest horizontal/vertical for a phone standing on an edge,
     * degrees in -45..45.
     */
    fun edgeDeviation(x: Float, y: Float): Float =
        if (isPortraitEdge(x, y)) deg(atan2(x.toDouble(), abs(y).toDouble()))
        else deg(atan2(y.toDouble(), abs(x).toDouble()))

    /** Slope in percent (rise over run) for an angle in degrees. */
    fun slopePercent(angleDeg: Float): Float = (tan(Math.toRadians(angleDeg.toDouble())) * 100.0).toFloat()
}

/** Speed and distance display units keyed by the ids in AppConfig.SPEED_UNITS. */
object SpeedUnits {
    fun fromMetersPerSecond(ms: Float, unit: String): Float = when (unit) {
        "mph" -> ms * 2.2369363f
        "kn" -> ms * 1.9438445f
        "ms" -> ms
        else -> ms * 3.6f
    }

    fun toMetersPerSecond(value: Float, unit: String): Float = when (unit) {
        "mph" -> value / 2.2369363f
        "kn" -> value / 1.9438445f
        "ms" -> value
        else -> value / 3.6f
    }

    fun symbol(unit: String): String = when (unit) {
        "mph" -> "mph"
        "kn" -> "kn"
        "ms" -> "m/s"
        else -> "km/h"
    }

    /** Trip distance in the unit that matches the speed unit: mi, nmi, m or km. */
    fun distance(meters: Float, unit: String): Float = when (unit) {
        "mph" -> meters / 1609.344f
        "kn" -> meters / 1852f
        "ms" -> meters
        else -> meters / 1000f
    }

    fun distanceSymbol(unit: String): String = when (unit) {
        "mph" -> "mi"
        "kn" -> "nmi"
        "ms" -> "m"
        else -> "km"
    }

    fun altitude(meters: Float, unit: String): Float = if (unit == "mph") meters * 3.28084f else meters

    fun altitudeSymbol(unit: String): String = if (unit == "mph") "ft" else "m"
}

/** Snaps [value] to a multiple of [step] and clamps it; avoids float drift in +/- steppers. */
fun snapToStep(value: Float, step: Float, min: Float, max: Float): Float {
    val snapped = (value / step).roundToInt() * step
    return snapped.coerceIn(min, max)
}

/**
 * Other ways to express an illuminance measured in lux. Foot-candles and EV are exact
 * conversions. Irradiance and PPFD depend on the spectrum of the light, which a phone
 * sensor cannot see, so those two are estimates valid for daylight only.
 */
object LightUnits {
    const val LUX_PER_FOOT_CANDLE = 10.763910f

    /** Incident-light calibration constant C = 250 at ISO 100 gives EV = log2(lux / 2.5). */
    private const val LUX_AT_EV0 = 2.5f

    fun footCandles(lux: Float): Float = lux / LUX_PER_FOOT_CANDLE

    /** Photographic exposure value at ISO 100; NaN in darkness (no defined value at 0 lx). */
    fun ev100(lux: Float): Float =
        if (lux <= 0f) Float.NaN else (Math.log((lux / LUX_AT_EV0).toDouble()) / Math.log(2.0)).toFloat()

    /** Estimated irradiance in W/m² for a light source with [luxPerWattM2] lx per W/m². */
    fun irradiance(lux: Float, luxPerWattM2: Float): Float = lux / luxPerWattM2

    /** Estimated photosynthetic photon flux density in µmol/m²/s. */
    fun ppfd(lux: Float, luxPerMicromol: Float): Float = lux / luxPerMicromol
}

/** Wi-Fi and mobile signal helpers. */
object SignalMath {
    /** Platform marker for "value not reported". */
    const val UNAVAILABLE = Int.MAX_VALUE

    fun isValid(value: Int): Boolean = value != UNAVAILABLE && value != Int.MIN_VALUE

    /** Common linear mapping of Wi-Fi RSSI to a percentage: -100 dBm = 0 %, -50 dBm = 100 %. */
    fun wifiQualityPercent(rssiDbm: Int): Int = ((rssiDbm + 100) * 2).coerceIn(0, 100)

    /** Level 0..4 from a Wi-Fi quality percentage, matching the five signal-level labels. */
    fun wifiLevel(rssiDbm: Int): Int = when (wifiQualityPercent(rssiDbm)) {
        0 -> 0
        in 1..30 -> 1
        in 31..55 -> 2
        in 56..80 -> 3
        else -> 4
    }

    /** Wi-Fi channel number for a centre frequency in MHz, or -1 when it is not a Wi-Fi channel. */
    fun wifiChannel(frequencyMhz: Int): Int = when (frequencyMhz) {
        2484 -> 14
        in 2412..2472 -> (frequencyMhz - 2407) / 5
        in 5160..5885 -> (frequencyMhz - 5000) / 5
        in 5955..7115 -> (frequencyMhz - 5950) / 5
        else -> -1
    }

    /** "2.4", "5" or "6" (GHz), or an empty string for other frequencies. */
    fun wifiBand(frequencyMhz: Int): String = when (frequencyMhz) {
        in 2400..2500 -> "2.4"
        in 5150..5895 -> "5"
        in 5925..7125 -> "6"
        else -> ""
    }

    /** Dotted IPv4 text from the little-endian integer Android reports; empty for 0. */
    fun ipv4(address: Int): String =
        if (address == 0) ""
        else "${address and 0xFF}.${address shr 8 and 0xFF}.${address shr 16 and 0xFF}.${address shr 24 and 0xFF}"

    /**
     * Mobile generation ("2G".."5G") for an Android TelephonyManager.NETWORK_TYPE_* value,
     * or an empty string when unknown.
     */
    fun generation(networkType: Int): String = when (networkType) {
        1, 2, 4, 7, 11, 16 -> "2G"          // GPRS, EDGE, CDMA, 1xRTT, iDEN, GSM
        3, 5, 6, 8, 9, 10, 12, 14, 15, 17 -> "3G" // UMTS, EV-DO, HSDPA, HSUPA, HSPA, eHRPD, HSPA+, TD-SCDMA
        13, 19 -> "4G"                      // LTE, LTE-CA
        20 -> "5G"                          // NR
        else -> ""
    }

    /** Removes the double quotes Android puts around a Wi-Fi network name. */
    fun cleanSsid(ssid: String?): String {
        if (ssid == null || ssid == "<unknown ssid>") return ""
        return if (ssid.length >= 2 && ssid.startsWith("\"") && ssid.endsWith("\"")) ssid.substring(1, ssid.length - 1) else ssid
    }
}

/** Rough distance figures for the signal "radars". All of them are estimates. */
object RangeMath {
    /** One-way distance per LTE timing-advance step, metres. */
    const val LTE_TA_METERS = 78.12f

    /** One-way distance per GSM timing-advance step, metres. */
    const val GSM_TA_METERS = 553.5f

    /** One-way distance per microsecond of 5G timing advance, metres (half the speed of light). */
    const val METERS_PER_MICROSECOND = 149.896f

    /**
     * Free-space estimate of the distance to a Wi-Fi access point from its signal level.
     * Walls, antennas and transmit power are unknown, so this is an order of magnitude only.
     */
    fun wifiDistanceMeters(rssiDbm: Int, frequencyMhz: Int): Float {
        if (frequencyMhz <= 0) return Float.NaN
        val exponent = (27.55 - 20.0 * log10(frequencyMhz.toDouble()) + abs(rssiDbm)) / 20.0
        return 10.0.pow(exponent).toFloat()
    }

    /**
     * Rough distance to a Bluetooth device from its signal level, assuming it would be received
     * at [dbmAtOneMeter] from one metre and free-space spreading. Order of magnitude only.
     */
    fun bluetoothDistanceMeters(rssiDbm: Int, dbmAtOneMeter: Float = -59f): Float =
        10.0.pow((dbmAtOneMeter - rssiDbm) / 20.0).toFloat()

    /** Distance to the serving LTE cell from its timing advance, or NaN when not reported. */
    fun lteDistanceMeters(timingAdvance: Int): Float =
        if (timingAdvance in 0..1282) timingAdvance * LTE_TA_METERS else Float.NaN

    /** Distance to the serving GSM cell from its timing advance, or NaN when not reported. */
    fun gsmDistanceMeters(timingAdvance: Int): Float =
        if (timingAdvance in 0..219) timingAdvance * GSM_TA_METERS else Float.NaN

    /** A fixed pseudo-direction 0..359 for a key, so a radar dot stays in place between updates. */
    fun stableAngle(key: String): Float = ((key.hashCode() and 0x7FFFFFFF) % 360).toFloat()

    /** Radar radius 0..1 for a distance on a log scale: 1 m = 1/3, 10 m = 2/3, 100 m and more = 1. */
    fun wifiRadius(distanceMeters: Float): Float {
        if (distanceMeters.isNaN() || distanceMeters <= 0f) return 1f
        return ((log10(distanceMeters.toDouble()) + 1.0) / 3.0).toFloat().coerceIn(0.06f, 1f)
    }

    /** Radar radius 0..1 for a mobile signal: [strongDbm] is the centre, [weakDbm] the outer ring. */
    fun signalRadius(dbm: Int, strongDbm: Float, weakDbm: Float): Float =
        ((strongDbm - dbm) / (strongDbm - weakDbm)).coerceIn(0.06f, 1f)
}

/** Battery readings. */
object BatteryMath {
    /**
     * Battery current in mA from the raw platform value. Android specifies microamperes, but
     * some phones report milliamperes; magnitudes above [microampThreshold] are taken as µA.
     * NaN when the phone does not report the current.
     */
    fun currentMilliamps(raw: Int, microampThreshold: Int): Float {
        if (raw == Int.MIN_VALUE || raw == Int.MAX_VALUE) return Float.NaN
        return if (abs(raw) > microampThreshold) raw / 1000f else raw.toFloat()
    }

    /**
     * Rough minutes until full from the charge counter, the level and the present current:
     * the capacity is taken as charge / level, and the missing part is divided by the current.
     * Charging slows down near the top, so the real time is usually somewhat longer.
     * NaN when any input is missing or the current is too small to mean anything.
     */
    fun minutesToFull(chargeMicroampHours: Int, levelPercent: Float, currentMilliamps: Float): Float {
        if (chargeMicroampHours <= 0 || chargeMicroampHours == Int.MAX_VALUE) return Float.NaN
        if (levelPercent.isNaN() || levelPercent <= 0f || levelPercent >= 100f) return Float.NaN
        if (currentMilliamps.isNaN() || abs(currentMilliamps) < MIN_CHARGE_CURRENT_MA) return Float.NaN
        val nowMah = chargeMicroampHours / 1000f
        val fullMah = nowMah / (levelPercent / 100f)
        return (fullMah - nowMah) / abs(currentMilliamps) * 60f
    }

    /** Minutes until full from how long the last percent took. */
    fun minutesToFullFromRate(levelPercent: Float, millisPerPercent: Long): Float =
        if (levelPercent.isNaN() || levelPercent >= 100f || millisPerPercent <= 0L) Float.NaN
        else (100f - levelPercent) * millisPerPercent / 60000f

    private const val MIN_CHARGE_CURRENT_MA = 20f

    /** Power in watts from current (mA, either sign) and voltage (mV). */
    fun powerWatts(milliamps: Float, millivolts: Int): Float =
        if (milliamps.isNaN() || millivolts <= 0) Float.NaN else abs(milliamps) * millivolts / 1_000_000f
}

/** Step counting from the phone's hardware step counter, which counts since the last boot. */
object StepMath {
    /** Marker for "no baseline stored yet". */
    const val NO_BASE = -1f

    /**
     * The baseline to count from: [storedBase] when it is still valid, otherwise a new one.
     * A counter below the stored baseline means the phone was restarted (the counter began
     * again at zero), so counting then starts from zero.
     */
    fun baseline(counter: Float, storedBase: Float): Float = when {
        storedBase < 0f -> counter
        counter < storedBase -> 0f
        else -> storedBase
    }

    fun steps(counter: Float, base: Float): Int = maxOf(0f, counter - base).toInt()

    /** Distance walked in metres for a stride length in centimetres. */
    fun distanceMeters(steps: Int, strideCm: Float): Float = steps * strideCm / 100f

    /** Steps per minute from a number of steps taken over a time span. */
    fun cadence(steps: Float, millis: Long): Float = if (millis <= 0L) 0f else steps * 60000f / millis
}

/**
 * Counts steps from accelerometer readings: a step is one swing of the acceleration magnitude
 * above its slow-moving average. Used when the phone's own step counter gives nothing.
 */
class StepDetector(
    /** The swing must rise above this to count as a step, m/s². */
    private val upThreshold: Float,
    /** ...and fall below this before the next step can be counted, m/s². */
    private val downThreshold: Float,
    /** Shortest time between two steps, ms (faster swings are shaking, not walking). */
    private val minIntervalMs: Long
) {
    private var average = Float.NaN
    private var swing = 0f
    private var above = false
    private var lastStepAt = 0L

    /** Feeds one sample (magnitude of the acceleration vector, m/s²); true when it completes a step. */
    fun onSample(magnitude: Float, timeMs: Long): Boolean {
        if (magnitude.isNaN() || magnitude.isInfinite()) return false
        if (average.isNaN()) average = magnitude
        average += AVERAGE_ALPHA * (magnitude - average)
        swing += SWING_ALPHA * (magnitude - average - swing)
        if (!above) {
            if (swing > upThreshold && (lastStepAt == 0L || timeMs - lastStepAt >= minIntervalMs)) {
                above = true
                lastStepAt = timeMs
                return true
            }
        } else if (swing < downThreshold) {
            above = false
        }
        return false
    }

    private companion object {
        const val AVERAGE_ALPHA = 0.02f
        const val SWING_ALPHA = 0.3f
    }
}
