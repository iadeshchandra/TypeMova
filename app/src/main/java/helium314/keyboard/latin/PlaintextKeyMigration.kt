// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin

import android.content.Context
import android.content.SharedPreferences
import helium314.keyboard.latin.utils.Log
import helium314.keyboard.latin.utils.prefs
import helium314.keyboard.latin.utils.protectedPrefs
import helium314.keyboard.settings.SettingsWithoutKey

/**
 * One-time wipe of plaintext API-key copies left in the keyboard's own
 * preferences by older versions (security audit 2026-12-21, queue 2):
 *
 * - H1: the setup wizard used to persist the Gemini / Groq / HuggingFace
 *   ("OpenAI-compatible" provider) key into main prefs as well as into the
 *   encrypted store. Queue 1 stopped the write; installs that already ran
 *   the old wizard may still hold the plaintext copy.
 * - H2: the GIF settings screen used to mirror the GIF provider key from
 *   the plugin into keyboard prefs (`gif_cred_<provider>_<field>`). Queue 2
 *   removes the mirroring; existing mirrors are wiped here.
 *
 * The real keys are untouched: cloud-AI keys stay in the encrypted store
 * (ProofreadService) and GIF keys stay in the GIF plugin app. Only the
 * plaintext duplicates in [Context.prefs] / [Context.protectedPrefs] go.
 *
 * Runs once, gated by a versioned flag in main prefs, and is idempotent:
 * re-running after the flag is set is a no-op, and running with no residue
 * present just records the flag. If a commit fails the flag is not
 * recorded, so the next launch retries. Backup restore cannot re-import
 * these keys (see isInBackup in BackupRestorePreference), and a restore
 * that removes the flag re-triggers this wipe.
 */
object PlaintextKeyMigration {

    /** Bump when a future wipe needs to run again on already-migrated installs. */
    const val CURRENT_VERSION = 1

    const val FLAG_KEY = "security_migration_plaintext_key_wipe_version"

    const val GIF_CREDENTIAL_PREFIX = "gif_cred_"

    /** Main-prefs keys that held plaintext cloud-AI key copies (H1). */
    val PLAINTEXT_AI_KEYS: Set<String> = setOf(
        SettingsWithoutKey.GEMINI_API_KEY,
        SettingsWithoutKey.GROQ_TOKEN,
        SettingsWithoutKey.HUGGINGFACE_TOKEN
    )

    /** True for any pref key that is a plaintext key copy, never a real setting. */
    fun isPlaintextKeyPref(key: String): Boolean =
        key in PLAINTEXT_AI_KEYS || key.startsWith(GIF_CREDENTIAL_PREFIX)

    /** The subset of [keys] this migration removes. Pure, for tests. */
    fun keysToWipe(keys: Collection<String>): List<String> =
        keys.filter(::isPlaintextKeyPref)

    /**
     * Wipe plaintext key copies from both preference stores.
     * Returns true if the migration ran (or had nothing to do and recorded
     * the flag), false if it was already done or a commit failed and the
     * wipe must be retried on a later launch.
     */
    fun run(context: Context): Boolean {
        val mainPrefs = context.prefs()
        if (mainPrefs.getInt(FLAG_KEY, 0) >= CURRENT_VERSION) return false

        // Credential-encrypted store first: if this commit fails, the flag
        // stays unset and the whole wipe retries next launch. On devices
        // where both accessors resolve to the same store this is a harmless
        // first pass; the flag is only written with the main store below.
        if (!wipe(context.protectedPrefs(), recordFlag = false)) {
            Log.w(TAG, "plaintext key wipe failed (protected prefs), will retry")
            return false
        }
        if (!wipe(mainPrefs, recordFlag = true)) {
            Log.w(TAG, "plaintext key wipe failed (main prefs), will retry")
            return false
        }
        Log.i(TAG, "plaintext key wipe done (version $CURRENT_VERSION)")
        return true
    }

    private fun wipe(prefs: SharedPreferences, recordFlag: Boolean): Boolean {
        val editor = prefs.edit()
        keysToWipe(prefs.all.keys).forEach { editor.remove(it) }
        if (recordFlag) editor.putInt(FLAG_KEY, CURRENT_VERSION)
        // commit(), not apply(): the wipe must be durable before the flag
        // can claim it happened, even if the process dies right after.
        return editor.commit()
    }

    private const val TAG = "PlaintextKeyMigration"
}
