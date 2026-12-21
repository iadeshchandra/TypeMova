// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.utils

import java.net.URL

/**
 * Queue 6 (audit M11/M12): pure policy for every manifest/remote-driven
 * download. No Android, no IO — unit-tested directly and mirrored in
 * docs/security/tests/mirror_test_queue6.py.
 *
 * Rules: https only (initial URL and every redirect hop, checked BEFORE
 * the hop is followed), no private/reserved host literals in any spelling
 * (canonical IPv4, inet_aton forms like 2130706433 / 0x7f000001 / 127.1 /
 * 0177.0.0.1, IPv6 incl. ::ffff:127.0.0.1 and zone ids), hard byte caps,
 * and a sha256 from a manifest is mandatory: present-but-malformed or
 * mismatched fails closed, never "skip the check".
 */
object DownloadPolicy {
    const val MAX_REDIRECTS = 5
    const val CONNECT_TIMEOUT_MS = 15_000
    const val READ_TIMEOUT_MS = 30_000
    const val JSON_CONNECT_TIMEOUT_MS = 10_000
    const val JSON_READ_TIMEOUT_MS = 15_000

    // Byte caps. Sized from the real payloads in tree, with headroom:
    // manifests/indexes are KBs of JSON; sound zips already cap at 10 MiB
    // on import (SoundPackRules.MAX_ZIP_SIZE); fallback sound packs are
    // ~17-32 KB; the largest voice model listed is 182 MB
    // (VoiceModelRegistry), so 512 MiB bounds a hostile response without
    // breaking a legitimately bigger future model.
    const val MAX_JSON_BYTES: Long = 2L * 1024 * 1024
    const val MAX_DICTIONARY_BYTES: Long = 64L * 1024 * 1024
    const val MAX_SOUND_PACK_BYTES: Long = 10L * 1024 * 1024
    const val MAX_PLUGIN_APK_BYTES: Long = 256L * 1024 * 1024
    const val MAX_VOICE_MODEL_BYTES: Long = 512L * 1024 * 1024
    const val MAX_HANDWRITING_MODEL_BYTES: Long = 128L * 1024 * 1024
    const val MAX_GESTURE_LIB_BYTES: Long = 32L * 1024 * 1024
    const val MAX_LANGUAGE_PACK_BYTES: Long = 8L * 1024 * 1024

    private val SHA256_HEX = Regex("^[0-9a-fA-F]{64}$")

    /** True only for a well-formed 64-hex sha256. */
    fun isWellFormedSha256(value: String?): Boolean =
        value != null && SHA256_HEX.matches(value.trim())

    /**
     * A manifest hash, when provided (non-blank), must be well-formed and
     * must match. Blank means the manifest offered none (the caller then
     * relies on https + cap + any signature check downstream).
     */
    fun hashAcceptable(provided: String?, actualHex: String?): Boolean {
        if (provided.isNullOrBlank()) return true
        if (!isWellFormedSha256(provided)) return false
        return actualHex != null && provided.trim().equals(actualHex, ignoreCase = true)
    }

    /** Content-Length pre-check: unknown (-1) passes, over-cap fails. */
    fun contentLengthAcceptable(contentLength: Long, maxBytes: Long): Boolean =
        contentLength < 0 || contentLength <= maxBytes

    fun isRedirect(status: Int): Boolean = status in intArrayOf(301, 302, 303, 307, 308)

    /**
     * Validates a download URL before any connection is opened to it.
     * Userinfo is refused (credentials-in-URL is a phishing/SSRF shape and
     * no legitimate manifest here uses it).
     */
    fun isAllowedDownloadUrl(raw: String): Boolean {
        val url = try {
            URL(raw.trim())
        } catch (e: Exception) {
            return false
        }
        if (!url.protocol.equals("https", ignoreCase = true)) return false
        if (!url.userInfo.isNullOrEmpty()) return false
        val host = normalizeHost(url.host) ?: return false
        return !isBlockedHost(host)
    }

