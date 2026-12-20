// SPDX-License-Identifier: GPL-3.0-only
package app.typemova.keyboard.phonetic

import kotlin.math.pow

/**
 * Learned phonetic words: per-pack roman -> native pairs the user has
 * actually committed, so a spelling the pack dictionary/rules get wrong
 * for THIS user (names, dialect spellings, chat spellings) stops needing
 * the same correction every time.
 *
 * Pure Kotlin, no Android imports: persistence lives behind [LearnedStore]
 * (see LearnedWordsFileStore), ranking/guards/serialization are here and
 * unit-testable on the JVM. Mirrored by docs/phonetic/tests/learned_words_mirror.py.
 *
 * Ranking decision (the whole point of this file):
 *  - A learned alternate is always VISIBLE: inserted as first alternate
 *    (right after the preview) from the first time it is picked, so the
 *    user can pick it again without hunting.
 *  - It only becomes the PREVIEW (what space commits, WYSIWYG) after
 *    repeated DELIBERATE picks: decayed explicit-pick count >= 3 when the
 *    current preview is authored (pack dictionary / alias / english
 *    guard), >= 2 when the preview is merely the regular rule reading
 *    (RULE / VARIANT). One accidental strip tap must never override an
 *    authored spelling; three deliberate picks is a stated preference.
 *  - Promotion also requires the alternate's score to be at least half
 *    the score of the learned entry matching the current preview, so a
 *    word the user usually accepts as-is but occasionally picks an
 *    alternate for (context-dependent spelling) is not hijacked.
 *  - Plain commits (space accepting the preview) reinforce frequency but
 *    NEVER promote anything by themselves: explicitCount stays 0.
 *
 * Score = (count + 2 * explicitCount) decayed with a 180-day half-life
 * since last use. Decay drives ranking among learned entries, eviction,
 * and slowly demotes a promoted alternate the user stopped picking.
 */

enum class LearnKind {
    /** Space/separator accepted the preview the user saw. */
    COMMIT,

    /** User deliberately picked a non-preview candidate from the strip. */
    EXPLICIT_PICK,
}

data class LearnedEntry(
    val roman: String,
    val native: String,
    var count: Int,
    var explicitCount: Int,
    var lastUsedMs: Long,
)

/** Field/user context the guard needs; the Android side maps editor info onto this. */
data class LearnContext(
    val passwordField: Boolean,
    val incognito: Boolean,
    /** Editor asked for no personalized learning (IME_FLAG_NO_PERSONALIZED_LEARNING). */
    val noLearning: Boolean,
    /** User's "Personalized suggestions" setting. Off = no learn, no lookup. */
    val personalizedEnabled: Boolean,
)

/** Persistence seam used by PhoneticInputManager; implemented by LearnedWordsFileStore. */
interface LearnedStore {
    fun lookup(packId: String, roman: String, nowMs: Long): List<LearnedEntry>
    fun record(
        packId: String, roman: String, native: String,
        kind: LearnKind, nowMs: Long, context: LearnContext,
    ): Boolean
}

object LearnedWordsGuard {
    private val ROMAN_OK = Regex("""[a-z][a-z'\-]*""")
    private val DIGIT_RUN = Regex("""\d{4,}""")

    /**
     * Never learn from password fields, incognito, editors that opted out
     * of learning, or when the user turned personalization off. Never
     * learn OTP-like values (a 4+ digit run in either side, or any digit
     * at all in the native side — digit tails are stripped before this
     * point, see [LearnedWords.normalizePair]). Roman must be a plain
     * phonetic buffer word; native must be one spaceless word.
     * Learning the word "password" typed in a normal field is harmless
     * (it is a transliteration pair, not a credential) and is allowed.
     */
    fun shouldLearn(roman: String, native: String, context: LearnContext): Boolean {
        if (context.passwordField || context.incognito || context.noLearning) return false
        if (!context.personalizedEnabled) return false
        if (DIGIT_RUN.containsMatchIn(roman) || DIGIT_RUN.containsMatchIn(native)) return false
        if (roman.length !in 2..32 || !ROMAN_OK.matches(roman)) return false
        if (native.isEmpty() || native.length > 64) return false
        if (native.any { it.isWhitespace() || it.isDigit() || it.isISOControl() }) return false
        return true
    }
}

class LearnedWords(private val capPerPack: Int = DEFAULT_CAP_PER_PACK) {

    // packId -> roman -> entries (one per distinct native spelling)
    private val packs = mutableMapOf<String, MutableMap<String, MutableList<LearnedEntry>>>()

