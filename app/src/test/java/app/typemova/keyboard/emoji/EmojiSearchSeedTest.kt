package app.typemova.keyboard.emoji

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * JVM unit tests for [EmojiSearchSeed] and [KaomojiSeed].
 * Pure Kotlin seeds, so these run without Android / Robolectric.
 */
class EmojiSearchSeedTest {

    // --- Known Banglish terms resolve to the expected emoji ---

    @Test
    fun hashiResolvesToLaughingFace() {
        val result = EmojiSearchSeed.search("hashi")
        assertTrue("hashi should contain 😂 or 😄, was $result",
            result.contains("😂") || result.contains("😄"))
    }

    @Test
    fun bhalobashaResolvesToRedHeart() {
        assertTrue(EmojiSearchSeed.search("bhalobasha").contains("❤️"))
    }

    @Test
    fun brishtiResolvesToRain() {
        assertTrue(EmojiSearchSeed.search("brishti").contains("🌧️"))
    }

    @Test
    fun coreBanglishTermsResolve() {
        // term -> one emoji that must be in its result list
        val expected = mapOf(
            "kanna" to "😢",
            "rag" to "😡",
            "obak" to "😲",
            "ghum" to "😴",
            "bhat" to "🍚",
            "cha" to "🍵",
            "mishti" to "🍬",
            "rod" to "☀️",
            "chaand" to "🌙",
            "biral" to "🐱",
            "kukur" to "🐶",
            "taka" to "💰",
            "eid" to "🕌",
            "puja" to "🕉️",
            "biye" to "💍",
            "jonmodin" to "🎂",
            "poribar" to "👪",
            "bari" to "🏠",
            "dhonnobad" to "🙏",
        )
        for ((term, emoji) in expected) {
            assertTrue("$term should contain $emoji, was ${EmojiSearchSeed.search(term)}",
                EmojiSearchSeed.search(term).contains(emoji))
        }
    }

    @Test
    fun banglaScriptTermsResolve() {
        assertTrue(EmojiSearchSeed.search("হাসি").contains("😂"))
        assertTrue(EmojiSearchSeed.search("ভালোবাসা").contains("❤️"))
        assertTrue(EmojiSearchSeed.search("বৃষ্টি").contains("🌧️"))
        assertTrue(EmojiSearchSeed.search("ভাত").contains("🍚"))
        assertTrue(EmojiSearchSeed.search("চা").isNotEmpty())
    }

    @Test
    fun hindiRomanTermsResolve() {
        assertTrue(EmojiSearchSeed.search("pyaar").isNotEmpty())
        assertTrue(EmojiSearchSeed.search("baarish").contains("🌧️"))
        assertTrue(EmojiSearchSeed.search("gussa").contains("😡"))
        assertTrue(EmojiSearchSeed.search("dil").contains("❤️"))
    }

    @Test
    fun searchIsCaseInsensitiveAndTrims() {
        assertEquals(EmojiSearchSeed.search("hashi"), EmojiSearchSeed.search("  HASHI "))
        assertTrue(EmojiSearchSeed.search("").isEmpty())
        assertTrue(EmojiSearchSeed.search("zzzznotaterm").isEmpty())
    }

    @Test
    fun prefixSearchFindsBanglishTerms() {
        assertTrue(EmojiSearchSeed.searchByPrefix("bhalo").contains("❤️"))
        assertTrue(EmojiSearchSeed.searchByPrefix("bris").contains("🌧️"))
        assertTrue(EmojiSearchSeed.searchByPrefix("").isEmpty())
    }

    // --- Structural invariants ---

    @Test
    fun coversAtLeast120DistinctEmoji() {
        assertTrue("distinct emoji = ${EmojiSearchSeed.allEmoji.size}",
            EmojiSearchSeed.allEmoji.size >= 120)
    }

    @Test
    fun allTermsAreLowercase() {
        for (term in EmojiSearchSeed.terms.keys) {
            assertEquals("term not lowercase: $term", term.lowercase(), term)
            assertTrue("term blank or padded: '$term'",
                term.isNotBlank() && term == term.trim())
        }
    }

    @Test
    fun noEmptyOrDuplicatedEmojiLists() {
        for ((term, emoji) in EmojiSearchSeed.terms) {
            assertTrue("empty list for $term", emoji.isNotEmpty())
            assertEquals("duplicates for $term", emoji.distinct(), emoji)
            assertTrue("blank emoji for $term", emoji.all { it.isNotBlank() })
        }
    }

    @Test
    fun everyEmojiReachableByRomanTerm() {
        // Roman (ASCII) terms cover Banglish + Hindi-roman + English;
        // no emoji may be reachable only via a non-roman script term.
        val romanReachable = EmojiSearchSeed.terms.entries
            .filter { (term, _) -> term.all { it.code < 128 } }
            .flatMap { it.value }
            .toSet()
        for (emoji in EmojiSearchSeed.allEmoji) {
            assertTrue("$emoji has no roman search term", emoji in romanReachable)
        }
    }

    // --- Kaomoji ---

    @Test
    fun kaomojiCountAndGroups() {
        assertTrue("kaomoji = ${KaomojiSeed.all.size}", KaomojiSeed.all.size >= 60)
        val expectedGroups = listOf(
            "happy", "sad", "love", "angry", "surprised",
            "shrug", "table-flip", "cat", "bear",
        )
        for (group in expectedGroups) {
            val entries = KaomojiSeed.groups[group]
            assertTrue("missing kaomoji group $group", entries != null)
            assertTrue("group $group too small", entries!!.size >= 5)
        }
    }

    @Test
    fun kaomojiLabelsAreLowercaseBanglishAndUnique() {
        val labels = KaomojiSeed.all.map { it.label }
        assertEquals(labels.distinct(), labels)
        for (entry in KaomojiSeed.all) {
            assertEquals(entry.label.lowercase(), entry.label)
            assertTrue(entry.label.all { it.code < 128 })
            assertTrue(entry.kaomoji.isNotBlank())
        }
        val kaomoji = KaomojiSeed.all.map { it.kaomoji }
        assertEquals(kaomoji.distinct(), kaomoji)
    }

    @Test
    fun kaomojiSearchByBanglishLabel() {
        assertTrue(KaomojiSeed.search("biral").isNotEmpty())
        assertTrue(KaomojiSeed.search("janina").any { it.kaomoji.contains("ツ") })
        assertTrue(KaomojiSeed.search("").isEmpty())
    }
}
