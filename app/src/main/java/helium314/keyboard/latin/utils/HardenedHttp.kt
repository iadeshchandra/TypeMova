// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.utils

import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.URL
import java.security.MessageDigest

/**
 * Queue 6 (audit M11/M12): the one way remote-driven downloads happen.
 *
 *  - https only, validated before connecting (DownloadPolicy), including
 *    EVERY redirect hop: auto-redirect is disabled and each Location is
 *    checked before it is followed, so a 302 to http://127.0.0.1/… is
 *    refused without ever connecting to it (the old code checked the
 *    final URL after the platform had already followed the chain).
 *  - resolve-and-check: a public name that resolves to a private/
 *    reserved address is refused. Residual, labelled: DNS can still
 *    rebind between this check and the connect (TOCTOU) — closing that
 *    needs connect-by-IP with SNI/hostname verification, out of scope.
 *  - connect/read timeouts always set; bodies are streamed with a hard
 *    byte cap (Content-Length pre-checked, stream aborted over cap);
 *  - a provided sha256 is verified over the streamed bytes and is
 *    mandatory when present (malformed = refuse before downloading).
 */
object HardenedHttp {

    class DownloadException(message: String) : IOException(message)

    /**
     * Opens [rawUrl] following validated redirects. Returns the live
     * connection (any status; caller reads/disconnects) or throws
     * DownloadException before connecting to a disallowed hop.
     */
    fun open(
        rawUrl: String,
        userAgent: String,
        connectTimeoutMs: Int = DownloadPolicy.CONNECT_TIMEOUT_MS,
        readTimeoutMs: Int = DownloadPolicy.READ_TIMEOUT_MS,
        method: String = "GET",
        headers: Map<String, String> = emptyMap()
    ): HttpURLConnection {
        var current = rawUrl.trim()
        var hop = 0
        while (true) {
            if (!DownloadPolicy.isAllowedDownloadUrl(current)) {
                throw DownloadException("Refused non-https or private-host download URL")
            }
            checkResolvedAddresses(URL(current).host)
            val conn = URL(current).openConnection() as HttpURLConnection
            conn.instanceFollowRedirects = false
            conn.connectTimeout = connectTimeoutMs
            conn.readTimeout = readTimeoutMs
            conn.requestMethod = method
            conn.setRequestProperty("User-Agent", userAgent)
            headers.forEach { (name, value) -> conn.setRequestProperty(name, value) }
            val status = conn.responseCode
            if (!DownloadPolicy.isRedirect(status)) return conn
            val next = DownloadPolicy.redirectTarget(current, conn.getHeaderField("Location"), hop)
            conn.disconnect()
            if (next == null) throw DownloadException("Refused redirect from download URL (HTTP $status)")
            current = next
            hop++
        }
    }

    private fun checkResolvedAddresses(host: String?) {
        val normalized = DownloadPolicy.normalizeHost(host) ?: throw DownloadException("Bad download host")
        // IP literals were already judged by DownloadPolicy; resolving a
        // literal does no DNS. Names: every answer must be public.
        val addresses = try {
            InetAddress.getAllByName(normalized)
        } catch (e: Exception) {
            throw DownloadException("Could not resolve download host")
        }
        if (addresses.isEmpty()) throw DownloadException("Could not resolve download host")
        for (address in addresses) {
            if (address.isLoopbackAddress || address.isLinkLocalAddress ||
                address.isSiteLocalAddress || address.isMulticastAddress ||
                address.isAnyLocalAddress
            ) {
                throw DownloadException("Download host resolves to a private address")
            }
            // Site-local misses CGNAT/TEST-NET/reserved spellings; judge the
            // raw bytes with the same policy as literals.
            val bytes = address.address
            val blocked = when (bytes.size) {
                4 -> DownloadPolicy.isBlockedIpv4(
                    bytes.fold(0L) { acc, byte -> (acc shl 8) or (byte.toLong() and 0xFF) }
                )
                16 -> {
                    val groups = IntArray(8) { i ->
                        ((bytes[2 * i].toInt() and 0xFF) shl 8) or (bytes[2 * i + 1].toInt() and 0xFF)
                    }
                    DownloadPolicy.isBlockedIpv6(groups.joinToString(":") { it.toString(16) })
                }
                else -> true
            }
            if (blocked) throw DownloadException("Download host resolves to a reserved address")
        }
    }

