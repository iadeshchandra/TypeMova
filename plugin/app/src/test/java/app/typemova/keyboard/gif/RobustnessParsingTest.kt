// SPDX-License-Identifier: GPL-3.0-only
package app.typemova.keyboard.gif

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Batch E: provider payloads and download URLs are untrusted input. */
class RobustnessParsingTest {

    @Test fun giphyCapsItemsDimsAndUrls() {
        val item = mapOf(
            "id" to "x",
            "images" to mapOf(
                "fixed_width" to mapOf(
                    "url" to "https://m/fw.gif", "width" to -5, "height" to 999_999
                ),
                "original" to mapOf("url" to "http://insecure/orig.gif")
            )
        )
        val root = mapOf("data" to List(500) { item }, "pagination" to emptyMap<String, Any>())
        val page = ProviderParsing.parseGiphy(root, 0)
        assertEquals(ProviderParsing.MAX_ITEMS, page.items.size)
        assertEquals(1, page.items[0].width)
        assertEquals(4096, page.items[0].height)
        // Non-https media URL falls back to the https preview.
        assertEquals("https://m/fw.gif", page.items[0].mediaUrl)
    }

    @Test fun klipyRejectsNonHttpsPreview() {
        val root = mapOf(
            "data" to mapOf(
                "data" to listOf(
                    mapOf("id" to "1", "preview_url" to "file:///etc/passwd")
                )
            )
        )
        assertTrue(ProviderParsing.parseKlipy(root, 0).items.isEmpty())
    }

    @Test fun safeDownloadUrlAllowlist() {
        assertTrue(SafeDownload.isAllowedUrl("https://media.giphy.com/x.gif"))
        assertFalse(SafeDownload.isAllowedUrl("http://media.giphy.com/x.gif"))
        assertFalse(SafeDownload.isAllowedUrl("file:///etc/passwd"))
        assertFalse(SafeDownload.isAllowedUrl("https://127.0.0.1/x.gif"))
        assertFalse(SafeDownload.isAllowedUrl("https://192.168.1.1/x.gif"))
        assertFalse(SafeDownload.isAllowedUrl("https://10.0.0.5/x.gif"))
        assertFalse(SafeDownload.isAllowedUrl("https://172.16.0.1/x.gif"))
        assertFalse(SafeDownload.isAllowedUrl("https://localhost/x.gif"))
        assertFalse(SafeDownload.isAllowedUrl("not a url"))
        assertFalse(SafeDownload.isAllowedUrl(""))
    }
}
