package com.vislupus.toolbox.ui

import android.content.res.ColorStateList
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.Space
import com.vislupus.toolbox.MainActivity
import com.vislupus.toolbox.R

/** Grid of tool tiles. */
class HomeScreen(host: MainActivity) : Screen(host) {
    override fun createView(): View {
        val (scroll, col) = Ui.screenColumn(host)
        val perRow = host.resources.getInteger(R.integer.home_columns)
        val gap = Ui.px(host, R.dimen.space_s)
        Tools.all.chunked(perRow).forEachIndexed { rowIndex, chunk ->
            val row = LinearLayout(host)
            row.orientation = LinearLayout.HORIZONTAL
            for (i in 0 until perRow) {
                val cell = if (i < chunk.size) tile(chunk[i]) else Space(host)
                row.addView(cell, Ui.lp(0, Ui.MATCH, 1f, start = if (i == 0) 0 else gap))
            }
            col.addView(row, Ui.lp(Ui.MATCH, Ui.WRAP, top = if (rowIndex == 0) 0 else gap))
        }
        return scroll
    }

    private fun tile(tool: ToolDef): View {
        val box = Ui.column(host)
        box.gravity = Gravity.CENTER
        box.background = Ui.ripple(host, Ui.rounded(host, host.getColor(R.color.surface)))
        box.minimumHeight = Ui.px(host, R.dimen.tile_min_height)
        val p = Ui.px(host, R.dimen.space_s)
        box.setPadding(p, p, p, p)

        // Icon on a soft round badge in the accent colour.
        val icon = ImageView(host)
        icon.setImageResource(tool.iconRes)
        icon.imageTintList = ColorStateList.valueOf(Ui.accent(host))
        icon.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(Ui.accentSoft(host))
        }
        val inner = Ui.px(host, R.dimen.badge_padding)
        icon.setPadding(inner, inner, inner, inner)
        val badge = Ui.px(host, R.dimen.badge_size)
        box.addView(icon, LinearLayout.LayoutParams(badge, badge))

        val label = Ui.text(host, R.dimen.text_caption, R.color.on_surface, centered = true)
        label.setText(tool.titleRes)
        label.maxLines = 2
        box.addView(label, Ui.lp(Ui.MATCH, Ui.WRAP, top = p))

        box.isClickable = true
        box.isFocusable = true
        box.setOnClickListener { host.show(tool.id) }
        return box
    }
}
