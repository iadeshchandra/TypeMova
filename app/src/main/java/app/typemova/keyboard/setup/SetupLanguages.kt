// SPDX-License-Identifier: GPL-3.0-only
package app.typemova.keyboard.setup

/**
 * The 13 TypeMova phonetic packs as the setup wizard presents them: first,
 * before every other subtype, because chat-spelling typing is the product.
 *
 * Pure data, no Android types. [packId] is the subtype extra
 * `PhoneticPack=<id>` in res/xml/method.xml and the registry key of
 * PhoneticInputManager.forPackId; [subtypeLocale] and [layoutName] are the
 * method.xml values for that subtype (Hindi is the odd one out: locale
 * "hi", layout "qwerty"). tools/setup_wizard_check.py verifies all three
 * against method.xml so this catalog can never silently drift from the
 * shipped subtypes.
 *
 * [exampleRoman] -> [exampleNative] pairs are dictionary entries of the
 * packs themselves (the pack JSON files in docs/phonetic), so the demo's first word
 * is guaranteed to preview exactly as shown; a unit test asserts
 * PhoneticInputManager preview equality for all 13.
 */
data class SetupLanguage(
    val packId: String,
    val englishName: String,
    val nativeName: String,
    val subtypeLocale: String,
    val layoutName: String,
    val exampleRoman: String,
    val exampleNative: String,
    val rightToLeft: Boolean = false,
)

object SetupLanguages {

    const val DEFAULT_PACK_ID = "kothon"

    val all: List<SetupLanguage> = listOf(
        SetupLanguage("kothon", "Bangla (Kothon)", "বাংলা", "bn_BD", "qwerty_kothon", "kemon", "কেমন"),
        SetupLanguage("hindi", "Hindi", "हिन्दी", "hi", "qwerty", "namaste", "नमस्ते"),
        SetupLanguage("assamese", "Assamese", "অসমীয়া", "as_IN", "qwerty_assamese", "nomoskar", "নমস্কাৰ"),
        SetupLanguage("nepali", "Nepali", "नेपाली", "ne_NP", "qwerty_nepali", "namaste", "नमस्ते"),
        SetupLanguage("marathi", "Marathi", "मराठी", "mr_IN", "qwerty_marathi", "namaskar", "नमस्कार"),
        SetupLanguage("urdu", "Urdu", "اردو", "ur_PK", "qwerty_urdu", "shukriya", "شکریہ", rightToLeft = true),
        SetupLanguage("punjabi", "Punjabi", "ਪੰਜਾਬੀ", "pa_IN", "qwerty_punjabi", "shukriya", "ਸ਼ੁਕਰੀਆ"),
        SetupLanguage("gujarati", "Gujarati", "ગુજરાતી", "gu_IN", "qwerty_gujarati", "namaste", "નમસ્તે"),
        SetupLanguage("tamil", "Tamil", "தமிழ்", "ta_IN", "qwerty_tamil", "vanakkam", "வணக்கம்"),
        SetupLanguage("telugu", "Telugu", "తెలుగు", "te_IN", "qwerty_telugu", "namaskaram", "నమస్కారం"),
        SetupLanguage("malayalam", "Malayalam", "മലയാളം", "ml_IN", "qwerty_malayalam", "namaskaram", "നമസ്കാരം"),
        SetupLanguage("kannada", "Kannada", "ಕನ್ನಡ", "kn_IN", "qwerty_kannada", "namaskara", "ನಮಸ್ಕಾರ"),
        SetupLanguage("odia", "Odia", "ଓଡ଼ିଆ", "or_IN", "qwerty_odia", "namaskara", "ନମସ୍କାର"),
    )

    private val byPackId: Map<String, SetupLanguage> = all.associateBy { it.packId }

    fun byId(packId: String): SetupLanguage? = byPackId[packId]

    fun default(): SetupLanguage = byPackId.getValue(DEFAULT_PACK_ID)
}
