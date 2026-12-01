package com.vislupus.toolbox.config

/**
 * Single source of truth for build-time behaviour defaults, ranges and tuning values.
 * Every value here needs a rebuild to change; user-adjustable values live in [Prefs]
 * and are validated against the ranges declared here. See CONFIG.md.
 */
object AppConfig {
    // ---- General UI -------------------------------------------------------------------------
    /** Minimum time between text refreshes of a live readout, ms (graphs still get every sample). */
    const val UI_TEXT_INTERVAL_MS = 120L

    /** Rolling line charts keep GRAPH_POINTS time buckets of GRAPH_BUCKET_MS each (60 s in total). */
    const val GRAPH_POINTS = 240
    const val GRAPH_BUCKET_MS = 250L

    // ---- Settings choices (first entry is not special; defaults are named explicitly) ---------
    const val THEME_SYSTEM = "system"
    const val THEME_LIGHT = "light"
    const val THEME_DARK = "dark"
    val THEMES = listOf(THEME_SYSTEM, THEME_LIGHT, THEME_DARK)
    const val DEFAULT_THEME = THEME_SYSTEM

    const val LANG_SYSTEM = "system"
    val LANGUAGES = listOf(LANG_SYSTEM, "en", "bg")
    const val DEFAULT_LANGUAGE = LANG_SYSTEM

    val ACCENTS = listOf("teal", "blue", "green", "orange", "red", "purple")
    const val DEFAULT_ACCENT = "teal"

    /** Multipliers applied on top of the system font scale. */
    val TEXT_SCALES = listOf(0.85f, 1.0f, 1.15f, 1.3f)
    const val DEFAULT_TEXT_SCALE = 1.0f

    val SPEED_UNITS = listOf("kmh", "mph", "kn", "ms")
    const val DEFAULT_SPEED_UNIT = "kmh"

    const val DEFAULT_KEEP_SCREEN_ON = true

    // ---- Metal detector (magnetometer, microtesla) --------------------------------------------
    const val METAL_THRESHOLD_DEFAULT = 80f
    const val METAL_THRESHOLD_MIN = 40f
    const val METAL_THRESHOLD_MAX = 400f
    const val METAL_THRESHOLD_STEP = 10f
    const val METAL_SOUND_DEFAULT = true
    /** Beep volume 0..100 and timing; the beep repeats faster as the field grows. */
    const val BEEP_VOLUME = 70
    const val BEEP_DURATION_MS = 60
    const val BEEP_INTERVAL_SLOW_MS = 600L
    const val BEEP_INTERVAL_FAST_MS = 120L

    /** Field strength at which the gauge is full, µT. */
    const val METAL_GAUGE_MAX_UT = 200f

    // ---- Level / protractor plumb (accelerometer) ---------------------------------------------
    /** Low-pass factor 0..1 for accelerometer smoothing (smaller = steadier, slower). */
    const val TILT_FILTER_ALPHA = 0.12f
    /** Reading counts as level within this many degrees. */
    const val LEVEL_TOLERANCE_DEG = 0.3f
    /** Tilt at which the bubble reaches the edge of the vial, degrees. */
    const val LEVEL_RANGE_DEG = 15f
    /** The phone is treated as lying flat when |z| exceeds this fraction of gravity. */
    const val LEVEL_FLAT_Z_FRACTION = 0.75f
    /** Largest zero offset a calibration may store, degrees. */
    const val LEVEL_ZERO_LIMIT_DEG = 10f

    // ---- Lux meter ------------------------------------------------------------------------------
    const val LUX_FACTOR_DEFAULT = 1.0f
    const val LUX_FACTOR_MIN = 0.5f
    const val LUX_FACTOR_MAX = 2.0f
    const val LUX_FACTOR_STEP = 0.05f

    /** Illuminance at which the (logarithmic) gauge is full, lx. */
    const val LUX_GAUGE_MAX = 100000f

    /**
     * Daylight-only estimates. Lux weights light by human vision, so converting to energy or
     * photon units needs the spectrum; these factors are for sunlight and are wrong for lamps.
     * 120 lx per W/m² (1000 W/m² of sunlight is about 120 klx); 54 lx per µmol/m²/s.
     */
    const val LUX_PER_WM2_SUNLIGHT = 120f
    const val LUX_PER_PPFD_SUNLIGHT = 54f

