package com.vislupus.toolbox.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Build
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Space
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import com.vislupus.toolbox.R
import java.util.Locale

/** Small helpers for building the programmatic UI; all sizes and colours come from resources. */
object Ui {
    const val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
    const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT

    fun px(c: Context, dimenRes: Int): Int = c.resources.getDimensionPixelSize(dimenRes)

    fun pxF(c: Context, dimenRes: Int): Float = c.resources.getDimension(dimenRes)

    fun locale(c: Context): Locale = c.resources.configuration.locales[0]

    /** Formats a number with a fixed number of decimals in the app language. */
    fun num(c: Context, value: Float, decimals: Int): String {
        if (value.isNaN() || value.isInfinite()) return c.getString(R.string.no_value)
        val text = String.format(locale(c), "%." + decimals + "f", value)
        // A tiny negative value rounds to "-0.0"; show it as plain zero.
        return if (text.startsWith("-") && text.none { it in '1'..'9' }) text.substring(1) else text
    }

    /** A distance as "850 m" or "1.2 km", rounded to what such estimates can support. */
    fun distance(c: Context, meters: Float): String = when {
        meters.isNaN() || meters.isInfinite() -> c.getString(R.string.no_value)
        meters < 10f -> num(c, meters, 1) + " " + c.getString(R.string.unit_meter)
        meters < 1000f -> num(c, meters, 0) + " " + c.getString(R.string.unit_meter)
        else -> num(c, meters / 1000f, 1) + " " + c.getString(R.string.unit_kilometer)
    }

    fun themeColor(c: Context, attr: Int): Int {
        val tv = TypedValue()
        if (!c.theme.resolveAttribute(attr, tv, true)) return Color.GRAY
        return if (tv.resourceId != 0) c.getColor(tv.resourceId) else tv.data
    }

    fun accent(c: Context): Int = themeColor(c, android.R.attr.colorAccent)

    /** Resolves a drawable theme attribute such as selectableItemBackground. */
    fun themeDrawable(c: Context, attr: Int): Drawable? {
        val tv = TypedValue()
        if (!c.theme.resolveAttribute(attr, tv, true) || tv.resourceId == 0) return null
        return c.getDrawable(tv.resourceId)
    }

    fun text(
        c: Context,
        sizeRes: Int,
        colorRes: Int,
        bold: Boolean = false,
        centered: Boolean = false
    ): TextView {
        val t = TextView(c)
        t.setTextSize(TypedValue.COMPLEX_UNIT_PX, pxF(c, sizeRes))
        t.setTextColor(c.getColor(colorRes))
        if (bold) t.typeface = Typeface.DEFAULT_BOLD
        if (centered) t.gravity = Gravity.CENTER
        return t
    }

    fun column(c: Context): LinearLayout =
        LinearLayout(c).apply { orientation = LinearLayout.VERTICAL }

