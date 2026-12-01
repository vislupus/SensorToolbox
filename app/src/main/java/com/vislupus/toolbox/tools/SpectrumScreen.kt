package com.vislupus.toolbox.tools

import android.Manifest
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Handler
import android.os.Looper
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import com.vislupus.toolbox.MainActivity
import com.vislupus.toolbox.R
import com.vislupus.toolbox.config.AppConfig
import com.vislupus.toolbox.domain.Fft
import com.vislupus.toolbox.domain.Pitch
import com.vislupus.toolbox.domain.Spectrum
import com.vislupus.toolbox.ui.PermissionGate
import com.vislupus.toolbox.ui.Screen
import com.vislupus.toolbox.ui.Ui
import kotlin.math.max

/**
 * Sound spectrum: which frequencies the microphone hears, as bars on a logarithmic frequency
 * scale from bass to treble, plus the strongest frequency and the musical note closest to it.
 * Audio is analysed in memory only while the screen is visible; nothing is recorded.
 */
class SpectrumScreen(host: MainActivity) : Screen(host) {
    private val main = Handler(Looper.getMainLooper())
    private lateinit var gate: PermissionGate
    private lateinit var content: View
    private lateinit var frequency: TextView
    private lateinit var note: TextView
    private lateinit var bars: SpectrumView

    @Volatile
    private var worker: Worker? = null

    override fun createView(): View {
        val frame = FrameLayout(host)
        val col = Ui.column(host)
        val p = Ui.px(host, R.dimen.space_m)
        col.setPadding(p, p, p, p)
        frequency = Ui.text(host, R.dimen.text_value_m, R.color.on_surface, bold = true, centered = true)
        frequency.setText(R.string.no_value)
        note = Ui.text(host, R.dimen.text_body, R.color.on_surface_variant, centered = true)
        note.setText(R.string.spectrum_listening)
        bars = SpectrumView(host)
        bars.contentDescription = str(R.string.tool_spectrum)
        val hint = Ui.text(host, R.dimen.text_caption, R.color.on_surface_variant, centered = true)
        hint.setText(R.string.spectrum_note)
        col.addView(frequency, LinearLayout.LayoutParams(Ui.MATCH, Ui.WRAP))
        col.addView(note, LinearLayout.LayoutParams(Ui.MATCH, Ui.WRAP))
        col.addView(bars, Ui.lp(Ui.MATCH, 0, 1f, top = p))
        col.addView(hint, Ui.lp(Ui.MATCH, Ui.WRAP, top = Ui.px(host, R.dimen.space_s)))
        content = col

        gate = PermissionGate(host, arrayOf(Manifest.permission.RECORD_AUDIO), R.string.sound_permission_reason)
        frame.addView(col, FrameLayout.LayoutParams(Ui.MATCH, Ui.MATCH))
        frame.addView(gate.view, FrameLayout.LayoutParams(Ui.MATCH, Ui.MATCH))
        return frame
    }

    override fun onStart() = refresh()

    override fun onStop() = stopWorker()

    override fun onPermissionsResult() {
        gate.afterResult()
        refresh()
    }

    private fun refresh() {
        val granted = gate.granted()
        content.visibility = if (granted) View.VISIBLE else View.GONE
        gate.view.visibility = if (granted) View.GONE else View.VISIBLE
        if (granted) startWorker() else stopWorker()
    }

    private fun startWorker() {
        if (worker != null) return
        val w = Worker()
        worker = w
        w.start()
    }

    private fun stopWorker() {
        val w = worker ?: return
        worker = null
        w.running = false
        w.interrupt()
        main.removeCallbacksAndMessages(null)
    }

    /** Main thread: one analysed block. [peakHz] is NaN when nothing stands out. */
    private fun onFrame(source: Worker, levels: FloatArray, peakHz: Float) {
        if (worker !== source) return
        bars.show(levels)
        if (peakHz.isNaN()) {
            frequency.setText(R.string.no_value)
            note.setText(R.string.spectrum_listening)
            return
        }
        frequency.text = host.getString(R.string.spectrum_frequency, Ui.num(host, peakHz, if (peakHz < 1000f) 1 else 0))
        val nearest = Pitch.nearest(peakHz)
        note.text = if (nearest == null) str(R.string.no_value) else {
            val cents = if (nearest.cents > 0) "+" + nearest.cents else nearest.cents.toString()
            host.getString(R.string.spectrum_note_value, nearest.toString(), cents)
        }
    }

    private fun onFailure(source: Worker) {
        if (worker !== source) return
        worker = null
        frequency.setText(R.string.no_value)
        note.setText(R.string.sound_unavailable)
    }

