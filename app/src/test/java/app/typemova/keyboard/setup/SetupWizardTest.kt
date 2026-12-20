// SPDX-License-Identifier: GPL-3.0-only
package app.typemova.keyboard.setup

import app.typemova.keyboard.phonetic.PhoneticInputManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Setup wizard core: state machine, skip/resume persistence format, the
 * 13-pack catalog, and the demo examples against the real phonetic engine.
 * Pure JVM — runs in CI unit tests. Mirrored by tools/setup_wizard_check.py.
 */
class SetupWizardTest {

    // ---- entry points (inherited determineStep semantics) ----

    @Test
    fun initialEntryPoints() {
        assertEquals(SetupStep.WELCOME, SetupState.initial(false, false).step)
        assertEquals(SetupStep.SELECT, SetupState.initial(true, false).step)
        assertEquals(SetupStep.LANGUAGES, SetupState.initial(true, true).step)
    }

    @Test
    fun startSkipsSatisfiedSystemPages() {
        val welcome = SetupState()
        assertEquals(SetupStep.ENABLE, welcome.onEvent(SetupEvent.Start(false, false)).step)
        assertEquals(SetupStep.SELECT, welcome.onEvent(SetupEvent.Start(true, false)).step)
        assertEquals(SetupStep.LANGUAGES, welcome.onEvent(SetupEvent.Start(true, true)).step)
    }

    // ---- system pages ----

    @Test
    fun enablePageReactsOnlyToSystemState() {
        val enable = SetupState(step = SetupStep.ENABLE)
        assertEquals(SetupStep.ENABLE, enable.onEvent(SetupEvent.SystemState(false, false)).step)
        assertEquals(SetupStep.SELECT, enable.onEvent(SetupEvent.SystemState(true, false)).step)
        assertEquals(SetupStep.LANGUAGES, enable.onEvent(SetupEvent.SystemState(true, true)).step)
        // Tapping Next can never fake enabling the keyboard.
        assertEquals(SetupStep.ENABLE, enable.onEvent(SetupEvent.Next).step)
    }

    @Test
    fun selectPageWaitsUntilCurrent() {
        val select = SetupState(step = SetupStep.SELECT)
        assertEquals(SetupStep.SELECT, select.onEvent(SetupEvent.SystemState(true, false)).step)
        assertEquals(SetupStep.LANGUAGES, select.onEvent(SetupEvent.SystemState(true, true)).step)
        assertEquals(SetupStep.SELECT, select.onEvent(SetupEvent.Next).step)
    }

    @Test
    fun laterPagesIgnoreSystemChanges() {
        val demo = SetupState(step = SetupStep.DEMO)
        assertEquals(SetupStep.DEMO, demo.onEvent(SetupEvent.SystemState(false, false)).step)
    }

    // ---- linear flow, back, finish ----

    @Test
    fun fullWalkLanguagesToFinish() {
        var state = SetupState(step = SetupStep.LANGUAGES)
        val seen = mutableListOf(state.step)
        repeat(5) {
            state = state.onEvent(SetupEvent.Next)
            seen += state.step
        }
        assertEquals(
            listOf(
                SetupStep.LANGUAGES, SetupStep.DEMO, SetupStep.LIBRARIES,
                SetupStep.APPEARANCE, SetupStep.CORRECTION, SetupStep.FINISH,
            ),
            seen,
        )
        assertEquals(SetupStatus.IN_PROGRESS, state.status)
        state = state.onEvent(SetupEvent.Finish)
        assertEquals(SetupStatus.COMPLETED, state.status)
        // Terminal: nothing moves a completed wizard.
        assertEquals(state, state.onEvent(SetupEvent.Next))
        assertEquals(state, state.onEvent(SetupEvent.Skip))
    }

    @Test
    fun finishOnlyFromFinishPage() {
        val demo = SetupState(step = SetupStep.DEMO)
        assertEquals(SetupStatus.IN_PROGRESS, demo.onEvent(SetupEvent.Finish).status)
    }

    @Test
    fun backOnlyWhereAllowed() {
        assertEquals(SetupStep.LANGUAGES, SetupState(step = SetupStep.DEMO).onEvent(SetupEvent.Back).step)
        assertEquals(SetupStep.DEMO, SetupState(step = SetupStep.LIBRARIES).onEvent(SetupEvent.Back).step)
        // System pages and welcome have no back.
        assertEquals(SetupStep.LANGUAGES, SetupState(step = SetupStep.LANGUAGES).onEvent(SetupEvent.Back).step)
        assertEquals(SetupStep.ENABLE, SetupState(step = SetupStep.ENABLE).onEvent(SetupEvent.Back).step)
        assertEquals(SetupStep.WELCOME, SetupState().onEvent(SetupEvent.Back).step)
    }

    @Test
    fun progressSegments() {
        assertEquals(8, SetupState().progressSegments)
        assertEquals(0, SetupState().progressSegment)
        assertEquals(4, SetupState(step = SetupStep.DEMO).progressSegment)
        assertEquals(8, SetupState(step = SetupStep.FINISH).progressSegment)
    }

    // ---- skip / resume ----

    @Test
    fun skipKeepsPageAndReopenResumesThere() {
        val skipped = SetupState(step = SetupStep.DEMO, selectedPackIds = listOf("hindi"))
            .onEvent(SetupEvent.Skip)
        assertEquals(SetupStatus.SKIPPED, skipped.status)
        assertEquals(SetupStep.DEMO, skipped.step)
        val resumed = skipped.onEvent(SetupEvent.Reopen(true, true))
        assertEquals(SetupStatus.IN_PROGRESS, resumed.status)
        assertEquals(SetupStep.DEMO, resumed.step)
        assertEquals(listOf("hindi"), resumed.selectedPackIds)
    }

