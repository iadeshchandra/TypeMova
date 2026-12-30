// SPDX-License-Identifier: GPL-3.0-only
package app.typemova.keyboard.clipboard

/**
 * Storage/expiry policy for smart clips. Pure Kotlin, no Android imports.
 *
 * Safety rules (non-negotiable):
 *  - Incognito, password-field, or OS-flagged-sensitive clips are NEVER stored.
 *  - OTP clips are stored only when the caller explicitly allows it
 *    ([shouldStore] `storeOtp`), and expire after the configured OTP expiry
 *    ([OTP_EXPIRY_CHOICES_MINUTES], default [OTP_EXPIRY_MILLIS]) even when
 *    pinned — a pin must never immortalise a one-time code.
 *  - Sensitive-flagged clips likewise expire after [SENSITIVE_EXPIRY_MILLIS]
 *    even if pinned (defence in depth; normally they are not stored at all).
 *    Sensitive expiry is fixed: it does NOT follow the OTP expiry setting.
 *  - Ordinary pinned clips never expire; ordinary unpinned clips have no
 *    expiry from this policy (retention caps live in the storage layer).
 *
 * Queue 5 (audit M7/M8/M9): [shouldStore] is the production capture gate
 * (ClipboardHistoryManager.fetchPrimaryClip and the screenshot harvest).
 * It covers embedded OTPs (via [ClipClassifier.extractOtp], not just a
 * bare digit run) and sensitive-flagged IMAGE clips, which previously
 * bypassed the check entirely. The user's "don't keep passwords and
 * codes" setting maps to [shouldStore] `skipSensitive` + `storeOtp`:
 * turning it off is the explicit opt-in to keep such clips, and OTPs
 * kept that way still expire (see [expiresAt]) even when pinned.
 * Incognito and password-field clips are never stored either way.
 */
enum class ClipFilter { ALL, TEXT, LINK, IMAGE, OTP, ADDRESS, PHONE, EMAIL, DATE }

object SmartClipPolicy {

    /** User-selectable OTP lifetimes, in minutes. */
    val OTP_EXPIRY_CHOICES_MINUTES: List<Int> = listOf(1, 5, 15)

    const val DEFAULT_OTP_EXPIRY_MINUTES: Int = 5

    /** Default OTP lifetime; equals [DEFAULT_OTP_EXPIRY_MINUTES] in millis. */
    const val OTP_EXPIRY_MILLIS: Long = 5 * 60 * 1000L
    const val SENSITIVE_EXPIRY_MILLIS: Long = 5 * 60 * 1000L

    /** fixes16: history is cached in RAM + DB + backup; a multi-MB copy
     *  must not bloat all three. System clipboard still holds it; only
     *  history storage is skipped (never truncated -- a cut clip lies). */
    const val MAX_HISTORY_TEXT_CHARS: Int = 100_000

    /**
     * Validates a stored OTP-expiry preference. Exact match against
     * [OTP_EXPIRY_CHOICES_MINUTES] only; anything else (corrupted, hand-edited,
     * or from a future build with different choices) falls back to
     * [DEFAULT_OTP_EXPIRY_MINUTES]. Deliberately NOT nearest-match: silently
     * rounding an unknown value could lengthen how long one-time codes live,
     * while the default is the known-safe, previously shipped behaviour.
     */
    fun sanitizeOtpExpiryMinutes(minutes: Int): Int =
        if (minutes in OTP_EXPIRY_CHOICES_MINUTES) minutes else DEFAULT_OTP_EXPIRY_MINUTES

    /** OTP lifetime in millis for a preference value (sanitised first). */
    fun otpExpiryMillis(minutes: Int): Long =
        sanitizeOtpExpiryMinutes(minutes) * 60_000L

    /**
     * Production capture gate. Defaults preserve the original strict
     * behaviour (sensitive-flagged and OTP clips never stored); the
     * capture path passes the user's setting explicitly:
     * `skipSensitive = setting, storeOtp = !setting`.
     *
     * [hasImage] clips carry no readable text at capture time (the image
     * wins over any caption), so the OTP text check does not apply to
     * them — but a sensitive-flagged image is skipped exactly like
     * sensitive text when [skipSensitive] is on. Blank text with no
     * image is never stored.
     */
    fun shouldStore(
        isSensitiveFlag: Boolean,
        text: String,
        incognito: Boolean,
        fromPasswordField: Boolean,
        storeOtp: Boolean = false,
        hasImage: Boolean = false,
        skipSensitive: Boolean = true
    ): Boolean {
        if (incognito || fromPasswordField) return false
        if (text.isBlank() && !hasImage) return false
        if (!hasImage && text.length > MAX_HISTORY_TEXT_CHARS) return false
        if (skipSensitive && isSensitiveFlag) return false
        // classify() is embedded-OTP aware: "Your OTP is 483920" is OTP,
        // not just a bare "483920" (audit M7).
        if (!hasImage && !storeOtp && ClipClassifier.classify(text) == ClipType.OTP) return false
        return true
    }

    // ---- Dismissed-clip hash (audit M8) ----

