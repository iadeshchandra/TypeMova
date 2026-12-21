// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin

import helium314.keyboard.latin.utils.AutomationPolicy
import helium314.keyboard.latin.utils.DownloadPolicy
import helium314.keyboard.latin.utils.FailClosedPrefs
import helium314.keyboard.latin.utils.InsecureEndpointPolicy
import helium314.keyboard.latin.utils.LogScrubber
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Queue 6 (audit M2/M3/M4/M10/M11/M12) pure-core tests. */
class SecurityQueue6Test {

    // ---- M11/M12 download URL policy ----
    @Test fun httpsPublicUrlsAllowed() {
        assertTrue(DownloadPolicy.isAllowedDownloadUrl("https://github.com/a/b/releases/download/v1/x.apk"))
        assertTrue(DownloadPolicy.isAllowedDownloadUrl("https://raw.githubusercontent.com/a/b/main/manifest.json"))
        assertTrue(DownloadPolicy.isAllowedDownloadUrl("https://8.8.8.8/x"))
        assertTrue(DownloadPolicy.isAllowedDownloadUrl("https://[2606:4700:4700::1111]/x"))
    }

    @Test fun cleartextAndPrivateRefused() {
        assertFalse(DownloadPolicy.isAllowedDownloadUrl("http://github.com/x"))
        assertFalse(DownloadPolicy.isAllowedDownloadUrl("https://127.0.0.1/x"))
        assertFalse(DownloadPolicy.isAllowedDownloadUrl("https://192.168.1.1/x"))
        assertFalse(DownloadPolicy.isAllowedDownloadUrl("https://10.0.0.5/x"))
        assertFalse(DownloadPolicy.isAllowedDownloadUrl("https://172.16.0.1/x"))
        assertFalse(DownloadPolicy.isAllowedDownloadUrl("https://169.254.169.254/latest/meta-data"))
        assertFalse(DownloadPolicy.isAllowedDownloadUrl("https://100.64.0.1/x"))
        assertFalse(DownloadPolicy.isAllowedDownloadUrl("https://localhost/x"))
        assertFalse(DownloadPolicy.isAllowedDownloadUrl("https://printer.local/x"))
        assertFalse(DownloadPolicy.isAllowedDownloadUrl("https://intranet/x"))
        assertFalse(DownloadPolicy.isAllowedDownloadUrl("https://user:pass@github.com/x"))
        assertFalse(DownloadPolicy.isAllowedDownloadUrl("file:///etc/passwd"))
    }

    @Test fun nonCanonicalIpFormsRefused() {
        // inet_aton spellings of 127.0.0.1
        for (host in listOf("2130706433", "0x7f000001", "127.1", "0177.0.0.1", "0x7f.1", "127.0.1")) {
            assertFalse(DownloadPolicy.isAllowedDownloadUrl("https://$host/x"), host)
        }
        assertFalse(DownloadPolicy.isAllowedDownloadUrl("https://3232235521/x")) // 192.168.0.1
        assertFalse(DownloadPolicy.isAllowedDownloadUrl("https://999.1.1.1/x")) // malformed literal
        assertFalse(DownloadPolicy.isAllowedDownloadUrl("https://1.2.3.4.5/x"))
    }

    @Test fun ipv6FormsRefused() {
        for (host in listOf(
            "[::1]", "[::]", "[fe80::1]", "[fd00::1]", "[fc00::1]", "[ff02::1]",
            "[::ffff:127.0.0.1]", "[::ffff:7f00:1]", "[::127.0.0.1]",
            "[2001:db8::1]", "[64:ff9b::a9fe:a9fe]", "[fe80::1%25eth0]"
        )) {
            assertFalse(DownloadPolicy.isAllowedDownloadUrl("https://$host/x"), host)
        }
    }

    @Test fun redirectHopsValidatedBeforeFollowing() {
        val start = "https://github.com/a/b/releases/download/v1/x.apk"
        assertEquals(
            "https://objects.githubusercontent.com/x?sig=abc",
            DownloadPolicy.redirectTarget(start, "https://objects.githubusercontent.com/x?sig=abc", 0)
        )
        assertNull(DownloadPolicy.redirectTarget(start, "http://objects.githubusercontent.com/x", 0))
        assertNull(DownloadPolicy.redirectTarget(start, "https://127.0.0.1/admin", 0))
        assertNull(DownloadPolicy.redirectTarget(start, "https://2130706433/admin", 0))
        assertNull(DownloadPolicy.redirectTarget(start, null, 0))
        assertNull(DownloadPolicy.redirectTarget(start, "https://example.com/x", DownloadPolicy.MAX_REDIRECTS))
    }

    @Test fun manifestHashMandatoryWhenProvided() {
        val good = "a".repeat(64)
        assertTrue(DownloadPolicy.hashAcceptable(null, null))
        assertTrue(DownloadPolicy.hashAcceptable("", null))
        assertTrue(DownloadPolicy.hashAcceptable(good, good.uppercase()))
        assertFalse(DownloadPolicy.hashAcceptable(good, "b".repeat(64)))
        assertFalse(DownloadPolicy.hashAcceptable(good, null))
        assertFalse(DownloadPolicy.hashAcceptable("not-a-hash", "not-a-hash"))
        assertFalse(DownloadPolicy.hashAcceptable("a".repeat(63), "a".repeat(63)))
    }