    @Test
    fun reopenRevalidatesSystemPages() {
        val skippedAtEnable = SetupState(step = SetupStep.ENABLE).onEvent(SetupEvent.Skip)
        assertEquals(
            SetupStep.LANGUAGES,
            skippedAtEnable.onEvent(SetupEvent.Reopen(true, true)).step,
        )
        assertEquals(
            SetupStep.SELECT,
            skippedAtEnable.onEvent(SetupEvent.Reopen(true, false)).step,
        )
        assertEquals(
            SetupStep.ENABLE,
            skippedAtEnable.onEvent(SetupEvent.Reopen(false, false)).step,
        )
        val skippedAtSelect = SetupState(step = SetupStep.SELECT).onEvent(SetupEvent.Skip)
        assertEquals(
            SetupStep.LANGUAGES,
            skippedAtSelect.onEvent(SetupEvent.Reopen(true, true)).step,
        )
    }

    @Test
    fun reopenCompletedStartsFresh() {
        val completed = SetupState(step = SetupStep.FINISH, status = SetupStatus.COMPLETED)
        assertEquals(SetupStep.LANGUAGES, completed.onEvent(SetupEvent.Reopen(true, true)).step)
        assertEquals(SetupStep.WELCOME, completed.onEvent(SetupEvent.Reopen(false, false)).step)
    }

    // ---- pack selection + demo ----

    @Test
    fun togglePackSelectionAndDemoFallback() {
        var state = SetupState(step = SetupStep.LANGUAGES)
        state = state.onEvent(SetupEvent.TogglePack("tamil", true))
        assertEquals(listOf("tamil"), state.selectedPackIds)
        assertEquals("tamil", state.demoPackId) // first pick becomes the demo
        state = state.onEvent(SetupEvent.TogglePack("hindi", true))
        assertEquals(listOf("tamil", "hindi"), state.selectedPackIds)
        assertEquals("tamil", state.demoPackId)
        state = state.onEvent(SetupEvent.TogglePack("tamil", false))
        assertEquals(listOf("hindi"), state.selectedPackIds)
        assertEquals("hindi", state.demoPackId) // demo falls back to a picked pack
        state = state.onEvent(SetupEvent.TogglePack("hindi", false))
        assertEquals(SetupLanguages.DEFAULT_PACK_ID, state.demoPackId)
        // Unknown packs are ignored, never stored.
        assertEquals(state, state.onEvent(SetupEvent.TogglePack("klingon", true)))
        assertEquals(state, state.onEvent(SetupEvent.SelectDemoPack("klingon")))
    }

    @Test
    fun demoTypedLatches() {
        var state = SetupState(step = SetupStep.DEMO)
        assertFalse(state.demoTried)
        state = state.onEvent(SetupEvent.DemoTyped(false))
        assertFalse(state.demoTried)
        state = state.onEvent(SetupEvent.DemoTyped(true))
        assertTrue(state.demoTried)
        assertTrue(state.onEvent(SetupEvent.DemoTyped(false)).demoTried)
    }

    // ---- persistence format ----

    @Test
    fun encodeDecodeRoundTrip() {
        val state = SetupState(
            step = SetupStep.DEMO,
            status = SetupStatus.SKIPPED,
            selectedPackIds = listOf("kothon", "urdu"),
            demoPackId = "urdu",
            demoTried = true,
        )
        assertEquals(state, SetupState.decode(state.encode()))
        assertEquals(SetupState(), SetupState.decode(SetupState().encode()))
    }

    @Test
    fun decodeRejectsGarbageAndFiltersUnknownPacks() {
        assertNull(SetupState.decode(null))
        assertNull(SetupState.decode(""))
        assertNull(SetupState.decode("hello"))
        assertNull(SetupState.decode("v2|DEMO|SKIPPED||kothon|0"))
        assertNull(SetupState.decode("v1|NOPE|SKIPPED||kothon|0"))
        assertNull(SetupState.decode("v1|DEMO|NOPE||kothon|0"))
        val filtered = SetupState.decode("v1|DEMO|SKIPPED|kothon,klingon,kothon|klingon|1")!!
        assertEquals(listOf("kothon"), filtered.selectedPackIds)
        assertEquals("kothon", filtered.demoPackId)
        assertTrue(filtered.demoTried)
    }

    // ---- catalog + demo examples against the real engine ----

    @Test
    fun catalogIsThirteenUniquePacks() {
        assertEquals(13, SetupLanguages.all.size)
        assertEquals(13, SetupLanguages.all.map { it.packId }.toSet().size)
        assertEquals(13, SetupLanguages.all.map { it.layoutName }.toSet().size)
        assertEquals("kothon", SetupLanguages.all.first().packId)
        assertEquals(1, SetupLanguages.all.count { it.rightToLeft })
        assertEquals("urdu", SetupLanguages.all.first { it.rightToLeft }.packId)
    }

    @Test
    fun everyCatalogPackResolvesInEngineRegistry() {
        for (language in SetupLanguages.all) {
            val manager = PhoneticInputManager.forPackId(language.packId)
            assertTrue("no engine pack for ${language.packId}", manager != null)
            assertEquals(language.packId, manager!!.packId)
        }
    }

    @Test
    fun demoExamplesPreviewExactlyAsShown() {
        for (language in SetupLanguages.all) {
            val manager = PhoneticInputManager.forPackId(language.packId)!!
            assertEquals(
                "${language.packId} example ${language.exampleRoman}",
                language.exampleNative,
                manager.preview(language.exampleRoman),
            )
            // WYSIWYG: space commits exactly the preview.
            assertEquals(manager.preview(language.exampleRoman), manager.commitText(language.exampleRoman))
        }
    }
}
