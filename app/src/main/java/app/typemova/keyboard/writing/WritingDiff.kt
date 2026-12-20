// SPDX-License-Identifier: GPL-3.0-only
package app.typemova.keyboard.writing

/**
 * Minimal change summary for the preview UI: the removed and added middle
 * after trimming the common prefix/suffix, pulled back to word boundaries
 * where possible so the preview shows whole words, not fragments.
 */
object WritingDiff {

    const val MAX_SUMMARY_CHARS = 512

    data class Summary(val removed: String, val added: String, val unchanged: Boolean)

    fun summarize(original: String, result: String): Summary {
        if (original == result) return Summary("", "", true)

        var prefix = 0
        val maxPrefix = minOf(original.length, result.length)
        while (prefix < maxPrefix && original[prefix] == result[prefix]) prefix++

        var suffix = 0
        val maxSuffix = minOf(original.length - prefix, result.length - prefix)
        while (suffix < maxSuffix &&
            original[original.length - 1 - suffix] == result[result.length - 1 - suffix]
        ) suffix++

        // Pull the prefix back to a word boundary where possible.
        val prefixMidWord = when {
            prefix in 1 until original.length && prefix < result.length ->
                !original[prefix - 1].isWhitespace() && !original[prefix].isWhitespace()
            prefix == original.length && prefix < result.length && prefix > 0 ->
                !original[prefix - 1].isWhitespace() && !result[prefix].isWhitespace()
            else -> false
        }
        if (prefixMidWord) {
            val cut = original.lastIndexOf(' ', prefix - 1)
            prefix = if (cut >= 0) cut + 1 else 0
        }

        // Push the suffix start forward to a word boundary where possible.
        if (suffix > 0) {
            val originalStart = original.length - suffix
            val resultStart = result.length - suffix
            if (originalStart > prefix && resultStart > prefix &&
                !original[originalStart - 1].isWhitespace() &&
                !original[originalStart].isWhitespace()
            ) {
                val next = original.indexOf(' ', originalStart)
                suffix = if (next >= 0) original.length - (next + 1) else 0
            }
        }

        // Cap the copies: the preview only ever shows a short diff line, and
        // a 100k-char rewrite must not allocate two 100k summary strings.
        val removed = original.substring(prefix, original.length - suffix).trim()
            .take(MAX_SUMMARY_CHARS)
        val added = result.substring(prefix, result.length - suffix).trim()
            .take(MAX_SUMMARY_CHARS)
        return Summary(removed, added, false)
    }
}
