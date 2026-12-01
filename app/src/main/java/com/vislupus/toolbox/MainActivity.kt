package com.vislupus.toolbox

import android.app.Activity
import android.app.AlertDialog
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import com.vislupus.toolbox.config.AppConfig
import com.vislupus.toolbox.config.Prefs
import com.vislupus.toolbox.platform.Api33
import com.vislupus.toolbox.ui.HomeScreen
import com.vislupus.toolbox.ui.Screen
import com.vislupus.toolbox.ui.SettingsScreen
import com.vislupus.toolbox.ui.Tools
import com.vislupus.toolbox.ui.Ui
import java.util.Locale

/**
 * The only Activity. Hosts one [Screen] at a time below a small title bar, applies the
 * user's theme / language / text-size overrides and forwards lifecycle and permission events.
 */
class MainActivity : Activity() {
    lateinit var prefs: Prefs
        private set

    private lateinit var titleView: TextView
    private lateinit var backButton: ImageButton
    private lateinit var settingsButton: ImageButton
    private lateinit var content: FrameLayout

    private var current: Screen? = null
    private var currentId = Tools.HOME
    private var resumed = false
    private var backCallback: Any? = null

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(newBase)
        val p = Prefs(newBase)
        val override = Configuration()
        when (p.theme) {
            AppConfig.THEME_LIGHT -> override.uiMode = Configuration.UI_MODE_NIGHT_NO
            AppConfig.THEME_DARK -> override.uiMode = Configuration.UI_MODE_NIGHT_YES
        }
        val scale = p.textScale
        if (scale != 1f) {
            // Multiply, never replace: the system accessibility font size stays in effect.
            override.fontScale = newBase.resources.configuration.fontScale * scale
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            val lang = p.language
            if (lang != AppConfig.LANG_SYSTEM) override.setLocale(Locale.forLanguageTag(lang))
        }
        applyOverrideConfiguration(override)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = Prefs(this)
        theme.applyStyle(accentStyle(prefs.accent), true)
        setContentView(buildLayout())
        setupSystemBars()
        show(savedInstanceState?.getString(KEY_SCREEN) ?: Tools.HOME)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(KEY_SCREEN, currentId)
    }

    override fun onResume() {
        super.onResume()
        resumed = true
        current?.onStart()
    }

    override fun onPause() {
        current?.onStop()
        resumed = false
        super.onPause()
    }

    override fun onDestroy() {
        setBackHandling(false)
        super.onDestroy()
    }

    /** Replaces the visible screen. Unknown ids fall back to the home grid. */
    fun show(id: String) {
        val tool = Tools.find(id)
        val targetId = if (tool != null || id == Tools.SETTINGS) id else Tools.HOME
        current?.let { if (resumed) it.onStop() }
        content.removeAllViews()

        val screen: Screen
        val titleRes: Int
        when {
            tool != null -> {
                screen = tool.create(this)
                titleRes = tool.titleRes
            }
            targetId == Tools.SETTINGS -> {
                screen = SettingsScreen(this)
                titleRes = R.string.settings
            }
            else -> {
                screen = HomeScreen(this)
                titleRes = R.string.app_name
            }
        }
        current = screen
        currentId = targetId
        val home = targetId == Tools.HOME
        titleView.setText(titleRes)
        backButton.visibility = if (home) View.GONE else View.VISIBLE
        settingsButton.visibility = if (home) View.VISIBLE else View.GONE
        content.addView(screen.createView(), FrameLayout.LayoutParams(Ui.MATCH, Ui.MATCH))

        if (tool != null && prefs.keepScreenOn) {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        setBackHandling(!home)
        if (resumed) screen.onStart()
    }

    fun requestToolPermissions(permissions: Array<String>) {
        requestPermissions(permissions, REQUEST_PERMISSIONS)
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQUEST_PERMISSIONS) current?.onPermissionsResult()
    }

    /** Starts an external activity; shows a message instead of crashing when nothing can handle it. */
    fun startActivitySafely(intent: Intent) {
        try {
            startActivity(intent)
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(this, R.string.no_app_found, Toast.LENGTH_SHORT).show()
        }
    }

    /**
     * Shows a dialog tinted with the user's accent colour. Dialog themes are separate from
     * the activity theme, so the runtime accent overlay has to be applied to them as well.
     */
    fun showDialog(builder: AlertDialog.Builder) {
        val dialog = builder.create()
        dialog.context.theme.applyStyle(accentStyle(prefs.accent), true)
        dialog.show()
    }

    val isNight: Boolean
        get() = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES

    // Android 8-12 deliver Back here; Android 13+ uses the callback registered in setBackHandling.
    @Deprecated("Deprecated in the platform; still required below Android 13")
    @Suppress("DEPRECATION")
    override fun onBackPressed() {
        if (currentId != Tools.HOME) show(Tools.HOME) else super.onBackPressed()
    }

    private fun setBackHandling(intercept: Boolean) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        val existing = backCallback
        if (intercept && existing == null) {
            backCallback = Api33.registerBack(this) { show(Tools.HOME) }
        } else if (!intercept && existing != null) {
            Api33.unregisterBack(this, existing)
            backCallback = null
        }
    }

    private fun buildLayout(): View {
        val root = Ui.column(this)
        root.setBackgroundColor(getColor(R.color.background))

        val bar = Ui.row(this)
        val barHeight = Ui.px(this, R.dimen.bar_height)
        val side = Ui.px(this, R.dimen.space_s)
        bar.setPadding(side, 0, side, 0)

        backButton = iconButton(R.drawable.ic_back, R.string.back) { show(Tools.HOME) }
        settingsButton = iconButton(R.drawable.ic_settings, R.string.settings) { show(Tools.SETTINGS) }
        titleView = Ui.text(this, R.dimen.text_title, R.color.on_surface, bold = true)
        titleView.maxLines = 1
        titleView.gravity = Gravity.CENTER_VERTICAL
        titleView.setPadding(side, 0, side, 0)

        val touch = Ui.px(this, R.dimen.touch_min)
        bar.addView(backButton, LinearLayout.LayoutParams(touch, touch))
        bar.addView(titleView, LinearLayout.LayoutParams(0, Ui.WRAP, 1f))
        bar.addView(settingsButton, LinearLayout.LayoutParams(touch, touch))

        content = FrameLayout(this)
        root.addView(bar, LinearLayout.LayoutParams(Ui.MATCH, barHeight))
        root.addView(content, LinearLayout.LayoutParams(Ui.MATCH, 0, 1f))

        // Edge-to-edge: keep content clear of system bars, display cutouts and the keyboard.
        root.setOnApplyWindowInsetsListener { v, insets ->
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val i = insets.getInsets(
                    WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout() or WindowInsets.Type.ime()
                )
                v.setPadding(i.left, i.top, i.right, i.bottom)
            } else {
                @Suppress("DEPRECATION")
                v.setPadding(
                    insets.systemWindowInsetLeft, insets.systemWindowInsetTop,
                    insets.systemWindowInsetRight, insets.systemWindowInsetBottom
                )
            }
            insets
        }
        return root
    }

    private fun iconButton(iconRes: Int, descriptionRes: Int, onClick: () -> Unit): ImageButton {
        val b = ImageButton(this)
        b.setImageResource(iconRes)
        b.imageTintList = ColorStateList.valueOf(getColor(R.color.on_surface))
        b.background = Ui.themeDrawable(this, android.R.attr.selectableItemBackgroundBorderless)
        b.contentDescription = getString(descriptionRes)
        b.setOnClickListener { onClick() }
        return b
    }

    @Suppress("DEPRECATION")
    private fun setupSystemBars() {
        val light = !isNight
        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor = Color.TRANSPARENT
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isNavigationBarContrastEnforced = false
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            window.setDecorFitsSystemWindows(false)
            val mask = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or
                WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
            window.insetsController?.setSystemBarsAppearance(if (light) mask else 0, mask)
        } else {
            var flags = View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
                View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
                View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
            if (light) {
                flags = flags or View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or
                    View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
            }
            window.decorView.systemUiVisibility = flags
        }
    }

    private fun accentStyle(accent: String): Int = when (accent) {
        "blue" -> R.style.Accent_Blue
        "green" -> R.style.Accent_Green
        "orange" -> R.style.Accent_Orange
        "red" -> R.style.Accent_Red
        "purple" -> R.style.Accent_Purple
        else -> R.style.Accent_Teal
    }

    private companion object {
        const val KEY_SCREEN = "screen"
        const val REQUEST_PERMISSIONS = 1
    }
}
