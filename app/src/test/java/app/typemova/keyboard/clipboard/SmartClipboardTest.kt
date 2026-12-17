// SPDX-License-Identifier: GPL-3.0-only
package app.typemova.keyboard.clipboard

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Phase 3 acceptance for the smart-clipboard core. Cases mirror the Python
 * executable spec in docs/clipboard/tests/ — keep them in lock-step.
 */
class SmartClipboardTest {

    // ---- OTP ----
    @Test fun otpStandalone() {
        assertEquals(ClipType.OTP, ClipClassifier.classify("123456"))
        assertEquals("1234", ClipClassifier.extractOtp("1234"))
        assertEquals("12345678", ClipClassifier.extractOtp(" 12345678 "))
    }

    @Test fun otpEmbeddedWithKeyword() {
        assertEquals("483920", ClipClassifier.extractOtp("Your OTP is 483920. Do not share."))
        assertEquals("9021", ClipClassifier.extractOtp("verification code: 9021"))
        assertEquals(ClipType.OTP, ClipClassifier.classify("Your one-time passcode is 778899"))
    }

    @Test fun nonOtpNumbersStayOut() {
        assertNull(ClipClassifier.extractOtp("Order 483920 shipped yesterday"))
        assertNull(ClipClassifier.extractOtp("Price is 1299.50 taka"))
        assertEquals(ClipType.TEXT, ClipClassifier.classify("$1,299"))
        assertNull(ClipClassifier.extractOtp("Call 01712345678 for the code")) // phone-length run
        assertEquals(ClipType.PHONE, ClipClassifier.classify("123456789")) // 9 digits: phone, never OTP
    }

    // ---- Whole-clip classification ----
    @Test fun linkEmailPhone() {
        assertEquals(ClipType.LINK, ClipClassifier.classify("https://example.com/a?b=1"))
        assertEquals(ClipType.LINK, ClipClassifier.classify("www.example.com"))
        assertEquals(ClipType.EMAIL, ClipClassifier.classify("adesh@example.com"))
        assertEquals(ClipType.PHONE, ClipClassifier.classify("01712345678"))
        assertEquals(ClipType.PHONE, ClipClassifier.classify("+8801712345678"))
        assertEquals(ClipType.PHONE, ClipClassifier.classify("+1 (415) 555-0132"))
    }

    @Test fun dates() {
        assertEquals(ClipType.DATE, ClipClassifier.classify("2026-12-17"))
        assertEquals(ClipType.DATE, ClipClassifier.classify("17/12/2026"))
        assertEquals(ClipType.DATE, ClipClassifier.classify("17 Dec 2026"))
        assertEquals(ClipType.DATE, ClipClassifier.classify("Dec 17, 2026"))
        assertEquals(1797465600000L, ClipClassifier.parseDateMillis("2026-12-17"))
        assertNull(ClipClassifier.parseDateMillis("2026-13-40"))
        assertEquals(ClipType.TEXT, ClipClassifier.classify("2026-13-40"))
    }

    @Test fun addressAndTextAndImage() {
        assertEquals(ClipType.ADDRESS, ClipClassifier.classify("House 12, Road 5, Dhanmondi, Dhaka 1205"))
        assertEquals(ClipType.ADDRESS, ClipClassifier.classify("221B Baker Street, London"))
        assertEquals(ClipType.TEXT, ClipClassifier.classify("see you tomorrow"))
        assertEquals(ClipType.IMAGE, ClipClassifier.classify("caption", imageUri = "content://media/1"))
        assertEquals(ClipType.TEXT, ClipClassifier.classify(""))
    }

    @Test fun embeddedEntities() {
        val text = "Mail adesh@example.com or see https://example.com/x, call 01712345678 on 17 Dec 2026"
        val types = ClipClassifier.entities(text).map { it.type }
        assertEquals(
            listOf(ClipType.EMAIL, ClipType.LINK, ClipType.PHONE, ClipType.DATE), types
        )
        val first = ClipClassifier.entities(text).first()
        assertEquals("adesh@example.com", text.substring(first.start, first.end))
    }

    // ---- Entity actions ----
    @Test fun phoneActions() {
        val actions = EntityActions.actionsFor("01712345678")
        assertTrue(actions.any { it.kind == ActionKind.CALL && it.uri == "tel:+8801712345678" })
        assertTrue(actions.any { it.kind == ActionKind.WHATSAPP && it.uri == "https://wa.me/8801712345678" })
    }

