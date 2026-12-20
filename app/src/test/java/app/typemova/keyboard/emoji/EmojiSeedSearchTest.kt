// SPDX-License-Identifier: GPL-3.0-only
package app.typemova.keyboard.emoji

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Batch B: ranked seed search + dictionary merge, against the real seed.
 * Mirrored in docs/writing/tests/batch_b_mirror.py.
 */
class EmojiSeedSearchTest {

    @Test fun `exact banglish and bangla terms`() {
        assertEquals("😂", EmojiSeedSearch.search("hashi").first())
        assertEquals("😂", EmojiSeedSearch.search("হাসি").first())
        assertEquals("😍", EmojiSeedSearch.search("bhalobasha").first())
        assertEquals("😍", EmojiSeedSearch.search("ভালোবাসা").first())
    }

    @Test fun `case and whitespace normalised`() {
        assertEquals(
            EmojiSeedSearch.search("hashi"),
            EmojiSeedSearch.search("  HASHI ")
        )
    }

    @Test fun `prefix finds longer term`() {
        assertTrue("😍" in EmojiSeedSearch.search("bhalo"))
        assertTrue("😂" in EmojiSeedSearch.search("hash"))
    }

    @Test fun `exact beats prefix-only matches`() {
        val results = EmojiSeedSearch.search("prem")
        assertEquals("😍", results.first())
    }

    @Test fun `multi-word query uses tokens`() {
        val results = EmojiSeedSearch.search("ami khushi")
        assertTrue("😄" in results)
    }

    @Test fun `substring needs two characters`() {
        assertTrue("😂" in EmojiSeedSearch.search("ashi"))
        assertEquals(emptyList(), EmojiSeedSearch.search("z"))
    }

    @Test fun `empty and unknown queries`() {
        assertEquals(emptyList(), EmojiSeedSearch.search(""))
        assertEquals(emptyList(), EmojiSeedSearch.search("   "))
        assertEquals(emptyList(), EmojiSeedSearch.search("qqqqqq"))
    }

    @Test fun `limit respected and results deduped`() {
        val results = EmojiSeedSearch.search("a", limit = 5)
        assertTrue(results.size <= 5)
        val all = EmojiSeedSearch.search("bhalobasha")
        assertEquals(all.distinct(), all)
    }

    @Test fun `merge puts seed first then dictionary, deduped`() {
        val merged = EmojiSeedSearch.merge("hashi", listOf("😂", "🦄", "😄"))
        assertEquals("😂", merged.first())
        assertEquals(merged.distinct(), merged)
        assertTrue("🦄" in merged)
        assertTrue(merged.indexOf("🦄") > merged.indexOf("😄"))
    }

    @Test fun `merge with no dictionary still answers`() {
        assertEquals("😂", EmojiSeedSearch.merge("হাসি", emptyList()).first())
    }
}
