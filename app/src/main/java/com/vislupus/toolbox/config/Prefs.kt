package com.vislupus.toolbox.config

import android.content.Context
import android.content.SharedPreferences

/**
 * User preferences. Precedence: validated stored value -> [AppConfig] default.
 * Unknown, out-of-range or wrongly typed values silently fall back to the default,
 * so older or damaged preference files never crash the app.
 */
class Prefs(context: Context) {
    private val sp: SharedPreferences =
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    var theme: String
        get() = choice(K_THEME, AppConfig.THEMES, AppConfig.DEFAULT_THEME)
        set(v) = putString(K_THEME, v)

    /** Used on Android 8-12 only; Android 13+ keeps the per-app language in the system. */
    var language: String
        get() = choice(K_LANGUAGE, AppConfig.LANGUAGES, AppConfig.DEFAULT_LANGUAGE)
        set(v) = putString(K_LANGUAGE, v)

    var accent: String
        get() = choice(K_ACCENT, AppConfig.ACCENTS, AppConfig.DEFAULT_ACCENT)
        set(v) = putString(K_ACCENT, v)

    var textScale: Float
        get() {
            val v = float(K_TEXT_SCALE, AppConfig.DEFAULT_TEXT_SCALE, 0.5f, 2f)
            return AppConfig.TEXT_SCALES.firstOrNull { it == v } ?: AppConfig.DEFAULT_TEXT_SCALE
        }
        set(v) = putFloat(K_TEXT_SCALE, v)

    var speedUnit: String
        get() = choice(K_SPEED_UNIT, AppConfig.SPEED_UNITS, AppConfig.DEFAULT_SPEED_UNIT)
        set(v) = putString(K_SPEED_UNIT, v)

    var keepScreenOn: Boolean
        get() = bool(K_KEEP_SCREEN_ON, AppConfig.DEFAULT_KEEP_SCREEN_ON)
        set(v) = putBool(K_KEEP_SCREEN_ON, v)

    var metalThreshold: Float
        get() = float(
            K_METAL_THRESHOLD, AppConfig.METAL_THRESHOLD_DEFAULT,
            AppConfig.METAL_THRESHOLD_MIN, AppConfig.METAL_THRESHOLD_MAX
        )
        set(v) = putFloat(K_METAL_THRESHOLD, v)

    var metalSound: Boolean
        get() = bool(K_METAL_SOUND, AppConfig.METAL_SOUND_DEFAULT)
        set(v) = putBool(K_METAL_SOUND, v)

    var levelZeroX: Float
        get() = zero(K_LEVEL_ZERO_X)
        set(v) = putFloat(K_LEVEL_ZERO_X, v)

    var levelZeroY: Float
        get() = zero(K_LEVEL_ZERO_Y)
        set(v) = putFloat(K_LEVEL_ZERO_Y, v)

    var levelZeroEdge: Float
        get() = zero(K_LEVEL_ZERO_EDGE)
        set(v) = putFloat(K_LEVEL_ZERO_EDGE, v)

    var luxFactor: Float
        get() = float(
            K_LUX_FACTOR, AppConfig.LUX_FACTOR_DEFAULT,
            AppConfig.LUX_FACTOR_MIN, AppConfig.LUX_FACTOR_MAX
        )
        set(v) = putFloat(K_LUX_FACTOR, v)

    var soundCalibration: Float
        get() = float(
            K_SOUND_CAL, AppConfig.SOUND_CAL_DEFAULT,
            AppConfig.SOUND_CAL_MIN, AppConfig.SOUND_CAL_MAX
        )
        set(v) = putFloat(K_SOUND_CAL, v)

    var compassTrueNorth: Boolean
        get() = bool(K_COMPASS_TRUE, AppConfig.COMPASS_TRUE_NORTH_DEFAULT)
        set(v) = putBool(K_COMPASS_TRUE, v)

    var rulerFactor: Float
        get() = float(
            K_RULER_FACTOR, AppConfig.RULER_FACTOR_DEFAULT,
            AppConfig.RULER_FACTOR_MIN, AppConfig.RULER_FACTOR_MAX
        )
        set(v) = putFloat(K_RULER_FACTOR, v)

