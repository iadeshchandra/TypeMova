// SPDX-License-Identifier: GPL-3.0-only
package app.typemova.keyboard.phonetic

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Learned phonetic words: guard, ranking/promotion rule, decay, cap,
 * erase, serialization. Same cases as docs/phonetic/tests/learned_words_mirror.py.
 * Pure JVM — runs in CI unit tests.
 */
class LearnedWordsTest {

    private val now = 1_800_000_000_000L
    private val day = 86_400_000L
    private val ok = LearnContext(
        passwordField = false, incognito = false,
        noLearning = false, personalizedEnabled = true,
    )

    private fun entry(native: String, count: Int, explicit: Int, last: Long = now) =
        LearnedEntry("kemon", native, count, explicit, last)

    @Test
    fun guardBlocksSensitiveContexts() {
        assertFalse(LearnedWordsGuard.shouldLearn("kemon", "কেমন", ok.copy(passwordField = true)))
        assertFalse(LearnedWordsGuard.shouldLearn("kemon", "কেমন", ok.copy(incognito = true)))
        assertFalse(LearnedWordsGuard.shouldLearn("kemon", "কেমন", ok.copy(noLearning = true)))
        assertFalse(LearnedWordsGuard.shouldLearn("kemon", "কেমন", ok.copy(personalizedEnabled = false)))
        assertTrue(LearnedWordsGuard.shouldLearn("kemon", "কেমন", ok))
    }

    @Test
    fun guardBlocksOtpLikeAndMalformed() {
        assertFalse(LearnedWordsGuard.shouldLearn("otp1234", "x", ok))
        assertFalse(LearnedWordsGuard.shouldLearn("kemon", "১২৩৪", ok))
        assertFalse(LearnedWordsGuard.shouldLearn("kemon", "কেমন ১", ok))
        assertFalse(LearnedWordsGuard.shouldLearn("a", "আ", ok))
        assertFalse(LearnedWordsGuard.shouldLearn("ke mon", "কেমন", ok))
        assertFalse(LearnedWordsGuard.shouldLearn("kemon", "", ok))
        assertFalse(LearnedWordsGuard.shouldLearn("kemon", "কেমন আছো", ok))
        assertTrue(LearnedWordsGuard.shouldLearn("online", "online", ok))
    }

    @Test
    fun normalizePairStripsDigitTail() {
        assertEquals("bangla" to "বাংলা", LearnedWords.normalizePair("bangla123", "বাংলা১২৩"))
        assertEquals("kemon" to "কেমন", LearnedWords.normalizePair("Kemon", "কেমন"))
        assertNull(LearnedWords.normalizePair("1234", "১২৩৪"))
        assertNull(LearnedWords.normalizePair("bangla12", "১২"))
    }

    @Test
    fun learnLookupAndPerPackIsolation() {
        val store = LearnedWords()
        assertTrue(store.learn("kothon", "kemon", "কেমন", LearnKind.COMMIT, now, ok))
        assertTrue(store.learn("kothon", "kemon", "ক্যামন", LearnKind.EXPLICIT_PICK, now, ok))
        assertTrue(store.learn("kothon", "kemon", "ক্যামন", LearnKind.EXPLICIT_PICK, now, ok))
        val got = store.lookup("kothon", "kemon", now)
        assertEquals(listOf("ক্যামন", "কেমন"), got.map { it.native })
        assertEquals(2, got[0].count)
        assertEquals(2, got[0].explicitCount)
        assertTrue(store.lookup("hindi", "kemon", now).isEmpty())
        assertFalse(store.learn("kothon", "kemon", "কেমন", LearnKind.COMMIT, now, ok.copy(incognito = true)))
        assertEquals(2, store.packSize("kothon"))
        assertEquals(2, store.totalSize())
    }

    @Test
    fun scoreDecaysWith180DayHalfLife() {
        val e = entry("কেমন", count = 4, explicit = 0, last = now - 180 * day)
        assertEquals(2.0, LearnedWords.score(e, now), 1e-9)
        assertEquals(1.0, LearnedWords.decayFactor(now, now), 1e-9)
    }