    /** Next redirect hop, resolved against [current]; null = do not follow. */
    fun redirectTarget(current: String, location: String?, hop: Int): String? {
        if (location.isNullOrBlank() || hop >= MAX_REDIRECTS) return null
        val next = try {
            URL(URL(current), location.trim()).toString()
        } catch (e: Exception) {
            return null
        }
        return next.takeIf { isAllowedDownloadUrl(it) }
    }

    /** Lowercase, unbracketed, no trailing dot; null when unusable. */
    fun normalizeHost(rawHost: String?): String? {
        var host = rawHost?.trim()?.lowercase().orEmpty()
        if (host.startsWith("[") && host.endsWith("]")) host = host.substring(1, host.length - 1)
        host = host.trimEnd('.')
        if (host.isEmpty() || host.any { it.isWhitespace() || it == '/' || it == '@' }) return null
        return host
    }

    /**
     * Hostnames/IP literals that must never be fetched from a remote-driven
     * URL: loopback/private/link-local/reserved in every spelling, plus
     * local-only names. Public DNS names pass here; HardenedHttp also
     * resolve-and-checks them (TOCTOU rebinding stays a labelled residual).
     */
    fun isBlockedHost(normalizedHost: String): Boolean {
        val host = normalizedHost
        if (host == "localhost" || host.endsWith(".localhost")) return true
        if (host.endsWith(".local") || host.endsWith(".internal") ||
            host.endsWith(".lan") || host.endsWith(".home.arpa")
        ) return true
        if (':' in host) return isBlockedIpv6(host)
        parseInetAton(host)?.let { return isBlockedIpv4(it) }
        // Looks like an IP literal attempt but did not parse (999.1.1.1,
        // 0x100000000, 1.2.3.4.5): fail closed instead of handing it to DNS,
        // where some resolvers would still interpret it as an address.
        if (looksLikeIpLiteral(host)) return true
        // Single-label names resolve via search domains / mDNS on some
        // networks; no legitimate download host here is single-label.
        if ('.' !in host) return true
        return false
    }

    private fun looksLikeIpLiteral(host: String): Boolean {
        val parts = host.split('.')
        return parts.all { part ->
            part.isNotEmpty() && (part.all { it.isDigit() } ||
                (part.startsWith("0x") && part.length > 2 && part.drop(2).all { it in '0'..'9' || it in 'a'..'f' }))
        }
    }

    /**
     * inet_aton semantics: 1-4 dot parts, each decimal / 0x-hex / 0-octal;
     * the last part widens to fill the remaining bytes (127.1 == 127.0.0.1,
     * 2130706433 == 127.0.0.1). Returns the 32-bit address or null.
     */
    fun parseInetAton(host: String): Long? {
        val parts = host.split('.')
        if (parts.size !in 1..4) return null
        val values = parts.map { parseAtonPart(it) ?: return null }
        val lastMax = when (parts.size) {
            1 -> 0xFFFF_FFFFL
            2 -> 0xFF_FFFFL
            3 -> 0xFFFFL
            else -> 0xFFL
        }
        if (values.dropLast(1).any { it > 0xFF } || values.last() > lastMax) return null
        var addr = values.last()
        for (i in 0 until values.size - 1) {
            addr = addr or (values[i] shl (24 - 8 * i))
        }
        return addr
    }

    private fun parseAtonPart(part: String): Long? {
        if (part.isEmpty()) return null
        val (digits, radix) = when {
            part.startsWith("0x") -> part.drop(2) to 16
            part.length > 1 && part.startsWith("0") -> part.drop(1) to 8
            else -> part to 10
        }
        if (digits.isEmpty()) return null // bare "0x" is not a number
        return digits.toLongOrNull(radix)?.takeIf { it >= 0 }
    }

    fun isBlockedIpv4(addr: Long): Boolean {
        val a = (addr shr 24) and 0xFF
        val b = (addr shr 16) and 0xFF
        return when {
            a == 0L || a == 10L || a == 127L -> true            // this-host, private, loopback
            a == 100L && b in 64..127 -> true                    // CGNAT 100.64/10
            a == 169L && b == 254L -> true                       // link-local
            a == 172L && b in 16..31 -> true                     // private
            a == 192L && b == 168L -> true                       // private
            a == 198L && b in 18..19 -> true                     // benchmarking 198.18/15
            a >= 224L -> true                                    // multicast + reserved + broadcast
            else -> false
        } || isTestNet(addr)
    }