    /**
     * Record one committed pair. Returns false when the guard refuses.
     * [roman] must already be normalized/canonicalized by the caller
     * (lowercase, alias-resolved, digit tail stripped).
     */
    fun learn(
        packId: String, roman: String, native: String,
        kind: LearnKind, nowMs: Long, context: LearnContext,
    ): Boolean {
        if (!LearnedWordsGuard.shouldLearn(roman, native, context)) return false
        val pack = packs.getOrPut(packId) { mutableMapOf() }
        val entries = pack.getOrPut(roman) { mutableListOf() }
        val existing = entries.firstOrNull { it.native == native }
        if (existing == null) {
            entries += LearnedEntry(
                roman, native,
                count = 1,
                explicitCount = if (kind == LearnKind.EXPLICIT_PICK) 1 else 0,
                lastUsedMs = nowMs,
            )
        } else {
            existing.count += 1
            if (kind == LearnKind.EXPLICIT_PICK) existing.explicitCount += 1
            existing.lastUsedMs = nowMs
        }
        pruneStale(pack, nowMs)
        evictOverCap(pack, nowMs)
        return true
    }

    /** Learned spellings for one roman word, best first. */
    fun lookup(packId: String, roman: String, nowMs: Long): List<LearnedEntry> =
        packs[packId]?.get(roman)
            ?.sortedByDescending { score(it, nowMs) }
            ?: emptyList()

    fun erasePack(packId: String) {
        packs.remove(packId)
    }

    fun eraseAll() {
        packs.clear()
    }

    fun packSize(packId: String): Int =
        packs[packId]?.values?.sumOf { it.size } ?: 0

    fun totalSize(): Int = packs.keys.sumOf { packSize(it) }

    fun packIds(): Set<String> = packs.keys.toSet()

    /** Drop entries unused for over a year whose decayed score is negligible. */
    private fun pruneStale(pack: MutableMap<String, MutableList<LearnedEntry>>, nowMs: Long) {
        val iterator = pack.entries.iterator()
        while (iterator.hasNext()) {
            val (_, entries) = iterator.next()
            entries.removeAll {
                nowMs - it.lastUsedMs > STALE_AGE_MS && score(it, nowMs) < STALE_SCORE
            }
            if (entries.isEmpty()) iterator.remove()
        }
    }

    /** Cap per pack: evict lowest decayed score first, oldest first on ties. */
    private fun evictOverCap(pack: MutableMap<String, MutableList<LearnedEntry>>, nowMs: Long) {
        var excess = pack.values.sumOf { it.size } - capPerPack
        if (excess <= 0) return
        val all = pack.values.flatten()
            .sortedWith(compareBy<LearnedEntry> { score(it, nowMs) }.thenBy { it.lastUsedMs })
        for (victim in all) {
            if (excess <= 0) break
            val entries = pack[victim.roman] ?: continue
            if (entries.remove(victim)) excess--
            if (entries.isEmpty()) pack.remove(victim.roman)
        }
    }

    /**
     * Versioned JSON for backup/file storage. Deterministic ordering
     * (packs and romans sorted) so backups diff cleanly.
     * Format: {"version":1,"packs":{"kothon":[{"r":"kemon","n":"কেমন","c":3,"x":1,"t":123}]}}
     */
    fun serialize(): String {
        val out = StringBuilder()
        out.append("{\"version\":").append(FORMAT_VERSION).append(",\"packs\":{")
        var firstPack = true
        for (packId in packs.keys.sorted()) {
            val pack = packs.getValue(packId)
            if (pack.isEmpty()) continue
            if (!firstPack) out.append(',')
            firstPack = false
            out.append(jsonString(packId)).append(":[")
            var firstEntry = true
            for (roman in pack.keys.sorted()) {
                for (entry in pack.getValue(roman).sortedBy { it.native }) {
                    if (!firstEntry) out.append(',')
                    firstEntry = false
                    out.append("{\"r\":").append(jsonString(entry.roman))
                        .append(",\"n\":").append(jsonString(entry.native))
                        .append(",\"c\":").append(entry.count)
                        .append(",\"x\":").append(entry.explicitCount)
                        .append(",\"t\":").append(entry.lastUsedMs)
                        .append('}')
                }
            }
            out.append(']')
        }
        out.append("}}")
        return out.toString()
    }

