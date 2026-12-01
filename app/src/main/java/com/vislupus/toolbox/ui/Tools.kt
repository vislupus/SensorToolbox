package com.vislupus.toolbox.ui

import com.vislupus.toolbox.MainActivity
import com.vislupus.toolbox.R
import com.vislupus.toolbox.tools.BatteryScreen
import com.vislupus.toolbox.tools.BluetoothScreen
import com.vislupus.toolbox.tools.CellScreen
import com.vislupus.toolbox.tools.CompassScreen
import com.vislupus.toolbox.tools.GpsScreen
import com.vislupus.toolbox.tools.LevelScreen
import com.vislupus.toolbox.tools.LuxScreen
import com.vislupus.toolbox.tools.MetalScreen
import com.vislupus.toolbox.tools.MorseScreen
import com.vislupus.toolbox.tools.NetScreen
import com.vislupus.toolbox.tools.NfcScreen
import com.vislupus.toolbox.tools.PedometerScreen
import com.vislupus.toolbox.tools.ProtractorScreen
import com.vislupus.toolbox.tools.RulerScreen
import com.vislupus.toolbox.tools.SensorsScreen
import com.vislupus.toolbox.tools.SoundScreen
import com.vislupus.toolbox.tools.SpectrumScreen
import com.vislupus.toolbox.tools.SpeedScreen
import com.vislupus.toolbox.tools.UnitsScreen
import com.vislupus.toolbox.tools.VibrationScreen
import com.vislupus.toolbox.tools.WifiScreen

class ToolDef(
    val id: String,
    val titleRes: Int,
    val iconRes: Int,
    val create: (MainActivity) -> Screen
)

/** The tool catalogue. The order here is the order of the tiles on the home screen. */
object Tools {
    const val HOME = "home"
    const val SETTINGS = "settings"

    val all: List<ToolDef> = listOf(
        ToolDef("level", R.string.tool_level, R.drawable.ic_level) { LevelScreen(it) },
        ToolDef("compass", R.string.tool_compass, R.drawable.ic_compass) { CompassScreen(it) },
        ToolDef("ruler", R.string.tool_ruler, R.drawable.ic_ruler) { RulerScreen(it) },
        ToolDef("protractor", R.string.tool_protractor, R.drawable.ic_protractor) { ProtractorScreen(it) },
        ToolDef("sound", R.string.tool_sound, R.drawable.ic_sound) { SoundScreen(it) },
        ToolDef("spectrum", R.string.tool_spectrum, R.drawable.ic_spectrum) { SpectrumScreen(it) },
        ToolDef("lux", R.string.tool_lux, R.drawable.ic_lux) { LuxScreen(it) },
        ToolDef("vibration", R.string.tool_vibration, R.drawable.ic_vibration) { VibrationScreen(it) },
        ToolDef("metal", R.string.tool_metal, R.drawable.ic_metal) { MetalScreen(it) },
        ToolDef("gps", R.string.tool_gps, R.drawable.ic_gps) { GpsScreen(it) },
        ToolDef("speed", R.string.tool_speed, R.drawable.ic_speed) { SpeedScreen(it) },
        ToolDef("cell", R.string.tool_cell, R.drawable.ic_cell) { CellScreen(it) },
        ToolDef("wifi", R.string.tool_wifi, R.drawable.ic_wifi) { WifiScreen(it) },
        ToolDef("bluetooth", R.string.tool_bluetooth, R.drawable.ic_bluetooth) { BluetoothScreen(it) },
        ToolDef("net", R.string.tool_net, R.drawable.ic_net) { NetScreen(it) },
        ToolDef("nfc", R.string.tool_nfc, R.drawable.ic_nfc) { NfcScreen(it) },
        ToolDef("morse", R.string.tool_morse, R.drawable.ic_morse) { MorseScreen(it) },
        ToolDef("sensors", R.string.tool_sensors, R.drawable.ic_sensors) { SensorsScreen(it) },
        ToolDef("battery", R.string.tool_battery, R.drawable.ic_battery) { BatteryScreen(it) },
        ToolDef("pedometer", R.string.tool_pedometer, R.drawable.ic_pedometer) { PedometerScreen(it) },
        ToolDef("units", R.string.tool_units, R.drawable.ic_units) { UnitsScreen(it) }
    )

    fun find(id: String): ToolDef? = all.firstOrNull { it.id == id }
}
