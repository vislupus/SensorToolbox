package com.vislupus.toolbox.domain

import java.nio.charset.Charset

/** Decoding helpers for NFC tag content. Pure byte handling, no Android classes. */
object Tags {
    private const val HEX = "0123456789ABCDEF"

    /** Bytes as upper-case hex pairs joined by [separator], e.g. "04:A2:1B". */
    fun hex(bytes: ByteArray?, separator: String = ":", limit: Int = Int.MAX_VALUE): String {
        if (bytes == null || bytes.isEmpty()) return ""
        val text = StringBuilder()
        val n = minOf(bytes.size, limit)
        for (i in 0 until n) {
            if (i > 0) text.append(separator)
            val v = bytes[i].toInt() and 0xFF
            text.append(HEX[v shr 4]).append(HEX[v and 0x0F])
        }
        if (bytes.size > n) text.append('…')
        return text.toString()
    }

    /**
     * Text of an NDEF "T" (text) record: the first byte holds the encoding flag (bit 7, UTF-16
     * when set) and the length of the language code that precedes the text.
     */
    fun ndefText(payload: ByteArray?): String {
        if (payload == null || payload.isEmpty()) return ""
        val status = payload[0].toInt() and 0xFF
        val languageLength = status and 0x3F
        val start = 1 + languageLength
        if (start > payload.size) return ""
        val charset: Charset = if (status and 0x80 != 0) Charsets.UTF_16 else Charsets.UTF_8
        return String(payload, start, payload.size - start, charset)
    }

    /** Language code of an NDEF text record, e.g. "en"; empty when absent. */
    fun ndefLanguage(payload: ByteArray?): String {
        if (payload == null || payload.isEmpty()) return ""
        val length = payload[0].toInt() and 0x3F
        if (length == 0 || 1 + length > payload.size) return ""
        return String(payload, 1, length, Charsets.US_ASCII)
    }

    /**
     * Shows a payload as text when it is valid, printable UTF-8 and as hex otherwise;
     * long content is cut at [maxChars] characters or [maxBytes] bytes.
     */
    fun readable(payload: ByteArray?, maxChars: Int = 300, maxBytes: Int = 64): String {
        if (payload == null || payload.isEmpty()) return ""
        val text = String(payload, Charsets.UTF_8)
        val printable = text.none { it == '�' || (it < ' ' && it != '\n' && it != '\r' && it != '\t') }
        if (!printable) return hex(payload, " ", maxBytes)
        return if (text.length > maxChars) text.substring(0, maxChars) + "…" else text
    }
}