    companion object {
        const val DEFAULT_CAP_PER_PACK = 2000
        const val FORMAT_VERSION = 1
        const val HALF_LIFE_DAYS = 180.0
        const val PROMOTE_EXPLICIT_AUTHORED = 3.0
        const val PROMOTE_EXPLICIT_RULE = 2.0
        private const val DAY_MS = 86_400_000.0
        private const val STALE_AGE_MS = 365L * 86_400_000L
        private const val STALE_SCORE = 0.5
        private const val MAX_LEARNED_CANDIDATES = 3

        fun decayFactor(lastUsedMs: Long, nowMs: Long): Double {
            val ageDays = ((nowMs - lastUsedMs).coerceAtLeast(0L)) / DAY_MS
            return 0.5.pow(ageDays / HALF_LIFE_DAYS)
        }

        /** Frequency + recency: explicit picks weigh 3x a plain commit. */
        fun score(entry: LearnedEntry, nowMs: Long): Double =
            (entry.count + 2.0 * entry.explicitCount) * decayFactor(entry.lastUsedMs, nowMs)

        /**
         * Strip a trailing digit tail from both sides ("bangla123" /
         * "বাংলা১২৩" -> "bangla" / "বাংলা") and lowercase the roman.
         * Returns null when nothing learnable remains.
         */
        fun normalizePair(roman: String, native: String): Pair<String, String>? {
            val digitTail = roman.takeLastWhile { it.isDigit() }.length
            val letters = roman.dropLast(digitTail).lowercase()
            if (letters.isEmpty() || native.length <= digitTail) return null
            val nativeCore = if (digitTail == 0) native else native.dropLast(digitTail)
            if (nativeCore.isEmpty()) return null
            return letters to nativeCore
        }

        /**
         * Merge learned spellings into the engine's ranked candidates.
         * See the class doc for the promotion rule. Engine order is
         * otherwise preserved; learned entries already present in the
         * engine list are not duplicated.
         */
        fun mergeCandidates(
            candidates: List<Candidate>,
            learned: List<LearnedEntry>,
            nowMs: Long,
        ): List<Candidate> {
            if (candidates.isEmpty() || learned.isEmpty()) return candidates
            val sorted = learned.sortedByDescending { score(it, nowMs) }
                .take(MAX_LEARNED_CANDIDATES)
            val top = candidates.first()
            val best = sorted.first()
            val learnedCandidates = sorted.map {
                Candidate(it.native, CandidateSource.LEARNED, 0.85)
            }
            val rest = candidates.drop(1).filter { c -> sorted.none { it.native == c.text } }
            val extraLearned = learnedCandidates.drop(1)
                .filter { lc -> candidates.none { it.text == lc.text } }

            if (best.native == top.text) {
                // Learned agrees with the preview: order unchanged, other
                // learned spellings become the first alternates.
                return listOf(top) + extraLearned + rest
            }
            val threshold = when (top.source) {
                CandidateSource.DICTIONARY, CandidateSource.ALIAS, CandidateSource.ENGLISH ->
                    PROMOTE_EXPLICIT_AUTHORED
                else -> PROMOTE_EXPLICIT_RULE
            }
            val decayedExplicit = best.explicitCount * decayFactor(best.lastUsedMs, nowMs)
            val topEntryScore = sorted.firstOrNull { it.native == top.text }
                ?.let { score(it, nowMs) } ?: 0.0
            val promoted = decayedExplicit >= threshold &&
                score(best, nowMs) >= 0.5 * topEntryScore
            return if (promoted) {
                listOf(learnedCandidates.first().copy(score = 1.0), top) + extraLearned + rest
            } else {
                listOf(top, learnedCandidates.first()) + extraLearned + rest
            }
        }

        /**
         * Parse [serialize] output. Never throws: corrupt input yields an
         * empty store (a keyboard must not crash on its own data file),
         * invalid entries are skipped, guards are re-applied so a hand-
         * edited or restored file cannot smuggle digit/OTP entries in,
         * counts are clamped, and the per-pack cap is enforced.
         */
        fun deserialize(json: String, capPerPack: Int = DEFAULT_CAP_PER_PACK): LearnedWords {
            val store = LearnedWords(capPerPack)
            val root = try {
                JsonParser(json).parse() as? Map<*, *> ?: return store
            } catch (e: Exception) {
                return store
            }
            if ((root["version"] as? Number)?.toInt() != FORMAT_VERSION) return store
            val packsNode = root["packs"] as? Map<*, *> ?: return store
            val permissive = LearnContext(
                passwordField = false, incognito = false,
                noLearning = false, personalizedEnabled = true,
            )
            for ((packIdNode, entriesNode) in packsNode) {
                val packId = packIdNode as? String ?: continue
                if (packId.isEmpty() || packId.length > 64) continue
                val entries = entriesNode as? List<*> ?: continue
                val pack = store.packs.getOrPut(packId) { mutableMapOf() }
                for (node in entries) {
                    val obj = node as? Map<*, *> ?: continue
                    val roman = obj["r"] as? String ?: continue
                    val native = obj["n"] as? String ?: continue
                    if (!LearnedWordsGuard.shouldLearn(roman, native, permissive)) continue
                    val count = ((obj["c"] as? Number)?.toInt() ?: 1).coerceIn(1, 100_000)
                    val explicit = ((obj["x"] as? Number)?.toInt() ?: 0).coerceIn(0, count)
                    val lastUsed = ((obj["t"] as? Number)?.toLong() ?: 0L).coerceAtLeast(0L)
                    val list = pack.getOrPut(roman) { mutableListOf() }
                    if (list.none { it.native == native }) {
                        list += LearnedEntry(roman, native, count, explicit, lastUsed)
                    }
                }
                if (pack.isEmpty()) store.packs.remove(packId)
                else store.evictOverCap(pack, System.currentTimeMillis())
            }
            return store
        }

        private fun jsonString(value: String): String {
            val out = StringBuilder(value.length + 2)
            out.append('"')
            for (ch in value) {
                when (ch) {
                    '"' -> out.append("\\\"")
                    '\\' -> out.append("\\\\")
                    '\n' -> out.append("\\n")
                    '\r' -> out.append("\\r")
                    '\t' -> out.append("\\t")
                    else -> if (ch.isISOControl()) {
                        out.append("\\u").append(ch.code.toString(16).padStart(4, '0'))
                    } else {
                        out.append(ch)
                    }
                }
            }
            out.append('"')
            return out.toString()
        }
    }

