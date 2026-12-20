// SPDX-License-Identifier: GPL-3.0-only
package app.typemova.keyboard.writing

/**
 * On-device, rule-based text fixer. No AI, no network: deterministic rules
 * only, and the UI must label it as rule-based (it is not a proofreader).
 *
 * Latin-script words get typo/contraction fixes, double-word removal,
 * standalone-i and sentence capitalization. Bangla/Hindi script words are
 * never altered except spacing around punctuation including the danda ।.
 * URLs and email addresses are protected spans: no rule touches them.
 *
 * Idempotent: `fix(fix(x).text)` returns the same text with no changes.
 */
object RuleBasedFixer {

    data class Result(val text: String, val changes: List<String>)

    /** Authored common-typo seed. Keys are lowercase misspellings. */
    private val TYPOS: Map<String, String> = mapOf(
        "accomodate" to "accommodate", "accomodation" to "accommodation", "acheive" to "achieve",
        "acknowlege" to "acknowledge", "adress" to "address", "agian" to "again",
        "alot" to "a lot", "amoung" to "among", "anual" to "annual",
        "apparantly" to "apparently", "aquaintance" to "acquaintance", "arguement" to "argument",
        "assasination" to "assassination", "basicly" to "basically", "becuase" to "because",
        "befor" to "before", "begining" to "beginning", "beleive" to "believe",
        "belive" to "believe", "brocolli" to "broccoli", "buisness" to "business",
        "calender" to "calendar", "caputure" to "capture", "carefull" to "careful",
        "cemetary" to "cemetery", "challange" to "challenge", "changable" to "changeable",
        "cheif" to "chief", "choosen" to "chosen", "collegue" to "colleague",
        "comming" to "coming", "completly" to "completely", "comunity" to "community",
        "concious" to "conscious", "curently" to "currently", "decieve" to "deceive",
        "definately" to "definitely", "diffrent" to "different", "dissapear" to "disappear",
        "dissapoint" to "disappoint", "dowload" to "download", "dumbell" to "dumbbell",
        "eachother" to "each other", "embarass" to "embarrass", "embarassed" to "embarrassed",
        "enought" to "enough", "enviroment" to "environment", "excelent" to "excellent",
        "existance" to "existence", "experiance" to "experience", "familar" to "familiar",
        "finaly" to "finally", "follwing" to "following", "foriegn" to "foreign",
        "formating" to "formatting", "fourty" to "forty", "freind" to "friend",
        "freinds" to "friends", "generaly" to "generally", "goverment" to "government",
        "grammer" to "grammar", "greatful" to "grateful", "guage" to "gauge",
        "hapen" to "happen", "happend" to "happened", "happyness" to "happiness",
        "heigth" to "height", "homwork" to "homework", "humerous" to "humorous",
        "immediatly" to "immediately", "incase" to "in case", "independant" to "independent",
        "insted" to "instead", "interupt" to "interrupt", "intrest" to "interest",
        "jewelery" to "jewellery", "knowlege" to "knowledge", "langauge" to "language",
        "learing" to "learning", "lenght" to "length", "liason" to "liaison",
        "libary" to "library", "lisense" to "licence", "machiene" to "machine",
        "maintanance" to "maintenance", "maintence" to "maintenance", "managment" to "management",
        "manouver" to "manoeuvre", "millenium" to "millennium", "mispell" to "misspell",
        "neccessary" to "necessary", "neigbor" to "neighbour", "noticable" to "noticeable",
        "occassion" to "occasion", "occassionally" to "occasionally", "occured" to "occurred",
        "occuring" to "occurring", "omision" to "omission", "oppinion" to "opinion",
        "origional" to "original", "pasttime" to "pastime", "peice" to "piece",
        "percieve" to "perceive", "posession" to "possession", "posibly" to "possibly",
        "preferance" to "preference", "prefered" to "preferred", "probelm" to "problem",
        "promiss" to "promise", "publically" to "publicly", "questionaire" to "questionnaire",
        "quetion" to "question", "readible" to "readable", "realy" to "really",
        "recieve" to "receive", "recieved" to "received", "recomend" to "recommend",
        "refered" to "referred", "refering" to "referring", "regualr" to "regular",
        "relevent" to "relevant", "rember" to "remember", "repaly" to "replay",
        "repitition" to "repetition", "requirment" to "requirement", "reserch" to "research",
        "responce" to "response", "restaraunt" to "restaurant", "rythm" to "rhythm",
        "schedual" to "schedule", "secound" to "second", "secratary" to "secretary",
        "sentance" to "sentence", "seperate" to "separate", "sieze" to "seize",
        "similiar" to "similar", "speach" to "speech", "succes" to "success",
        "succesful" to "successful", "supercede" to "supersede", "suprise" to "surprise",
        "tatoo" to "tattoo", "teh" to "the", "tendancy" to "tendency",
        "thankyou" to "thank you", "thier" to "their", "threshhold" to "threshold",
        "tomarrow" to "tomorrow", "tommorow" to "tomorrow", "transfered" to "transferred",
        "truely" to "truly", "underate" to "underrate", "untill" to "until",
        "vaccuum" to "vacuum", "vegeterian" to "vegetarian", "wich" to "which",
        "wierd" to "weird", "withing" to "within", "writen" to "written",
        "writting" to "writing", "yeild" to "yield",
    )

