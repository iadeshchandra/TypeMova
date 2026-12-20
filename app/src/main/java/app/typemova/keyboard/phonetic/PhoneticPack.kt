// SPDX-License-Identifier: GPL-3.0-only
package app.typemova.keyboard.phonetic

/**
 * A language rule-pack for the TypeMova phonetic engine.
 *
 * Everything language-specific lives here as DATA; [PhoneticEngine] contains
 * only shared logic per strategy (Indic conjuncts via virama/matra, or the
 * arabic-abjad-v1 letter rules for Urdu). Adding a language = authoring a
 * pack, never touching the engine. See PACK-FORMAT.md for the schema; packs are authored
 * as JSON under packs/ and generated into Kotlin objects by
 * tools/generate_packs.py so the app needs no runtime parser for built-ins.
 */
data class PhoneticPack(
    val id: String,
    val name: String,
    val locale: String,
    val script: String,
    /** Virama/halant joining consonant clusters into conjuncts. */
    val virama: String,
    val flags: Flags,
    /** Roman token -> consonant letter. Multi-char tokens win (kh, chh, sh). */
    val consonants: Map<String, String>,
    /** Roman token -> (independent form, matra form). */
    val vowels: Map<String, VowelForms>,
    /** Roman token -> sign (e.g. "ng" -> anusvara). */
    val signs: Map<String, String>,
    /** Native digit glyphs 0-9, in order. */
    val digits: String,
    val punctuation: Map<String, String>,
    /** Authored common words whose spelling rules alone cannot decide. */
    val dictionary: Map<String, String>,
    /** Chat-spelling aliases -> canonical roman form (kmon -> kemon). */
    val aliases: Map<String, String>,
    /** English words that stay English in mixed typing (heuristic guard). */
    val englishGuard: Set<String>,
    /**
     * Transliteration strategy: "indic" (virama/matra, default) or
     * "arabic-abjad-v1" (Urdu: short vowels unwritten, long vowels are
     * positional letters, aspirates are consonant+ھ digraphs).
     * Dictionary/alias/guard lookup is identical for every strategy.
     */
    val engineStrategy: String = "indic",
    /** Text direction of the native script: "ltr" or "rtl" (Urdu). */
    val direction: String = "ltr",
) {
    data class VowelForms(val independent: String, val matra: String)

    data class Flags(
        /** Hindi-style: medial "a" is the inherent vowel (namaste), final "a" is ा. */
        val aMedialInherent: Boolean,
        /** Bangla-style: "ri" is the vowel ঋ/ৃ, not r+i. */
        val riAsVowel: Boolean,
        /** Bangla-style: "o" may be inherent ô; engine offers it as a variant. */
        val oVariantInherent: Boolean,
        /** "ng" final / before consonant renders as anusvara (ং/ं). */
        val ngAsAnusvara: Boolean,
        val digitsNative: Boolean,
    )
}

enum class CandidateSource { DICTIONARY, ALIAS, RULE, VARIANT, ENGLISH, LEARNED }

data class Candidate(
    val text: String,
    val source: CandidateSource,
    val score: Double,
)