    // ---- Sound meter ----------------------------------------------------------------------------
    const val SOUND_SAMPLE_RATE = 44100
    /** Analysis window, ms (one reading per window). */
    const val SOUND_WINDOW_MS = 125
    /** dB added to dBFS before the user calibration; phone microphones are not calibrated. */
    const val SOUND_BASE_OFFSET_DB = 90f
    const val SOUND_CAL_DEFAULT = 0f
    const val SOUND_CAL_MIN = -30f
    const val SOUND_CAL_MAX = 30f
    const val SOUND_CAL_STEP = 1f
    const val SOUND_GRAPH_MIN_DB = 20f
    const val SOUND_GRAPH_MAX_DB = 110f

    // ---- Vibration meter ------------------------------------------------------------------------
    /** Gravity low-pass factor used only when the device has no linear-acceleration sensor. */
    const val VIBRATION_GRAVITY_ALPHA = 0.9f
    /** Window over which the peak used for the intensity estimate is held, ms. */
    const val VIBRATION_PEAK_HOLD_MS = 1500L

    /** Acceleration at which the gauge is full, m/s². */
    const val VIBRATION_GAUGE_MAX = 5f

    // ---- Compass --------------------------------------------------------------------------------
    const val COMPASS_FILTER_ALPHA = 0.15f
    const val COMPASS_TRUE_NORTH_DEFAULT = false

    // ---- GPS / speed / satellites ---------------------------------------------------------------
    const val GPS_INTERVAL_MS = 1000L
    /** Fixes slower than this (m/s) or less accurate than the limit (m) do not add trip distance. */
    const val SPEED_MIN_MOVING_MS = 0.5f
    const val SPEED_MAX_ACCURACY_M = 25f
    /** A satellite counts as having a usable signal from this carrier-to-noise density, dB-Hz. */
    const val GNSS_USABLE_CN0 = 20f
    /** Satellites needed for a three-dimensional position fix. */
    const val GNSS_NEEDED = 4
    /** Top of the signal-strength bars, dB-Hz. */
    const val GNSS_CN0_MAX = 50f

    // ---- Mobile and Wi-Fi signal ---------------------------------------------------------------
    /** How often the mobile cell information is refreshed, ms (the modem limits faster polling). */
    const val CELL_INTERVAL_MS = 2000L
    const val CELL_GRAPH_MIN_DBM = -130f
    const val CELL_GRAPH_MAX_DBM = -50f
    const val CELL_MAX_NEIGHBOURS = 12
    const val WIFI_INTERVAL_MS = 1000L
    const val WIFI_GRAPH_MIN_DBM = -100f
    const val WIFI_GRAPH_MAX_DBM = -30f
    /** Android allows about four scans per two minutes; ask no more often than this, ms. */
    const val WIFI_SCAN_INTERVAL_MS = 30000L
    /** How often the list of nearby networks is rebuilt from the system's cached scan, ms. */
    const val WIFI_NEARBY_INTERVAL_MS = 5000L
    const val WIFI_MAX_NETWORKS = 20

    /** Mobile signal radar: the centre and the outer ring, dBm. */
    const val CELL_RADAR_STRONG_DBM = -50f
    const val CELL_RADAR_WEAK_DBM = -130f
    const val RADAR_MAX_ITEMS = 12
    /**
     * How long a transmitter stays on a radar after it was last reported, ms. Scans often miss
     * one for a cycle; this keeps the picture steady.
     */
    const val RADAR_HOLD_MS = 15000L
    const val RADAR_LABEL_CHARS = 12

    // ---- Internet test --------------------------------------------------------------------------
    /** Server offering GET /__down?bytes=N and POST /__up (Cloudflare's public speed test). */
    const val NET_TEST_BASE_URL = "https://speed.cloudflare.com"
    const val NET_LATENCY_SAMPLES = 8
    /** Each of download and upload stops after this time or after its byte limit, whichever is first. */
    const val NET_PHASE_MS = 8000L
    const val NET_DOWNLOAD_BYTES = 60_000_000L
    const val NET_UPLOAD_BYTES = 20_000_000L
    /** Smaller limits on metered connections (mobile data). */
    const val NET_DOWNLOAD_BYTES_METERED = 20_000_000L
    const val NET_UPLOAD_BYTES_METERED = 8_000_000L
    const val NET_DOWNLOAD_STREAMS = 3
    const val NET_UPLOAD_STREAMS = 2
    const val NET_TIMEOUT_MS = 6000
    /** Speed at which the (logarithmic) gauge is full, Mbit/s. */
    const val NET_GAUGE_MAX_MBPS = 1000f

