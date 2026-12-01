package com.vislupus.toolbox.domain

/**
 * International Morse code for Latin letters, digits and punctuation, plus the Bulgarian
 * Cyrillic standard (note: in Bulgarian use Ъ is -..- and Ь is -.--, unlike Russian).
 * Timing follows the usual rule: dot 1 unit, dash 3, gap inside a letter 1, between
 * letters 3, between words 7.
 */
object Morse {
    private val TABLE: Map<Char, String> = mapOf(
        'A' to ".-", 'B' to "-...", 'C' to "-.-.", 'D' to "-..", 'E' to ".", 'F' to "..-.",
        'G' to "--.", 'H' to "....", 'I' to "..", 'J' to ".---", 'K' to "-.-", 'L' to ".-..",
        'M' to "--", 'N' to "-.", 'O' to "---", 'P' to ".--.", 'Q' to "--.-", 'R' to ".-.",
        'S' to "...", 'T' to "-", 'U' to "..-", 'V' to "...-", 'W' to ".--", 'X' to "-..-",
        'Y' to "-.--", 'Z' to "--..",
        '0' to "-----", '1' to ".----", '2' to "..---", '3' to "...--", '4' to "....-",
        '5' to ".....", '6' to "-....", '7' to "--...", '8' to "---..", '9' to "----.",
        '.' to ".-.-.-", ',' to "--..--", '?' to "..--..", '\'' to ".----.", '!' to "-.-.--",
        '/' to "-..-.", '(' to "-.--.", ')' to "-.--.-", '&' to ".-...", ':' to "---...",
        ';' to "-.-.-.", '=' to "-...-", '+' to ".-.-.", '-' to "-....-", '_' to "..--.-",
        '"' to ".-..-.", '$' to "...-..-", '@' to ".--.-.",
        'А' to ".-", 'Б' to "-...", 'В' to ".--", 'Г' to "--.", 'Д' to "-..", 'Е' to ".",
        'Ж' to "...-", 'З' to "--..", 'И' to "..", 'Й' to ".---", 'К' to "-.-", 'Л' to ".-..",
        'М' to "--", 'Н' to "-.", 'О' to "---", 'П' to ".--.", 'Р' to ".-.", 'С' to "...",
        'Т' to "-", 'У' to "..-", 'Ф' to "..-.", 'Х' to "....", 'Ц' to "-.-.", 'Ч' to "---.",
        'Ш' to "----", 'Щ' to "--.-", 'Ъ' to "-..-", 'Ь' to "-.--", 'Ю' to "..--", 'Я' to ".-.-"
    )

    /** [code] uses '.' and '-', one space between letters and " / " between words. */
    class Encoded(val code: String, val skipped: String)

    fun codeOf(c: Char): String? = TABLE[c.uppercaseChar()]

    /** Characters without a Morse code are left out and reported once each in [Encoded.skipped]. */
    fun encode(text: String): Encoded {
        val code = StringBuilder()
        val skipped = StringBuilder()
        for (word in text.trim().split(Regex("\\s+"))) {
            val letters = StringBuilder()
            for (c in word) {
                val symbol = codeOf(c)
                if (symbol == null) {
                    if (skipped.indexOf(c) < 0) skipped.append(c)
                    continue
                }
                if (letters.isNotEmpty()) letters.append(' ')
                letters.append(symbol)
            }
            if (letters.isEmpty()) continue
            if (code.isNotEmpty()) code.append(" / ")
            code.append(letters)
        }
        return Encoded(code.toString(), skipped.toString())
    }

    /**
     * Light on/off durations in milliseconds for [code]: even indices are "on", odd are "off".
     * The sequence always ends with a full word gap, so it can be repeated seamlessly.
     */
    fun timeline(code: String, unitMs: Long): LongArray {
        val out = ArrayList<Long>()
        for (c in code) {
            when (c) {
                '.' -> {
                    out.add(unitMs)
                    out.add(unitMs)
                }
                '-' -> {
                    out.add(3 * unitMs)
                    out.add(unitMs)
                }
                ' ' -> if (out.isNotEmpty() && out[out.size - 1] < 3 * unitMs) out[out.size - 1] = 3 * unitMs
                '/' -> if (out.isNotEmpty()) out[out.size - 1] = 7 * unitMs
            }
        }
        if (out.isNotEmpty()) out[out.size - 1] = 7 * unitMs
        return out.toLongArray()
    }

    /** Total duration of a timeline in milliseconds. */
    fun duration(timeline: LongArray): Long = timeline.sum()
}
