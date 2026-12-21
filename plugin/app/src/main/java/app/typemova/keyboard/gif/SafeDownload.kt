// SPDX-License-Identifier: GPL-3.0-only
package app.typemova.keyboard.gif

import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.URL

/**
 * Bounded HTTPS download for provider media/thumbnails. The plugin service
 * and thumbnail provider are exported, so every URL is untrusted input.
 * Queue 6 (audit M12): https-only/no-userinfo checked before connecting;
 * private/reserved host literals refused in every spelling (inet_aton
 * forms, IPv6 incl. ::ffff:127.0.0.1 and zone ids); local-only names
 * refused; resolve-and-check for public names (TOCTOU rebinding remains a
 * labelled residual); redirects NOT auto-followed — each Location is
 * validated before the hop (old code checked the final URL after the
 * platform had already connected through the chain); timeouts; hard cap.
 * Mirrors the keyboard's DownloadPolicy (separate app, duplicated on
 * purpose; kept in sync by docs/security/tests/mirror_test_queue6.py).
 */
object SafeDownload {

    const val MAX_MEDIA_BYTES: Long = 25L * 1024 * 1024
    const val MAX_THUMB_BYTES: Long = 5L * 1024 * 1024
    const val MAX_REDIRECTS = 5

    fun isAllowedUrl(raw: String): Boolean {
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

    private fun resolvedAddressesAllowed(host: String): Boolean {
        val addresses = try {
            InetAddress.getAllByName(host)
        } catch (e: Exception) {
            return false
        }
        if (addresses.isEmpty()) return false
        return addresses.all { address ->
            if (address.isLoopbackAddress || address.isLinkLocalAddress ||
                address.isSiteLocalAddress || address.isMulticastAddress ||
                address.isAnyLocalAddress
            ) return@all false
            val bytes = address.address
            when (bytes.size) {
                4 -> !isBlockedIpv4(
                    bytes.fold(0L) { acc, byte -> (acc shl 8) or (byte.toLong() and 0xFF) }
                )
                16 -> {
                    val groups = IntArray(8) { i ->
                        ((bytes[2 * i].toInt() and 0xFF) shl 8) or (bytes[2 * i + 1].toInt() and 0xFF)
                    }
                    !isBlockedIpv6(groups.joinToString(":") { it.toString(16) })
                }
                else -> false
            }
        }
    }

    /** Downloads [rawUrl] to [dest]; false (and no partial file) on any failure. */
    fun downloadToFile(rawUrl: String, dest: File, maxBytes: Long): Boolean {
        val tmp = File(dest.parentFile, dest.name + ".part")
        var conn: HttpURLConnection? = null
        return try {
            var current = rawUrl.trim()
            var hop = 0
            while (true) {
                if (!isAllowedUrl(current)) return false
                val host = normalizeHost(URL(current).host) ?: return false
                if (!resolvedAddressesAllowed(host)) return false
                val connection = URL(current).openConnection() as HttpURLConnection
                conn = connection
                connection.connectTimeout = 10_000
                connection.readTimeout = 15_000
                connection.instanceFollowRedirects = false
                connection.setRequestProperty("User-Agent", "TypeMova-GIF-Plugin/0.1")
                val status = connection.responseCode
                if (status in intArrayOf(301, 302, 303, 307, 308)) {
                    val location = connection.getHeaderField("Location")
                    connection.disconnect()
                    conn = null
                    if (location.isNullOrBlank() || hop >= MAX_REDIRECTS) return false
                    current = try {
                        URL(URL(current), location.trim()).toString()
                    } catch (e: Exception) {
                        return false
                    }
                    hop++
                    continue
                }
                if (status !in 200..299) return false
                val contentLength = connection.getHeaderField("Content-Length")?.toLongOrNull()
                    ?: connection.contentLength.toLong()
                if (contentLength > maxBytes) return false
                var total = 0L
                connection.inputStream.use { input ->
                    tmp.outputStream().use { output ->
                        val buffer = ByteArray(16 * 1024)
                        while (true) {
                            val read = input.read(buffer)
                            if (read < 0) break
                            total += read
                            if (total > maxBytes) throw IOException("download too large")
                            output.write(buffer, 0, read)
                        }
                    }
                }
                if (total == 0L) return false
                return tmp.renameTo(dest) || run {
                    tmp.copyTo(dest, overwrite = true)
                    tmp.delete()
                    true
                }
            }
            @Suppress("UNREACHABLE_CODE") false
        } catch (e: Exception) {
            false
        } finally {
            tmp.delete()
            conn?.disconnect()
        }
    }
}
