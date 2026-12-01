package com.vislupus.toolbox.tools

import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.Editable
import android.text.InputType
import android.text.TextUtils
import android.text.TextWatcher
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.AdapterView
import android.widget.BaseAdapter
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.Spinner
import android.widget.TextView
import com.vislupus.toolbox.MainActivity
import com.vislupus.toolbox.R
import com.vislupus.toolbox.domain.UnitConverter
import com.vislupus.toolbox.ui.Screen
import com.vislupus.toolbox.ui.Ui

/**
 * Unit converter. The category is chosen from a drop-down list and gives the screen its
 * colour. The value and its unit share one line: the unit picker takes the width its text
 * needs and the value gets the rest. Below, the value is shown in every unit of the category,
 * one per line in the same layout, with large numbers grouped in threes. Tap a result to copy it.
 */
class UnitsScreen(host: MainActivity) : Screen(host) {
    private lateinit var input: EditText
    private lateinit var categorySpinner: Spinner
    private lateinit var unitSpinner: Spinner
    private lateinit var results: LinearLayout
    private var category = UnitConverter.category(host.prefs.unitCategory)
    private var from = 0
    private var rows: List<Row> = emptyList()

    /** The colour of the current category, used for every highlight on the screen. */
    private var tint = categoryColor(category.id)

    private class Row(val box: LinearLayout, val value: TextView, val unit: TextView)

    override fun createView(): View {
        val (scroll, col) = Ui.screenColumn(host)
        val gap = Ui.px(host, R.dimen.space_s)
        val touch = Ui.px(host, R.dimen.touch_min)

        val form = Ui.card(host)
        categorySpinner = Spinner(host)
        categorySpinner.adapter = LabelAdapter(
            UnitConverter.categories.map { str(categoryName(it.id)) },
            UnitConverter.categories.map { categoryIcon(it.id) },
            UnitConverter.categories.map { categoryColor(it.id) }
        )
        categorySpinner.setSelection(UnitConverter.categories.indexOf(category).coerceAtLeast(0))
        categorySpinner.minimumHeight = touch
        categorySpinner.contentDescription = str(R.string.units_category)
        form.addView(categorySpinner, LinearLayout.LayoutParams(Ui.MATCH, Ui.WRAP))

        // Value and unit on one line: the unit takes what it needs, the value the rest.
        val line = Ui.row(host)
        input = EditText(host)
        input.inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL or
            InputType.TYPE_NUMBER_FLAG_SIGNED
        input.setHint(R.string.units_value)
        input.setSingleLine()
        input.setText("1")
        input.typeface = Typeface.DEFAULT_BOLD
        input.setTextSize(TypedValue.COMPLEX_UNIT_PX, Ui.pxF(host, R.dimen.text_value_m))
        input.minimumHeight = touch
        unitSpinner = Spinner(host)
        unitSpinner.minimumHeight = touch
        unitSpinner.contentDescription = str(R.string.units_from)
        line.addView(input, LinearLayout.LayoutParams(0, Ui.WRAP, 1f))
        line.addView(unitSpinner, Ui.lp(Ui.WRAP, Ui.WRAP, start = gap))
        form.addView(line, Ui.lp(Ui.MATCH, Ui.WRAP, top = Ui.px(host, R.dimen.space_xs)))
        col.addView(form, LinearLayout.LayoutParams(Ui.MATCH, Ui.WRAP))

        results = Ui.column(host)
        col.addView(results, Ui.lp(Ui.MATCH, Ui.WRAP, top = Ui.px(host, R.dimen.space_m)))

        val hint = Ui.text(host, R.dimen.text_caption, R.color.on_surface_variant, centered = true)
        hint.setText(R.string.units_hint)
        col.addView(hint, Ui.lp(Ui.MATCH, Ui.WRAP, top = Ui.px(host, R.dimen.space_m)))

        categorySpinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                val picked = UnitConverter.categories.getOrNull(position) ?: return
                if (picked === category) return
                category = picked
                host.prefs.unitCategory = picked.id
                bindCategory(animate = true)
            }

