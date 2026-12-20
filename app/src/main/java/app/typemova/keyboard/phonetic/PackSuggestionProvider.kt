// SPDX-License-Identifier: GPL-3.0-only
package app.typemova.keyboard.phonetic

/**
 * Interim prediction source for phonetic subtypes whose language has no
 * binary main_<lang>.dict yet (hi/as/ne/mr/ur/pa/gu/ta/te/ml/kn/or).
 *
 * The pack's authored dictionary already drives exact-word candidates via
 * [PhoneticEngine]; this adds prefix COMPLETIONS from the same authored data:
 * typing "nam" offers नमस्ते before the word is finished. Pure Kotlin, no
 * Android types, deterministic — ranking is authored dictionary order
 * (common words were authored first), alias keys resolve to their canonical
 * word. When real binary dictionaries ship (docs/dicts/), this stays as the
 * roman-prefix layer a native-script dictionary cannot provide.
 */
object PackSuggestionProvider {

    /**
     * Native completions for a roman [prefix], best first, at most [limit].
     * Excludes the exact word itself and any native text in [exclude]
     * (the exact candidates already on the strip).
     */
    fun completions(
        pack: PhoneticPack,
        prefix: String,
        exclude: Set<String> = emptySet(),
        limit: Int = 6,
    ): List<Candidate> {
        if (prefix.length < 2 || limit <= 0) return emptyList()
        val seen = exclude.toMutableSet()
        val out = ArrayList<Candidate>(limit)
        // authored order = frequency judgement; iterate once, stop at limit
        for ((roman, native) in pack.dictionary) {
            if (out.size >= limit) break
            if (roman.length <= prefix.length || !roman.startsWith(prefix)) continue
            if (!seen.add(native)) continue
            out += Candidate(native, CandidateSource.DICTIONARY, 0.5 - 0.01 * out.size)
        }
        if (out.size < limit) {
            for ((alias, canonical) in pack.aliases) {
                if (out.size >= limit) break
                if (alias.length <= prefix.length || !alias.startsWith(prefix)) continue
                val native = pack.dictionary[canonical] ?: continue
                if (!seen.add(native)) continue
                out += Candidate(native, CandidateSource.ALIAS, 0.4 - 0.01 * out.size)
            }
        }
        return out
    }
}
