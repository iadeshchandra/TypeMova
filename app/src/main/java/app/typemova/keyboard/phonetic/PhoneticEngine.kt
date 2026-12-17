// SPDX-License-Identifier: GPL-3.0-only
package app.typemova.keyboard.phonetic

/**
 * Language-generic Indic phonetic transliteration engine.
 *
 * Pure Kotlin, no Android dependencies: unit-testable on the JVM and safe to
 * call per keystroke. All language knowledge comes from [PhoneticPack] data.
 *
 * WYSIWYG law: [commit] returns exactly [preview] — what the user sees in the
 * composing region is what space commits, by construction, never a surprise
 * rewrite at commit time.
 *
 * Honest limits: roman Indic spelling is genuinely ambiguous (Bangla o/ô,
 * শ/স/ষ, Hindi short/long vowels). Rules produce the regular reading;
 * the pack dictionary decides common words; alternates are returned as
 * lower-scored candidates for the suggestion strip instead of being hidden.
 */
class PhoneticEngine(val pack: PhoneticPack) {

    /** Ranked candidates for one roman word; first entry is the preview. */
    fun transliterate(word: String): List<Candidate> {
        if (word.isEmpty()) return emptyList()
        val lower = word.lowercase()
        val candidates = mutableListOf<Candidate>()
        fun add(text: String, source: CandidateSource, score: Double) {
            if (text.isNotEmpty() && candidates.none { it.text == text }) {
                candidates += Candidate(text, source, score)
            }
        }
        val canonical = pack.aliases[lower] ?: lower
        if (canonical in pack.englishGuard) {
            add(canonical, CandidateSource.ENGLISH, 1.0)
            add(render(canonical), CandidateSource.RULE, 0.4)
            return candidates
        }
        pack.dictionary[canonical]?.let { native ->
            add(native, if (lower in pack.aliases) CandidateSource.ALIAS else CandidateSource.DICTIONARY, 1.0)
            add(render(canonical), CandidateSource.RULE, 0.6)
            return candidates
        }
        if (lower in pack.englishGuard) {
            add(lower, CandidateSource.ENGLISH, 1.0)
            add(render(lower), CandidateSource.RULE, 0.4)
            return candidates
        }
        add(render(lower), CandidateSource.RULE, 0.9)
        if (pack.flags.oVariantInherent) {
            add(render(lower, oInherentVariant = true), CandidateSource.VARIANT, 0.7)
        }
        add(lower, CandidateSource.ENGLISH, 0.3)
        return candidates
    }

    fun preview(word: String): String = transliterate(word).firstOrNull()?.text ?: ""

    /** Space commits exactly the preview. */
    fun commit(word: String): String = preview(word)

    /** Word-by-word transliteration; digits map to native glyphs per pack. */
    fun transliterateText(text: String): String {
        val out = StringBuilder()
        val buf = StringBuilder()
        fun flush() {
            if (buf.isNotEmpty()) {
                out.append(preview(buf.toString()))
                buf.clear()
            }
        }
        for (ch in text) {
            when {
                ch.isLetter() || ch == '-' -> buf.append(ch)
                ch.isDigit() && pack.flags.digitsNative -> {
                    flush()
                    out.append(pack.digits[ch - '0'])
                }
                else -> {
                    flush()
                    out.append(ch)
                }
            }
        }
        flush()
        return out.toString()
    }

    /** Incremental per-keystroke composition session for one word. */
    inner class Session {
        var buffer: String = ""
            private set

        fun onKey(ch: Char): String {
            buffer += ch
            return preview(buffer)
        }

        fun onBackspace(): String {
            buffer = buffer.dropLast(1)
            return preview(buffer)
        }

        fun onCommit(): String {
            val text = commit(buffer)
            buffer = ""
            return text
        }
    }

    // ---- internals: tokenize -> syllables -> render (mirrors tests/engine_mirror.py) ----

    private sealed interface Unit {
        data class Cons(val letter: String) : Unit
        data class Vowel(val token: String, val forms: PhoneticPack.VowelForms) : Unit
        data class Sign(val glyph: String) : Unit
        data class Literal(val glyph: String) : Unit
    }

    private sealed interface Syllable {
        data class WithVowel(val cluster: List<String>, val token: String, val forms: PhoneticPack.VowelForms) : Syllable
        data class Bare(val cluster: List<String>) : Syllable
        data class Glyph(val glyph: String) : Syllable
    }

    private fun tokenize(word: String): List<Unit> {
        val units = mutableListOf<Unit>()
        var i = 0
        while (i < word.length) {
            if (pack.flags.ngAsAnusvara && word.regionMatches(i, "ng", 0, 2, ignoreCase = true)) {
                val next = word.getOrNull(i + 2)
                if (next == null || next.lowercaseChar() !in "aeiou") {
                    units += Unit.Sign(pack.signs.getValue("ng"))
                    i += 2
                    continue
                }
            }
            var matched: Unit? = null
            var matchedLength = 0
            for (length in 3 downTo 1) {
                if (i + length > word.length) continue
                val sub = word.substring(i, i + length)
                for (cand in listOf(sub, sub.lowercase())) {
                    pack.consonants[cand]?.let {
                        matched = Unit.Cons(it); matchedLength = length
                    }
                    if (matched == null && (cand != "ri" || pack.flags.riAsVowel)) {
                        pack.vowels[cand]?.let {
                            matched = Unit.Vowel(cand, it); matchedLength = length
                        }
                    }
                    if (matched != null) break
                }
                if (matched != null) break
            }
            if (matched != null) {
                units += matched
                i += matchedLength
            } else {
                units += Unit.Literal(word[i].toString())
                i++
            }
        }
        return units
    }

    private fun syllables(units: List<Unit>): List<Syllable> {
        val out = mutableListOf<Syllable>()
        var cluster = mutableListOf<String>()
        fun flushBare() {
            if (cluster.isNotEmpty()) {
                out += Syllable.Bare(cluster)
                cluster = mutableListOf()
            }
        }
        for (unit in units) {
            when (unit) {
                is Unit.Cons -> cluster += unit.letter
                is Unit.Vowel -> {
                    out += Syllable.WithVowel(cluster, unit.token, unit.forms)
                    cluster = mutableListOf()
                }
                is Unit.Sign -> { flushBare(); out += Syllable.Glyph(unit.glyph) }
                is Unit.Literal -> { flushBare(); out += Syllable.Glyph(unit.glyph) }
            }
        }
        flushBare()
        return out
    }

    private fun render(word: String, oInherentVariant: Boolean = false): String {
        val sylls = syllables(tokenize(word))
        val out = StringBuilder()
        sylls.forEachIndexed { idx, syll ->
            val isLast = idx == sylls.lastIndex
            when (syll) {
                is Syllable.Glyph -> out.append(syll.glyph)
                is Syllable.Bare -> out.append(syll.cluster.joinToString(pack.virama))
                is Syllable.WithVowel -> {
                    if (syll.cluster.isEmpty()) {
                        out.append(syll.forms.independent)
                    } else {
                        var matra = syll.forms.matra
                        if (syll.token == "a" && pack.flags.aMedialInherent && !isLast) matra = ""
                        if (syll.token == "o" && pack.flags.oVariantInherent) {
                            val next = sylls.getOrNull(idx + 1)
                            val nextIsSign = next is Syllable.Glyph && next.glyph == pack.signs["ng"]
                            if (nextIsSign || (oInherentVariant && !isLast)) matra = ""
                        }
                        out.append(syll.cluster.joinToString(pack.virama)).append(matra)
                    }
                }
            }
        }
        return out.toString()
    }
}
