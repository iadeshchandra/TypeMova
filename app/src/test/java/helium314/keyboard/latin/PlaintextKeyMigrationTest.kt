// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import helium314.keyboard.latin.utils.DeviceProtectedUtils
import helium314.keyboard.latin.utils.prefs
import helium314.keyboard.latin.utils.protectedPrefs
import helium314.keyboard.settings.SettingsWithoutKey
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class PlaintextKeyMigrationTest {

    private lateinit var context: Context

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        // Bind the process-wide cache to this test's storage context.
        DeviceProtectedUtils::class.java.getDeclaredField("prefs").apply { isAccessible = true }.set(null, null)
        assertTrue(context.prefs().edit().clear().commit())
        assertTrue(context.protectedPrefs().edit().clear().commit())
    }

    private fun seedPlaintextCopies() {
        assertTrue(
            context.prefs().edit()
                .putString(SettingsWithoutKey.GEMINI_API_KEY, "plain-gemini")
                .putString(SettingsWithoutKey.GROQ_TOKEN, "plain-groq")
                .putString(SettingsWithoutKey.HUGGINGFACE_TOKEN, "plain-hf")
                .putString("gif_cred_klipy_api_key", "plain-klipy")
                .putString("gif_cred_giphy_api_key", "plain-giphy")
                .putString("theme_style", "keep-me")
                .commit()
        )
        assertTrue(
            context.protectedPrefs().edit()
                .putString(SettingsWithoutKey.GEMINI_API_KEY, "plain-gemini-protected")
                .putString("gif_cred_klipy_api_key", "plain-klipy-protected")
                .putString("protected_setting", "keep-me-too")
                .commit()
        )
    }

    @Test
    fun wipesPlaintextCopiesFromBothStoresAndKeepsRealSettings() {
        seedPlaintextCopies()
        assertTrue(PlaintextKeyMigration.run(context))

        val main = context.prefs()
        for (key in PlaintextKeyMigration.PLAINTEXT_AI_KEYS) assertFalse(main.contains(key), key)
        assertFalse(main.contains("gif_cred_klipy_api_key"))
        assertFalse(main.contains("gif_cred_giphy_api_key"))
        assertEquals("keep-me", main.getString("theme_style", null))
        assertEquals(
            PlaintextKeyMigration.CURRENT_VERSION,
            main.getInt(PlaintextKeyMigration.FLAG_KEY, 0)
        )

        val protected = context.protectedPrefs()
        assertFalse(protected.contains(SettingsWithoutKey.GEMINI_API_KEY))
        assertFalse(protected.contains("gif_cred_klipy_api_key"))
        assertEquals("keep-me-too", protected.getString("protected_setting", null))
    }

    @Test
    fun runsOnceAndIsIdempotent() {
        seedPlaintextCopies()
        assertTrue(PlaintextKeyMigration.run(context))
        // Second run: flag already recorded, nothing happens — even a key
        // reappearing afterwards is not this migration's job (backup restore
        // blocks re-import; no code path writes these keys any more).
        assertFalse(PlaintextKeyMigration.run(context))
        assertEquals("keep-me", context.prefs().getString("theme_style", null))
    }

    @Test
    fun cleanInstallJustRecordsFlag() {
        assertTrue(PlaintextKeyMigration.run(context))
        assertEquals(
            PlaintextKeyMigration.CURRENT_VERSION,
            context.prefs().getInt(PlaintextKeyMigration.FLAG_KEY, 0)
        )
        assertFalse(PlaintextKeyMigration.run(context))
    }

    @Test
    fun flagRemovedByOldBackupRestoreReRunsWipe() {
        seedPlaintextCopies()
        assertTrue(PlaintextKeyMigration.run(context))
        // Simulate restoring a pre-migration backup: flag gone, residue back.
        seedPlaintextCopies()
        assertTrue(context.prefs().edit().remove(PlaintextKeyMigration.FLAG_KEY).commit())
        assertTrue(PlaintextKeyMigration.run(context))
        assertFalse(context.prefs().contains(SettingsWithoutKey.GEMINI_API_KEY))
        assertFalse(context.prefs().contains("gif_cred_klipy_api_key"))
    }

    @Test
    fun keysToWipeSelectsExactlyThePlaintextCopies() {
        val keys = listOf(
            SettingsWithoutKey.GEMINI_API_KEY,
            SettingsWithoutKey.GROQ_TOKEN,
            SettingsWithoutKey.HUGGINGFACE_TOKEN,
            "gif_cred_klipy_api_key",
            "gif_cred_giphy_token",
            // Lookalikes that are real settings and must survive:
            "gemini_model",
            "groq_model",
            "huggingface_model",
            "huggingface_endpoint",
            "ai_provider",
            "pref_gif_provider",
            "theme_style"
        )
        assertEquals(keys.take(5), PlaintextKeyMigration.keysToWipe(keys))
    }
}
