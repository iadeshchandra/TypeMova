// SPDX-License-Identifier: GPL-3.0-only
package app.typemova.keyboard.phonetic

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Phase 2 acceptance: the published test-word list (docs/phonetic/testwords.md)
 * must pass 100% on every push. Cases mirror the Python mirror suite
 * (docs/phonetic/tests/run_tests.py) — keep them in lock-step. Slice 3 added
 * a deterministic sample across the grown Kothon/Hindi dictionaries, aliases
 * and English guard (156 new word cases).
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
        Case(kothon, "jay", "যায়"),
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
        Case(kothon, "aain", "আইন"),
        Case(kothon, "alu", "আলু"),
        Case(kothon, "asbo", "আসবো"),
        Case(kothon, "baccha", "বাচ্চা"),
        Case(kothon, "beche", "বেঁচে"),
        Case(kothon, "bhabun", "ভাবুন"),
        Case(kothon, "bhulbo", "ভুলবো"),
        Case(kothon, "bisshobidyaloy", "বিশ্ববিদ্যালয়"),
        Case(kothon, "bolchi", "বলছি"),
        Case(kothon, "bolun", "বলুন"),
        Case(kothon, "bosechi", "বসেছি"),
        Case(kothon, "bujhcho", "বুঝছো"),
        Case(kothon, "byasto", "ব্যস্ত"),
        Case(kothon, "chailo", "চাইলো"),
        Case(kothon, "cheyeche", "চেয়েছে"),
        Case(kothon, "chhuti", "ছুটি"),
        Case(kothon, "cholchen", "চলছেন"),
        Case(kothon, "cholun", "চলুন"),
        Case(kothon, "darai", "দাঁড়াই"),
        Case(kothon, "dekhechen", "দেখেছেন"),
        Case(kothon, "dey", "দেয়"),
        Case(kothon, "dhoro", "ধরো"),
        Case(kothon, "dilo", "দিলো"),
        Case(kothon, "dosh", "দশ"),
        Case(kothon, "ekhoni", "এখনই"),
        Case(kothon, "esechi", "এসেছি"),
        Case(kothon, "gelam", "গেলাম"),
        Case(kothon, "ghumalam", "ঘুমালাম"),
        Case(kothon, "giyecho", "গিয়েছো"),
        Case(kothon, "har", "হাড়"),
        Case(kothon, "hasun", "হাসুন"),
        Case(kothon, "holam", "হলাম"),
        Case(kothon, "hoyni", "হয়নি"),
        Case(kothon, "jama", "জামা"),
        Case(kothon, "janle", "জানলে"),
        Case(kothon, "jhor", "ঝড়"),
        Case(kothon, "kache", "কাছে"),
        Case(kothon, "kede", "কেঁদে"),
        Case(kothon, "khaccho", "খাচ্ছো"),
        Case(kothon, "khelechi", "খেলেছি"),
        Case(kothon, "khola", "খোলা"),
        Case(kothon, "khunji", "খুঁজি"),
        Case(kothon, "kini", "কিনি"),
        Case(kothon, "komola", "কমলা"),
        Case(kothon, "korecho", "করেছো"),
        Case(kothon, "koto", "কত"),
        Case(kothon, "lago", "লাগো"),
        Case(kothon, "likhche", "লিখছে"),
        Case(kothon, "ma", "মা"),
        Case(kothon, "mithya", "মিথ্যা"),
        Case(kothon, "nak", "নাক"),
        Case(kothon, "nibo", "নেবো"),
        Case(kothon, "niye", "নিয়ে"),
        Case(kothon, "ontoto", "অন্তত"),
        Case(kothon, "paccho", "পাচ্ছো"),
        Case(kothon, "pare", "পারে"),
        Case(kothon, "pathai", "পাঠাই"),
        Case(kothon, "pere", "পেরে"),
        Case(kothon, "porbe", "পড়বে"),
        Case(kothon, "porishkar", "পরিষ্কার"),
        Case(kothon, "puja", "পূজা"),
        Case(kothon, "rakhi", "রাখি"),
        Case(kothon, "rekhechi", "রেখেছি"),
        Case(kothon, "shafollo", "সাফল্য"),
        Case(kothon, "shob", "সব"),
        Case(kothon, "shordi", "সর্দি"),
        Case(kothon, "shunchi", "শুনছি"),
        Case(kothon, "shustho", "সুস্থ"),
        Case(kothon, "table", "টেবিল"),
        Case(kothon, "thakche", "থাকছে"),
        Case(kothon, "theke", "থেকে"),
        Case(kothon, "tokhon", "তখন"),
        Case(hindi, "aa", "आ"),
        Case(hindi, "aao", "आओ"),
        Case(hindi, "aath", "आठ"),
        Case(hindi, "ameer", "अमीर"),
        Case(hindi, "baat", "बात"),
        Case(hindi, "baithne", "बैठने"),
        Case(hindi, "bas", "बस"),
        Case(hindi, "bhi", "भी"),
        Case(hindi, "bolo", "बोलो"),
        Case(hindi, "chaabi", "चाबी"),
        Case(hindi, "chalo", "चलो"),
        Case(hindi, "chhatra", "छात्र"),
        Case(hindi, "dard", "दर्द"),
        Case(hindi, "dekhoge", "देखोगे"),
        Case(hindi, "dheere", "धीरे"),
        Case(hindi, "dukaan", "दुकान"),
        Case(hindi, "gaon", "गाँव"),
        Case(hindi, "haath", "हाथ"),
        Case(hindi, "hogi", "होगी"),
        Case(hindi, "intezaar", "इंतज़ार"),
        Case(hindi, "jangal", "जंगल"),
        Case(hindi, "ka", "का"),
        Case(hindi, "kam", "कम"),
        Case(hindi, "karti", "करती"),
        Case(hindi, "kharch", "ख़र्च"),
        Case(hindi, "khelkar", "खेलकर"),
        Case(hindi, "khushi", "ख़ुशी"),
        Case(hindi, "kyun", "क्यों"),
        Case(hindi, "lekar", "लेकर"),
        Case(hindi, "likhne", "लिखने"),
        Case(hindi, "lunga", "लूँगा"),
        Case(hindi, "matlab", "मतलब"),
        Case(hindi, "milo", "मिलो"),
        Case(hindi, "mushkil", "मुश्किल"),
        Case(hindi, "naukri", "नौकरी"),
        Case(hindi, "padegi", "पड़ेगी"),
        Case(hindi, "padhunga", "पढ़ूँगा"),
        Case(hindi, "parivaar", "परिवार"),
        Case(hindi, "pita", "पिता"),
        Case(hindi, "rahi", "रही"),
        Case(hindi, "rehti", "रहती"),
        Case(hindi, "sadak", "सड़क"),
        Case(hindi, "samajhta", "समझता"),
        Case(hindi, "sarkar", "सरकार"),
        Case(hindi, "shahar", "शहर"),
        Case(hindi, "somvaar", "सोमवार"),
        Case(hindi, "suna", "सुना"),
        Case(hindi, "suraj", "सूरज"),
        Case(hindi, "thanda", "ठंडा"),
        Case(hindi, "tumhari", "तुम्हारी"),
        Case(hindi, "uski", "उसकी"),
        Case(hindi, "uthti", "उठती"),
        Case(kothon, "aage", "আগে"),
        Case(kothon, "bolsi", "বলছি"),
        Case(kothon, "des", "দেশ"),
        Case(kothon, "hocchhi", "হচ্ছি"),
        Case(kothon, "jonne", "জন্য"),
        Case(kothon, "kinso", "কিনছো"),
        Case(kothon, "nimu", "নেবো"),
        Case(kothon, "shunen", "শোনেন"),
        Case(kothon, "about", "about"),
        Case(kothon, "chair", "chair"),
        Case(kothon, "everything", "everything"),
        Case(kothon, "holiday", "holiday"),
        Case(kothon, "message", "message"),
        Case(kothon, "possible", "possible"),
        Case(kothon, "social", "social"),
        Case(kothon, "tonight", "tonight"),
        Case(hindi, "achha", "अच्छा"),
        Case(hindi, "beemar", "बीमार"),
        Case(hindi, "dhanyavad", "धन्यवाद"),
        Case(hindi, "han", "हाँ"),
        Case(hindi, "kese", "कैसे"),
        Case(hindi, "kyon", "क्यों"),
        Case(hindi, "namaskar", "नमस्ते"),
        Case(hindi, "pyar", "प्यार"),
        Case(hindi, "about", "about"),
        Case(hindi, "chair", "chair"),
        Case(hindi, "everyone", "everyone"),
        Case(hindi, "holiday", "holiday"),
        Case(hindi, "mine", "mine"),
        Case(hindi, "price", "price"),
        Case(hindi, "sometimes", "sometimes"),
        Case(hindi, "try", "try"),
    )

    private val textCases = listOf(
        Case(kothon, "kemon acho", "কেমন আছো"),
        Case(kothon, "ami bhalo achi please", "আমি ভালো আছি please"),
        Case(kothon, "2026", "২০২৬"),
        Case(hindi, "kaise ho", "कैसे हो"),
        Case(hindi, "mera naam", "मेरा नाम"),
        Case(hindi, "2026", "२०२६"),
        Case(kothon, "ami online achi", "আমি online আছি"),
        Case(kothon, "tumi kothay jachho", "তুমি কোথায় যাচ্ছো"),
        Case(hindi, "main ghar ja raha hun", "मैं घर जा रहा हूँ"),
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