    @Test fun capsAreRealNumbers() {
        assertEquals(2L * 1024 * 1024, DownloadPolicy.MAX_JSON_BYTES)
        assertEquals(10L * 1024 * 1024, DownloadPolicy.MAX_SOUND_PACK_BYTES)
        assertTrue(DownloadPolicy.MAX_VOICE_MODEL_BYTES > 182L * 1024 * 1024)
        assertFalse(DownloadPolicy.contentLengthAcceptable(DownloadPolicy.MAX_JSON_BYTES + 1, DownloadPolicy.MAX_JSON_BYTES))
        assertTrue(DownloadPolicy.contentLengthAcceptable(-1, DownloadPolicy.MAX_JSON_BYTES))
    }

    // ---- M2 per-host insecure policy ----
    @Test fun insecureScopedPerHost() {
        val allowed = setOf("192.168.1.10")
        assertTrue(InsecureEndpointPolicy.isInsecureAllowed("http://192.168.1.10:11434/v1", allowed))
        assertTrue(InsecureEndpointPolicy.isInsecureAllowed("https://192.168.1.10:11434/v1", allowed))
        assertFalse(InsecureEndpointPolicy.isInsecureAllowed("http://192.168.1.11:11434/v1", allowed))
        assertFalse(InsecureEndpointPolicy.isInsecureAllowed("http://evil.example.com/v1", allowed))
        assertFalse(InsecureEndpointPolicy.isInsecureAllowed("http://192.168.1.10.evil.com/v1", allowed))
    }

    @Test fun builtInHostsNeverBypassed() {
        val poisoned = setOf("api.openai.com", "api.groq.com", "generativelanguage.googleapis.com", "x.googleapis.com")
        assertFalse(InsecureEndpointPolicy.isInsecureAllowed("https://api.openai.com/v1", poisoned))
        assertFalse(InsecureEndpointPolicy.isInsecureAllowed("https://api.groq.com/v1", poisoned))
        assertFalse(InsecureEndpointPolicy.isInsecureAllowed("https://generativelanguage.googleapis.com/v1", poisoned))
        assertFalse(InsecureEndpointPolicy.isInsecureAllowed("https://x.googleapis.com/v1", poisoned))
        assertFalse(InsecureEndpointPolicy.canOptIn("https://api.openai.com/v1/chat/completions"))
        assertTrue(InsecureEndpointPolicy.canOptIn("http://192.168.1.10:11434/v1"))
        // withOptIn refuses to even store a built-in host
        assertTrue(InsecureEndpointPolicy.withOptIn(emptySet(), "https://api.openai.com/v1", true).isEmpty())
        assertEquals(
            setOf("myserver.lan"),
            InsecureEndpointPolicy.withOptIn(emptySet(), "http://MyServer.lan.:8080/v1", true)
        )
    }

    // ---- M3 automation ----
    @Test fun automationOptInAndClipboardNever() {
        assertFalse(AutomationPolicy.receiverEnabled(false))
        assertTrue(AutomationPolicy.receiverEnabled(true))
        assertFalse(AutomationPolicy.modeAllowed(true, "clipboard"))
        assertFalse(AutomationPolicy.modeAllowed(true, "Clip"))
        assertFalse(AutomationPolicy.modeAllowed(false, "emoji"))
        assertTrue(AutomationPolicy.modeAllowed(true, "emoji"))
        assertTrue(AutomationPolicy.modeAllowed(true, null))
    }

    // ---- M4 fail-closed prefs ----
    @Test fun failClosedPrefsDiscardWrites() {
        assertNull(FailClosedPrefs.getString("gemini_api_key", null))
        assertFalse(FailClosedPrefs.contains("gemini_api_key"))
        FailClosedPrefs.edit().putString("gemini_api_key", "secret").apply()
        assertNull(FailClosedPrefs.getString("gemini_api_key", null))
        assertFalse(FailClosedPrefs.edit().commit())
        assertTrue(FailClosedPrefs.all.isEmpty())
    }

    // ---- M10 log scrubber ----
    @Test fun scrubberRedactsKeysAndUrlSecrets() {
        assertEquals(
            "GET https://generativelanguage.googleapis.com/v1beta/models?[redacted] failed",
            LogScrubber.scrub("GET https://generativelanguage.googleapis.com/v1beta/models?key=AIzaSyD1234567890abcdefghijklmnopqrstu failed")
        )
        assertTrue("SECRETKEY" !in LogScrubber.scrub("https://api.giphy.com/v1/gifs/search?api_key=SECRETKEY&q=cat"))
        assertTrue("SECRETKEY" !in LogScrubber.scrub("https://api.klipy.com/api/v1/SECRETKEY/gifs/search?q=cat"))
        assertTrue("abc123token" !in LogScrubber.scrub("Authorization: Bearer abc123token456"))
        assertTrue("gsk_" !in LogScrubber.scrub("key was gsk_1234567890abcdefghijklmnop ok"))
        assertEquals("plain log line", LogScrubber.scrub("plain log line"))
        assertEquals("body 42 chars (not logged)", LogScrubber.describeBody("x".repeat(42)))
    }
}