    private val CONTRACTIONS: Map<String, String> = mapOf(
        "arent" to "aren't", "cant" to "can't", "couldnt" to "couldn't",
        "didnt" to "didn't", "doesnt" to "doesn't", "dont" to "don't",
        "hadnt" to "hadn't", "hasnt" to "hasn't", "havent" to "haven't",
        "heres" to "here's", "im" to "I'm", "isnt" to "isn't",
        "ive" to "I've", "shouldnt" to "shouldn't", "thats" to "that's",
        "theres" to "there's", "theyre" to "they're", "wasnt" to "wasn't",
        "werent" to "weren't", "weve" to "we've", "whats" to "what's",
        "wont" to "won't", "wouldnt" to "wouldn't", "youre" to "you're",
    )

    private val ABBREVIATIONS = setOf(
        "mr", "mrs", "ms", "dr", "st", "vs", "etc", "approx", "fig",
        "vol", "pp", "prof", "sr", "jr"
    )

    private val WORD = Regex("""[A-Za-z]+""")
    private val DOUBLE_WORD = Regex("""\b([A-Za-z]+)[ \t]+\1\b""", RegexOption.IGNORE_CASE)
    private val PROTECTED = Regex("""https?://\S+|www\.\S+|\S+@\S+\.\S+""")
    private val STANDALONE_I_APOS = Regex("""\bi(?=')""")
    private val STANDALONE_I = Regex("""\bi\b""")
    private val SPACE_BEFORE_PUNCT = Regex("""[ \t]+(?=[.,!?;:।])""")

    // '.' + lowercase Latin is deliberately excluded from space-after rules:
    // it is indistinguishable from a domain/file name (example.com).
    private val SPACE_AFTER_PUNCT = Regex("""([!?।,;:])([A-Za-z\u0980-\u09FF\u0900-\u097F])""")
    private val SPACE_AFTER_PERIOD = Regex("""(\.)([A-Z\u0980-\u09FF\u0900-\u097F])""")
    private val MULTI_SPACE_AFTER_PUNCT = Regex("""([.!?।])[ \t]{2,}(?=\S)""")
    private val EXTRA_SPACES = Regex(""" {3,}""")

    private const val MAX_CHANGES = 12
    const val MAX_CHARS = 20_000

    fun fix(text: String): Result {
        // Ten regex passes over an unbounded selection would jank the IME
        // main thread. Past the cap, return the text untouched (the caller
        // shows its no-change message) instead of a partial edit.
        if (text.length > MAX_CHARS) return Result(text, emptyList())
        val changes = mutableListOf<String>()
        val out = StringBuilder()
        var pos = 0
        for (match in PROTECTED.findAll(text)) {
            out.append(fixSegment(text.substring(pos, match.range.first), changes, pos == 0))
            out.append(match.value)
            pos = match.range.last + 1
        }
        out.append(fixSegment(text.substring(pos), changes, pos == 0))
        return Result(out.toString(), changes.take(MAX_CHANGES))
    }

