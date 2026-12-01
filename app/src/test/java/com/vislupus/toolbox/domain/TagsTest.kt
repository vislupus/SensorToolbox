package com.vislupus.toolbox.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class TagsTest {
    @Test
    fun hex() {
        assertEquals("04:A2:1B:FF", Tags.hex(byteArrayOf(0x04, 0xA2.toByte(), 0x1B, 0xFF.toByte())))
        assertEquals("00 0F", Tags.hex(byteArrayOf(0, 15), " "))
        assertEquals("01:02…", Tags.hex(byteArrayOf(1, 2, 3), ":", 2))
        assertEquals("", Tags.hex(null))
        assertEquals("", Tags.hex(ByteArray(0)))
    }

    @Test
    fun ndefTextRecords() {
        // Status 0x02: UTF-8, two-letter language code.
        val english = byteArrayOf(0x02, 'e'.code.toByte(), 'n'.code.toByte()) + "Hello".toByteArray()
        assertEquals("Hello", Tags.ndefText(english))
        assertEquals("en", Tags.ndefLanguage(english))
        val bulgarian = byteArrayOf(0x02, 'b'.code.toByte(), 'g'.code.toByte()) + "Здравей".toByteArray(Charsets.UTF_8)
        assertEquals("Здравей", Tags.ndefText(bulgarian))
        // Status 0x82: UTF-16 with byte order mark.
        val wide = byteArrayOf(0x82.toByte(), 'e'.code.toByte(), 'n'.code.toByte()) + "Hi".toByteArray(Charsets.UTF_16)
        assertEquals("Hi", Tags.ndefText(wide))
        assertEquals("", Tags.ndefText(null))
        assertEquals("", Tags.ndefText(ByteArray(0)))
        // A language length that runs past the payload must not crash.
        assertEquals("", Tags.ndefText(byteArrayOf(0x3F, 1, 2)))
        assertEquals("", Tags.ndefLanguage(byteArrayOf(0x3F, 1, 2)))
        assertEquals("", Tags.ndefLanguage(byteArrayOf(0x00)))
    }

    @Test
    fun readablePayloads() {
        assertEquals("plain text", Tags.readable("plain text".toByteArray()))
        assertEquals("00 01 FE", Tags.readable(byteArrayOf(0, 1, 0xFE.toByte())))
        assertEquals("abcde…", Tags.readable("abcdefgh".toByteArray(), maxChars = 5))
        assertEquals("", Tags.readable(null))
    }
}