    fun row(c: Context): LinearLayout = LinearLayout(c).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
    }

    fun lp(w: Int, h: Int, weight: Float = 0f, top: Int = 0, start: Int = 0): LinearLayout.LayoutParams =
        LinearLayout.LayoutParams(w, h, weight).apply {
            topMargin = top
            marginStart = start
        }

    fun rounded(c: Context, color: Int): GradientDrawable = GradientDrawable().apply {
        shape = GradientDrawable.RECTANGLE
        cornerRadius = pxF(c, R.dimen.corner)
        setColor(color)
    }

    fun ripple(c: Context, content: Drawable): RippleDrawable =
        RippleDrawable(ColorStateList.valueOf(c.getColor(R.color.ripple)), content, null)

    /** Rounded surface container with standard padding. */
    fun card(c: Context): LinearLayout = column(c).apply {
        background = rounded(c, c.getColor(R.color.surface))
        val p = px(c, R.dimen.space_m)
        setPadding(p, p, p, p)
    }

    fun button(c: Context, textRes: Int, primary: Boolean = false, onClick: () -> Unit): Button {
        val b = Button(c)
        b.setText(textRes)
        b.isAllCaps = false
        b.stateListAnimator = null
        b.minHeight = px(c, R.dimen.touch_min)
        b.minimumHeight = px(c, R.dimen.touch_min)
        b.setTextSize(TypedValue.COMPLEX_UNIT_PX, pxF(c, R.dimen.text_body))
        val p = px(c, R.dimen.space_m)
        b.setPadding(p, 0, p, 0)
        styleButton(b, primary)
        b.setOnClickListener { onClick() }
        return b
    }

    fun styleButton(b: Button, primary: Boolean) {
        val c = b.context
        val fill = if (primary) accent(c) else c.getColor(R.color.surface_variant)
        b.setTextColor(c.getColor(if (primary) R.color.on_accent else R.color.on_surface))
        b.background = ripple(c, rounded(c, fill))
    }

    /** Vertically scrolling, padded column used as the root of form-like screens. */
    fun screenColumn(c: Context): Pair<ScrollView, LinearLayout> {
        val col = column(c)
        val p = px(c, R.dimen.space_m)
        col.setPadding(p, p, p, p)
        val scroll = ScrollView(c)
        scroll.isFillViewport = true
        scroll.addView(col, ViewGroup.LayoutParams(MATCH, WRAP))
        return Pair(scroll, col)
    }

    fun gap(c: Context, dimenRes: Int): View = Space(c).apply {
        layoutParams = LinearLayout.LayoutParams(px(c, dimenRes), px(c, dimenRes))
    }

    /** Centred secondary text used for empty / unavailable / hint states. */
    fun message(c: Context, textRes: Int): TextView =
        text(c, R.dimen.text_body, R.color.on_surface_variant, centered = true).apply {
            setText(textRes)
            val p = px(c, R.dimen.space_l)
            setPadding(p, p, p, p)
        }

    /** Caption above a value, centred; returns the container and the value view. */
    fun stat(c: Context, labelRes: Int): Pair<LinearLayout, TextView> {
        val (box, _, value) = statWithLabel(c, labelRes)
        return Pair(box, value)
    }

    /** Like [stat] but also returns the caption view, for captions that change at run time. */
    fun statWithLabel(c: Context, labelRes: Int): Triple<LinearLayout, TextView, TextView> {
        val box = column(c)
        box.gravity = Gravity.CENTER_HORIZONTAL
        val label = text(c, R.dimen.text_caption, R.color.on_surface_variant, centered = true)
        label.setText(labelRes)
        val value = text(c, R.dimen.text_title, R.color.on_surface, bold = true, centered = true)
        value.setText(R.string.no_value)
        box.addView(label, LinearLayout.LayoutParams(MATCH, WRAP))
        box.addView(value, LinearLayout.LayoutParams(MATCH, WRAP))
        return Triple(box, label, value)
    }

    /** A card holding equally wide [stat] cells; returns the card and the value views in order. */
    fun statsCard(c: Context, vararg labelRes: Int): Pair<LinearLayout, List<TextView>> {
        val card = card(c)
        card.orientation = LinearLayout.HORIZONTAL
        val values = ArrayList<TextView>(labelRes.size)
        for (res in labelRes) {
            val (box, value) = stat(c, res)
            card.addView(box, LinearLayout.LayoutParams(0, WRAP, 1f))
            values.add(value)
        }
        return Pair(card, values)
    }

    /** The accent colour at low opacity, for soft icon backgrounds. */
    fun accentSoft(c: Context): Int = (accent(c) and 0x00FFFFFF) or SOFT_ALPHA

    private const val SOFT_ALPHA = 0x26000000

    /** Labelled on/off switch with a comfortable touch height. */
    fun toggle(c: Context, textRes: Int, checked: Boolean, onChange: (Boolean) -> Unit): Switch {
        val s = Switch(c)
        s.setText(textRes)
        s.setTextColor(c.getColor(R.color.on_surface))
        s.setTextSize(TypedValue.COMPLEX_UNIT_PX, pxF(c, R.dimen.text_body))
        s.minimumHeight = px(c, R.dimen.touch_min)
        s.isChecked = checked
        s.setOnCheckedChangeListener { _, value -> onChange(value) }
        return s
    }

    fun copy(c: Context, text: String) {
        val cm = c.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText(c.getString(R.string.app_name), text))
        // Android 13+ shows its own clipboard confirmation.
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            Toast.makeText(c, R.string.copied, Toast.LENGTH_SHORT).show()
        }
    }
}
