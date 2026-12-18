package app.typemova.keyboard.emoji

/**
 * Kaomoji seed for TypeMova, grouped by mood with Banglish labels.
 * Pure Kotlin, no Android imports.
 * Coverage: 69 kaomoji in 10 groups.
 */
object KaomojiSeed {

    /** One kaomoji: a Banglish [label] for search and the [kaomoji] text. */
    data class Entry(val label: String, val kaomoji: String)

    /** Mood group -> entries, in display order. */
    val groups: Map<String, List<Entry>> = mapOf(
        "happy" to listOf(
            Entry("khushi", "(^_^)"),
            Entry("hashi", "(≧▽≦)"),
            Entry("anondo", "(＾▽＾)"),
            Entry("moja", "(¬‿¬)"),
            Entry("bhalo", "(•‿•)"),
            Entry("joy", "ヽ(>∀<☆)ノ"),
            Entry("hasikhushi", "(⌒‿⌒)"),
            Entry("dustumi", "(≧◡≦)"),
        ),
        "sad" to listOf(
            Entry("dukho", "(╥﹏╥)"),
            Entry("kanna", "(T_T)"),
            Entry("monkharap", "(︶︹︺)"),
            Entry("hotash", "(；_；)"),
            Entry("kosto", "(>_<)"),
            Entry("ekla", "(._.)"),
            Entry("bhangamon", "(╥_╥)"),
            Entry("chupchap", "(-_-)"),
        ),
        "love" to listOf(
            Entry("bhalobasha", "(♡‿♡)"),
            Entry("prem", "(♥ω♥*)"),
            Entry("ador", "(´♡‿♡`)"),
            Entry("chumu", "(づ￣ ³￣)づ"),
            Entry("hridoy", "(♡˙︶˙♡)"),
            Entry("mohabbat", "(ღ˘⌣˘ღ)"),
            Entry("priyo", "(◕‿◕)♡"),
        ),
        "angry" to listOf(
            Entry("rag", "(╬ Ò﹏Ó)"),
            Entry("regegechi", "(¬_¬)"),
            Entry("gussa", "(≧д≦)"),
            Entry("birokto", "(눈_눈)"),
            Entry("jidd", "(￣へ￣)"),
            Entry("marbo", "(ง'̀-'́)ง"),
            Entry("dhoirjo", "(╯°□°)╯"),
        ),
        "surprised" to listOf(
            Entry("obak", "(⊙_⊙)"),
            Entry("ashchorjo", "(°o°)"),
            Entry("wow", "(ﾟДﾟ)"),
            Entry("bhoy", "(；ﾟДﾟ)"),
            Entry("ki", "(⊙ˍ⊙)"),
            Entry("hairan", "Σ(°△°|||)"),
            Entry("chomke", "(ʘᗩʘ')"),
        ),
        "shrug" to listOf(
            Entry("janina", "¯\\_(ツ)_/¯"),
            Entry("kijani", "╮(╯_╰)╭"),
            Entry("hoteo", "¯\\_(⊙_ʖ⊙)_/¯"),
            Entry("baddeo", "┐(´-｀)┌"),
            Entry("cholbe", "╮(︶︿︶)╭"),
            Entry("bujhlamna", "┐(￣ヘ￣)┌"),
        ),
        "table-flip" to listOf(
            Entry("ragflip", "(╯°□°)╯︵ ┻━┻"),
            Entry("oshantiflip", "┻━┻ ︵ヽ(`Д´)ﾉ︵ ┻━┻"),
            Entry("dhoirjoshesh", "(ノಠ益ಠ)ノ彡┻━┻"),
            Entry("thikkorbo", "┬─┬ノ( º _ ºノ)"),
            Entry("shantiflip", "(ヘ･_･)ヘ┳━┳"),
            Entry("bujhle", "(╯‵□′)╯︵┴─┴"),
        ),
        "cat" to listOf(
            Entry("biral", "(=^･ω･^=)"),
            Entry("biralhashi", "(=^‿^=)"),
            Entry("biralghum", "(=^･ｪ･^=)"),
            Entry("biralador", "(ฅ^•ﻌ•^ฅ)"),
            Entry("biralobak", "(=⊙ω⊙=)"),
            Entry("biralmoja", "(=^･^=)"),
            Entry("biralbhalo", "(=^-ω-^=)"),
        ),
        "bear" to listOf(
            Entry("bhaluk", "ʕ•ᴥ•ʔ"),
            Entry("bhalukhashi", "ʕᵔᴥᵔʔ"),
            Entry("bhalukador", "ʕっ•ᴥ•ʔっ"),
            Entry("bhalukghum", "ʕ-ᴥ-ʔ"),
            Entry("bhalukdukho", "ʕ;ᴥ;ʔ"),
            Entry("bhalukjoy", "ʕ•̀ω•́ʔ✧"),
            Entry("bhalukprem", "ʕ♡ᴥ♡ʔ"),
        ),
        "sleepy" to listOf(
            Entry("ghum", "(-_-)zzz"),
            Entry("ghumonto", "(∪｡∪)｡｡｡zzz"),
            Entry("klanto", "(－ω－)"),
            Entry("hai", "(￣o￣)"),
            Entry("bichana", "[▓▓]"),
            Entry("raat", "(´-ω-`)"),
        ),
    )

    /** Every kaomoji across all groups. */
    val all: List<Entry> = groups.values.flatten()

    /** Entries whose label contains [query] (case-insensitive). */
    fun search(query: String): List<Entry> {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return emptyList()
        return all.filter { it.label.contains(q) }
    }
}