    /**
     * Downloads to [dest] (via a .part sibling, renamed only on success;
     * no partial file is left behind). [expectedSha256] blank/null = the
     * manifest offered none. [expectedBytes] > 0 = exact size required
     * (dictionary manifest). Returns bytes written.
     */
    fun downloadToFile(
        rawUrl: String,
        dest: File,
        maxBytes: Long,
        userAgent: String,
        expectedSha256: String? = null,
        expectedBytes: Long = -1L,
        connectTimeoutMs: Int = DownloadPolicy.CONNECT_TIMEOUT_MS,
        readTimeoutMs: Int = DownloadPolicy.READ_TIMEOUT_MS,
        onProgress: ((Float) -> Unit)? = null
    ): Long {
        if (!expectedSha256.isNullOrBlank() && !DownloadPolicy.isWellFormedSha256(expectedSha256)) {
            throw DownloadException("Manifest sha256 is malformed; refusing download")
        }
        if (expectedBytes > maxBytes) throw DownloadException("Manifest size exceeds download cap")
        val conn = open(rawUrl, userAgent, connectTimeoutMs, readTimeoutMs)
        val part = File(dest.parentFile, dest.name + ".part")
        try {
            if (conn.responseCode != HttpURLConnection.HTTP_OK) {
                throw DownloadException("Download failed: HTTP ${conn.responseCode}")
            }
            val contentLength = contentLengthOf(conn)
            if (!DownloadPolicy.contentLengthAcceptable(contentLength, maxBytes)) {
                throw DownloadException("Download exceeds size cap")
            }
            if (expectedBytes > 0 && contentLength > 0 && contentLength != expectedBytes) {
                throw DownloadException("Download size does not match manifest")
            }
            val digest = MessageDigest.getInstance("SHA-256")
            var total = 0L
            conn.inputStream.use { input ->
                part.outputStream().use { output ->
                    val buffer = ByteArray(32 * 1024)
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        total += read
                        if (total > maxBytes) throw DownloadException("Download exceeds size cap")
                        digest.update(buffer, 0, read)
                        output.write(buffer, 0, read)
                        if (onProgress != null && contentLength > 0) {
                            onProgress((total.toFloat() / contentLength.toFloat()).coerceIn(0f, 1f))
                        }
                    }
                }
            }
            if (total == 0L) throw DownloadException("Download was empty")
            if (contentLength > 0 && total != contentLength) {
                throw DownloadException("Download truncated")
            }
            if (expectedBytes > 0 && total != expectedBytes) {
                throw DownloadException("Download size does not match manifest")
            }
            val actualSha = digest.digest().joinToString("") { "%02x".format(it) }
            if (!DownloadPolicy.hashAcceptable(expectedSha256, actualSha)) {
                throw DownloadException("Download sha256 mismatch")
            }
            if (!part.renameTo(dest)) {
                part.copyTo(dest, overwrite = true)
                part.delete()
            }
            onProgress?.invoke(1f)
            return total
        } catch (e: Exception) {
            part.delete()
            throw e
        } finally {
            conn.disconnect()
        }
    }

    // getContentLengthLong() is API 24+ and minSdk is 23; the header is exact.
    private fun contentLengthOf(conn: HttpURLConnection): Long =
        conn.getHeaderField("Content-Length")?.toLongOrNull() ?: conn.contentLength.toLong()

    /** Capped text body (manifests/indexes/update JSON). Throws over cap. */
    fun readTextCapped(conn: HttpURLConnection, maxBytes: Long = DownloadPolicy.MAX_JSON_BYTES): String {
        val contentLength = contentLengthOf(conn)
        if (!DownloadPolicy.contentLengthAcceptable(contentLength, maxBytes)) {
            throw DownloadException("Response exceeds size cap")
        }
        val out = java.io.ByteArrayOutputStream()
        conn.inputStream.use { input ->
            val buffer = ByteArray(16 * 1024)
            var total = 0L
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                total += read
                if (total > maxBytes) throw DownloadException("Response exceeds size cap")
                out.write(buffer, 0, read)
            }
        }
        return out.toString(Charsets.UTF_8.name())
    }

    /** Convenience: validated GET + capped text; null on any failure. */
    fun fetchText(
        rawUrl: String,
        userAgent: String,
        maxBytes: Long = DownloadPolicy.MAX_JSON_BYTES,
        headers: Map<String, String> = emptyMap()
    ): String? {
        var conn: HttpURLConnection? = null
        return try {
            conn = open(
                rawUrl, userAgent,
                DownloadPolicy.JSON_CONNECT_TIMEOUT_MS,
                DownloadPolicy.JSON_READ_TIMEOUT_MS,
                headers = headers
            )
            if (conn.responseCode != HttpURLConnection.HTTP_OK) null
            else readTextCapped(conn, maxBytes)
        } catch (e: Exception) {
            null
        } finally {
            conn?.disconnect()
        }
    }
}