    private fun isTestNet(addr: Long): Boolean {
        val a = (addr shr 24) and 0xFF
        val b = (addr shr 16) and 0xFF
        val c = (addr shr 8) and 0xFF
        return (a == 192L && b == 0L && (c == 0L || c == 2L)) || // 192.0.0/24 + TEST-NET-1
            (a == 198L && b == 51L && c == 100L) ||
            (a == 203L && b == 0L && c == 113L)
    }

    /**
     * IPv6 literal check without DNS: ::1, ::, fe80::/10, fc00::/7,
     * ff00::/8, 2001:db8::/32, discard 100::/64, Teredo 2001::/32,
     * NAT64 64:ff9b::/96, and IPv4-mapped/compatible forms defer to the
     * embedded IPv4. A zone id (%eth0, %25eth0) is always blocked.
     * Unparseable colon-hosts fail closed.
     */
    fun isBlockedIpv6(host: String): Boolean {
        if ('%' in host) return true
        val groups = parseIpv6(host) ?: return true
        val g = groups
        val allZeroHead = g.take(5).all { it == 0 }
        return when {
            g.all { it == 0 } -> true                                   // ::
            allZeroHead && g[5] == 0 && g[6] == 0 && g[7] == 1 -> true  // ::1
            // ::ffff:a.b.c.d and ::a.b.c.d (mapped / compatible)
            allZeroHead && (g[5] == 0xFFFF || g[5] == 0) ->
                isBlockedIpv4(((g[6].toLong() shl 16) or g[7].toLong()))
            (g[0] and 0xFFC0) == 0xFE80 -> true                         // fe80::/10 link-local
            (g[0] and 0xFE00) == 0xFC00 -> true                         // fc00::/7 unique-local
            (g[0] and 0xFF00) == 0xFF00 -> true                         // ff00::/8 multicast
            g[0] == 0x2001 && g[1] == 0x0DB8 -> true                    // documentation
            g[0] == 0x2001 && g[1] == 0x0000 -> true                    // Teredo (embeds IPv4)
            g[0] == 0x0064 && g[1] == 0xFF9B -> true                    // NAT64 (embeds IPv4)
            g[0] == 0x0100 && g[1] == 0 && g[2] == 0 && g[3] == 0 -> true // discard-only
            else -> false
        }
    }

    /** Eight 16-bit groups, or null. Embedded IPv4 tail via inet_aton. */
    fun parseIpv6(host: String): IntArray? {
        var text = host
        var tailGroups: List<Int> = emptyList()
        if ('.' in text) {
            val cut = text.lastIndexOf(':')
            if (cut < 0) return null
            val v4 = parseInetAton(text.substring(cut + 1)) ?: return null
            tailGroups = listOf(((v4 shr 16) and 0xFFFF).toInt(), (v4 and 0xFFFF).toInt())
            text = text.substring(0, cut + 1) + "0:0"
            // The placeholder keeps group counting simple; replaced below.
            val parsed = parseIpv6Groups(text) ?: return null
            parsed[6] = tailGroups[0]
            parsed[7] = tailGroups[1]
            return parsed
        }
        return parseIpv6Groups(text)
    }

    private fun parseIpv6Groups(text: String): IntArray? {
        val halves = text.split("::")
        if (halves.size > 2) return null
        fun side(s: String): List<Int>? {
            if (s.isEmpty()) return emptyList()
            return s.split(':').map { part ->
                if (part.isEmpty() || part.length > 4) return null
                part.toIntOrNull(16)?.takeIf { it in 0..0xFFFF } ?: return null
            }
        }
        val head = side(halves[0]) ?: return null
        if (halves.size == 1) {
            return if (head.size == 8) head.toIntArray() else null
        }
        val tail = side(halves[1]) ?: return null
        val missing = 8 - head.size - tail.size
        if (missing < 1) return null
        return (head + List(missing) { 0 } + tail).toIntArray()
    }
}
