// SPDX-License-Identifier: GPL-3.0-only
package app.typemova.keyboard.writing

/**
 * Script-based language detection for the writing layer. Pure Kotlin, no
 * Android imports, so it is unit-testable on the JVM.
 *
 * A script counts as "substantial" when it contributes at least 2 letters and
 * at least 20% of all counted letters; two or more substantial scripts mean
 * [Lang.MIXED]. A single stray letter (e.g. one Bangla character inside an
 * English message) does not flip the result. Digits in any script are ignored.
 */
object WritingLanguage {

    enum class Lang { ENGLISH, BANGLA, HINDI, MIXED, OTHER }

    fun detect(text: String): Lang {
        var bengali = 0
        var devanagari = 0
        var latin = 0
        for (ch in text) {
            when (ch.code) {
                in 0x0980..0x09FF -> if (ch.code !in 0x09E6..0x09EF) bengali++
                in 0x0900..0x097F -> if (ch.code !in 0x0966..0x096F) devanagari++
                in 0x0041..0x005A, in 0x0061..0x007A -> latin++
                in 0x00C0..0x024F -> if (ch.isLetter()) latin++
            }
        }
        val total = bengali + devanagari + latin
        if (total == 0) return Lang.OTHER
        val counts = listOf(
            Lang.BANGLA to bengali,
            Lang.HINDI to devanagari,
            Lang.ENGLISH to latin
        )
        val substantial = counts.filter { (_, count) -> count >= 2 && count * 5 >= total }
        return when {
            substantial.size >= 2 -> Lang.MIXED
            substantial.size == 1 -> substantial[0].first
            else -> counts.maxByOrNull { it.second }!!.first
        }
    }
}
