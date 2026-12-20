// SPDX-License-Identifier: GPL-3.0-only
package app.typemova.keyboard.clipboard

import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

/**
 * Smart-clipboard classification core. Pure Kotlin/JVM, no Android imports,
 * so it is unit-testable off-device and safe to call on every clipboard change.
 *
 * minSdk is 23, so java.time (API 26+) is NOT used; dates parse through
 * [SimpleDateFormat] pinned to UTC.
 *
 * Priority order for [classify] (whole-clip decision):
 *   IMAGE > OTP > LINK/EMAIL/PHONE (whole clip) > DATE > ADDRESS > TEXT
 * [entities] is the embedded view: it finds link/email/phone/date (and an
 * embedded OTP) inside longer text even when the whole clip is TEXT.
 *
 * Heuristic limits (labelled, deliberate):
 *  - OTP standalone is exactly `^\d{4,8}$` on the trimmed clip. A bare year
 *    ("2026") or a bare 4-8 digit price/amount is therefore OTP by this rule;
 *    that ambiguity is unresolvable from the digits alone and matches the
 *    pre-existing behaviour. Prices with currency/decimals ("$1,299",
 *    "1299.50") and phone numbers (9+ digits, or '+'-prefixed) never match.
 *  - Embedded OTP requires an OTP keyword near a 4-8 digit run that is not
 *    part of a longer number, so order numbers in ordinary prose stay TEXT.
 *  - ADDRESS is a conservative heuristic (street words / comma segments with
 *    digits), not a postal parser; it will miss rural addresses and may flag
 *    comma-heavy lists that contain digits.
 */
enum class ClipType { TEXT, LINK, EMAIL, PHONE, OTP, ADDRESS, DATE, IMAGE }

data class ClipEntity(val type: ClipType, val value: String, val start: Int, val end: Int)

object ClipClassifier {

    /** Whole-clip checks only ever need a bounded head; see [classify]. */
    const val MAX_CLASSIFY_CHARS = 4096
    const val MAX_ENTITY_SCAN_CHARS = 16384
    const val MAX_ENTITIES = 64

    private val OTP_STANDALONE = Regex("""^\d{4,8}$""")
    private val OTP_KEYWORDS = Regex(
        """(?i)\b(otp|code|verification|verify|pin|passcode|one[- ]?time|2fa|auth)\b"""
    )
    // 4-8 digits not glued to more digits (so phone/order numbers don't leak in).
    private val OTP_CANDIDATE = Regex("""(?<!\d)\d{4,8}(?!\d)""")

    private val LINK_WHOLE = Regex("""(?i)^(https?://|www\.)[^\s]+$""")
    private val LINK_EMBEDDED = Regex("""(?i)(https?://|www\.)[^\s<>()\[\]{}"']+""")
    private val EMAIL = Regex("""[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}""")

    private val BD_MOBILE = Regex("""^01[3-9]\d{8}$""")
    private val INTL_PHONE = Regex("""^\+\d{7,15}$""")
    private val PLAIN_LONG_DIGITS = Regex("""^\d{9,15}$""")
    // Embedded phone: BD mobile, +intl, or separated groups totalling 7-15 digits.
    private val PHONE_EMBEDDED = Regex(
        """(?<!\d)(\+8801[3-9]\d{8}|01[3-9]\d{8}|\+\d[\d\s\-()]{6,}\d)(?!\d)"""
    )

    private val DATE_PATTERNS = listOf(
        "yyyy-MM-dd", "dd/MM/yyyy", "dd-MM-yyyy", "d MMM yyyy", "MMM d, yyyy", "MMMM d, yyyy"
    )
    private val DATE_EMBEDDED = Regex(
        """(?i)(\d{4}-\d{2}-\d{2}|\d{1,2}/\d{1,2}/\d{4}|\d{1,2}-\d{1,2}-\d{4}|""" +
            """\d{1,2} (Jan|Feb|Mar|Apr|May|Jun|Jul|Aug|Sep|Oct|Nov|Dec)[a-z]* \d{4}|""" +
            """(Jan|Feb|Mar|Apr|May|Jun|Jul|Aug|Sep|Oct|Nov|Dec)[a-z]* \d{1,2}, \d{4})"""
    )

    private val STREET_WORDS = Regex(
        """(?i)\b(street|st|road|rd|avenue|ave|lane|house|flat|apartment|apt|block|sector|""" +
            """postal|zip|district|upazila|thana|village|para|nagar|bazar)\b\.?"""
    )

