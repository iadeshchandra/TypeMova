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
class PhoneticInputManager(private val engine: PhoneticEngine) {

    val packId: String get() = engine.pack.id

    /** Ranked candidates for the roman buffer; first entry is the preview. */
    fun candidates(roman: String): List<Candidate> {
        if (roman.isEmpty()) return emptyList()
        val digitSuffix = roman.takeLastWhile { it.isDigit() }
        if (digitSuffix.isEmpty() || !engine.pack.flags.digitsNative) {
            return engine.transliterate(roman)
        }
        // Mixed word+digits (bangla123): transliterate the letter part,
        // map the digit tail to native glyphs (বাংলা১২৩).
        val letters = roman.dropLast(digitSuffix.length)
        val nativeDigits = digitSuffix.map { engine.pack.digits[it - '0'] }.joinToString("")
        if (letters.isEmpty()) {
            return listOf(Candidate(nativeDigits, CandidateSource.RULE, 1.0))
        }
        return engine.transliterate(letters).map { candidate ->
            Candidate(candidate.text + nativeDigits, candidate.source, candidate.score)
        }
    }

    /** What the composing region shows for the current roman buffer. */
    fun preview(roman: String): String = candidates(roman).firstOrNull()?.text ?: ""

    /** What a separator commits: exactly the preview. */
    fun commitText(roman: String): String = preview(roman)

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
        fun forPackId(packId: String?): PhoneticInputManager? = when (packId) {
            KothonPack.id -> PhoneticInputManager(PhoneticEngine(KothonPack))
            HindiPack.id -> PhoneticInputManager(PhoneticEngine(HindiPack))
            AssamesePack.id -> PhoneticInputManager(PhoneticEngine(AssamesePack))
            NepaliPack.id -> PhoneticInputManager(PhoneticEngine(NepaliPack))
            MarathiPack.id -> PhoneticInputManager(PhoneticEngine(MarathiPack))
            UrduPack.id -> PhoneticInputManager(PhoneticEngine(UrduPack))
            PunjabiPack.id -> PhoneticInputManager(PhoneticEngine(PunjabiPack))
            GujaratiPack.id -> PhoneticInputManager(PhoneticEngine(GujaratiPack))
            TamilPack.id -> PhoneticInputManager(PhoneticEngine(TamilPack))
            TeluguPack.id -> PhoneticInputManager(PhoneticEngine(TeluguPack))
            MalayalamPack.id -> PhoneticInputManager(PhoneticEngine(MalayalamPack))
            KannadaPack.id -> PhoneticInputManager(PhoneticEngine(KannadaPack))
            OdiaPack.id -> PhoneticInputManager(PhoneticEngine(OdiaPack))
            else -> null
        }
    }
}
