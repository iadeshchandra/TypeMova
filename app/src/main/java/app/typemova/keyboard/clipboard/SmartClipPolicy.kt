// SPDX-License-Identifier: GPL-3.0-only
package app.typemova.keyboard.clipboard

/**
 * Storage/expiry policy for smart clips. Pure Kotlin, no Android imports.
 *
 * Safety rules (non-negotiable):
 *  - Incognito, password-field, or OS-flagged-sensitive clips are NEVER stored.
 *  - OTP clips are stored only when the caller explicitly allows it
 *    ([shouldStore] `storeOtp`), and expire after [OTP_EXPIRY_MILLIS] even
 *    when pinned — a pin must never immortalise a one-time code.
 *  - Sensitive-flagged clips likewise expire after [SENSITIVE_EXPIRY_MILLIS]
 *    even if pinned (defence in depth; normally they are not stored at all).
 *  - Ordinary pinned clips never expire; ordinary unpinned clips have no
 *    expiry from this policy (retention caps live in the storage layer).
 */
enum class ClipFilter { ALL, TEXT, LINK, IMAGE, OTP, ADDRESS, PHONE, EMAIL, DATE }

object SmartClipPolicy {

    const val OTP_EXPIRY_MILLIS: Long = 5 * 60 * 1000L
    const val SENSITIVE_EXPIRY_MILLIS: Long = 5 * 60 * 1000L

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
    fun expiresAt(type: ClipType, isSensitiveFlag: Boolean, timestamp: Long, pinned: Boolean): Long? {
        if (type == ClipType.OTP) return timestamp + OTP_EXPIRY_MILLIS
        if (isSensitiveFlag) return timestamp + SENSITIVE_EXPIRY_MILLIS
        if (pinned) return null
        return null
    }

    fun isExpired(expiresAt: Long?, now: Long): Boolean =
        expiresAt != null && now >= expiresAt

    fun isExpired(
        type: ClipType, isSensitiveFlag: Boolean, timestamp: Long, pinned: Boolean, now: Long
    ): Boolean = isExpired(expiresAt(type, isSensitiveFlag, timestamp, pinned), now)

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