    /** Minimal JSON parser for our own format: objects, arrays, strings, numbers, literals. */
    private class JsonParser(private val text: String) {
        private var pos = 0

        fun parse(): Any? {
            val value = readValue()
            skipWhitespace()
            require(pos == text.length) { "trailing content" }
            return value
        }

        private fun skipWhitespace() {
            while (pos < text.length && text[pos].isWhitespace()) pos++
        }

        private fun readValue(): Any? {
            skipWhitespace()
            require(pos < text.length) { "unexpected end" }
            return when (text[pos]) {
                '{' -> readObject()
                '[' -> readArray()
                '"' -> readString()
                't' -> readLiteral("true", true)
                'f' -> readLiteral("false", false)
                'n' -> readLiteral("null", null)
                else -> readNumber()
            }
        }

        private fun readObject(): Map<String, Any?> {
            val map = mutableMapOf<String, Any?>()
            pos++ // {
            skipWhitespace()
            if (pos < text.length && text[pos] == '}') {
                pos++
                return map
            }
            while (true) {
                skipWhitespace()
                val key = readString()
                skipWhitespace()
                require(pos < text.length && text[pos] == ':') { "expected :" }
                pos++
                map[key] = readValue()
                skipWhitespace()
                require(pos < text.length) { "unexpected end in object" }
                when (text[pos]) {
                    ',' -> pos++
                    '}' -> {
                        pos++
                        return map
                    }
                    else -> throw IllegalArgumentException("expected , or }")
                }
            }
        }

        private fun readArray(): List<Any?> {
            val list = mutableListOf<Any?>()
            pos++ // [
            skipWhitespace()
            if (pos < text.length && text[pos] == ']') {
                pos++
                return list
            }
            while (true) {
                list += readValue()
                skipWhitespace()
                require(pos < text.length) { "unexpected end in array" }
                when (text[pos]) {
                    ',' -> pos++
                    ']' -> {
                        pos++
                        return list
                    }
                    else -> throw IllegalArgumentException("expected , or ]")
                }
            }
        }

        private fun readString(): String {
            require(pos < text.length && text[pos] == '"') { "expected string" }
            pos++
            val out = StringBuilder()
            while (pos < text.length) {
                val ch = text[pos++]
                when (ch) {
                    '"' -> return out.toString()
                    '\\' -> {
                        require(pos < text.length) { "bad escape" }
                        when (val esc = text[pos++]) {
                            '"' -> out.append('"')
                            '\\' -> out.append('\\')
                            '/' -> out.append('/')
                            'b' -> out.append('\b')
                            'f' -> out.append('\u000C')
                            'n' -> out.append('\n')
                            'r' -> out.append('\r')
                            't' -> out.append('\t')
                            'u' -> {
                                require(pos + 4 <= text.length) { "bad unicode escape" }
                                out.append(text.substring(pos, pos + 4).toInt(16).toChar())
                                pos += 4
                            }
                            else -> throw IllegalArgumentException("bad escape $esc")
                        }
                    }
                    else -> out.append(ch)
                }
            }
            throw IllegalArgumentException("unterminated string")
        }

        private fun readLiteral(word: String, value: Any?): Any? {
            require(text.regionMatches(pos, word, 0, word.length)) { "bad literal" }
            pos += word.length
            return value
        }

        private fun readNumber(): Number {
            val start = pos
            while (pos < text.length && text[pos] in "-+0123456789.eE") pos++
            require(pos > start) { "bad value" }
            val raw = text.substring(start, pos)
            return raw.toLongOrNull() ?: raw.toDouble()
        }
    }
}