    private val dictCands = listOf(
        Candidate("কেমন", CandidateSource.DICTIONARY, 1.0),
        Candidate("কেমোন", CandidateSource.RULE, 0.6),
    )

    @Test
    fun mergeWithoutLearnedIsUnchanged() {
        assertEquals(dictCands, LearnedWords.mergeCandidates(dictCands, emptyList(), now))
        assertTrue(LearnedWords.mergeCandidates(emptyList(), listOf(entry("ক্যামন", 1, 1)), now).isEmpty())
    }

    @Test
    fun dictionaryHoldsUntilThirdExplicitPick() {
        for (picks in 1..2) {
            val merged = LearnedWords.mergeCandidates(dictCands, listOf(entry("ক্যামন", picks, picks)), now)
            assertEquals("কেমন", merged[0].text)
            assertEquals(Candidate("ক্যামন", CandidateSource.LEARNED, 0.85), merged[1])
        }
        val promoted = LearnedWords.mergeCandidates(dictCands, listOf(entry("ক্যামন", 3, 3)), now)
        assertEquals(Candidate("ক্যামন", CandidateSource.LEARNED, 1.0), promoted[0])
        assertEquals("কেমন", promoted[1].text)
    }

    @Test
    fun commitsAloneNeverPromote() {
        val merged = LearnedWords.mergeCandidates(dictCands, listOf(entry("ক্যামন", 50, 0)), now)
        assertEquals("কেমন", merged[0].text)
    }

    @Test
    fun rulePreviewPromotesAtSecondPickEnglishGuardAtThird() {
        val ruleCands = listOf(
            Candidate("কেমোন", CandidateSource.RULE, 0.9),
            Candidate("kemon", CandidateSource.ENGLISH, 0.3),
        )
        assertEquals("কেমোন", LearnedWords.mergeCandidates(ruleCands, listOf(entry("কেমন", 1, 1)), now)[0].text)
        assertEquals("কেমন", LearnedWords.mergeCandidates(ruleCands, listOf(entry("কেমন", 2, 2)), now)[0].text)

        val engCands = listOf(
            Candidate("online", CandidateSource.ENGLISH, 1.0),
            Candidate("অনলাইন", CandidateSource.RULE, 0.4),
        )
        val online = LearnedEntry("online", "অনলাইন", 2, 2, now)
        assertEquals("online", LearnedWords.mergeCandidates(engCands, listOf(online), now)[0].text)
        assertEquals(
            "অনলাইন",
            LearnedWords.mergeCandidates(engCands, listOf(online.copy(count = 3, explicitCount = 3)), now)[0].text,
        )
    }

    @Test
    fun usuallyAcceptedPreviewIsNotHijacked() {
        val both = listOf(entry("কেমন", 50, 0), entry("ক্যামন", 3, 3))
        assertEquals("কেমন", LearnedWords.mergeCandidates(dictCands, both, now)[0].text)
    }

    @Test
    fun agreeingLearnedDoesNotDuplicateAndPromotionDecays() {
        val merged = LearnedWords.mergeCandidates(dictCands, listOf(entry("কেমন", 5, 0)), now)
        assertEquals(listOf("কেমন", "কেমোন"), merged.map { it.text })

        val old = entry("ক্যামন", 3, 3, last = now - 360 * day)
        assertEquals("কেমন", LearnedWords.mergeCandidates(dictCands, listOf(old), now)[0].text)
    }

    @Test
    fun capEvictsWeakestAndStaleEntriesPrune() {
        val small = LearnedWords(capPerPack = 3)
        small.learn("p", "aa", "নক", LearnKind.COMMIT, now, ok)
        small.learn("p", "bb", "নখ", LearnKind.COMMIT, now, ok)
        small.learn("p", "cc", "নগ", LearnKind.COMMIT, now, ok)
        small.learn("p", "aa", "নক", LearnKind.COMMIT, now, ok)
        small.learn("p", "dd", "নঘ", LearnKind.COMMIT, now, ok)
        assertEquals(3, small.packSize("p"))
        assertTrue(small.lookup("p", "aa", now).isNotEmpty())
        assertTrue(small.lookup("p", "dd", now).isNotEmpty())

        val stale = LearnedWords()
        stale.learn("p", "oldword", "পুরনো", LearnKind.COMMIT, now - 400 * day, ok)
        stale.learn("p", "newword", "নতুন", LearnKind.COMMIT, now, ok)
        assertTrue(stale.lookup("p", "oldword", now).isEmpty())
        assertEquals(1, stale.packSize("p"))
    }

