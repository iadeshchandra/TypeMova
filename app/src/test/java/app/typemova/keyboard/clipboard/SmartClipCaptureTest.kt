// SPDX-License-Identifier: GPL-3.0-only
package app.typemova.keyboard.clipboard

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Queue 5 (audit M7/M8/M9): production capture gate, dismissed-clip hash,
 * and expiry-timer delay. Mirrored in docs/security/tests/
 * mirror_test_queue5.py — keep them in lock-step.
 */
class SmartClipCaptureTest {

    // Capture-path mapping used by ClipboardHistoryManager.captureAllowed:
    // skipSensitive = setting, storeOtp = !setting.
    private fun capture(
        sensitive: Boolean = false,
        text: String = "hello",
        incognito: Boolean = false,
        hasImage: Boolean = false,
        skipSettingOn: Boolean = true
    ): Boolean = SmartClipPolicy.shouldStore(
        isSensitiveFlag = sensitive,
        text = text,
        incognito = incognito,
        fromPasswordField = false,
        storeOtp = !skipSettingOn,
        hasImage = hasImage,
        skipSensitive = skipSettingOn
    )

    // ---- M7: embedded OTP ----
    @Test fun embeddedOtpSkippedByDefault() {
        assertFalse(capture(text = "Your OTP is 483920. Do not share."))
        assertFalse(capture(text = "verification code: 9021"))
        assertFalse(capture(text = "483920")) // bare code, as before
        // Ordinary prose with a number is not an OTP and is kept.
        assertTrue(capture(text = "Order 483920 shipped yesterday"))
        assertTrue(capture(text = "Price is 1299.50 taka"))
    }

    @Test fun embeddedOtpKeptOnlyWhenUserTurnsSkipOff() {
        assertTrue(capture(text = "Your OTP is 483920", skipSettingOn = false))
        // ...and then it still expires, pinned or not (M9 backstop).
        val t = 1_000_000L
        assertTrue(
            SmartClipPolicy.isExpired(
                ClipClassifier.classify("Your OTP is 483920"), false, t,
                pinned = true, now = t + 300_000L
            )
        )
    }

    // ---- M7: image clips ----
    @Test fun sensitiveImageSkippedByDefault() {
        assertFalse(capture(sensitive = true, text = "", hasImage = true))
        assertTrue(capture(sensitive = false, text = "", hasImage = true))
        // Explicit opt-in keeps it.
        assertTrue(capture(sensitive = true, text = "", hasImage = true, skipSettingOn = false))
    }

    @Test fun sensitiveTextAndIncognito() {
        assertFalse(capture(sensitive = true, text = "hunter2"))
        assertTrue(capture(sensitive = true, text = "hunter2", skipSettingOn = false))
        // Incognito is never stored, whatever the setting.
        assertFalse(capture(incognito = true))
        assertFalse(capture(incognito = true, skipSettingOn = false))
        assertFalse(capture(incognito = true, text = "", hasImage = true, skipSettingOn = false))
        // Blank text with no image is never stored.
        assertFalse(capture(text = "   "))
        assertFalse(capture(text = "", skipSettingOn = false))
    }

    @Test fun strictDefaultsUnchanged() {
        // Original signature/defaults: sensitive and OTP never stored.
        assertFalse(SmartClipPolicy.shouldStore(true, "hello", incognito = false, fromPasswordField = false))
        assertFalse(SmartClipPolicy.shouldStore(false, "Your OTP is 483920", incognito = false, fromPasswordField = false))
        assertTrue(SmartClipPolicy.shouldStore(false, "hello", incognito = false, fromPasswordField = false))
    }

    // ---- M8: dismissed hash ----
    @Test fun dismissedHashVectors() {
        assertEquals(
            "1b8241d994434a19b8edbc92e265c6619adb2bf316dc21d145c54025cc5f6c8d",
            SmartClipPolicy.dismissedHash("483920")
        )
        assertEquals(
            "8356ca6e7ee63bf2b932c1c947522f9f91256827d6526deeef812dccbe25bd31",
            SmartClipPolicy.dismissedHash("hello")
        )
        assertEquals(64, SmartClipPolicy.dismissedHash("anything").length)
    }

    @Test fun isDismissedMatching() {
        val hash = SmartClipPolicy.dismissedHash("483920")
        assertTrue(SmartClipPolicy.isDismissed("483920", hash))
        assertFalse(SmartClipPolicy.isDismissed("483921", hash))
        assertFalse(SmartClipPolicy.isDismissed("483920", null))
        assertFalse(SmartClipPolicy.isDismissed("483920", ""))
        // The stored value never contains the clip itself.
        assertFalse(hash.contains("483920"))
    }

    // ---- M9: timer delay ----
    @Test fun nextSweepDelayNumbers() {
        val t = 1_000_000L
        val otp = SmartClipPolicy.ClipExpiryInput(ClipType.OTP, false, t, pinned = false)
        val text = SmartClipPolicy.ClipExpiryInput(ClipType.TEXT, false, t, pinned = true)
        // Nothing expiring -> no timer.
        assertNull(SmartClipPolicy.nextSweepDelayMillis(emptyList(), t))
        assertNull(SmartClipPolicy.nextSweepDelayMillis(listOf(text), t))
        // OTP at t, 5-minute lifetime: full delay at t, 1s left near the end.
        assertEquals(300_000L, SmartClipPolicy.nextSweepDelayMillis(listOf(otp, text), t))
        assertEquals(1_000L, SmartClipPolicy.nextSweepDelayMillis(listOf(otp), t + 299_000L))
        // At/past expiry -> sweep now.
        assertEquals(0L, SmartClipPolicy.nextSweepDelayMillis(listOf(otp), t + 300_000L))
        assertEquals(0L, SmartClipPolicy.nextSweepDelayMillis(listOf(otp), t + 999_999L))
        // Pinned OTP still drives the timer.
        assertEquals(
            300_000L,
            SmartClipPolicy.nextSweepDelayMillis(listOf(otp.copy(pinned = true)), t)
        )
        // Earliest of several wins; configured 1-minute lifetime honoured.
        val later = SmartClipPolicy.ClipExpiryInput(ClipType.OTP, false, t + 120_000L, pinned = false)
        assertEquals(300_000L, SmartClipPolicy.nextSweepDelayMillis(listOf(later, otp), t))
        assertEquals(
            60_000L,
            SmartClipPolicy.nextSweepDelayMillis(listOf(otp), t, SmartClipPolicy.otpExpiryMillis(1))
        )
        // Sensitive-flagged non-OTP also expires (defence in depth).
        val sensitive = SmartClipPolicy.ClipExpiryInput(ClipType.TEXT, true, t, pinned = true)
        assertEquals(300_000L, SmartClipPolicy.nextSweepDelayMillis(listOf(sensitive), t))
    }
}
