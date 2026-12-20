// SPDX-License-Identifier: GPL-3.0-only
package app.typemova.keyboard.phonetic

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PackSuggestionProviderTest {
    @Test fun prefixCompletionsFromAuthoredDictionary() {
        val out = PackSuggestionProvider.completions(HindiPack, "nam")
        assertTrue(out.isNotEmpty())
        assertTrue(out.all { it.source == CandidateSource.DICTIONARY || it.source == CandidateSource.ALIAS })
    }

    @Test fun shortPrefixAndExactWordExcluded() {
        assertEquals(emptyList(), PackSuggestionProvider.completions(HindiPack, "n"))
        val exact = HindiPack.dictionary["aaj"]
        val out = PackSuggestionProvider.completions(HindiPack, "aaj", exclude = setOfNotNull(exact))
        assertTrue(out.none { it.text == exact })
    }

    @Test fun limitAndExcludeRespected() {
        val all = PackSuggestionProvider.completions(HindiPack, "ka", limit = 3)
        assertTrue(all.size <= 3)
        val excluded = PackSuggestionProvider.completions(HindiPack, "ka", exclude = all.map { it.text }.toSet())
        assertTrue(excluded.none { c -> all.any { it.text == c.text } })
    }

    @Test fun everyPackOffersCompletions() {
        for (pack in listOf(HindiPack, AssamesePack, NepaliPack, MarathiPack, UrduPack,
                PunjabiPack, GujaratiPack, TamilPack, TeluguPack, MalayalamPack, KannadaPack, OdiaPack)) {
            val prefix = pack.dictionary.keys.first { it.length >= 4 }.take(2)
            assertTrue(PackSuggestionProvider.completions(pack, prefix).isNotEmpty(), pack.id)
        }
    }
}
