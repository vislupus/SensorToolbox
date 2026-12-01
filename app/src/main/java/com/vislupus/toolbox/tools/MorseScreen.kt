package com.vislupus.toolbox.tools

import android.content.Context
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.hardware.camera2.CameraAccessException
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.text.Editable
import android.text.InputFilter
import android.text.InputType
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import com.vislupus.toolbox.MainActivity
import com.vislupus.toolbox.R
import com.vislupus.toolbox.config.AppConfig
import com.vislupus.toolbox.domain.Morse
import com.vislupus.toolbox.domain.snapToStep
import com.vislupus.toolbox.ui.Screen
import com.vislupus.toolbox.ui.Stepper
import com.vislupus.toolbox.ui.Ui

/**
 * Morse light: the typed message is converted to Morse code and flashed with the camera
 * LED (no camera permission is needed for the torch). A lamp on the screen blinks in step,
 * and is the only output on phones without a flash. Everything stops when the screen closes.
 */
class MorseScreen(host: MainActivity) : Screen(host) {
    private val camera = host.getSystemService(Context.CAMERA_SERVICE) as CameraManager
    private val torchId: String? = findTorch()
    private val main = Handler(Looper.getMainLooper())
    private lateinit var input: EditText
    private lateinit var code: TextView
    private lateinit var status: TextView
    private lateinit var sendButton: Button
    private lateinit var steadyButton: Button
    private lateinit var unitView: TextView
    private val lamp = GradientDrawable()
    private val lampOff = host.getColor(R.color.surface_variant)
    private val lampOn = Ui.accent(host)

    private var unitMs = host.prefs.morseUnitMs
    private var repeat = host.prefs.morseRepeat
    private var steady = false

    @Volatile
    private var player: Player? = null

    override fun createView(): View {
        val (scroll, col) = Ui.screenColumn(host)
        val gap = Ui.px(host, R.dimen.space_m)

        val form = Ui.card(host)
        input = EditText(host)
        input.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or
            InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS
        input.filters = arrayOf(InputFilter.LengthFilter(AppConfig.MORSE_MAX_CHARS))
        input.setHint(R.string.morse_hint)
        input.minimumHeight = Ui.px(host, R.dimen.touch_min)
        code = Ui.text(host, R.dimen.text_title, R.color.on_surface, bold = true)
        code.typeface = Typeface.MONOSPACE
        code.setTextIsSelectable(true)
        status = Ui.text(host, R.dimen.text_caption, R.color.on_surface_variant)
        form.addView(input, LinearLayout.LayoutParams(Ui.MATCH, Ui.WRAP))
        form.addView(code, Ui.lp(Ui.MATCH, Ui.WRAP, top = Ui.px(host, R.dimen.space_s)))
        form.addView(status, Ui.lp(Ui.MATCH, Ui.WRAP, top = Ui.px(host, R.dimen.space_xs)))
        col.addView(form, LinearLayout.LayoutParams(Ui.MATCH, Ui.WRAP))

        val lampView = View(host)
        lamp.shape = GradientDrawable.OVAL
        lamp.setColor(lampOff)
        lampView.background = lamp
        lampView.contentDescription = str(R.string.morse_lamp)
        val lampSize = Ui.px(host, R.dimen.lamp_size)
        col.addView(lampView, LinearLayout.LayoutParams(lampSize, lampSize).apply {
            topMargin = gap
            gravity = Gravity.CENTER_HORIZONTAL
        })

        val actions = Ui.row(host)
        sendButton = Ui.button(host, R.string.morse_send, primary = true) { toggleSend() }
        steadyButton = Ui.button(host, R.string.morse_light_on) { toggleSteady() }
        actions.addView(sendButton, Ui.lp(0, Ui.WRAP, 1f))
        actions.addView(steadyButton, Ui.lp(0, Ui.WRAP, 1f, start = Ui.px(host, R.dimen.space_s)))
        col.addView(actions, Ui.lp(Ui.MATCH, Ui.WRAP, top = gap))

        val stepper = Stepper(host, R.string.morse_unit) { direction ->
            unitMs = snapToStep(
                unitMs + direction * AppConfig.MORSE_UNIT_STEP_MS, AppConfig.MORSE_UNIT_STEP_MS,
                AppConfig.MORSE_UNIT_MIN_MS, AppConfig.MORSE_UNIT_MAX_MS
            )
            host.prefs.morseUnitMs = unitMs
            showUnit()
            preview()
        }
        unitView = stepper.value
        showUnit()
        col.addView(stepper.view, Ui.lp(Ui.MATCH, Ui.WRAP, top = gap))
        col.addView(Ui.toggle(host, R.string.morse_repeat, repeat) { enabled ->
            repeat = enabled
            host.prefs.morseRepeat = enabled
        }, LinearLayout.LayoutParams(Ui.MATCH, Ui.WRAP))

        if (torchId == null) {
            steadyButton.visibility = View.GONE
            val note = Ui.text(host, R.dimen.text_caption, R.color.on_surface_variant, centered = true)
            note.setText(R.string.morse_no_flash)
            col.addView(note, Ui.lp(Ui.MATCH, Ui.WRAP, top = gap))
        }

        input.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {
            }

            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
            }

