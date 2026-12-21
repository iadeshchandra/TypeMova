// SPDX-License-Identifier: GPL-3.0-only
package app.typemova.keyboard.gif

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Queue 6 (audit M12): SSRF spellings must all be refused pre-connect. */
class SafeDownloadTest {
    @Test fun publicHttpsAllowed() {
        assertTrue(SafeDownload.isAllowedUrl("https://media.giphy.com/media/x/giphy.gif"))
        assertTrue(SafeDownload.isAllowedUrl("https://8.8.8.8/x.gif"))
        assertTrue(SafeDownload.isAllowedUrl("https://[2606:4700:4700::1111]/x.gif"))
    }

    @Test fun privateAndNonCanonicalRefused() {
        for (url in listOf(
            "http://media.giphy.com/x.gif",
            "https://127.0.0.1/x", "https://2130706433/x", "https://0x7f000001/x",
            "https://127.1/x", "https://0177.0.0.1/x", "https://192.168.0.1/x",
            "https://3232235521/x", "https://169.254.169.254/latest/meta-data",
            "https://localhost/x", "https://box.local/x", "https://intranet/x",
            "https://[::1]/x", "https://[fe80::1]/x", "https://[fd00::1]/x",
            "https://[::ffff:127.0.0.1]/x", "https://[::ffff:7f00:1]/x",
            "https://user:pass@media.giphy.com/x", "file:///etc/passwd"
        )) {
            assertFalse(url, SafeDownload.isAllowedUrl(url))
        }
    }
}