    @Test fun linkEmailMapsCalendarOtpActions() {
        assertTrue(
            EntityActions.actionsFor("www.example.com")
                .any { it.kind == ActionKind.OPEN_LINK && it.uri == "https://www.example.com" }
        )
        assertTrue(
            EntityActions.actionsFor("adesh@example.com")
                .any { it.kind == ActionKind.WRITE_EMAIL && it.uri == "mailto:adesh@example.com" }
        )
        assertTrue(
            EntityActions.actionsFor("House 12, Road 5, Dhaka")
                .any { it.kind == ActionKind.OPEN_MAPS && it.uri == "geo:0,0?q=House%2012%2C%20Road%205%2C%20Dhaka" }
        )
        val cal = EntityActions.actionsFor("2026-12-17").first { it.kind == ActionKind.ADD_CALENDAR }
        assertEquals("1797465600000", cal.extra["beginMillis"])
        val otp = EntityActions.actionsFor("Your OTP is 483920").first { it.kind == ActionKind.PASTE_OTP }
        assertEquals("483920", otp.extra["code"])
        assertEquals("a%20b%26c", EntityActions.urlEncode("a b&c"))
    }

    // ---- Policy ----
    @Test fun shouldStoreRules() {
        assertTrue(SmartClipPolicy.shouldStore(false, "hello", incognito = false, fromPasswordField = false))
        assertFalse(SmartClipPolicy.shouldStore(false, "hello", incognito = true, fromPasswordField = false))
        assertFalse(SmartClipPolicy.shouldStore(false, "hello", incognito = false, fromPasswordField = true))
        assertFalse(SmartClipPolicy.shouldStore(true, "hello", incognito = false, fromPasswordField = false))
        assertFalse(SmartClipPolicy.shouldStore(false, "  ", incognito = false, fromPasswordField = false))
        assertFalse(SmartClipPolicy.shouldStore(false, "123456", incognito = false, fromPasswordField = false))
        assertTrue(
            SmartClipPolicy.shouldStore(
                false, "123456", incognito = false, fromPasswordField = false, storeOtp = true
            )
        )
    }

    @Test fun expiryRules() {
        val t = 1_000_000L
        assertEquals(t + 300_000L, SmartClipPolicy.expiresAt(ClipType.OTP, false, t, pinned = false))
        // Pinned OTP still expires — safety over pin.
        assertEquals(t + 300_000L, SmartClipPolicy.expiresAt(ClipType.OTP, false, t, pinned = true))
        assertEquals(t + 300_000L, SmartClipPolicy.expiresAt(ClipType.TEXT, true, t, pinned = true))
        assertNull(SmartClipPolicy.expiresAt(ClipType.TEXT, false, t, pinned = true))
        assertNull(SmartClipPolicy.expiresAt(ClipType.LINK, false, t, pinned = false))
        assertTrue(SmartClipPolicy.isExpired(ClipType.OTP, false, t, pinned = true, now = t + 300_000L))
        assertFalse(SmartClipPolicy.isExpired(ClipType.OTP, false, t, pinned = false, now = t + 299_999L))
        assertFalse(SmartClipPolicy.isExpired(null, Long.MAX_VALUE))
    }

    @Test fun filterMatching() {
        assertTrue(SmartClipPolicy.matchesFilter(ClipType.TEXT, ClipFilter.ALL))
        assertTrue(SmartClipPolicy.matchesFilter(ClipType.OTP, ClipFilter.OTP))
        assertFalse(SmartClipPolicy.matchesFilter(ClipType.OTP, ClipFilter.TEXT))
        assertTrue(SmartClipPolicy.matchesFilter(ClipType.IMAGE, ClipFilter.IMAGE))
        assertFalse(SmartClipPolicy.matchesFilter(ClipType.LINK, ClipFilter.EMAIL))
        assertTrue(SmartClipPolicy.matchesFilter(ClipType.DATE, ClipFilter.DATE))
    }

    // ---- Snippet search ----
    private val items = listOf(
        SnippetItem("1", "address", "House 12, Dhaka", SnippetKind.PIN),
        SnippetItem("2", "addr-work", "Office address here", SnippetKind.EXPANDER),
        SnippetItem("3", "thanks", "Thank you, address noted", SnippetKind.EXPANDER),
        SnippetItem("4", "reply:thanks", "Thanks a lot!", SnippetKind.EXPANDER)
    )

    @Test fun searchRanking() {
        assertEquals(listOf("1", "2", "3", "4"), SnippetSearch.search(items, "").map { it.id })
        // title prefix (1,2) > body contains (3); 4 has no "addr"
        assertEquals(listOf("1", "2", "3"), SnippetSearch.search(items, "ADDR").map { it.id })
        // exact title-prefix beats reply:-stripped prefix? both rank 0, stable order
        assertEquals(listOf("3", "4"), SnippetSearch.search(items, "thanks").map { it.id })
        assertTrue(SnippetSearch.search(items, "zzz").isEmpty())
    }

    @Test fun replyConvention() {
        assertTrue(SnippetSearch.isReply(items[3]))
        assertFalse(SnippetSearch.isReply(items[2]))
        assertEquals(SnippetKind.REPLY, SnippetSearch.effectiveKind(items[3]))
        assertEquals("thanks", SnippetSearch.displayTitle(items[3]))
        assertEquals(SnippetKind.PIN, SnippetSearch.effectiveKind(items[0]))
    }
}
