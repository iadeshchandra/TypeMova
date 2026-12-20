// SPDX-License-Identifier: GPL-3.0-only
package app.typemova.keyboard.ai

import android.app.ActivityManager
import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import java.io.File
import java.security.MessageDigest

/**
 * Bring-your-own-model storage: the user picks a .gguf file with the system
 * file picker; we copy it into private storage (so it survives the source
 * being moved/deleted), validate the GGUF header and size, and record its
 * SHA-256. Nothing is ever downloaded — this app has no INTERNET permission.
 */
class ModelStore(private val context: Context) {
    private val dir = File(context.filesDir, "models").apply { mkdirs() }
    private val modelFile = File(dir, "model.gguf")
    private val prefs = context.getSharedPreferences("model", Context.MODE_PRIVATE)

    fun modelPath(): String? = modelFile.takeIf { it.exists() && it.length() > 0 }?.absolutePath
    fun modelName(): String? = if (modelPath() == null) null else prefs.getString("name", "model.gguf")
    fun modelBytes(): Long = if (modelFile.exists()) modelFile.length() else 0L

    sealed class ImportResult {
        data class Ok(val name: String, val bytes: Long, val warnLarge: Boolean) : ImportResult()
        data class Failed(val message: String) : ImportResult()
    }

    fun importFrom(uri: Uri): ImportResult {
        val name = displayName(uri) ?: "model.gguf"
        val part = File(dir, "model.gguf.part")
        val digest = MessageDigest.getInstance("SHA-256")
        try {
            val input = context.contentResolver.openInputStream(uri)
                ?: return ImportResult.Failed("The file could not be opened.")
            input.use { ins ->
                part.outputStream().use { out ->
                    val buf = ByteArray(1 shl 16)
                    while (true) {
                        val n = ins.read(buf); if (n < 0) break
                        digest.update(buf, 0, n); out.write(buf, 0, n)
                    }
                }
            }
        } catch (e: Exception) {
            part.delete(); return ImportResult.Failed("Import failed: ${e.message}")
        }
        val header = part.inputStream().use { Gguf.parse(it.readNBytesCompat(Gguf.HEADER_BYTES)) }
        if (header == null) {
            part.delete()
            return ImportResult.Failed("That is not a supported GGUF model file (GGUF v2/v3 expected).")
        }
        val verdict = ModelGuard.evaluate(part.length(), totalRamBytes(), dir.usableSpace + part.length())
        if (verdict == ModelGuard.Verdict.REJECT_TOO_LARGE) {
            part.delete()
            return ImportResult.Failed(
                "This model (${part.length() / (1024 * 1024)} MB) is too large for this phone's memory.")
        }
        if (verdict == ModelGuard.Verdict.REJECT_NO_STORAGE) {
            part.delete(); return ImportResult.Failed("Not enough free storage for this model.")
        }
        if (modelFile.exists()) modelFile.delete()
        if (!part.renameTo(modelFile)) {
            part.delete(); return ImportResult.Failed("The model could not be saved.")
        }
        prefs.edit()
            .putString("name", name)
            .putString("sha256", digest.digest().joinToString("") { "%02x".format(it) })
            .apply()
        return ImportResult.Ok(name, modelFile.length(), verdict == ModelGuard.Verdict.WARN_LARGE)
    }

    fun deleteModel() {
        modelFile.delete()
        prefs.edit().clear().apply()
    }

    private fun totalRamBytes(): Long {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager ?: return 0L
        return ActivityManager.MemoryInfo().also { am.getMemoryInfo(it) }.totalMem
    }

    private fun displayName(uri: Uri): String? = try {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
    } catch (_: Exception) { null }
}

/** InputStream.readNBytes is API 33+; minSdk is 23. */
private fun java.io.InputStream.readNBytesCompat(n: Int): ByteArray {
    val buf = ByteArray(n); var off = 0
    while (off < n) {
        val r = read(buf, off, n - off); if (r < 0) break; off += r
    }
    return if (off == n) buf else buf.copyOf(off)
}
