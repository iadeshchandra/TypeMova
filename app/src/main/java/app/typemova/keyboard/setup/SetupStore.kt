// SPDX-License-Identifier: GPL-3.0-only
package app.typemova.keyboard.setup

import android.content.Context
import androidx.core.content.edit
import helium314.keyboard.latin.utils.prefs

/**
 * Persistence for the setup wizard's skip/resume state, in the same
 * device-protected preferences every other setting uses (Context.prefs()).
 *
 * This complements — does not replace — the inherited
 * Settings.PREF_SETUP_WIZARD_DISMISSED gate in SettingsActivity: dismissed
 * decides whether the wizard auto-shows on first run; this store remembers
 * WHERE a skipped wizard stopped so reopening it from Settings resumes
 * there instead of starting over.
 */
object SetupStore {

    private const val KEY_STATE = "typemova_setup_state_v1"

    /** Stored state, or null on first run / unreadable value. */
    fun load(context: Context): SetupState? =
        SetupState.decode(context.prefs().getString(KEY_STATE, null))

    /**
     * The state the wizard should open with: resume the stored one
     * (re-validated against the live IME enabled/current facts), or the
     * inherited first-run entry point when nothing is stored.
     */
    fun openingState(context: Context, imeEnabled: Boolean, imeCurrent: Boolean): SetupState =
        load(context)?.onEvent(SetupEvent.Reopen(imeEnabled, imeCurrent))
            ?: SetupState.initial(imeEnabled, imeCurrent)

    fun save(context: Context, state: SetupState) {
        context.prefs().edit { putString(KEY_STATE, state.encode()) }
    }

    /** Synchronous save for the finish path, which may exit the process. */
    fun saveBlocking(context: Context, state: SetupState) {
        context.prefs().edit(commit = true) { putString(KEY_STATE, state.encode()) }
    }
}