    private fun fixSegment(segment: String, changes: MutableList<String>, initialExpect: Boolean): String {
        fun add(label: String) {
            if (label !in changes) changes.add(label)
        }
        var s = segment

        // 1. Typos + contractions (Latin words only; Bangla/Hindi untouched).
        s = WORD.replace(s) { match ->
            val token = match.value
            val key = token.lowercase()
            when {
                key in TYPOS -> {
                    add("typo: $key→${TYPOS[key]}")
                    matchCase(token, TYPOS.getValue(key))
                }
                key in CONTRACTIONS -> {
                    add("contraction: $key→${CONTRACTIONS[key]}")
                    matchCase(token, CONTRACTIONS.getValue(key))
                }
                else -> token
            }
        }

        // 2. Double words, keep the first; loop for triples.
        while (true) {
            val next = DOUBLE_WORD.replace(s) { it.groupValues[1] }
            if (next == s) break
            add("double-word")
            s = next
        }

        // 3. Standalone i -> I (including i'm).
        var next = STANDALONE_I.replace(STANDALONE_I_APOS.replace(s, "I"), "I")
        if (next != s) {
            add("standalone-i")
            s = next
        }

        // 4. No space before punctuation (including danda ।).
        next = SPACE_BEFORE_PUNCT.replace(s, "")
        if (next != s) {
            add("space-before-punctuation")
            s = next
        }

        // 5. Exactly one space after sentence punctuation before a letter.
        next = SPACE_AFTER_PUNCT.replace(s) { "${it.groupValues[1]} ${it.groupValues[2]}" }
        next = SPACE_AFTER_PERIOD.replace(next) { "${it.groupValues[1]} ${it.groupValues[2]}" }
        next = MULTI_SPACE_AFTER_PUNCT.replace(next) { "${it.groupValues[1]} " }
        if (next != s) {
            add("space-after-punctuation")
            s = next
        }

        // 6. Collapse 3+ spaces (newlines are never touched).
        next = EXTRA_SPACES.replace(s, " ")
        if (next != s) {
            add("extra-spaces")
            s = next
        }

        // 7. Capitalize sentence starts (Latin only).
        return capitalizeSentences(s, changes, initialExpect)
    }

    private fun matchCase(token: String, replacement: String): String = when {
        token.length > 1 && token.all { it.isUpperCase() } -> replacement.uppercase()
        token.first().isUpperCase() ->
            replacement.first().uppercaseChar() + replacement.substring(1)
        else -> replacement
    }

    private fun capitalizeSentences(
        s: String,
        changes: MutableList<String>,
        initialExpect: Boolean
    ): String {
        val out = s.toCharArray()
        var expect = initialExpect // start of text (not after a protected span)
        var pending = false // saw sentence punctuation, waiting for whitespace
        for (i in out.indices) {
            val ch = out[i]
            when {
                ch == '.' || ch == '!' || ch == '?' || ch == '।' -> {
                    if (ch == '.') {
                        var j = i - 1
                        while (j >= 0 && out[j].code < 128 && out[j].isLetter()) j--
                        val word = String(out, j + 1, i - j - 1).lowercase()
                        // Abbreviations, initials and ellipses do not end a sentence.
                        if (word.length <= 1 || word in ABBREVIATIONS ||
                            (i > 0 && out[i - 1] == '.')
                        ) {
                            pending = false
                            continue
                        }
                    }
                    pending = true
                    expect = false
                }
                ch == ' ' || ch == '\t' || ch == '\n' -> {
                    if (pending) {
                        expect = true
                        pending = false
                    }
                }
                ch == '"' || ch == '\'' || ch == '“' || ch == '‘' ||
                    ch == '(' || ch == '[' || ch == '{' -> Unit // keep expect as-is
                else -> {
                    if (expect && ch in 'a'..'z') {
                        out[i] = ch.uppercaseChar()
                        if ("capitalization" !in changes) changes.add("capitalization")
                    }
                    expect = false
                    pending = false
                }
            }
        }
        return String(out)
    }
}
