package com.vislupus.toolbox.ui

import android.app.AlertDialog
import android.content.pm.PackageManager
import android.os.Build
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import com.vislupus.toolbox.MainActivity
import com.vislupus.toolbox.R
import com.vislupus.toolbox.config.AppConfig
import com.vislupus.toolbox.domain.SpeedUnits
import com.vislupus.toolbox.platform.Api33

/** Appearance and behaviour preferences with reset-to-defaults. */
class SettingsScreen(host: MainActivity) : Screen(host) {
    override fun createView(): View {
        val (scroll, col) = Ui.screenColumn(host)
        val prefs = host.prefs
        val gap = Ui.px(host, R.dimen.space_s)

        val themeLabels = listOf(str(R.string.theme_system), str(R.string.theme_light), str(R.string.theme_dark))
        col.addView(choiceRow(R.string.setting_theme, AppConfig.THEMES, themeLabels, prefs.theme) {
            prefs.theme = it
            host.recreate()
        })

        val languageLabels = listOf(str(R.string.language_system), "English", "Български")
        col.addView(choiceRow(R.string.setting_language, AppConfig.LANGUAGES, languageLabels, currentLanguage()) {
            setLanguage(it)
        }, Ui.lp(Ui.MATCH, Ui.WRAP, top = gap))

        val accentLabels = host.resources.getStringArray(R.array.accent_names).toList()
        col.addView(choiceRow(R.string.setting_accent, AppConfig.ACCENTS, accentLabels, prefs.accent) {
            prefs.accent = it
            host.recreate()
        }, Ui.lp(Ui.MATCH, Ui.WRAP, top = gap))

        val scaleValues = AppConfig.TEXT_SCALES.map { it.toString() }
        val scaleLabels = host.resources.getStringArray(R.array.text_scale_names).toList()
        col.addView(choiceRow(R.string.setting_text_size, scaleValues, scaleLabels, prefs.textScale.toString()) {
            prefs.textScale = it.toFloatOrNull() ?: AppConfig.DEFAULT_TEXT_SCALE
            host.recreate()
        }, Ui.lp(Ui.MATCH, Ui.WRAP, top = gap))

        val unitLabels = AppConfig.SPEED_UNITS.map { SpeedUnits.symbol(it) }
        col.addView(choiceRow(R.string.setting_speed_unit, AppConfig.SPEED_UNITS, unitLabels, prefs.speedUnit) {
            prefs.speedUnit = it
            host.show(Tools.SETTINGS)
        }, Ui.lp(Ui.MATCH, Ui.WRAP, top = gap))

        val keepOn = Ui.toggle(host, R.string.setting_keep_screen_on, prefs.keepScreenOn) { prefs.keepScreenOn = it }
        val keepCard = Ui.card(host)
        keepCard.addView(keepOn, LinearLayout.LayoutParams(Ui.MATCH, Ui.WRAP))
        col.addView(keepCard, Ui.lp(Ui.MATCH, Ui.WRAP, top = gap))

        col.addView(Ui.button(host, R.string.setting_reset) { confirmReset() },
            Ui.lp(Ui.MATCH, Ui.WRAP, top = Ui.px(host, R.dimen.space_l)))

        val about = Ui.text(host, R.dimen.text_caption, R.color.on_surface_variant, centered = true)
        about.text = host.getString(R.string.about, str(R.string.app_name), versionName())
        col.addView(about, Ui.lp(Ui.MATCH, Ui.WRAP, top = Ui.px(host, R.dimen.space_l)))
        return scroll
    }

    private fun choiceRow(
        labelRes: Int,
        values: List<String>,
        labels: List<String>,
        current: String,
        onPick: (String) -> Unit
    ): View {
        val card = Ui.card(host)
        card.background = Ui.ripple(host, Ui.rounded(host, host.getColor(R.color.surface)))
        card.gravity = Gravity.CENTER_VERTICAL
        card.minimumHeight = Ui.px(host, R.dimen.touch_min)
        val title = Ui.text(host, R.dimen.text_body, R.color.on_surface)
        title.setText(labelRes)
        val index = values.indexOf(current).coerceAtLeast(0)
        val value = Ui.text(host, R.dimen.text_caption, R.color.on_surface_variant)
        value.text = labels.getOrElse(index) { "" }
        card.addView(title, LinearLayout.LayoutParams(Ui.MATCH, Ui.WRAP))
        card.addView(value, LinearLayout.LayoutParams(Ui.MATCH, Ui.WRAP))
        card.isClickable = true
        card.isFocusable = true
        card.setOnClickListener {
            host.showDialog(
                AlertDialog.Builder(host)
                    .setTitle(labelRes)
                    .setSingleChoiceItems(labels.toTypedArray(), index) { dialog, which ->
                        dialog.dismiss()
                        if (which in values.indices && values[which] != current) onPick(values[which])
                    }
                    .setNegativeButton(android.R.string.cancel, null)
            )
        }
        return card
    }

    private fun currentLanguage(): String =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) Api33.languageTag(host)
        else host.prefs.language

    private fun setLanguage(tag: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Api33.setLanguage(host, tag)
        } else {
            host.prefs.language = tag
            host.recreate()
        }
    }

    private fun confirmReset() {
        host.showDialog(
            AlertDialog.Builder(host)
                .setTitle(R.string.setting_reset)
                .setMessage(R.string.setting_reset_message)
                .setPositiveButton(R.string.setting_reset_confirm) { _, _ ->
                    host.prefs.resetAll()
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        Api33.setLanguage(host, AppConfig.LANG_SYSTEM)
                    }
                    host.recreate()
                }
                .setNegativeButton(android.R.string.cancel, null)
        )
    }

    private fun versionName(): String =
        try {
            host.packageManager.getPackageInfo(host.packageName, 0).versionName ?: ""
        } catch (e: PackageManager.NameNotFoundException) {
            ""
        }
}
