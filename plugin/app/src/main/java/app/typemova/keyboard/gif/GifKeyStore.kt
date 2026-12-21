// SPDX-License-Identifier: GPL-3.0-only
package app.typemova.keyboard.gif

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

/**
 * Queue 6 (audit M5): GIF provider keys live in EncryptedSharedPreferences,
 * not plaintext prefs. Keys saved by older versions in the plaintext
 * "gif_plugin" store are migrated once (copied into the encrypted store,
 * then removed from plaintext). If encrypted storage cannot be created,
 * this fails closed: keys read as absent and saves report failure —
 * never a silent plaintext fallback (same law as the keyboard, M4).
 */
object GifKeyStore {
    private const val PLAIN_PREFS = "gif_plugin"
    private const val SECURE_PREFS = "gif_plugin_secure"
    private val PROVIDERS = listOf("klipy", "giphy")

    @Volatile
    private var cached: SharedPreferences? = null

    @Volatile
    private var unavailable = false

    /** Encrypted prefs, or null when secure storage is unavailable. */
    fun prefs(context: Context): SharedPreferences? {
        cached?.let { return it }
        if (unavailable) return null
        synchronized(this) {
            cached?.let { return it }
            if (unavailable) return null
            return try {
                val appContext = context.applicationContext
                val masterKey = MasterKey.Builder(appContext)
                    .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                    .build()
                val secure = EncryptedSharedPreferences.create(
                    appContext,
                    SECURE_PREFS,
                    masterKey,
                    EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                    EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
                )
                migratePlaintext(appContext, secure)
                secure.also { cached = it }
            } catch (e: Exception) {
                unavailable = true
                null
            }
        }
    }

    private fun migratePlaintext(context: Context, secure: SharedPreferences) {
        val plain = context.getSharedPreferences(PLAIN_PREFS, Context.MODE_PRIVATE)
        val editor = secure.edit()
        val plainEditor = plain.edit()
        var changed = false
        for (provider in PROVIDERS) {
            val key = "key_$provider"
            val legacy = plain.getString(key, null)
            if (!legacy.isNullOrBlank()) {
                if (secure.getString(key, null).isNullOrBlank()) {
                    editor.putString(key, legacy)
                }
                plainEditor.remove(key)
                changed = true
            }
        }
        if (changed) {
            editor.apply()
            plainEditor.apply()
        }
    }

    fun key(context: Context, provider: String): String? =
        prefs(context)?.getString("key_$provider", null)?.takeIf { it.isNotBlank() }

    /** False when secure storage is unavailable (nothing was saved). */
    fun setKey(context: Context, provider: String, value: String): Boolean {
        val secure = prefs(context) ?: return false
        secure.edit().putString("key_$provider", value.trim().take(512)).apply()
        return true
    }

    fun clearKey(context: Context, provider: String) {
        prefs(context)?.edit()?.remove("key_$provider")?.apply()
    }

    fun isUnavailable(): Boolean = unavailable
}