            override fun onNothingSelected(parent: AdapterView<*>?) {
            }
        }
        unitSpinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                if (position == from || position !in category.units.indices) return
                from = position
                markSource()
                recalculate()
            }

            override fun onNothingSelected(parent: AdapterView<*>?) {
            }
        }
        input.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {
            }

            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
            }

            override fun afterTextChanged(s: Editable?) = recalculate()
        })
        bindCategory(animate = false)
        return scroll
    }

    /** Rebuilds the unit picker and the result lines for the current category. */
    private fun bindCategory(animate: Boolean) {
        from = 0
        tint = categoryColor(category.id)
        // The category colour runs through the whole screen: pickers, input line and results.
        input.backgroundTintList = ColorStateList.valueOf(tint)
        categorySpinner.backgroundTintList = ColorStateList.valueOf(tint)
        unitSpinner.backgroundTintList = ColorStateList.valueOf(tint)
        unitSpinner.adapter = LabelAdapter(category.units.map { it.symbol }, null, null)

        results.removeAllViews()
        val gap = Ui.px(host, R.dimen.space_s)
        val built = ArrayList<Row>(category.units.size)
        category.units.forEachIndexed { index, unit ->
            val row = row(unit.symbol)
            results.addView(row.box, Ui.lp(Ui.MATCH, Ui.WRAP, top = if (index == 0) 0 else gap))
            built.add(row)
        }
        rows = built
        markSource()
        recalculate()
        if (animate) {
            // A short fade keeps the change of the whole list from feeling abrupt.
            results.alpha = 0f
            results.animate().alpha(1f).setDuration(FADE_MS).start()
        }
    }

    /** One result: the value on the left taking all free width, the unit in a pill on the right. */
    private fun row(symbol: String): Row {
        val box = Ui.row(host)
        val side = Ui.px(host, R.dimen.space_m)
        val small = Ui.px(host, R.dimen.space_s)
        box.setPadding(side, small, small, small)
        box.minimumHeight = Ui.px(host, R.dimen.touch_min) + small

        val value = Ui.text(host, R.dimen.text_title, R.color.on_surface, bold = true)
        value.maxLines = 1
        value.ellipsize = TextUtils.TruncateAt.END
        val unit = Ui.text(host, R.dimen.text_body, R.color.on_surface)
        unit.text = symbol
        unit.maxLines = 1
        unit.gravity = Gravity.CENTER
        unit.setPadding(side, Ui.px(host, R.dimen.space_xs), side, Ui.px(host, R.dimen.space_xs))
        box.addView(value, LinearLayout.LayoutParams(0, Ui.WRAP, 1f))
        box.addView(unit, Ui.lp(Ui.WRAP, Ui.WRAP, start = small))

        box.isClickable = true
        box.isFocusable = true
        val placeholder = str(R.string.no_value)
        box.setOnClickListener {
            val text = value.text.toString()
            // Copy the plain number: the grouping spaces would get in the way when pasting.
            if (text != placeholder) Ui.copy(host, UnitConverter.ungroup(text) + " " + symbol)
        }
        return Row(box, value, unit)
    }

    private fun pill(color: Int): GradientDrawable = GradientDrawable().apply {
        shape = GradientDrawable.RECTANGLE
        cornerRadius = Ui.pxF(host, R.dimen.touch_min)
        setColor(color)
    }

    /** Highlights the line of the unit that is being typed in. */
    private fun markSource() {
        val soft = (tint and 0x00FFFFFF) or SOFT_ALPHA
        rows.forEachIndexed { index, row ->
            val selected = index == from
            val shape = Ui.rounded(host, host.getColor(R.color.surface))
            if (selected) shape.setStroke(Ui.px(host, R.dimen.stroke), tint)
            row.box.background = Ui.ripple(host, shape)
            row.unit.background = pill(if (selected) tint else soft)
            row.unit.setTextColor(if (selected) host.getColor(R.color.on_accent) else tint)
            row.unit.typeface = if (selected) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        }
    }

    private fun recalculate() {
        val units = category.units
        if (rows.size != units.size) return
        val source = units.getOrNull(from)
        val amount = UnitConverter.parse(input.text.toString())
        for (i in units.indices) {
            rows[i].value.text =
                if (source == null || amount == null) str(R.string.no_value)
                else UnitConverter.formatGrouped(UnitConverter.convert(amount, source, units[i]))
        }
    }

    /**
     * Drop-down entries drawn in the app's own text style, optionally with a leading icon and a
     * colour per entry. The closed picker shows its choice in bold in that colour.
     */
    private inner class LabelAdapter(
        private val labels: List<String>,
        private val icons: List<Int>?,
        private val colors: List<Int>?
    ) : BaseAdapter() {
        override fun getCount(): Int = labels.size

        override fun getItem(position: Int): Any = labels[position]

        override fun getItemId(position: Int): Long = position.toLong()

        override fun getView(position: Int, convertView: View?, parent: ViewGroup?): View =
            bind(position, convertView, closed = true)

        override fun getDropDownView(position: Int, convertView: View?, parent: ViewGroup?): View =
            bind(position, convertView, closed = false)

        private fun bind(position: Int, convertView: View?, closed: Boolean): View {
            val view = convertView as? TextView ?: Ui.text(host, R.dimen.text_body, R.color.on_surface).apply {
                gravity = Gravity.CENTER_VERTICAL
                maxLines = 1
                minHeight = Ui.px(host, R.dimen.touch_min)
                compoundDrawablePadding = Ui.px(host, R.dimen.space_m)
            }
            val color = colors?.getOrNull(position) ?: tint
            val side = if (closed) 0 else Ui.px(host, R.dimen.space_m)
            view.setPadding(side, 0, side, 0)
            view.text = labels[position]
            view.typeface = if (closed) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            view.setTextColor(if (closed) color else host.getColor(R.color.on_surface))
            view.compoundDrawableTintList = ColorStateList.valueOf(color)
            view.setCompoundDrawablesRelativeWithIntrinsicBounds(icons?.getOrNull(position) ?: 0, 0, 0, 0)
            return view
        }
    }

    /**
     * Each category has its own colour. In the dark theme the colour is lightened so that
     * text in it stays readable on the dark surface.
     */
    private fun categoryColor(id: String): Int {
        val base = host.getColor(
            when (id) {
                "area" -> R.color.cat_area
                "volume" -> R.color.cat_volume
                "mass" -> R.color.cat_mass
                "temperature" -> R.color.cat_temperature
                "speed" -> R.color.cat_speed
                "pressure" -> R.color.cat_pressure
                "energy" -> R.color.cat_energy
                "power" -> R.color.cat_power
                "time" -> R.color.cat_time
                "data" -> R.color.cat_data
                "angle" -> R.color.cat_angle
                else -> R.color.cat_length
            }
        )
        if (!host.isNight) return base
        return Color.rgb(lighten(Color.red(base)), lighten(Color.green(base)), lighten(Color.blue(base)))
    }

    private fun lighten(channel: Int): Int = channel + ((255 - channel) * NIGHT_LIGHTEN).toInt()

    private fun categoryName(id: String): Int = when (id) {
        "area" -> R.string.cat_area
        "volume" -> R.string.cat_volume
        "mass" -> R.string.cat_mass
        "temperature" -> R.string.cat_temperature
        "speed" -> R.string.cat_speed
        "pressure" -> R.string.cat_pressure
        "energy" -> R.string.cat_energy
        "power" -> R.string.cat_power
        "time" -> R.string.cat_time
        "data" -> R.string.cat_data
        "angle" -> R.string.cat_angle
        else -> R.string.cat_length
    }

    private fun categoryIcon(id: String): Int = when (id) {
        "area" -> R.drawable.ic_cat_area
        "volume" -> R.drawable.ic_cat_volume
        "mass" -> R.drawable.ic_cat_mass
        "temperature" -> R.drawable.ic_cat_temperature
        "speed" -> R.drawable.ic_speed
        "pressure" -> R.drawable.ic_cat_pressure
        "energy" -> R.drawable.ic_cat_energy
        "power" -> R.drawable.ic_cat_power
        "time" -> R.drawable.ic_cat_time
        "data" -> R.drawable.ic_cat_data
        "angle" -> R.drawable.ic_cat_angle
        else -> R.drawable.ic_ruler
    }

    private companion object {
        const val FADE_MS = 180L
        const val SOFT_ALPHA = 0x26000000
        const val NIGHT_LIGHTEN = 0.45f
    }
}
