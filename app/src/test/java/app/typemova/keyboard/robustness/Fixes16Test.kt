// SPDX-License-Identifier: GPL-3.0-only
package app.typemova.keyboard.robustness

import app.typemova.keyboard.clipboard.SmartClipPolicy
import app.typemova.keyboard.phonetic.PhoneticInputManager
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class Fixes16Test {
    @Test fun allPackIdsResolveByLiteral() {
        val ids = listOf("kothon","hindi","assamese","nepali","marathi","urdu",
            "punjabi","gujarati","tamil","telugu","malayalam","kannada","odia")
        ids.forEach { assertEquals(it, assertNotNull(PhoneticInputManager.forPackId(it)).packId) }
        assertNull(PhoneticInputManager.forPackId("nope"))
        assertNull(PhoneticInputManager.forPackId(null))
    }
    @Test fun giantClipNotStoredInHistory() {
        val big = "a".repeat(SmartClipPolicy.MAX_HISTORY_TEXT_CHARS + 1)
        assertFalse(SmartClipPolicy.shouldStore(false, big, incognito = false, fromPasswordField = false))
        assertTrue(SmartClipPolicy.shouldStore(false, "hello", incognito = false, fromPasswordField = false))
        // image clips unaffected by text cap
        assertTrue(SmartClipPolicy.shouldStore(false, big, incognito = false, fromPasswordField = false, hasImage = true))
    }
}
