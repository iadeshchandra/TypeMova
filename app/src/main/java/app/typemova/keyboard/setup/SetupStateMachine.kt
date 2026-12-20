// SPDX-License-Identifier: GPL-3.0-only
package app.typemova.keyboard.setup

/**
 * Pure-Kotlin state machine for the TypeMova first-run setup wizard.
 *
 * No Android dependencies: the Compose layer (WelcomeWizard) feeds it events
 * and renders [SetupState.step]; [SetupStore] persists [encode] output so a
 * skipped wizard resumes exactly where the user left it. The transition
 * table is mirrored by tools/setup_wizard_check.py — change both together.
 *
 * Step order preserves the inherited LeanType/HeliBoard wizard pages
 * (libraries, appearance, correction, AI/finish) and inserts the TypeMova
 * pages where they belong: privacy promise on WELCOME, the 13 phonetic
 * packs first on LANGUAGES, and the try-your-first-word DEMO right after
 * language picking, while the choice is still fresh.
 */
enum class SetupStep {
    WELCOME,     // 0: welcome + privacy promise
    ENABLE,      // 1: deep-link to system input-method settings
    SELECT,      // 2: pick TypeMova as the default keyboard
    LANGUAGES,   // 3: 13 phonetic packs first, then every other subtype
    DEMO,        // 4: try your first word, live phonetic preview
    LIBRARIES,   // 5: emoji / gesture libraries (inherited page)
    APPEARANCE,  // 6: theme etc. (inherited page)
    CORRECTION,  // 7: autocorrect etc. (inherited page)
    FINISH,      // 8: AI page + finish (inherited last page)
    ;

    /** Pages the user may step back from; system pages (1-3) have no back. */
    val canGoBack: Boolean get() = this in setOf(DEMO, LIBRARIES, APPEARANCE, CORRECTION, FINISH)
}

enum class SetupStatus { IN_PROGRESS, SKIPPED, COMPLETED }