    /** Bars over a logarithmic frequency axis; each bar falls back slowly after a sound ends. */
    private class SpectrumView(context: Context) : View(context) {
        private val shown = FloatArray(AppConfig.SPECTRUM_BANDS) { AppConfig.SPECTRUM_MIN_DB }
        private val bar = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = Ui.accent(context)
        }
        private val grid = Paint().apply {
            style = Paint.Style.STROKE
            strokeWidth = Ui.pxF(context, R.dimen.stroke_thin)
            color = context.getColor(R.color.outline)
        }
        private val label = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = Ui.pxF(context, R.dimen.text_axis)
            textAlign = Paint.Align.CENTER
            color = context.getColor(R.color.on_surface_variant)
        }
        private val unit = Ui.pxF(context, R.dimen.space_s)
        private val marks = floatArrayOf(100f, 1000f, 10000f)
        private val markLabels = arrayOf("100 Hz", "1 kHz", "10 kHz")

        init {
            background = Ui.rounded(context, context.getColor(R.color.surface))
        }

        fun show(levels: FloatArray) {
            for (i in shown.indices) {
                val level = if (i < levels.size) levels[i] else AppConfig.SPECTRUM_MIN_DB
                shown[i] = max(level, shown[i] - AppConfig.SPECTRUM_DECAY_DB)
            }
            invalidate()
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val left = unit
            val right = width - unit
            val top = unit
            val bottom = height - unit - label.textSize - unit / 2f
            if (right <= left || bottom <= top) return
            val span = AppConfig.SPECTRUM_MAX_DB - AppConfig.SPECTRUM_MIN_DB
            val slot = (right - left) / shown.size
            canvas.drawLine(left, bottom, right, bottom, grid)
            canvas.drawLine(left, (top + bottom) / 2f, right, (top + bottom) / 2f, grid)

            // Frequency marks at their place on the logarithmic axis.
            val logMin = Math.log10(AppConfig.SPECTRUM_MIN_HZ.toDouble())
            val logSpan = Math.log10(AppConfig.SPECTRUM_MAX_HZ.toDouble()) - logMin
            for (i in marks.indices) {
                val x = left + ((Math.log10(marks[i].toDouble()) - logMin) / logSpan).toFloat() * (right - left)
                canvas.drawLine(x, top, x, bottom, grid)
                canvas.drawText(markLabels[i], x, height - unit, label)
            }
            for (i in shown.indices) {
                val part = ((shown[i] - AppConfig.SPECTRUM_MIN_DB) / span).coerceIn(0f, 1f)
                if (part <= 0f) continue
                val x = left + i * slot
                canvas.drawRect(x + slot * 0.12f, bottom - part * (bottom - top), x + slot * 0.88f, bottom, bar)
            }
        }
    }

    /** Reads the microphone, runs the FFT and posts one frame per half block (about 20 a second). */
    private inner class Worker : Thread("sound-spectrum") {
        @Volatile
        var running = true

        override fun run() {
            val rate = AppConfig.SOUND_SAMPLE_RATE
            val size = AppConfig.SPECTRUM_FFT_SIZE
            val hop = size / 2
            val minBytes = AudioRecord.getMinBufferSize(rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
            if (minBytes <= 0) {
                main.post { onFailure(this) }
                return
            }
            val fft = Fft(size)
            val window = Spectrum.hann(size)
            val edges = Spectrum.bandEdges(AppConfig.SPECTRUM_BANDS, AppConfig.SPECTRUM_MIN_HZ, AppConfig.SPECTRUM_MAX_HZ)
            val samples = ShortArray(size)
            val fresh = ShortArray(hop)
            val input = FloatArray(size)
            val magnitudes = FloatArray(size / 2)
            var record: AudioRecord? = null
            try {
                record = AudioRecord(
                    audioSource(), rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT,
                    max(minBytes, size * 4)
                )
                if (record.state != AudioRecord.STATE_INITIALIZED) {
                    main.post { onFailure(this) }
                    return
                }
                record.startRecording()
                while (running) {
                    var filled = 0
                    while (running && filled < hop) {
                        val n = record.read(fresh, filled, hop - filled)
                        if (n <= 0) {
                            running = false
                            main.post { onFailure(this) }
                            break
                        }
                        filled += n
                    }
                    if (!running) break
                    // Slide the block by half its length so consecutive frames overlap.
                    System.arraycopy(samples, hop, samples, 0, size - hop)
                    System.arraycopy(fresh, 0, samples, size - hop, hop)
                    for (i in 0 until size) input[i] = samples[i] * window[i]
                    fft.magnitudes(input, magnitudes)

                    val levels = FloatArray(AppConfig.SPECTRUM_BANDS)
                    Spectrum.bandLevels(magnitudes, edges, rate, size, levels)
                    val bin = Spectrum.strongestBin(magnitudes, AppConfig.SPECTRUM_MIN_HZ, AppConfig.SPECTRUM_MAX_HZ, rate, size)
                    val loud = bin > 0 && Spectrum.levelDb(magnitudes[bin], size) >= AppConfig.SPECTRUM_NOTE_MIN_DB
                    val peak = if (loud) Spectrum.binFrequency(Spectrum.refinePeak(magnitudes, bin), rate, size) else Float.NaN
                    main.post { onFrame(this, levels, peak) }
                }
            } catch (e: SecurityException) {
                main.post { onFailure(this) }
            } catch (e: IllegalStateException) {
                main.post { onFailure(this) }
            } catch (e: IllegalArgumentException) {
                main.post { onFailure(this) }
            } finally {
                releaseQuietly(record)
            }
        }

        private fun releaseQuietly(record: AudioRecord?) {
            if (record == null) return
            try {
                if (record.recordingState == AudioRecord.RECORDSTATE_RECORDING) record.stop()
            } catch (e: IllegalStateException) {
                // Already stopped by the system; release below is still required.
            }
            record.release()
        }

        /** Prefers an input path without automatic gain control or noise suppression. */
        private fun audioSource(): Int {
            val audio = host.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            val unprocessed = audio.getProperty(AudioManager.PROPERTY_SUPPORT_AUDIO_SOURCE_UNPROCESSED)
            return if (unprocessed == "true") MediaRecorder.AudioSource.UNPROCESSED
            else MediaRecorder.AudioSource.VOICE_RECOGNITION
        }
    }
}
