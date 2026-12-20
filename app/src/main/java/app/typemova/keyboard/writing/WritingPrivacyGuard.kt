// SPDX-License-Identifier: GPL-3.0-only
package app.typemova.keyboard.writing

/**
 * Privacy gate for AI writing actions. Password and OTP fields are blocked
 * first (even in incognito, so the UI can show the more specific reason),
 * then incognito, otherwise allowed. Pure Kotlin; the Android side maps its
 * editor-info input types onto [FieldKind].
 */
object WritingPrivacyGuard {

    const val MAX_SCAN_CHARS = 8192

    enum class FieldKind { NORMAL, PASSWORD, OTP, NUMBER }

    enum class Decision { ALLOW, BLOCK_PASSWORD, BLOCK_OTP, BLOCK_INCOGNITO }

    fun decide(kind: FieldKind, incognito: Boolean): Decision = when {
        kind == FieldKind.PASSWORD -> Decision.BLOCK_PASSWORD
        kind == FieldKind.OTP -> Decision.BLOCK_OTP
        incognito -> Decision.BLOCK_INCOGNITO
        else -> Decision.ALLOW
    }

    private val BARE_CODE = Regex("""\d{4,8}""")
    private val GROUPED_CODE = Regex("""\d[\d \-]*\d""")
    private const val KEYWORD =
        """(?:otp|one[- ]time (?:password|code|pin)|verification code|""" +
            """security code|auth code|code|pin)"""
    private val KEYWORD_BEFORE = Regex(
        """\b$KEYWORD\b[^0-9]{0,20}\d{4,8}\b""", RegexOption.IGNORE_CASE
    )
    private val KEYWORD_AFTER = Regex(
        """\b\d{4,8}\b[^0-9]{0,20}\b$KEYWORD\b""", RegexOption.IGNORE_CASE
    )

    /**
     * True when [text] looks like a one-time code: 4–8 digits alone
     * (optionally grouped with spaces/hyphens, Bengali/Devanagari digits
     * included), or a code keyword near a 4–8 digit number. A bare order
     * number inside a sentence is not OTP-like.
     */
    fun isOtpLike(text: String): Boolean {
        // Bounded scan (head of the text): a bare/grouped code is short by
        // definition, and keyword+code pairs in real messages sit near the
        // start. Residual: a code buried past the bound in a huge document
        // is not detected here; password-field and incognito blocks still apply.
        val bounded = text.trim().take(MAX_SCAN_CHARS)
        val normalized = buildString(bounded.length) {
            for (ch in bounded) {
                append(
                    when (ch.code) {
                        in 0x09E6..0x09EF -> '0' + (ch.code - 0x09E6) // Bengali digits
                        in 0x0966..0x096F -> '0' + (ch.code - 0x0966) // Devanagari digits
                        else -> ch
                    }
                )
            }
        }
        if (BARE_CODE.matches(normalized)) return true
        if (GROUPED_CODE.matches(normalized)) {
            val digits = normalized.count { it.isDigit() }
            if (digits in 4..8) return true
        }
        return KEYWORD_BEFORE.containsMatchIn(normalized) ||
            KEYWORD_AFTER.containsMatchIn(normalized)
    }
}
