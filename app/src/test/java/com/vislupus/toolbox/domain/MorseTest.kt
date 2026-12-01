package com.vislupus.toolbox.domain

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MorseTest {
    @Test
    fun encodesLatinLettersDigitsAndPunctuation() {
        assertEquals("... --- ...", Morse.encode("SOS").code)
        assertEquals("... --- ...", Morse.encode("sos").code)
        assertEquals(".... . .-.. .-.. --- / .-- --- .-. .-.. -..", Morse.encode("Hello world").code)
        assertEquals(".---- ..--- ...-- / ----- ----.", Morse.encode("123 09").code)
        assertEquals("..--.. / .-.-.- / --..--", Morse.encode("? . ,").code)
    }

    @Test
    fun encodesBulgarianCyrillic() {
        // С О С shares its codes with S O S.
        assertEquals("... --- ...", Morse.encode("сос").code)
        // З Д Р А В Е Й
        assertEquals("--.. -.. .-. .- .-- . .---", Morse.encode("Здравей").code)
        assertEquals("---.", Morse.codeOf('Ч'))
        assertEquals("----", Morse.codeOf('ш'))
        assertEquals("--.-", Morse.codeOf('Щ'))
        // Bulgarian standard: Ъ is -..- and Ь is -.-- (they differ from Russian usage).
        assertEquals("-..-", Morse.codeOf('ъ'))
        assertEquals("-.--", Morse.codeOf('ь'))
        assertEquals("..--", Morse.codeOf('Ю'))
        assertEquals(".-.-", Morse.codeOf('я'))
        assertEquals(".---", Morse.codeOf('й'))
    }

    @Test
    fun everyBulgarianLetterHasACode() {
        for (c in "АБВГДЕЖЗИЙКЛМНОПРСТУФХЦЧШЩЪЬЮЯ") {
            val code = Morse.codeOf(c)
            assertEquals("letter $c", true, code != null && code.isNotEmpty() && code.all { it == '.' || it == '-' })
        }
        assertEquals(30, "АБВГДЕЖЗИЙКЛМНОПРСТУФХЦЧШЩЪЬЮЯ".length)
    }

    @Test
    fun unknownCharactersAreSkippedAndReportedOnce() {
        val encoded = Morse.encode("A#B ## €")
        assertEquals(".- -...", encoded.code)
        assertEquals("#€", encoded.skipped)
        assertNull(Morse.codeOf('#'))
        assertEquals("", Morse.encode("").code)
        assertEquals("", Morse.encode("   ").code)
        assertEquals("", Morse.encode("###").code)
    }

    @Test
    fun whitespaceIsNormalised() {
        assertEquals(". / .", Morse.encode("  e \n\t e  ").code)
    }

    @Test
    fun timelineFollowsStandardTiming() {
        val u = 100L
        // E = dot: on 1, then the closing word gap.
        assertArrayEquals(longArrayOf(u, 7 * u), Morse.timeline(".", u))
        // A = dot dash: 1 on, 1 off, 3 on, word gap.
        assertArrayEquals(longArrayOf(u, u, 3 * u, 7 * u), Morse.timeline(".-", u))
        // Two letters: letter gap of 3 units between them.
        assertArrayEquals(longArrayOf(u, 3 * u, u, 7 * u), Morse.timeline(". .", u))
        // Two words: word gap of 7 units between them.
        assertArrayEquals(longArrayOf(u, 7 * u, u, 7 * u), Morse.timeline(". / .", u))
        assertEquals(0, Morse.timeline("", u).size)
    }

    @Test
    fun timelineAlternatesAndHasTheKnownLengthOfParis() {
        // "PARIS" is the reference word: 50 units including the trailing word gap.
        val timeline = Morse.timeline(Morse.encode("PARIS").code, 1L)
        assertEquals(0, timeline.size % 2)
        assertEquals(50L, Morse.duration(timeline))
        // SOS: 3 dots, 3 dashes, 3 dots.
        val sos = Morse.timeline(Morse.encode("SOS").code, 10L)
        assertArrayEquals(
            longArrayOf(10, 10, 10, 10, 10, 30, 30, 10, 30, 10, 30, 30, 10, 10, 10, 10, 10, 70), sos
        )
    }
}
