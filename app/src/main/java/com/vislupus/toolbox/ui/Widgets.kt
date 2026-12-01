package com.vislupus.toolbox.ui

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.vislupus.toolbox.MainActivity
import com.vislupus.toolbox.R

/** Label with a "-  value  +" control; [onStep] receives -1 or +1. */
class Stepper(c: Context, labelRes: Int, onStep: (Int) -> Unit) {
    val view: LinearLayout = Ui.row(c)
    val value: TextView = Ui.text(c, R.dimen.text_body, R.color.on_surface, bold = true, centered = true)

    init {
        val label = Ui.text(c, R.dimen.text_body, R.color.on_surface)
        label.setText(labelRes)
        val size = Ui.px(c, R.dimen.touch_min)
        val minus = Ui.button(c, R.string.minus) { onStep(-1) }
        minus.contentDescription = c.getString(R.string.decrease)
        val plus = Ui.button(c, R.string.plus) { onStep(1) }
        plus.contentDescription = c.getString(R.string.increase)
        minus.setPadding(0, 0, 0, 0)
        plus.setPadding(0, 0, 0, 0)
        value.minWidth = Ui.px(c, R.dimen.stepper_value_width)
        view.addView(label, LinearLayout.LayoutParams(0, Ui.WRAP, 1f))
        view.addView(minus, LinearLayout.LayoutParams(size, size))
        view.addView(value, LinearLayout.LayoutParams(Ui.WRAP, Ui.WRAP))
        view.addView(plus, LinearLayout.LayoutParams(size, size))
    }
}

/**
 * Standard layout of a live meter: an arc gauge with the reading, a note line, a three-cell
 * statistics card, a rolling graph, then [column] for tool-specific controls.
 */
class MeterPanel(
    c: Context,
    unit: String,
    midLabelRes: Int = R.string.stat_avg,
    firstLabelRes: Int = R.string.stat_min,
    lastLabelRes: Int = R.string.stat_max
) {
    val root: ScrollView
    val column: LinearLayout
    val gauge = GaugeView(c, unit)
    val note: TextView = Ui.text(c, R.dimen.text_body, R.color.on_surface_variant, centered = true)
    val graph = GraphView(c)
    private val hint: TextView = Ui.text(c, R.dimen.text_caption, R.color.on_surface_variant, centered = true)
    private val stats: List<TextView>
    private val noValue = c.getString(R.string.no_value)

    init {
        val (scroll, col) = Ui.screenColumn(c)
        root = scroll
        column = col
        val gap = Ui.px(c, R.dimen.space_m)

        val head = Ui.card(c)
        head.addView(gauge, LinearLayout.LayoutParams(Ui.MATCH, Ui.px(c, R.dimen.gauge_height)))
        head.addView(note, Ui.lp(Ui.MATCH, Ui.WRAP, top = Ui.px(c, R.dimen.space_xs)))
        hint.visibility = View.GONE
        head.addView(hint, Ui.lp(Ui.MATCH, Ui.WRAP, top = Ui.px(c, R.dimen.space_xs)))
        col.addView(head, LinearLayout.LayoutParams(Ui.MATCH, Ui.WRAP))

        val (card, values) = Ui.statsCard(c, firstLabelRes, midLabelRes, lastLabelRes)
        stats = values
        col.addView(card, Ui.lp(Ui.MATCH, Ui.WRAP, top = gap))
        graph.unit = unit
        col.addView(graph, Ui.lp(Ui.MATCH, Ui.px(c, R.dimen.graph_height), top = gap))
    }

    /** Small explanatory line under the note, e.g. how to read the unit. */
    fun setHint(textRes: Int) {
        hint.setText(textRes)
        hint.visibility = View.VISIBLE
    }

    /** Shows the reading and how far the gauge is filled (0..1). */
    fun show(text: String, fraction: Float) = gauge.show(text, fraction)

    /** Shows the "no reading" placeholder with an empty gauge. */
    fun showNone() = gauge.show(noValue, 0f)

    fun showStats(first: String, mid: String, last: String) {
        stats[0].text = first
        stats[1].text = mid
        stats[2].text = last
    }

    /** Adds a tool-specific control below the graph with the standard spacing. */
    fun add(view: View) {
        column.addView(view, Ui.lp(Ui.MATCH, Ui.WRAP, top = Ui.px(view.context, R.dimen.space_m)))
    }

    /** Adds a view right under the previous one with only a small gap (captions, notes). */
    fun addClose(view: View) {
        column.addView(view, Ui.lp(Ui.MATCH, Ui.WRAP, top = Ui.px(view.context, R.dimen.space_xs)))
    }
}

