// SPDX-License-Identifier: GPL-3.0-only
package app.typemova.keyboard.gif

import android.content.ContentProvider
import android.content.ContentValues
import android.content.pm.PackageManager
import android.database.Cursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import java.io.File
import java.util.concurrent.Executors

/**
 * Serves preview thumbnails to the keyboard as content:// URIs (contract law:
 * previewUri is always plugin-served). Downloads on a background thread into
 * the size-capped cache; grid scrolling never blocks typing (core panel
 * lazy-loads tiles; this provider only does file IO off the main thread).
 * Skeleton: blocking openFile on binder thread is acceptable for previews;
 * production pass should prefetch via the engine.
 */
class ThumbProvider : ContentProvider() {
    private val io = Executors.newFixedThreadPool(2) { r -> Thread(r, "gif-thumbs").apply { isDaemon = true } }
    override fun onCreate(): Boolean = true
    override fun getType(uri: Uri): String = "image/gif"
    override fun query(uri: Uri, p: Array<out String>?, s: String?, a: Array<out String>?, o: String?): Cursor? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, s: String?, a: Array<out String>?): Int = 0
    override fun update(uri: Uri, v: ContentValues?, s: String?, a: Array<out String>?): Int = 0

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor? {
        val ctx = context ?: return null
        // Exported provider: only the same-signer keyboard may ask it to
        // fetch arbitrary URLs (SSRF / key-adjacent abuse otherwise).
        val calling = callingPackage
        // Fail closed: a null calling package is not proof of same-app
        // origin (security audit 2026-12-21).
        if (calling == null) return null
        if (calling != ctx.packageName) {
            val allowed = try {
                ctx.packageManager.checkSignatures(calling, ctx.packageName) ==
                    PackageManager.SIGNATURE_MATCH
            } catch (e: Exception) {
                false
            }
            if (!allowed) return null
        }
        val url = Uri.decode(uri.lastPathSegment ?: return null)
        if (!SafeDownload.isAllowedUrl(url)) return null
        val dir = File(ctx.cacheDir, "thumbs").apply { mkdirs() }
        val file = File(dir, url.hashCode().toString())
        if (!file.exists()) {
            val future = io.submit<Boolean> {
                SafeDownload.downloadToFile(url, file, SafeDownload.MAX_THUMB_BYTES)
            }
            val ok = runCatching { future.get() }.getOrDefault(false)
            if (!ok || !CachePolicy().fits(file.length())) {
                file.delete()
                return null
            }
        }
        return ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
    }
}