    // ---- Sensors and battery --------------------------------------------------------------------
    /** Minimum time between text updates of one sensor row, ms. */
    const val SENSOR_ROW_INTERVAL_MS = 250L
    const val BATTERY_INTERVAL_MS = 1000L
    /**
     * Android defines the battery current in microamperes, but some phones report milliamperes.
     * Raw values larger than this are treated as microamperes.
     */
    const val BATTERY_MICROAMP_THRESHOLD = 20000

    // ---- Bluetooth radar ------------------------------------------------------------------------
    const val BLUETOOTH_INTERVAL_MS = 1000L
    /** Signal level assumed at one metre when estimating the distance, dBm. */
    const val BLUETOOTH_DBM_AT_1M = -59f
    const val BLUETOOTH_MAX_ROWS = 30

    // ---- Sound spectrum -------------------------------------------------------------------------
    /** FFT length in samples (a power of two): 4096 at 44.1 kHz resolves about 11 Hz. */
    const val SPECTRUM_FFT_SIZE = 4096
    const val SPECTRUM_BANDS = 48
    const val SPECTRUM_MIN_HZ = 40f
    const val SPECTRUM_MAX_HZ = 16000f
    /** Vertical range of the bars, dB relative to the loudest possible sine. */
    const val SPECTRUM_MIN_DB = -90f
    const val SPECTRUM_MAX_DB = -10f
    /** A tone must be at least this strong before its frequency and note are named. */
    const val SPECTRUM_NOTE_MIN_DB = -65f
    /** How fast a bar falls back after a sound ends, dB per frame. */
    const val SPECTRUM_DECAY_DB = 3f

    // ---- Pedometer ------------------------------------------------------------------------------
    const val STEP_GOAL_DEFAULT = 10000f
    const val STEP_GOAL_MIN = 1000f
    const val STEP_GOAL_MAX = 50000f
    const val STEP_GOAL_STEP = 1000f
    /** Stride length in centimetres used for the distance estimate. */
    const val STRIDE_DEFAULT_CM = 75f
    const val STRIDE_MIN_CM = 40f
    const val STRIDE_MAX_CM = 120f
    const val STRIDE_STEP_CM = 1f
    /**
     * Fallback step detection from the accelerometer: a step is a swing of the acceleration
     * above STEP_SWING_UP that falls back below STEP_SWING_DOWN (m/s²), at most one every
     * STEP_MIN_INTERVAL_MS.
     */
    const val STEP_SWING_UP = 1.2f
    const val STEP_SWING_DOWN = 0.4f
    const val STEP_MIN_INTERVAL_MS = 280L
    /** Window for the steps-per-minute figure, ms. */
    const val STEP_PACE_WINDOW_MS = 20000L

    // ---- Morse light ----------------------------------------------------------------------------
    /** Length of one dot, ms. Phone LEDs need tens of ms to switch, so very short units smear. */
    const val MORSE_UNIT_DEFAULT_MS = 200f
    const val MORSE_UNIT_MIN_MS = 80f
    const val MORSE_UNIT_MAX_MS = 600f
    const val MORSE_UNIT_STEP_MS = 20f
    const val MORSE_REPEAT_DEFAULT = false
    const val MORSE_MAX_CHARS = 200

    // ---- Ruler ----------------------------------------------------------------------------------
    const val RULER_FACTOR_DEFAULT = 1.0f
    const val RULER_FACTOR_MIN = 0.8f
    const val RULER_FACTOR_MAX = 1.2f
    const val RULER_FACTOR_STEP = 0.005f

    // ---- Unit converter -------------------------------------------------------------------------
    const val UNITS_DEFAULT_CATEGORY = "length"
}