    var morseUnitMs: Float
        get() = float(
            K_MORSE_UNIT, AppConfig.MORSE_UNIT_DEFAULT_MS,
            AppConfig.MORSE_UNIT_MIN_MS, AppConfig.MORSE_UNIT_MAX_MS
        )
        set(v) = putFloat(K_MORSE_UNIT, v)

    var morseRepeat: Boolean
        get() = bool(K_MORSE_REPEAT, AppConfig.MORSE_REPEAT_DEFAULT)
        set(v) = putBool(K_MORSE_REPEAT, v)

    /** Hardware step-counter value at the last reset; negative means "not set yet". */
    var stepBase: Float
        get() = float(K_STEP_BASE, -1f, -1f, Float.MAX_VALUE)
        set(v) = putFloat(K_STEP_BASE, v)

    var stepGoal: Float
        get() = float(K_STEP_GOAL, AppConfig.STEP_GOAL_DEFAULT, AppConfig.STEP_GOAL_MIN, AppConfig.STEP_GOAL_MAX)
        set(v) = putFloat(K_STEP_GOAL, v)

    var strideCm: Float
        get() = float(K_STRIDE, AppConfig.STRIDE_DEFAULT_CM, AppConfig.STRIDE_MIN_CM, AppConfig.STRIDE_MAX_CM)
        set(v) = putFloat(K_STRIDE, v)

    /** Not validated here: the converter falls back to its default for unknown ids. */
    var unitCategory: String
        get() = string(K_UNIT_CATEGORY, AppConfig.UNITS_DEFAULT_CATEGORY)
        set(v) = putString(K_UNIT_CATEGORY, v)

    /** Removes every stored preference; all getters then return the project defaults. */
    fun resetAll() {
        sp.edit().clear().apply()
    }

    private fun zero(key: String): Float =
        float(key, 0f, -AppConfig.LEVEL_ZERO_LIMIT_DEG, AppConfig.LEVEL_ZERO_LIMIT_DEG)

    private fun string(key: String, def: String): String =
        try {
            sp.getString(key, def) ?: def
        } catch (e: ClassCastException) {
            def
        }

    private fun choice(key: String, allowed: List<String>, def: String): String {
        val v = string(key, def)
        return if (v in allowed) v else def
    }

    private fun float(key: String, def: Float, min: Float, max: Float): Float {
        val v = try {
            sp.getFloat(key, def)
        } catch (e: ClassCastException) {
            def
        }
        return if (v.isNaN()) def else v.coerceIn(min, max)
    }

    private fun bool(key: String, def: Boolean): Boolean =
        try {
            sp.getBoolean(key, def)
        } catch (e: ClassCastException) {
            def
        }

    private fun putString(key: String, v: String) = sp.edit().putString(key, v).apply()
    private fun putFloat(key: String, v: Float) = sp.edit().putFloat(key, v).apply()
    private fun putBool(key: String, v: Boolean) = sp.edit().putBoolean(key, v).apply()

    private companion object {
        const val FILE = "settings"
        const val K_THEME = "theme"
        const val K_LANGUAGE = "language"
        const val K_ACCENT = "accent"
        const val K_TEXT_SCALE = "text_scale"
        const val K_SPEED_UNIT = "speed_unit"
        const val K_KEEP_SCREEN_ON = "keep_screen_on"
        const val K_METAL_THRESHOLD = "metal_threshold"
        const val K_METAL_SOUND = "metal_sound"
        const val K_LEVEL_ZERO_X = "level_zero_x"
        const val K_LEVEL_ZERO_Y = "level_zero_y"
        const val K_LEVEL_ZERO_EDGE = "level_zero_edge"
        const val K_LUX_FACTOR = "lux_factor"
        const val K_SOUND_CAL = "sound_calibration"
        const val K_COMPASS_TRUE = "compass_true_north"
        const val K_RULER_FACTOR = "ruler_factor"
        const val K_UNIT_CATEGORY = "unit_category"
        const val K_MORSE_UNIT = "morse_unit_ms"
        const val K_MORSE_REPEAT = "morse_repeat"
        const val K_STEP_BASE = "step_base"
        const val K_STEP_GOAL = "step_goal"
        const val K_STRIDE = "stride_cm"
    }
}
