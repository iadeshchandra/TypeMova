// SPDX-License-Identifier: GPL-3.0-only
package app.typemova.keyboard.writing

/** Result of parsing a model response for a [WritingAction]. */
sealed interface WritingParseResult {
    data class Text(val text: String) : WritingParseResult
    data class Tone(val tone: String, val reads: String, val softer: String?) : WritingParseResult
    data class Synonyms(val words: List<String>) : WritingParseResult

    /** [reason] is one of "empty", "cut-off", "missing-tone". */
    data class Invalid(val reason: String) : WritingParseResult
}

/**
 * Defensive parsing of model output: models add code fences, preambles and
 * wrapping quotes despite the strict prompt contract, and occasionally return
 * a cut-off fragment. Anything unusable becomes [WritingParseResult.Invalid]
 * so the UI can keep the user's original text untouched.
 */
object WritingResponseParser {

    const val MAX_RAW_CHARS = 200_000

    private val PREAMBLE = Regex(
        """^\s*(?:sure[!.]?\s*)?(?:""" +
            """here(?:'s| is| are)\b[^:\n]{0,60}(?::|\n)|""" +
            """(?:corrected|fixed|rewritten|translation|translated(?: text)?|output|""" +
            """result|formal version|friendly version|shorter version|""" +
            """improved(?: version)?|synonyms?|tone check)\s*:""" +
            """)\s*""",
        RegexOption.IGNORE_CASE
    )

    private val TONE_LINE = Regex("""^\s*(TONE|READS|SOFTER)\s*:\s*(.*)$""", RegexOption.IGNORE_CASE)
    private val LIST_MARKER = Regex("""^\s*(?:[-*•]|\d+[.)])\s*""")

    private val QUOTE_PAIRS = listOf(
        '"' to '"', '\'' to '\'', '“' to '”', '‘' to '’'
    )

    private val CUTOFF_50 = setOf(
        WritingAction.FIX, WritingAction.FORMAL,
        WritingAction.FRIENDLY, WritingAction.CONFIDENT
    )

    fun parse(action: WritingAction, raw: String, original: String): WritingParseResult {
        // A runaway/hostile provider response must not be split/copied whole
        // on the main thread. 200k chars is far beyond any keyboard rewrite.
        if (raw.length > MAX_RAW_CHARS) return WritingParseResult.Invalid("too-large")
        val cleaned = clean(raw, original)
        if (cleaned.isEmpty()) return WritingParseResult.Invalid("empty")

        if (action == WritingAction.TONE_CHECK) {
            val fields = mutableMapOf<String, String>()
            for (line in cleaned.lines()) {
                val match = TONE_LINE.matchEntire(line) ?: continue
                val key = match.groupValues[1].uppercase()
                if (key !in fields) fields[key] = match.groupValues[2].trim()
            }
            val tone = fields["TONE"].orEmpty()
            if (tone.isEmpty()) return WritingParseResult.Invalid("missing-tone")
            return WritingParseResult.Tone(
                tone = tone,
                reads = fields["READS"].orEmpty(),
                softer = fields["SOFTER"]?.takeIf { it.isNotEmpty() }
            )
        }

        if (action == WritingAction.SYNONYMS) {
            val words = mutableListOf<String>()
            val seen = mutableSetOf<String>()
            for (part in cleaned.split(',', '\n')) {
                var word = part.replaceFirst(LIST_MARKER, "").trim()
                for ((open, close) in QUOTE_PAIRS) {
                    if (word.length >= 2 && word.first() == open && word.last() == close) {
                        word = word.substring(1, word.length - 1).trim()
                        break
                    }
                }
                if (word.isNotEmpty() && seen.add(word.lowercase())) words.add(word)
            }
            if (words.isEmpty()) return WritingParseResult.Invalid("empty")
            return WritingParseResult.Synonyms(words.take(12))
        }

        // Cut-off guard: a rewrite that lost most of the text is a truncated
        // response, not an edit. SHORT/ELABORATE are exempt (shrinking or
        // growing is their job); TRANSLATE gets a looser bound because
        // languages differ in length. Short originals are exempt entirely.
        val originalLength = original.trim().length
        if (originalLength > 20) {
            if (action in CUTOFF_50 && cleaned.length * 2 < originalLength) {
                return WritingParseResult.Invalid("cut-off")
            }
            if (action == WritingAction.TRANSLATE && cleaned.length * 10 < originalLength * 3) {
                return WritingParseResult.Invalid("cut-off")
            }
        }
        return WritingParseResult.Text(cleaned)
    }

    private fun clean(raw: String, original: String): String {
        var s = stripFences(raw)
        val preamble = PREAMBLE.find(s)
        if (preamble != null) {
            // Keep a label that was part of the user's own text
            // (e.g. original "Result: we won" must survive a FIX round-trip).
            val matched = preamble.value.trim().lowercase()
            if (!original.trim().lowercase().startsWith(matched)) {
                s = stripFences(s.substring(preamble.range.last + 1).trim())
            }
        }
        val orig = original.trim()
        for ((open, close) in QUOTE_PAIRS) {
            if (s.length >= 2 && s.first() == open && s.last() == close &&
                !(orig.startsWith(open) && orig.endsWith(close))
            ) {
                val inner = s.substring(1, s.length - 1)
                // Only unwrap when the quotes wrap the WHOLE text, not when
                // they are quoted speech inside it.
                if (open !in inner && close !in inner) s = inner.trim()
                break
            }
        }
        return s.trim()
    }

    private fun stripFences(s: String): String {
        val t = s.trim()
        if (!t.startsWith("```")) return t
        val newline = t.indexOf('\n')
        if (newline < 0) return t
        var body = t.substring(newline + 1)
        if (body.trimEnd().endsWith("```")) body = body.trimEnd().dropLast(3)
        return body.trim()
    }
}
