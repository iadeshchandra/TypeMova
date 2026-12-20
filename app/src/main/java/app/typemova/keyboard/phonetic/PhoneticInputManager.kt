// SPDX-License-Identifier: GPL-3.0-only
package app.typemova.keyboard.phonetic

/**
 * Slice-2 wiring between the phonetic engine and InputLogic.
 *
 * The roman buffer itself stays in InputLogic's WordComposer (it already owns
 * events, cursor-in-word and caps state); this manager is the pure transform
 * layer: roman buffer -> preview / candidates / commit text. Keeping it free
 * of Android types makes the whole behavior unit-testable on the JVM.
 *
 * WYSIWYG law: [commitText] returns exactly [preview] — space commits what
 * the composing region showed, by construction.
 */
class PhoneticInputManager(
    private val engine: PhoneticEngine,
    private val learnedStore: LearnedStore? = null,
) {

    val packId: String get() = engine.pack.id

    /** Ranked candidates for the roman buffer; first entry is the preview. */
    fun candidates(roman: String): List<Candidate> {
        if (roman.isEmpty()) return emptyList()
        val digitSuffix = roman.takeLastWhile { it.isDigit() }
        if (digitSuffix.isEmpty() || !engine.pack.flags.digitsNative) {
            return withLearned(roman)
        }
        // Mixed word+digits (bangla123): transliterate the letter part,
        // map the digit tail to native glyphs (বাংলা১২৩).
        val letters = roman.dropLast(digitSuffix.length)
        val nativeDigits = digitSuffix.map { engine.pack.digits[it - '0'] }.joinToString("")
        if (letters.isEmpty()) {
            return listOf(Candidate(nativeDigits, CandidateSource.RULE, 1.0))
        }
        return withLearned(letters).map { candidate ->
            Candidate(candidate.text + nativeDigits, candidate.source, candidate.score)
        }
    }

    /**
     * Engine candidates with this user's learned spellings merged in
     * (see LearnedWords.mergeCandidates for the promotion rule). Lookup
     * key is the alias-canonical roman, same key learn() records under,
     * so kmon and kemon share one learned entry.
     */
    private fun withLearned(letters: String): List<Candidate> {
        val candidates = engine.transliterate(letters)
        val store = learnedStore ?: return candidates
        val nowMs = System.currentTimeMillis()
        val learned = store.lookup(packId, canonicalRoman(letters), nowMs)
        return LearnedWords.mergeCandidates(candidates, learned, nowMs)
    }

    private fun canonicalRoman(letters: String): String {
        val lower = letters.lowercase()
        return engine.pack.aliases[lower] ?: lower
    }

    /**
     * Record a committed pair for learning. InputLogic calls this on
     * phonetic commit (COMMIT) and on strip picks (EXPLICIT_PICK for a
     * non-preview pick). Digit tails are stripped and the guard inside
     * the store refuses password/incognito/no-learning contexts.
     */
    fun recordLearn(
        roman: String, native: String, kind: LearnKind,
        context: LearnContext, nowMs: Long = System.currentTimeMillis(),
    ): Boolean {
        val store = learnedStore ?: return false
        val (letters, nativeCore) = LearnedWords.normalizePair(roman, native) ?: return false
        return store.record(packId, canonicalRoman(letters), nativeCore, kind, nowMs, context)
    }

    /** What the composing region shows for the current roman buffer. */
    fun preview(roman: String): String = candidates(roman).firstOrNull()?.text ?: ""

    /** What a separator commits: exactly the preview. */
    fun commitText(roman: String): String = preview(roman)

    /** Prefix completions from the authored pack dictionary (interim prediction). */
    fun completions(roman: String, exclude: Set<String>): List<Candidate> =
        PackSuggestionProvider.completions(engine.pack, roman, exclude)

    /** Alternates for the suggestion strip (everything after the preview). */
    fun alternates(roman: String): List<Candidate> = candidates(roman).drop(1)

    /**
     * Native glyph for a standalone digit key, or null when this pack does
     * not map digits / the code point is not an ASCII digit. InputLogic uses
     * this only in text fields; numeric fields keep hardware key events.
     */
    fun nativeDigit(codePoint: Int): String? {
        if (!engine.pack.flags.digitsNative) return null
        if (codePoint !in '0'.code..'9'.code) return null
        return engine.pack.digits[codePoint - '0'.code].toString()
    }

    companion object {
        /** Registry: subtype extra PhoneticPack=<id> -> manager, null = not phonetic. */
        fun forPackId(
            packId: String?,
            learnedStore: LearnedStore? = null,
        ): PhoneticInputManager? = when (packId) {
            KothonPack.id -> PhoneticInputManager(PhoneticEngine(KothonPack), learnedStore)
            HindiPack.id -> PhoneticInputManager(PhoneticEngine(HindiPack), learnedStore)
            AssamesePack.id -> PhoneticInputManager(PhoneticEngine(AssamesePack), learnedStore)
            NepaliPack.id -> PhoneticInputManager(PhoneticEngine(NepaliPack), learnedStore)
            MarathiPack.id -> PhoneticInputManager(PhoneticEngine(MarathiPack), learnedStore)
            UrduPack.id -> PhoneticInputManager(PhoneticEngine(UrduPack), learnedStore)
            PunjabiPack.id -> PhoneticInputManager(PhoneticEngine(PunjabiPack), learnedStore)
            GujaratiPack.id -> PhoneticInputManager(PhoneticEngine(GujaratiPack), learnedStore)
            TamilPack.id -> PhoneticInputManager(PhoneticEngine(TamilPack), learnedStore)
            TeluguPack.id -> PhoneticInputManager(PhoneticEngine(TeluguPack), learnedStore)
            MalayalamPack.id -> PhoneticInputManager(PhoneticEngine(MalayalamPack), learnedStore)
            KannadaPack.id -> PhoneticInputManager(PhoneticEngine(KannadaPack), learnedStore)
            OdiaPack.id -> PhoneticInputManager(PhoneticEngine(OdiaPack), learnedStore)
            else -> null
        }
    }
}
