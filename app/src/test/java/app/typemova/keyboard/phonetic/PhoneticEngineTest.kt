// SPDX-License-Identifier: GPL-3.0-only
package app.typemova.keyboard.phonetic

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Phase 2 acceptance: the published test-word list (testwords.md) must pass
 * 100% on every push. Cases are generated from the same list the Python
 * mirror executes (tests/run_tests.py) — keep them in lock-step.
 */
class PhoneticEngineTest {

    private val kothon = PhoneticEngine(KothonPack)
    private val hindi = PhoneticEngine(HindiPack)

    private data class Case(val engine: PhoneticEngine, val input: String, val expected: String)

    private val wordCases = listOf(
        Case(kothon, "kemon", "কেমন"),
        Case(kothon, "acho", "আছো"),
        Case(kothon, "kmon", "কেমন"),
        Case(kothon, "korsi", "করছি"),
        Case(kothon, "golp", "গল্প"),
        Case(kothon, "shobd", "শব্দ"),
        Case(kothon, "ami", "আমি"),
        Case(kothon, "tumi", "তুমি"),
        Case(kothon, "bhalo", "ভালো"),
        Case(kothon, "bangla", "বাংলা"),
        Case(kothon, "amar", "আমার"),
        Case(kothon, "tomar", "তোমার"),
        Case(kothon, "tar", "তার"),
        Case(kothon, "ki", "কি"),
        Case(kothon, "na", "না"),
        Case(kothon, "rat", "রাত"),
        Case(kothon, "din", "দিন"),
        Case(kothon, "pani", "পানি"),
        Case(kothon, "khabar", "খাবার"),
        Case(kothon, "bhat", "ভাত"),
        Case(kothon, "machh", "মাছ"),
        Case(kothon, "maya", "মায়া"),
        Case(kothon, "hoy", "হয়"),
        Case(kothon, "onek", "অনেক"),
        Case(kothon, "iskul", "ইস্কুল"),
        Case(kothon, "khela", "খেলা"),
        Case(kothon, "jay", "জায়"),
        Case(kothon, "khay", "খায়"),
        Case(kothon, "valo", "ভালো"),
        Case(kothon, "rong", "রং"),
        Case(kothon, "kotha", "কথা"),
        Case(kothon, "dhaka", "ঢাকা"),
        Case(kothon, "bhasha", "ভাষা"),
        Case(kothon, "krishi", "কৃষি"),
        Case(kothon, "boi", "বই"),
        Case(kothon, "ekhon", "এখন"),
        Case(kothon, "dhonnobad", "ধন্যবাদ"),
        Case(kothon, "bondhu", "বন্ধু"),
        Case(kothon, "manush", "মানুষ"),
        Case(kothon, "bhalobasha", "ভালোবাসা"),
        Case(kothon, "bangladesh", "বাংলাদেশ"),
        Case(kothon, "somoy", "সময়"),
        Case(kothon, "please", "please"),
        Case(kothon, "thanks", "thanks"),
        Case(kothon, "coffee", "coffee"),
        Case(kothon, "plz", "please"),
        Case(hindi, "namaste", "नमस्ते"),
        Case(hindi, "kaise", "कैसे"),
        Case(hindi, "ho", "हो"),
        Case(hindi, "dhanyavaad", "धन्यवाद"),
        Case(hindi, "mera", "मेरा"),
        Case(hindi, "naam", "नाम"),
        Case(hindi, "hai", "है"),
        Case(hindi, "kya", "क्या"),
        Case(hindi, "shukriya", "शुक्रिया"),
        Case(hindi, "dost", "दोस्त"),
        Case(hindi, "pyaar", "प्यार"),
        Case(hindi, "dil", "दिल"),
        Case(hindi, "kitaab", "किताब"),
        Case(hindi, "paani", "पानी"),
        Case(hindi, "khana", "खाना"),
        Case(hindi, "ghar", "घर"),
        Case(hindi, "raat", "रात"),
        Case(hindi, "din", "दिन"),
        Case(hindi, "bahut", "बहुत"),
        Case(hindi, "accha", "अच्छा"),
        Case(hindi, "zindagi", "ज़िंदगी"),
        Case(hindi, "please", "please"),
    )

    private val textCases = listOf(
        Case(kothon, "kemon acho", "কেমন আছো"),
        Case(kothon, "ami bhalo achi please", "আমি ভালো আছি please"),
        Case(kothon, "2026", "২০২৬"),
        Case(hindi, "kaise ho", "कैसे हो"),
        Case(hindi, "mera naam", "मेरा नाम"),
        Case(hindi, "2026", "२०२६"),
    )

    @Test
    fun publishedWordListPasses() {
        for (case in wordCases) {
            assertEquals(case.input, case.expected, case.engine.preview(case.input))
            // WYSIWYG law: space commits exactly the preview.
            assertEquals(case.input, case.engine.preview(case.input), case.engine.commit(case.input))
        }
    }

    @Test
    fun textCasesPass() {
        for (case in textCases) {
            assertEquals(case.input, case.expected, case.engine.transliterateText(case.input))
        }
    }

    @Test
    fun candidatesOfferAlternates() {
        val candidates = kothon.transliterate("kotha")
        assertEquals("কথা", candidates.first().text)
        assertTrue(candidates.size >= 2)
    }

    @Test
    fun incrementalSession() {
        val session = kothon.Session()
        var last = ""
        for (ch in "kemon") last = session.onKey(ch)
        assertEquals("কেমন", last)
        assertEquals("কেমন", session.onCommit())

        val hindiSession = hindi.Session()
        for (ch in "namaste") last = hindiSession.onKey(ch)
        assertEquals("नमस्ते", last)
        assertEquals(hindi.preview("namast"), hindiSession.onBackspace())
    }
}
