// SPDX-License-Identifier: GPL-3.0-only
package app.typemova.keyboard.writing

import app.typemova.keyboard.writing.WritingSendPolicy.Decision
import app.typemova.keyboard.writing.WritingSendPolicy.Kind
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Batch B: pre-send disclosure + no-key fallback policy. Mirrored in
 * docs/writing/tests/batch_b_mirror.py (no JDK in the build VM; this file
 * is the real gate in CI).
 */
class WritingSendPolicyTest {

    @Test fun `kind mapping`() {
        assertEquals(Kind.FIX, WritingSendPolicy.kindOf(WritingAction.FIX))
        assertEquals(Kind.TRANSLATE, WritingSendPolicy.kindOf(WritingAction.TRANSLATE))
        assertEquals(Kind.STYLE, WritingSendPolicy.kindOf(WritingAction.SYNONYMS))
        assertEquals(Kind.STYLE, WritingSendPolicy.kindOf(WritingAction.FORMAL))
        assertEquals(Kind.CUSTOM, WritingSendPolicy.kindOf(null))
    }

    @Test fun `on-device never asks and never needs a key`() {
        for (kind in Kind.entries) {
            for (hasKey in listOf(true, false)) {
                for (disclosure in listOf(true, false)) {
                    assertEquals(
                        Decision.SEND,
                        WritingSendPolicy.decide(kind, onDevice = true, hasKey, disclosure),
                        "$kind hasKey=$hasKey disclosure=$disclosure"
                    )
                }
            }
        }
    }

    @Test fun `cloud with key confirms by default, sends when disclosure off`() {
        for (kind in Kind.entries) {
            assertEquals(
                Decision.CONFIRM,
                WritingSendPolicy.decide(kind, onDevice = false, hasKey = true, disclosureEnabled = true)
            )
            assertEquals(
                Decision.SEND,
                WritingSendPolicy.decide(kind, onDevice = false, hasKey = true, disclosureEnabled = false)
            )
        }
    }

    @Test fun `no key falls back honestly per kind`() {
        for (disclosure in listOf(true, false)) {
            assertEquals(
                Decision.RULE_FIX,
                WritingSendPolicy.decide(Kind.FIX, false, hasKey = false, disclosure)
            )
            assertEquals(
                Decision.OFFER_RULE_FIX,
                WritingSendPolicy.decide(Kind.STYLE, false, hasKey = false, disclosure)
            )
            assertEquals(
                Decision.NEEDS_KEY,
                WritingSendPolicy.decide(Kind.TRANSLATE, false, hasKey = false, disclosure)
            )
            assertEquals(
                Decision.NEEDS_KEY,
                WritingSendPolicy.decide(Kind.CUSTOM, false, hasKey = false, disclosure)
            )
        }
    }

    @Test fun `pre-send message names provider length and scope`() {
        val selected = WritingSendPolicy.preSendMessage("Gemini", "hello world", true)
        assertTrue("Send 11 characters (2 words) to Gemini?" in selected)
        assertTrue("selected text" in selected)
        val whole = WritingSendPolicy.preSendMessage("Groq", "hello world", false)
        assertTrue("whole text field" in whole)
        assertTrue("passwords or one-time codes" in whole)
    }

    @Test fun `counts are code points and words`() {
        assertEquals(3, WritingSendPolicy.charCount("a😂b"))
        assertEquals(0, WritingSendPolicy.charCount(""))
        assertEquals(3, WritingSendPolicy.wordCount("  one  two\nthree "))
        assertEquals(0, WritingSendPolicy.wordCount("   "))
        assertEquals(2, WritingSendPolicy.wordCount("কেমন আছো"))
    }

    @Test fun `no-key offer does not dress rules up as AI`() {
        val msg = WritingSendPolicy.noKeyOfferMessage("Gemini", "Synonyms")
        assertTrue("No API key is set for Gemini" in msg)
        assertTrue("\"Synonyms\" cannot run" in msg)
        assertTrue("cannot rewrite style" in msg)
        assertTrue("without sending your text anywhere" in msg)
    }
}
