package com.vislupus.toolbox.tools

import android.content.Intent
import android.nfc.NdefRecord
import android.nfc.NfcAdapter
import android.nfc.Tag
import android.nfc.tech.IsoDep
import android.nfc.tech.MifareClassic
import android.nfc.tech.MifareUltralight
import android.nfc.tech.Ndef
import android.nfc.tech.NfcA
import android.nfc.tech.NfcF
import android.nfc.tech.NfcV
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import com.vislupus.toolbox.MainActivity
import com.vislupus.toolbox.R
import com.vislupus.toolbox.domain.Tags
import com.vislupus.toolbox.ui.InfoTable
import com.vislupus.toolbox.ui.Screen
import com.vislupus.toolbox.ui.Ui

/**
 * NFC tag reader. Hold a tag against the back of the phone: the tool shows its identifier,
 * technologies and type, and the NDEF content stored on it (texts, links, other records).
 * It only reads what the tag presents by itself: nothing is written, links are shown but
 * never opened, and payment cards reveal only their technology, not their data.
 */
class NfcScreen(host: MainActivity) : Screen(host), NfcAdapter.ReaderCallback {
    private val adapter: NfcAdapter? = NfcAdapter.getDefaultAdapter(host)
    private val main = Handler(Looper.getMainLooper())
    private lateinit var status: TextView
    private lateinit var settings: Button
    private lateinit var id: TextView
    private lateinit var technologies: TextView
    private lateinit var type: TextView
    private lateinit var memory: TextView
    private lateinit var content: TextView
    private var reading = false
    private var count = 0

    /** Everything worth showing about one tag, prepared off the main thread. */
    private class TagInfo(val id: String, val technologies: String, val type: String, val memory: String, val content: String)

    override fun createView(): View {
        if (adapter == null) return Ui.message(host, R.string.nfc_missing)
        val (scroll, col) = Ui.screenColumn(host)
        val gap = Ui.px(host, R.dimen.space_m)
        status = Ui.text(host, R.dimen.text_body, R.color.on_surface, centered = true)
        col.addView(status, LinearLayout.LayoutParams(Ui.MATCH, Ui.WRAP))
        settings = Ui.button(host, R.string.nfc_open_settings, primary = true) {
            host.startActivitySafely(Intent(Settings.ACTION_NFC_SETTINGS))
        }
        col.addView(settings, Ui.lp(Ui.MATCH, Ui.WRAP, top = gap))

        val table = InfoTable(host)
        id = table.row(R.string.nfc_id)
        technologies = table.row(R.string.nfc_technologies)
        type = table.row(R.string.nfc_type)
        memory = table.row(R.string.nfc_memory)
        col.addView(table.view, Ui.lp(Ui.MATCH, Ui.WRAP, top = gap))

        val card = Ui.card(host)
        val title = Ui.text(host, R.dimen.text_caption, R.color.on_surface_variant)
        title.setText(R.string.nfc_content)
        content = Ui.text(host, R.dimen.text_body, R.color.on_surface)
        content.setTextIsSelectable(true)
        content.setText(R.string.no_value)
        card.addView(title, LinearLayout.LayoutParams(Ui.MATCH, Ui.WRAP))
        card.addView(content, Ui.lp(Ui.MATCH, Ui.WRAP, top = Ui.px(host, R.dimen.space_xs)))
        col.addView(card, Ui.lp(Ui.MATCH, Ui.WRAP, top = gap))

        val note = Ui.text(host, R.dimen.text_caption, R.color.on_surface_variant, centered = true)
        note.setText(R.string.nfc_note)
        col.addView(note, Ui.lp(Ui.MATCH, Ui.WRAP, top = gap))
        return scroll
    }

    override fun onStart() {
        val nfc = adapter ?: return
        val enabled = nfc.isEnabled
        settings.visibility = if (enabled) View.GONE else View.VISIBLE
        if (!enabled) {
            status.setText(R.string.nfc_off)
            return
        }
        if (count == 0) status.setText(R.string.nfc_ready)
        // Reader mode gives this screen every tag while it is open, without the system
        // chooser, and switches itself off again in onStop.
        nfc.enableReaderMode(host, this, READER_FLAGS, null)
        reading = true
    }