/**
 * Explains why a runtime permission is needed and asks for it only when the user taps.
 * The first entry of [permissions] is the one that must be granted; after a permanent
 * denial the button opens the app's system settings instead of a dialog that would not show.
 */
class PermissionGate(
    private val host: MainActivity,
    private val permissions: Array<String>,
    messageRes: Int
) {
    val view: LinearLayout = Ui.column(host)
    private val button: Button
    private var asked = false
    private var permanentlyDenied = false

    init {
        view.gravity = Gravity.CENTER
        val p = Ui.px(host, R.dimen.space_l)
        view.setPadding(p, p, p, p)
        view.addView(Ui.message(host, messageRes), LinearLayout.LayoutParams(Ui.MATCH, Ui.WRAP))
        button = Ui.button(host, R.string.permission_grant, primary = true) { onClick() }
        view.addView(button, LinearLayout.LayoutParams(Ui.WRAP, Ui.WRAP))
    }

    fun granted(): Boolean =
        host.checkSelfPermission(permissions[0]) == PackageManager.PERMISSION_GRANTED

    /** Call from Screen.onPermissionsResult. */
    fun afterResult() {
        permanentlyDenied =
            asked && !granted() && !host.shouldShowRequestPermissionRationale(permissions[0])
        button.setText(if (permanentlyDenied) R.string.permission_open_settings else R.string.permission_grant)
    }

    private fun onClick() {
        if (permanentlyDenied) {
            openAppSettings(host)
        } else {
            asked = true
            host.requestToolPermissions(permissions)
        }
    }

    companion object {
        fun openAppSettings(host: MainActivity) {
            val intent = Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.fromParts("package", host.packageName, null)
            )
            host.startActivitySafely(intent)
        }
    }
}

/**
 * Card of "label: value" rows. Tapping a row copies its value to the clipboard.
 * [labelWeight] is the share of the width given to the labels (0..1).
 */
class InfoTable(private val c: Context, private val labelWeight: Float = 0.36f) {
    val view: LinearLayout = Ui.card(c)

    init {
        val p = Ui.px(c, R.dimen.space_m)
        view.setPadding(p, Ui.px(c, R.dimen.space_xs), p, Ui.px(c, R.dimen.space_xs))
    }

    /** [compact] rows are lower so that more of them fit on one screen. */
    fun row(labelRes: Int, compact: Boolean = false): TextView {
        val row = Ui.row(c)
        row.minimumHeight = Ui.px(c, if (compact) R.dimen.row_compact else R.dimen.touch_min)
        val label = Ui.text(c, R.dimen.text_caption, R.color.on_surface_variant)
        label.setText(labelRes)
        val value = Ui.text(c, R.dimen.text_body, R.color.on_surface)
        value.setText(R.string.no_value)
        value.gravity = Gravity.END
        row.addView(label, LinearLayout.LayoutParams(0, Ui.WRAP, labelWeight))
        row.addView(value, LinearLayout.LayoutParams(0, Ui.WRAP, 1f - labelWeight))
        row.background = Ui.themeDrawable(c, android.R.attr.selectableItemBackground)
        row.isClickable = true
        row.isFocusable = true
        val placeholder = c.getString(R.string.no_value)
        row.setOnClickListener {
            val text = value.text.toString()
            if (text.isNotEmpty() && text != placeholder) Ui.copy(c, text)
        }
        view.addView(row, LinearLayout.LayoutParams(Ui.MATCH, Ui.WRAP))
        return value
    }
}