            override fun afterTextChanged(s: Editable?) = preview()
        })
        preview()
        return scroll
    }

    private fun findTorch(): String? {
        try {
            for (id in camera.cameraIdList) {
                val traits = camera.getCameraCharacteristics(id)
                val hasFlash = traits.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
                val facesBack = traits.get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK
                if (hasFlash && facesBack) return id
            }
        } catch (e: CameraAccessException) {
            return null
        } catch (e: IllegalArgumentException) {
            return null
        }
        return null
    }

    /** Returns false when the flash could not be switched (for example the camera is in use). */
    private fun setTorch(on: Boolean): Boolean {
        val id = torchId ?: return true
        return try {
            camera.setTorchMode(id, on)
            true
        } catch (e: CameraAccessException) {
            false
        } catch (e: IllegalArgumentException) {
            false
        }
    }

    private fun showUnit() {
        unitView.text = host.getString(R.string.morse_unit_value, unitMs.toInt())
    }

    /** Shows the Morse code of the current text, its duration and any characters left out. */
    private fun preview() {
        val encoded = Morse.encode(input.text.toString())
        code.text = encoded.code
        val text = StringBuilder()
        if (encoded.code.isEmpty()) {
            text.append(str(R.string.morse_empty))
        } else {
            val seconds = Morse.duration(Morse.timeline(encoded.code, unitMs.toLong())) / 1000f
            text.append(host.getString(R.string.morse_duration, Ui.num(host, seconds, 1)))
        }
        if (encoded.skipped.isNotEmpty()) {
            text.append('\n').append(host.getString(R.string.morse_skipped, encoded.skipped))
        }
        status.text = text
    }

    private fun toggleSend() {
        if (player != null) {
            stopPlayer()
            return
        }
        val encoded = Morse.encode(input.text.toString())
        if (encoded.code.isEmpty()) {
            preview()
            return
        }
        if (steady) setSteady(false)
        val p = Player(Morse.timeline(encoded.code, unitMs.toLong()), repeat)
        player = p
        sendButton.setText(R.string.stop)
        p.start()
    }

    /** Stops playback and waits briefly so the flash is reliably off before anything else uses it. */
    private fun stopPlayer() {
        val p = player ?: return
        player = null
        p.running = false
        p.interrupt()
        try {
            p.join(STOP_WAIT_MS)
        } catch (e: InterruptedException) {
            Thread.currentThread().interrupt()
        }
        lamp.setColor(lampOff)
        sendButton.setText(R.string.morse_send)
    }

    private fun toggleSteady() {
        if (player != null) stopPlayer()
        setSteady(!steady)
    }

    private fun setSteady(on: Boolean) {
        if (on && !setTorch(true)) {
            steady = false
            status.setText(R.string.morse_flash_busy)
        } else {
            if (!on) setTorch(false)
            steady = on
        }
        lamp.setColor(if (steady) lampOn else lampOff)
        steadyButton.setText(if (steady) R.string.morse_light_off else R.string.morse_light_on)
    }

    override fun onStop() {
        stopPlayer()
        if (steady) setSteady(false)
    }

    /** Main thread: mirrors the flash on the screen lamp. */
    private fun onSymbol(source: Player, on: Boolean) {
        if (player === source) lamp.setColor(if (on) lampOn else lampOff)
    }

    /** Main thread: playback ended by itself or failed. */
    private fun onFinished(source: Player, failed: Boolean) {
        if (player !== source) return
        player = null
        lamp.setColor(lampOff)
        sendButton.setText(R.string.morse_send)
        if (failed) status.setText(R.string.morse_flash_busy)
    }

    /**
     * Plays a timeline on its own thread so that slow flash switching never blocks the UI.
     * Deadlines are absolute, so switching delays do not accumulate into drift.
     */
    private inner class Player(private val timeline: LongArray, private val loop: Boolean) : Thread("morse-light") {
        @Volatile
        var running = true

        override fun run() {
            var failed = false
            try {
                var deadline = SystemClock.elapsedRealtime()
                do {
                    var i = 0
                    while (running && i < timeline.size) {
                        val on = i % 2 == 0
                        if (!setTorch(on)) {
                            failed = true
                            running = false
                            break
                        }
                        main.post { onSymbol(this, on) }
                        deadline += timeline[i]
                        val wait = deadline - SystemClock.elapsedRealtime()
                        if (wait > 0) sleep(wait)
                        i++
                    }
                } while (running && loop)
            } catch (e: InterruptedException) {
                // Stopped by the user or because the screen closed.
            } finally {
                setTorch(false)
                val result = failed
                main.post { onFinished(this, result) }
            }
        }
    }

    private companion object {
        const val STOP_WAIT_MS = 400L
    }
}