    override fun onStop() {
        if (reading) adapter?.disableReaderMode(host)
        reading = false
    }

    /** Called by the NFC service on its own thread. */
    override fun onTagDiscovered(tag: Tag) {
        val info = describe(tag)
        main.post { show(info) }
    }

    private fun show(info: TagInfo) {
        if (!reading) return
        count++
        status.text = host.getString(R.string.nfc_read, count)
        id.text = info.id.ifEmpty { str(R.string.no_value) }
        technologies.text = info.technologies.ifEmpty { str(R.string.no_value) }
        type.text = info.type.ifEmpty { str(R.string.no_value) }
        memory.text = info.memory.ifEmpty { str(R.string.no_value) }
        content.text = info.content.ifEmpty { str(R.string.nfc_no_ndef) }
    }

    private fun describe(tag: Tag): TagInfo {
        val technologies = tag.techList.joinToString(", ") { it.substringAfterLast('.') }
        val type = StringBuilder()
        try {
            MifareClassic.get(tag)?.let {
                type.item("MIFARE Classic " + it.size + " B, " + it.sectorCount + " " + str(R.string.nfc_sectors))
            }
            MifareUltralight.get(tag)?.let {
                type.item(if (it.type == MifareUltralight.TYPE_ULTRALIGHT_C) "MIFARE Ultralight C" else "MIFARE Ultralight")
            }
            if (IsoDep.get(tag) != null) type.item("ISO 14443-4")
            NfcA.get(tag)?.let { type.item("ATQA " + Tags.hex(it.atqa, " ") + ", SAK " + Tags.hex(byteArrayOf(it.sak.toByte()))) }
            NfcF.get(tag)?.let { type.item("FeliCa " + Tags.hex(it.systemCode, " ")) }
            NfcV.get(tag)?.let { type.item("ISO 15693, DSFID " + Tags.hex(byteArrayOf(it.dsfId))) }
        } catch (e: RuntimeException) {
            // The platform's tag classes throw a plain RuntimeException for tags that announce a
            // technology they do not really implement (seen with MIFARE clones). The identifier
            // and technology list above are still valid, so the tag is shown without type details.
        }

        var memory = ""
        val content = StringBuilder()
        val ndef = Ndef.get(tag)
        if (ndef != null) {
            memory = host.getString(
                R.string.nfc_memory_value, ndef.maxSize,
                str(if (ndef.isWritable) R.string.nfc_writable else R.string.nfc_read_only)
            )
            val message = ndef.cachedNdefMessage
            if (message != null) {
                for (record in message.records) {
                    if (content.isNotEmpty()) content.append("\n\n")
                    content.append(describe(record))
                }
            }
        }
        return TagInfo(Tags.hex(tag.id), technologies, type.toString(), memory, content.toString())
    }

    private fun describe(record: NdefRecord): String {
        val uri = record.toUri()
        if (uri != null) return str(R.string.nfc_link) + "\n" + uri
        if (record.tnf == NdefRecord.TNF_WELL_KNOWN && record.type.contentEquals(NdefRecord.RTD_TEXT)) {
            val language = Tags.ndefLanguage(record.payload)
            val label = if (language.isEmpty()) str(R.string.nfc_text) else str(R.string.nfc_text) + " ($language)"
            return label + "\n" + Tags.ndefText(record.payload)
        }
        val kind = record.toMimeType() ?: Tags.readable(record.type).ifEmpty { str(R.string.nfc_record) }
        return kind + "\n" + Tags.readable(record.payload)
    }

    private fun StringBuilder.item(text: String) {
        if (isNotEmpty()) append("\n")
        append(text)
    }

    private companion object {
        const val READER_FLAGS = NfcAdapter.FLAG_READER_NFC_A or NfcAdapter.FLAG_READER_NFC_B or
            NfcAdapter.FLAG_READER_NFC_F or NfcAdapter.FLAG_READER_NFC_V
    }
}