    fun classify(text: String, imageUri: String? = null): ClipType {
        if (!imageUri.isNullOrBlank()) return ClipType.IMAGE
        // Bounded: classify runs for every clip on panel refresh / expiry
        // sweep, and a clip can be megabytes. Whole-clip types (OTP, link,
        // email, phone, date) are short by definition, so past the bound
        // only the address heuristic still runs, on the head.
        if (text.length > MAX_CLASSIFY_CHARS) {
            return if (isAddress(text.take(MAX_CLASSIFY_CHARS))) ClipType.ADDRESS
            else ClipType.TEXT
        }
        val t = text.trim()
        if (t.isEmpty()) return ClipType.TEXT
        if (extractOtp(t) != null) return ClipType.OTP
        if (LINK_WHOLE.matches(t)) return ClipType.LINK
        if (EMAIL.matches(t)) return ClipType.EMAIL
        if (isPhone(t)) return ClipType.PHONE
        if (parseDateMillis(t) != null) return ClipType.DATE
        if (isAddress(t)) return ClipType.ADDRESS
        return ClipType.TEXT
    }

    /**
     * Just the digits of an OTP, or null. Standalone: the whole trimmed clip
     * is 4-8 digits. Embedded: an OTP keyword occurs within 40 chars before
     * or 20 chars after a standalone 4-8 digit run.
     */
    fun extractOtp(text: String): String? {
        // Bounded head scan; real OTP messages are short. A code buried
        // past the bound in a huge clip is missed (labelled limit) rather
        // than regex-scanning megabytes on the main thread.
        val t = text.trim().take(MAX_CLASSIFY_CHARS)
        if (OTP_STANDALONE.matches(t)) return t
        if (!OTP_KEYWORDS.containsMatchIn(t)) return null
        for (m in OTP_CANDIDATE.findAll(t)) {
            val window = t.substring(maxOf(0, m.range.first - 40), minOf(t.length, m.range.last + 21))
            if (OTP_KEYWORDS.containsMatchIn(window)) return m.value
        }
        return null
    }

    /** Whole-clip phone check. Short digit runs (<=8) are OTP territory, never phone. */
    fun isPhone(text: String): Boolean {
        if (text.length > 32) return false // longest form: +15 digits + separators
        val compact = text.trim().replace(Regex("""[\s\-()]"""), "")
        if (BD_MOBILE.matches(compact)) return true
        if (INTL_PHONE.matches(compact)) return true
        if (PLAIN_LONG_DIGITS.matches(compact)) return true
        return false
    }

    /** Epoch millis (UTC midnight) for a whole-clip date, or null if not a valid date. */
    fun parseDateMillis(text: String): Long? {
        if (text.length > 32) return null // longest accepted form is well under this
        val t = text.trim()
        for (pattern in DATE_PATTERNS) {
            val fmt = SimpleDateFormat(pattern, Locale.ENGLISH)
            fmt.isLenient = false
            fmt.timeZone = TimeZone.getTimeZone("UTC")
            try {
                val pos = java.text.ParsePosition(0)
                val date = fmt.parse(t, pos)
                if (date != null && pos.index == t.length) return date.time
            } catch (e: Exception) {
                // try next pattern
            }
        }
        return null
    }

    /** Conservative address heuristic; see class doc for limits. */
    fun isAddress(text: String): Boolean {
        val t = text.trim()
        if (!t.any { it.isDigit() } || !t.any { it.isLetter() }) return false
        if (STREET_WORDS.containsMatchIn(t)) return true
        val segments = t.split(',').map { it.trim() }.filter { it.isNotEmpty() }
        if (segments.size >= 3 && segments.any { s -> s.any { it.isDigit() } }) return true
        return false
    }

    /**
     * Embedded entities in [text], in document order, non-overlapping.
     * Overlap resolution prefers LINK > EMAIL > PHONE > DATE > OTP.
     */
    fun entities(text: String): List<ClipEntity> {
        val boundedText = text.take(MAX_ENTITY_SCAN_CHARS)
        val found = mutableListOf<ClipEntity>()
        fun add(type: ClipType, regex: Regex, validate: (String) -> Boolean = { true }) {
            for (m in regex.findAll(boundedText)) {
                val v = m.value.trimEnd('.', ',', ';', ')')
                if (v.isEmpty() || !validate(v)) continue
                found += ClipEntity(type, v, m.range.first, m.range.first + v.length)
            }
        }
        add(ClipType.LINK, LINK_EMBEDDED)
        add(ClipType.EMAIL, EMAIL)
        add(ClipType.PHONE, PHONE_EMBEDDED) { isPhone(it) }
        add(ClipType.DATE, DATE_EMBEDDED) { parseDateMillis(it) != null }
        extractOtp(boundedText)?.let { code ->
            val idx = boundedText.indexOf(code)
            if (idx >= 0) found += ClipEntity(ClipType.OTP, code, idx, idx + code.length)
        }
        val rank = mapOf(
            ClipType.LINK to 0, ClipType.EMAIL to 1, ClipType.PHONE to 2,
            ClipType.DATE to 3, ClipType.OTP to 4
        )
        val kept = mutableListOf<ClipEntity>()
        for (e in found.sortedWith(compareBy({ it.start }, { rank[it.type] ?: 9 }))) {
            val last = kept.lastOrNull()
            if (last == null || e.start >= last.end) {
                kept += e
                if (kept.size >= MAX_ENTITIES) break
            }
        }
        return kept
    }
}