    /**
     * Domain-separated SHA-256 of a dismissed clip's text, hex-encoded.
     * Only this hash is persisted (never the clip itself), so the
     * "don't suggest this again" marker cannot leak the dismissed
     * password/code into prefs or a backup. Honest limit: the hash is
     * unsalted, so a short/low-entropy clip could be guessed offline by
     * someone who already holds the prefs file — it stops readable
     * disclosure, it is not encryption.
     */
    fun dismissedHash(text: String): String {
        val digest = java.security.MessageDigest.getInstance("SHA-256")
            .digest(("typemova-dismissed-v1:" + text).toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    /** True when [text] is the clip whose [dismissedHash] was stored. */
    fun isDismissed(text: String, storedHash: String?): Boolean =
        !storedHash.isNullOrEmpty() && dismissedHash(text) == storedHash

    // ---- Expiry timer (audit M9) ----

    /** One stored clip's expiry inputs, for [nextSweepDelayMillis]. */
    data class ClipExpiryInput(
        val type: ClipType,
        val isSensitiveFlag: Boolean,
        val timestamp: Long,
        val pinned: Boolean
    )

    /**
     * Milliseconds from [now] until the next clip expires, or null when
     * nothing stored will expire. Already-expired clips yield 0 (sweep
     * now). The capture/panel layer arms a timer for this delay so an
     * OTP is deleted when its lifetime ends while the keyboard is open,
     * not only at the next panel open; the open-time sweep remains the
     * backstop for time spent hidden.
     */
    fun nextSweepDelayMillis(
        clips: List<ClipExpiryInput>,
        now: Long,
        otpExpiryMillis: Long = OTP_EXPIRY_MILLIS
    ): Long? {
        var earliest: Long? = null
        for (clip in clips) {
            val expiry = expiresAt(
                clip.type, clip.isSensitiveFlag, clip.timestamp, clip.pinned, otpExpiryMillis
            ) ?: continue
            if (earliest == null || expiry < earliest) earliest = expiry
        }
        val next = earliest ?: return null
        return if (next <= now) 0L else next - now
    }

    /** Expiry epoch millis, or null for "never expires under this policy". */
    fun expiresAt(type: ClipType, isSensitiveFlag: Boolean, timestamp: Long, pinned: Boolean): Long? =
        expiresAt(type, isSensitiveFlag, timestamp, pinned, OTP_EXPIRY_MILLIS)

    /**
     * As [expiresAt] with a caller-configured OTP lifetime (build it with
     * [otpExpiryMillis] so it is sanitised). Only the OTP branch uses
     * [otpExpiryMillis]; sensitive expiry stays fixed at
     * [SENSITIVE_EXPIRY_MILLIS]. A zero/negative value expires the OTP
     * immediately — fail-safe, never fail-open.
     */
    fun expiresAt(
        type: ClipType,
        isSensitiveFlag: Boolean,
        timestamp: Long,
        pinned: Boolean,
        otpExpiryMillis: Long
    ): Long? {
        // Saturating add: a corrupt/future timestamp must not wrap into
        // the past and instantly expire (or overflow-crash downstream).
        if (type == ClipType.OTP) return saturatingAdd(timestamp, otpExpiryMillis)
        if (isSensitiveFlag) return saturatingAdd(timestamp, SENSITIVE_EXPIRY_MILLIS)
        if (pinned) return null
        return null
    }

    fun isExpired(expiresAt: Long?, now: Long): Boolean =
        expiresAt != null && now >= expiresAt

    fun isExpired(
        type: ClipType, isSensitiveFlag: Boolean, timestamp: Long, pinned: Boolean, now: Long
    ): Boolean = isExpired(type, isSensitiveFlag, timestamp, pinned, now, OTP_EXPIRY_MILLIS)

    /** As the 5-arg [isExpired] with a caller-configured OTP lifetime. */
    fun isExpired(
        type: ClipType,
        isSensitiveFlag: Boolean,
        timestamp: Long,
        pinned: Boolean,
        now: Long,
        otpExpiryMillis: Long
    ): Boolean = isExpired(
        expiresAt(type, isSensitiveFlag, timestamp, pinned, otpExpiryMillis), now
    )

    private fun saturatingAdd(a: Long, b: Long): Long =
        if (b > 0 && a > Long.MAX_VALUE - b) Long.MAX_VALUE
        else if (b < 0 && a < Long.MIN_VALUE - b) Long.MIN_VALUE
        else a + b

    fun matchesFilter(type: ClipType, filter: ClipFilter): Boolean = when (filter) {
        ClipFilter.ALL -> true
        ClipFilter.TEXT -> type == ClipType.TEXT
        ClipFilter.LINK -> type == ClipType.LINK
        ClipFilter.IMAGE -> type == ClipType.IMAGE
        ClipFilter.OTP -> type == ClipType.OTP
        ClipFilter.ADDRESS -> type == ClipType.ADDRESS
        ClipFilter.PHONE -> type == ClipType.PHONE
        ClipFilter.EMAIL -> type == ClipType.EMAIL
        ClipFilter.DATE -> type == ClipType.DATE
    }
}
