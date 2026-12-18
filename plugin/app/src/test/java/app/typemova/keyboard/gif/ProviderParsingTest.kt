// SPDX-License-Identifier: GPL-3.0-only
package app.typemova.keyboard.gif

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProviderParsingTest {
    @Test fun giphyPageParsesAndPaginates() {
        val root = mapOf(
            "data" to listOf(mapOf(
                "id" to "abc", "username" to "creator",
                "images" to mapOf(
                    "fixed_width" to mapOf("url" to "https://m/fw.gif", "width" to "200", "height" to "150"),
                    "original" to mapOf("url" to "https://m/orig.gif", "width" to "480", "height" to "360")))),
            "pagination" to mapOf("offset" to 0, "count" to 1, "total_count" to 50))
        val page = ProviderParsing.parseGiphy(root, 0)
        assertEquals(1, page.items.size)
        assertEquals("https://m/fw.gif", page.items[0].previewUrl)
        assertEquals("https://m/orig.gif", page.items[0].mediaUrl)
        assertEquals(200, page.items[0].width)
        assertEquals("1", page.nextPos)
    }

    @Test fun giphyLastPageHasNoNext() {
        val root = mapOf("data" to emptyList<Any>(),
            "pagination" to mapOf("offset" to 49, "count" to 1, "total_count" to 50))
        assertNull(ProviderParsing.parseGiphy(root, 0).nextPos)
    }

    @Test fun klipyPageParsesRenditions() {
        val root = mapOf("data" to mapOf(
            "data" to listOf(mapOf("id" to 42, "title" to "cat",
                "file" to mapOf(
                    "md" to mapOf("gif" to mapOf("url" to "https://k/md.gif", "width" to 220, "height" to 220)),
                    "hd" to mapOf("gif" to mapOf("url" to "https://k/hd.gif", "width" to 480, "height" to 480))))),
            "current_page" to 1, "has_next" to true))
        val page = ProviderParsing.parseKlipy(root, 1)
        assertEquals("42", page.items[0].id)
        assertEquals("https://k/md.gif", page.items[0].previewUrl)
        assertEquals("https://k/hd.gif", page.items[0].mediaUrl)
        assertEquals("2", page.nextPos)
    }

    @Test fun malformedItemsAreSkippedNotFatal() {
        val root = mapOf("data" to listOf(mapOf("id" to "x"), "junk", mapOf("images" to emptyMap<String, Any>())))
        assertTrue(ProviderParsing.parseGiphy(root, 0).items.isEmpty())
        assertTrue(ProviderParsing.parseKlipy(mapOf("data" to mapOf("data" to listOf("junk"))), 0).items.isEmpty())
    }

    @Test fun cacheEvictsOldestFirstAndKeepsNew() {
        val policy = CachePolicy(maxBytes = 100)
        val entries = listOf(
            CachePolicy.Entry("old", 60, 1), CachePolicy.Entry("mid", 60, 2),
            CachePolicy.Entry("new", 60, 3))
        assertEquals(listOf("old", "mid"), policy.evictions(entries, keepKey = "new"))
        assertTrue(policy.evictions(entries.take(1)).isEmpty())
        assertTrue(policy.fits(100)); assertTrue(!policy.fits(101)); assertTrue(!policy.fits(0))
    }
}