data class SetupState(
    val step: SetupStep = SetupStep.WELCOME,
    val status: SetupStatus = SetupStatus.IN_PROGRESS,
    /** Phonetic pack ids the user switched on, in pick order. */
    val selectedPackIds: List<String> = emptyList(),
    /** Pack shown in the demo; falls back to first selected, then Kothon. */
    val demoPackId: String = SetupLanguages.DEFAULT_PACK_ID,
    val demoTried: Boolean = false,
) {
    val isTerminal: Boolean get() = status == SetupStatus.COMPLETED

    /** 1-based progress segment for pages 1..8; WELCOME shows no progress. */
    val progressSegment: Int get() = step.ordinal
    val progressSegments: Int get() = SetupStep.entries.size - 1

    fun onEvent(event: SetupEvent): SetupState = when (event) {
        is SetupEvent.Start -> start(event.imeEnabled, event.imeCurrent)
        is SetupEvent.SystemState -> systemState(event.imeEnabled, event.imeCurrent)
        SetupEvent.Next -> next()
        SetupEvent.Back -> back()
        SetupEvent.Skip -> if (isTerminal) this else copy(status = SetupStatus.SKIPPED)
        SetupEvent.Finish ->
            if (step == SetupStep.FINISH) copy(status = SetupStatus.COMPLETED) else this
        is SetupEvent.Reopen -> reopen(event.imeEnabled, event.imeCurrent)
        is SetupEvent.TogglePack -> togglePack(event.packId, event.on)
        is SetupEvent.SelectDemoPack ->
            if (SetupLanguages.byId(event.packId) != null) copy(demoPackId = event.packId) else this
        is SetupEvent.DemoTyped -> if (event.nonEmpty && !demoTried) copy(demoTried = true) else this
    }

    /** WELCOME's "Get started": jump straight past pages already satisfied. */
    private fun start(imeEnabled: Boolean, imeCurrent: Boolean): SetupState {
        if (step != SetupStep.WELCOME || isTerminal) return this
        val target = when {
            !imeEnabled -> SetupStep.ENABLE
            !imeCurrent -> SetupStep.SELECT
            else -> SetupStep.LANGUAGES
        }
        return copy(step = target, status = SetupStatus.IN_PROGRESS)
    }

    /**
     * Return from system settings / the input-method picker, or the SELECT
     * page's poll noticing TypeMova became current. Only the two system
     * pages react; later pages are never yanked away by a system change.
     */
    private fun systemState(imeEnabled: Boolean, imeCurrent: Boolean): SetupState = when (step) {
        SetupStep.ENABLE -> when {
            imeEnabled && imeCurrent -> copy(step = SetupStep.LANGUAGES)
            imeEnabled -> copy(step = SetupStep.SELECT)
            else -> this // still not enabled: stay, user can retry or skip
        }
        SetupStep.SELECT -> if (imeCurrent) copy(step = SetupStep.LANGUAGES) else this
        else -> this
    }

    private fun next(): SetupState {
        if (isTerminal) return this
        return when (step) {
            // System pages advance only via SystemState, never by tapping Next.
            SetupStep.WELCOME, SetupStep.ENABLE, SetupStep.SELECT -> this
            SetupStep.FINISH -> copy(status = SetupStatus.COMPLETED)
            else -> copy(step = SetupStep.entries[step.ordinal + 1])
        }
    }

    private fun back(): SetupState =
        if (step.canGoBack) copy(step = SetupStep.entries[step.ordinal - 1]) else this

    /**
     * Wizard reopened from Settings. A skipped wizard resumes at its page,
     * re-validating the system pages against reality (the user may have
     * enabled/selected TypeMova outside the wizard meanwhile). A completed
     * wizard starts fresh at the first unsatisfied page, like the inherited
     * determineStep() did.
     */
    private fun reopen(imeEnabled: Boolean, imeCurrent: Boolean): SetupState {
        if (status == SetupStatus.COMPLETED) return initial(imeEnabled, imeCurrent)
        val resumed = when {
            step == SetupStep.ENABLE && imeEnabled && imeCurrent -> SetupStep.LANGUAGES
            step == SetupStep.ENABLE && imeEnabled -> SetupStep.SELECT
            step == SetupStep.SELECT && imeCurrent -> SetupStep.LANGUAGES
            else -> step
        }
        return copy(step = resumed, status = SetupStatus.IN_PROGRESS)
    }

    private fun togglePack(packId: String, on: Boolean): SetupState {
        if (SetupLanguages.byId(packId) == null) return this
        val selected = if (on) {
            if (packId in selectedPackIds) selectedPackIds else selectedPackIds + packId
        } else {
            selectedPackIds - packId
        }
        // Keep the demo on a pack the user actually picked when possible.
        val demo = when {
            on && selectedPackIds.isEmpty() -> packId
            !on && demoPackId == packId -> selected.firstOrNull() ?: SetupLanguages.DEFAULT_PACK_ID
            else -> demoPackId
        }
        return copy(selectedPackIds = selected, demoPackId = demo)
    }

    /** Versioned, tolerant persistence format: v1|STEP|STATUS|pack,pack|demo|tried */
    fun encode(): String = listOf(
        ENCODING_VERSION,
        step.name,
        status.name,
        selectedPackIds.joinToString(","),
        demoPackId,
        if (demoTried) "1" else "0",
    ).joinToString("|")

    companion object {
        private const val ENCODING_VERSION = "v1"

        /**
         * First-ever open, preserving the inherited determineStep() entry
         * points: not enabled -> WELCOME, enabled but not current -> SELECT,
         * already current -> LANGUAGES.
         */
        fun initial(imeEnabled: Boolean, imeCurrent: Boolean): SetupState = SetupState(
            step = when {
                !imeEnabled -> SetupStep.WELCOME
                !imeCurrent -> SetupStep.SELECT
                else -> SetupStep.LANGUAGES
            }
        )

        /** Null on anything unrecognised: a corrupt pref must never crash setup. */
        fun decode(raw: String?): SetupState? {
            if (raw.isNullOrBlank()) return null
            val parts = raw.split("|")
            if (parts.size != 6 || parts[0] != ENCODING_VERSION) return null
            val step = SetupStep.entries.firstOrNull { it.name == parts[1] } ?: return null
            val status = SetupStatus.entries.firstOrNull { it.name == parts[2] } ?: return null
            val packs = parts[3].split(",")
                .filter { SetupLanguages.byId(it) != null }
                .distinct()
            val demo = parts[4].takeIf { SetupLanguages.byId(it) != null }
                ?: packs.firstOrNull()
                ?: SetupLanguages.DEFAULT_PACK_ID
            return SetupState(
                step = step,
                status = status,
                selectedPackIds = packs,
                demoPackId = demo,
                demoTried = parts[5] == "1",
            )
        }
    }
}

sealed interface SetupEvent {
    data class Start(val imeEnabled: Boolean, val imeCurrent: Boolean) : SetupEvent
    data class SystemState(val imeEnabled: Boolean, val imeCurrent: Boolean) : SetupEvent
    data object Next : SetupEvent
    data object Back : SetupEvent
    data object Skip : SetupEvent
    data object Finish : SetupEvent
    data class Reopen(val imeEnabled: Boolean, val imeCurrent: Boolean) : SetupEvent
    data class TogglePack(val packId: String, val on: Boolean) : SetupEvent
    data class SelectDemoPack(val packId: String) : SetupEvent
    data class DemoTyped(val nonEmpty: Boolean) : SetupEvent
}