    @Test
    fun erasePackAndAll() {
        val store = LearnedWords()
        store.learn("kothon", "kemon", "কেমন", LearnKind.COMMIT, now, ok)
        store.learn("hindi", "namaste", "नमस्ते", LearnKind.COMMIT, now, ok)
        store.erasePack("kothon")
        assertEquals(1, store.totalSize())
        store.eraseAll()
        assertEquals(0, store.totalSize())
    }

    @Test
    fun serializeRoundtrip() {
        val store = LearnedWords()
        store.learn("kothon", "kemon", "ক্যামন", LearnKind.EXPLICIT_PICK, now, ok)
        store.learn("hindi", "namaste", "नमस्ते", LearnKind.COMMIT, now, ok)
        val text = store.serialize()
        assertTrue(text.startsWith("{\"version\":1,\"packs\":{"))
        val back = LearnedWords.deserialize(text)
        assertEquals(2, back.totalSize())
        val e = back.lookup("kothon", "kemon", now).single()
        assertEquals("ক্যামন", e.native)
        assertEquals(1, e.count)
        assertEquals(1, e.explicitCount)
        assertEquals(now, e.lastUsedMs)
        assertEquals(text, back.serialize())
    }

    @Test
    fun deserializeRejectsCorruptWrongVersionAndSmuggled() {
        assertEquals(0, LearnedWords.deserialize("not json").totalSize())
        assertEquals(0, LearnedWords.deserialize("{\"version\":99,\"packs\":{}}").totalSize())
        val smuggled = """{"version":1,"packs":{"kothon":[
            {"r":"otp1234","n":"x","c":5,"x":5,"t":$now},
            {"r":"kemon","n":"১২৩৪","c":5,"x":5,"t":$now},
            {"r":"kemon","n":"কেমন","c":999999999,"x":999999999,"t":$now},
            {"r":"bhalo","n":"ভালো","c":2,"x":1,"t":$now},
            "garbage"
        ]}}"""
        val cleaned = LearnedWords.deserialize(smuggled)
        assertEquals(2, cleaned.totalSize())
        val e = cleaned.lookup("kothon", "kemon", now).single()
        assertEquals(100_000, e.count)
        assertEquals(100_000, e.explicitCount)
    }

    @Test
    fun managerMergesLearnedAndRecordsCanonicalKey() {
        val backing = LearnedWords()
        val store = object : LearnedStore {
            override fun lookup(packId: String, roman: String, nowMs: Long) =
                backing.lookup(packId, roman, nowMs)

            override fun record(
                packId: String, roman: String, native: String,
                kind: LearnKind, nowMs: Long, context: LearnContext,
            ) = backing.learn(packId, roman, native, kind, nowMs, context)
        }
        val manager = PhoneticInputManager.forPackId("kothon", store)!!
        // three explicit picks of an alternate spelling, typed via the alias
        repeat(3) {
            assertTrue(manager.recordLearn("kmon", "ক্যামন", LearnKind.EXPLICIT_PICK, ok, now))
        }
        // learned under canonical "kemon", so both spellings see it promoted
        assertEquals("ক্যামন", manager.preview("kemon"))
        assertEquals("ক্যামন", manager.preview("kmon"))
        assertEquals(manager.preview("kemon"), manager.commitText("kemon"))
        // digit tail is stripped before learning and re-attached on candidates
        assertTrue(manager.recordLearn("bangla123", "বাংলা১২৩", LearnKind.COMMIT, ok, now))
        assertEquals(1, backing.lookup("kothon", "bangla", now).size)
        // guard context refuses through the manager too
        assertFalse(
            manager.recordLearn("kemon", "কেমন", LearnKind.COMMIT, ok.copy(passwordField = true), now)
        )
        // no store = today's behavior
        assertEquals("কেমন", PhoneticInputManager.forPackId("kothon")!!.preview("kemon"))
    }
}
