// SPDX-License-Identifier: GPL-3.0-only
package app.typemova.keyboard.phonetic

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Slice-2 manager behavior: the exact transform InputLogic applies to the
 * roman buffer. Pure JVM — runs in CI unit tests.
 */
class PhoneticInputManagerTest {

    private val kothon = PhoneticInputManager.forPackId("kothon")!!
    private val hindi = PhoneticInputManager.forPackId("hindi")!!

    @Test
    fun registryResolvesKnownPacksOnly() {
        assertEquals("kothon", kothon.packId)
        assertEquals("hindi", hindi.packId)
        assertEquals("nepali", PhoneticInputManager.forPackId("nepali")!!.packId)
        assertEquals("marathi", PhoneticInputManager.forPackId("marathi")!!.packId)
        assertEquals("urdu", PhoneticInputManager.forPackId("urdu")!!.packId)
        assertEquals("punjabi", PhoneticInputManager.forPackId("punjabi")!!.packId)
        assertEquals("gujarati", PhoneticInputManager.forPackId("gujarati")!!.packId)
        assertEquals("tamil", PhoneticInputManager.forPackId("tamil")!!.packId)
        assertEquals("telugu", PhoneticInputManager.forPackId("telugu")!!.packId)
        assertEquals("malayalam", PhoneticInputManager.forPackId("malayalam")!!.packId)
        assertEquals("kannada", PhoneticInputManager.forPackId("kannada")!!.packId)
        assertEquals("odia", PhoneticInputManager.forPackId("odia")!!.packId)
        assertNull(PhoneticInputManager.forPackId(null))
        assertNull(PhoneticInputManager.forPackId("unknown"))
        assertNull(PhoneticInputManager.forPackId(""))
    }

    @Test
    fun previewIsFirstCandidateAndCommitEqualsPreview() {
        for (roman in listOf("kemon", "kmon", "korsi", "golp", "shobd", "bangla", "online")) {
            assertEquals(kothon.candidates(roman).first().text, kothon.preview(roman))
            assertEquals(kothon.preview(roman), kothon.commitText(roman))
        }
        assertEquals("কেমন", kothon.preview("kemon"))
        assertEquals("কেমন", kothon.preview("kmon"))
        assertEquals("করছি", kothon.preview("korsi"))
        assertEquals("গল্প", kothon.preview("golp"))
        assertEquals("नमस्ते", hindi.preview("namaste"))
    }

    @Test
    fun alternatesExcludePreview() {
        val alternates = kothon.alternates("kemon")
        assertTrue(alternates.none { it.text == kothon.preview("kemon") })
        assertEquals(kothon.candidates("kemon").size - 1, alternates.size)
    }

    @Test
    fun emptyBufferIsEmpty() {
        assertEquals("", kothon.preview(""))
        assertEquals("", kothon.commitText(""))
        assertTrue(kothon.candidates("").isEmpty())
        assertTrue(kothon.alternates("").isEmpty())
    }

    @Test
    fun backspaceReformsFromRomanBuffer() {
        // InputLogic keeps the roman buffer; each backspace drops one roman
        // char and the preview re-forms from what remains.
        var roman = "kemon"
        val seen = mutableListOf<String>()
        while (roman.isNotEmpty()) {
            seen += kothon.preview(roman)
            roman = roman.dropLast(1)
        }
        assertEquals("কেমন", seen.first())
        assertEquals(kothon.preview("k"), seen.last())
    }

    @Test
    fun nativeDigitsStandaloneAndMixed() {
        assertEquals("০", kothon.nativeDigit('0'.code))
        assertEquals("৯", kothon.nativeDigit('9'.code))
        assertEquals("०", hindi.nativeDigit('0'.code))
        assertNull(kothon.nativeDigit('a'.code))
        assertEquals("বাংলা১২৩", kothon.preview("bangla123"))
        assertEquals("১২৩", kothon.preview("123"))
        assertEquals(kothon.preview("bangla123"), kothon.commitText("bangla123"))
    }

    @Test
    fun englishGuardStaysEnglishWithTransliterationAlternate() {
        assertEquals("online", kothon.preview("online"))
        assertTrue(kothon.alternates("online").isNotEmpty())
    }
}
