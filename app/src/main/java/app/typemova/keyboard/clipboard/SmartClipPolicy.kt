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
 */
enum class ClipFilter { ALL, TEXT, LINK, IMAGE, OTP, ADDRESS, PHONE, EMAIL, DATE }

object SmartClipPolicy {

    /** User-selectable OTP lifetimes, in minutes. */
    val OTP_EXPIRY_CHOICES_MINUTES: List<Int> = listOf(1, 5, 15)

    const val DEFAULT_OTP_EXPIRY_MINUTES: Int = 5

    /** Default OTP lifetime; equals [DEFAULT_OTP_EXPIRY_MINUTES] in millis. */
    const val OTP_EXPIRY_MILLIS: Long = 5 * 60 * 1000L
    const val SENSITIVE_EXPIRY_MILLIS: Long = 5 * 60 * 1000L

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

    fun shouldStore(
        isSensitiveFlag: Boolean,
        text: String,
        incognito: Boolean,
        fromPasswordField: Boolean,
        storeOtp: Boolean = false
    ): Boolean {
        if (incognito || fromPasswordField || isSensitiveFlag) return false
        if (text.isBlank()) return false
        if (!storeOtp && ClipClassifier.classify(text) == ClipType.OTP) return false
        return true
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
