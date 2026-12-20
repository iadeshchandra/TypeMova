// SPDX-License-Identifier: GPL-3.0-only
package app.typemova.keyboard.robustness

import app.typemova.keyboard.clipboard.ClipClassifier
import app.typemova.keyboard.clipboard.ClipType
import app.typemova.keyboard.clipboard.EntityActions
import app.typemova.keyboard.clipboard.FolderPolicy
import app.typemova.keyboard.clipboard.SmartClipPolicy
import app.typemova.keyboard.clipboard.SnippetItem
import app.typemova.keyboard.clipboard.SnippetKind
import app.typemova.keyboard.clipboard.SnippetSearch
import app.typemova.keyboard.phonetic.CandidateSource
import app.typemova.keyboard.phonetic.KothonPack
import app.typemova.keyboard.phonetic.PhoneticEngine
import app.typemova.keyboard.phonetic.PhoneticInputManager
import app.typemova.keyboard.writing.RuleBasedFixer
import app.typemova.keyboard.writing.WritingAction
import app.typemova.keyboard.writing.WritingDiff
import app.typemova.keyboard.writing.WritingParseResult
import app.typemova.keyboard.writing.WritingPrivacyGuard
import app.typemova.keyboard.writing.WritingResponseParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Batch E crash/robustness guards: corrupt data and huge input on the
 * phonetic / clipboard / writing paths must degrade, never crash or hang.
 * Pure JVM — runs in CI unit tests (app.typemova.keyboard.* filter).
 */
class RobustnessGuardTest {

    // ---- phonetic ----

    @Test fun phoneticLongTokenStaysVerbatim() {
        val manager = PhoneticInputManager.forPackId("kothon")!!
        val long = "kemon".repeat(40) // 200 chars > MAX_ROMAN_CHARS
        val candidates = manager.candidates(long)
        assertEquals(1, candidates.size)
        assertEquals(long, candidates[0].text)
        assertEquals(CandidateSource.ENGLISH, candidates[0].source)
        assertEquals(manager.preview(long), manager.commitText(long)) // WYSIWYG
    }

    @Test fun phoneticMemoReturnsSameListForSameBuffer() {
        val manager = PhoneticInputManager.forPackId("kothon")!!
        assertSame(manager.candidates("kemon"), manager.candidates("kemon"))
    }

    @Test fun phoneticCorruptPackDoesNotCrash() {
        // Short digit table + missing "ng" sign: fallbacks, no exception.
        val corrupt = KothonPack.copy(digits = "০১", signs = emptyMap())
        val engine = PhoneticEngine(corrupt)
        assertTrue(engine.transliterate("bangla").isNotEmpty())
        assertTrue(engine.transliterateText("song 123").isNotEmpty())
        val manager = PhoneticInputManager(engine)
        assertNull(manager.nativeDigit('9'.code))
        assertTrue(manager.candidates("kemon99").isNotEmpty())
    }

    @Test fun phoneticSessionBufferIsCapped() {
        val session = PhoneticEngine(KothonPack).Session()
        repeat(500) { session.onKey('a') }
        assertEquals(PhoneticEngine.MAX_BUFFER_CHARS, session.buffer.length)
    }

    // ---- clipboard ----

    @Test fun classifyHugeClipIsBounded() {
        val huge = "word ".repeat(100_000) // 500k chars
        assertEquals(ClipType.TEXT, ClipClassifier.classify(huge))
        assertNull(ClipClassifier.extractOtp(huge))
    }

    @Test fun entitiesAreCappedAndNonOverlapping() {
        val text = (1..500).joinToString(" ") { "user$it@example.com" }
        val entities = ClipClassifier.entities(text)
        assertTrue(entities.size <= ClipClassifier.MAX_ENTITIES)
        for (i in 1 until entities.size) {
            assertTrue(entities[i].start >= entities[i - 1].end)
        }
    }

    @Test fun phoneAndDateRejectHugeInputFast() {
        assertFalse(ClipClassifier.isPhone("1".repeat(10_000)))
        assertNull(ClipClassifier.parseDateMillis("2026-01-01" + "x".repeat(10_000)))
    }

    @Test fun snippetSearchBoundsBodyScan() {
        val item = SnippetItem("a", "hello", "x".repeat(100_000) + " needle", SnippetKind.EXPANDER)
        // Match past the scan bound is a labelled miss, not a hang.
        assertTrue(SnippetSearch.search(listOf(item), "needle").isEmpty())
        assertEquals(1, SnippetSearch.search(listOf(item), "hello").size)
    }

    @Test fun expirySaturatesInsteadOfOverflowing() {
        val expires = SmartClipPolicy.expiresAt(
            ClipType.OTP, false, Long.MAX_VALUE - 10, pinned = true
        )
        assertEquals(Long.MAX_VALUE, expires)
        assertFalse(SmartClipPolicy.isExpired(expires, 0L))
    }

    @Test fun folderNameBoundsHugeInput() {
        assertEquals(40, FolderPolicy.normalizeName("a".repeat(100_000))?.length)
        assertNull(FolderPolicy.normalizeName(" ".repeat(100_000)))
    }

    @Test fun mapsQueryIsCapped() {
        val address = "House 1, Road 2, " + "Dhaka ".repeat(2_000)
        val maps = EntityActions.actionsFor(address)
            .firstOrNull { it.uri?.startsWith("geo:") == true }
        assertTrue(maps != null)
        assertTrue(maps!!.uri!!.length <= 512 * 3 + 16) // percent-encoding headroom
    }

    // ---- writing ----

    @Test fun ruleFixerRefusesHugeInputUnchanged() {
        val huge = "teh ".repeat(10_000) // 40k > MAX_CHARS
        val result = RuleBasedFixer.fix(huge)
        assertEquals(huge, result.text)
        assertTrue(result.changes.isEmpty())
    }

    @Test fun parserRejectsRunawayResponse() {
        val raw = "x".repeat(WritingResponseParser.MAX_RAW_CHARS + 1)
        val parsed = WritingResponseParser.parse(WritingAction.FIX, raw, "hello")
        assertEquals(WritingParseResult.Invalid("too-large"), parsed)
    }

    @Test fun diffSummaryIsCapped() {
        val original = "a ".repeat(5_000)
        val result = "b ".repeat(5_000)
        val summary = WritingDiff.summarize(original, result)
        assertTrue(summary.removed.length <= WritingDiff.MAX_SUMMARY_CHARS)
        assertTrue(summary.added.length <= WritingDiff.MAX_SUMMARY_CHARS)
    }

    @Test fun otpGuardBoundsScanButStillCatchesCodes() {
        assertTrue(WritingPrivacyGuard.isOtpLike("Your code is 123456"))
        assertFalse(WritingPrivacyGuard.isOtpLike("word ".repeat(50_000)))
    }
}
