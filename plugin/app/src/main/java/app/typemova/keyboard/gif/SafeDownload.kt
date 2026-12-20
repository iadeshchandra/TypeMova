// SPDX-License-Identifier: GPL-3.0-only
package app.typemova.keyboard.gif

import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/**
 * Bounded HTTPS download for provider media/thumbnails.
 *
 * The plugin service and thumbnail provider are exported (the keyboard is a
 * different app), so every URL they are handed is untrusted input:
 *  - https only (no file://, no cleartext, no intent-scheme tricks),
 *  - no loopback/private/link-local host literals (SSRF into the LAN or the
 *    phone itself; DNS-rebinding to a public name remains a labelled
 *    residual — provider CDN hosts are the expected traffic),
 *  - connect/read timeouts so the small thread pools cannot be parked,
 *  - streamed to disk with a hard byte cap instead of readBytes() into RAM
 *    (a 50 MB response on a 2 GB phone is an OOM, not a GIF).
 */
object SafeDownload {

    const val MAX_MEDIA_BYTES: Long = 25L * 1024 * 1024
    const val MAX_THUMB_BYTES: Long = 5L * 1024 * 1024

    fun isAllowedUrl(raw: String): Boolean {
        val url = try {
            URL(raw)
        } catch (e: Exception) {
            return false
        }
        if (url.protocol != "https") return false
        val host = url.host?.lowercase().orEmpty()
        if (host.isEmpty()) return false
        if (host == "localhost" || host.endsWith(".local") || host == "::1") return false
        val parts = host.split('.')
        if (parts.size == 4 && parts.all { it.toIntOrNull() in 0..255 }) {
            val a = parts[0].toInt()
            val b = parts[1].toInt()
            if (a == 10 || a == 127 || a == 0) return false
            if (a == 172 && b in 16..31) return false
            if (a == 192 && b == 168) return false
            if (a == 169 && b == 254) return false
        }
        return true
    }

    /** Downloads [rawUrl] to [dest]; false (and no partial file) on any failure. */
    fun downloadToFile(rawUrl: String, dest: File, maxBytes: Long): Boolean {
        if (!isAllowedUrl(rawUrl)) return false
        val tmp = File(dest.parentFile, dest.name + ".part")
        var conn: HttpURLConnection? = null
        return try {
            conn = URL(rawUrl).openConnection() as HttpURLConnection
            conn.connectTimeout = 10_000
            conn.readTimeout = 15_000
            conn.instanceFollowRedirects = true
            conn.setRequestProperty("User-Agent", "TypeMova-GIF-Plugin/0.1")
            if (conn.responseCode !in 200..299) return false
            // Redirects are followed by the platform; re-check the final URL.
            if (!isAllowedUrl(conn.url.toString())) return false
            var total = 0L
            conn.inputStream.use { input ->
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
            tmp.renameTo(dest) || run {
                tmp.copyTo(dest, overwrite = true)
                tmp.delete()
                true
            }
        } catch (e: Exception) {
            false
        } finally {
            tmp.delete()
            conn?.disconnect()
        }
    }
}
