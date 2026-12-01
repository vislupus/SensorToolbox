package com.vislupus.toolbox.tools

import android.Manifest
import android.content.Context
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Handler
import android.os.Looper
import android.view.View
import android.widget.FrameLayout
import android.widget.TextView
import com.vislupus.toolbox.MainActivity
import com.vislupus.toolbox.R
import com.vislupus.toolbox.config.AppConfig
import com.vislupus.toolbox.domain.Axis
import com.vislupus.toolbox.domain.SoundMath
import com.vislupus.toolbox.domain.Stats
import com.vislupus.toolbox.domain.snapToStep
import com.vislupus.toolbox.ui.MeterPanel
import com.vislupus.toolbox.ui.PermissionGate
import com.vislupus.toolbox.ui.Screen
import com.vislupus.toolbox.ui.Stepper
import com.vislupus.toolbox.ui.Ui
import kotlin.math.max

/**
 * Sound level meter. Audio is analysed in memory only while the screen is visible;
 * nothing is recorded, stored or sent anywhere.
 */
class SoundScreen(host: MainActivity) : Screen(host) {
    private val main = Handler(Looper.getMainLooper())
    private val stats = Stats()
    private val leq = SoundMath.Leq()
    private lateinit var panel: MeterPanel
    private lateinit var gate: PermissionGate
    private lateinit var calibrationView: TextView
    private var calibration = host.prefs.soundCalibration

    @Volatile
    private var worker: Worker? = null

    override fun createView(): View {
        val frame = FrameLayout(host)
        panel = MeterPanel(host, str(R.string.unit_db), R.string.stat_leq)
        panel.note.setText(R.string.sound_note)
        panel.graph.fixedMin = AppConfig.SOUND_GRAPH_MIN_DB
        panel.graph.fixedMax = AppConfig.SOUND_GRAPH_MAX_DB

        val stepper = Stepper(host, R.string.sound_calibration) { direction ->
            calibration = snapToStep(
                calibration + direction * AppConfig.SOUND_CAL_STEP, AppConfig.SOUND_CAL_STEP,
                AppConfig.SOUND_CAL_MIN, AppConfig.SOUND_CAL_MAX
            )
            host.prefs.soundCalibration = calibration
            showCalibration()
            resetStats()
        }
        calibrationView = stepper.value
        showCalibration()
        panel.add(stepper.view)
        val hint = Ui.text(host, R.dimen.text_caption, R.color.on_surface_variant, centered = true)
        hint.setText(R.string.sound_disclaimer)
        panel.add(hint)
        panel.add(Ui.button(host, R.string.reset) { resetStats() })

        gate = PermissionGate(host, arrayOf(Manifest.permission.RECORD_AUDIO), R.string.sound_permission_reason)
        frame.addView(panel.root, FrameLayout.LayoutParams(Ui.MATCH, Ui.MATCH))
        frame.addView(gate.view, FrameLayout.LayoutParams(Ui.MATCH, Ui.MATCH))
        return frame
    }

    private fun showCalibration() {
        val sign = if (calibration > 0f) "+" else ""
        calibrationView.text = sign + Ui.num(host, calibration, 0) + " " + str(R.string.unit_db)
    }

    private fun resetStats() {
        stats.reset()
        leq.reset()
        panel.graph.clear()
    }

    override fun onStart() = refresh()

    override fun onStop() = stopWorker()

    override fun onPermissionsResult() {
        gate.afterResult()
        refresh()
    }

    private fun refresh() {
        val granted = gate.granted()
        panel.root.visibility = if (granted) View.VISIBLE else View.GONE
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

    /** Runs on the main thread. */
    private fun onLevel(source: Worker, dbfs: Float) {
        if (worker !== source) return
        val db = max(0f, dbfs + AppConfig.SOUND_BASE_OFFSET_DB + calibration)
        stats.add(db)
        leq.add(db)
        panel.graph.push(db)
        panel.show(
            Ui.num(host, db, 0),
            Axis.fraction(db, AppConfig.SOUND_GRAPH_MIN_DB, AppConfig.SOUND_GRAPH_MAX_DB)
        )
        panel.showStats(Ui.num(host, stats.min, 0), Ui.num(host, leq.value, 0), Ui.num(host, stats.max, 0))
        panel.note.setText(describe(db))
    }

    private fun onFailure(source: Worker) {
        if (worker !== source) return
        worker = null
        panel.showNone()
        panel.note.setText(R.string.sound_unavailable)
    }

    private fun describe(db: Float): Int = when {
        db < 30f -> R.string.sound_very_quiet
        db < 50f -> R.string.sound_quiet
        db < 65f -> R.string.sound_moderate
        db < 80f -> R.string.sound_loud
        else -> R.string.sound_very_loud
    }

    /** Reads the microphone on its own thread and posts one level per analysis window. */
    private inner class Worker : Thread("sound-meter") {
        @Volatile
        var running = true

        override fun run() {
            val rate = AppConfig.SOUND_SAMPLE_RATE
            val window = rate * AppConfig.SOUND_WINDOW_MS / 1000
            val minBytes = AudioRecord.getMinBufferSize(
                rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT
            )
            if (minBytes <= 0) {
                main.post { onFailure(this) }
                return
            }
            var record: AudioRecord? = null
            try {
                record = AudioRecord(
                    audioSource(), rate, AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT, max(minBytes, window * 4)
                )
                if (record.state != AudioRecord.STATE_INITIALIZED) {
                    main.post { onFailure(this) }
                    return
                }
                record.startRecording()
                val buffer = ShortArray(window)
                while (running) {
                    var filled = 0
                    while (running && filled < window) {
                        val n = record.read(buffer, filled, window - filled)
                        if (n <= 0) {
                            running = false
                            main.post { onFailure(this) }
                            break
                        }
                        filled += n
                    }
                    if (!running) break
                    val level = SoundMath.dbfs(SoundMath.rms(buffer, filled))
                    main.post { onLevel(this, level) }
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
