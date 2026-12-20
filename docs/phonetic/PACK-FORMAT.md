# TypeMova phonetic pack format

One engine, languages as data. A pack is a JSON file in `docs/phonetic/packs/`; the app
ships generated Kotlin objects (<!-- wave2:objects -->`KothonPack.kt`, `HindiPack.kt`, `AssamesePack.kt`, `NepaliPack.kt`, `MarathiPack.kt`, `UrduPack.kt`, `PunjabiPack.kt`, `GujaratiPack.kt`, `TamilPack.kt`, `TeluguPack.kt`, `MalayalamPack.kt`, `KannadaPack.kt`, `OdiaPack.kt`<!-- /wave2:objects --> in `app/src/main/java/app/typemova/keyboard/phonetic/`, produced by `docs/phonetic/tools/generate_packs.py`) so
built-in packs need no runtime parser. Large maps are generated as chunked
private functions merged with `buildMap` (JVM method-size safety). The same JSON schema is the future downloadable-pack format.

## Sources and honesty

Pack data is authored from standard Indic transliteration knowledge
(ISO 15919-style romanization adapted to how people actually chat-type:
no diacritics, no required Shift) plus an authored common-word list.
**No data was copied from Banglu, Ridmik, Gboard or any other keyboard.**
Where roman spelling is genuinely ambiguous (Bangla o/ô, শ/স/ষ, Hindi
short/long vowels), rules give the regular reading, the dictionary decides
common words, and alternates surface as candidates — never hidden rewrites.

## Schema

| Field | Meaning |
|---|---|
| `id`, `name`, `locale`, `script` | Pack identity (`kothon`, `bn_BD`, `Bengali`). |
| `virama` | Halant joining consonant clusters into conjuncts (্ / ्). |
| `flags.aMedialInherent` | Hindi: medial `a` = inherent vowel, final `a` = ा. |
| `flags.riAsVowel` | Bangla: `ri` = ঋ/ৃ. Hindi: `ri` = r + i (क्रि). |
| `flags.oVariantInherent` | Bangla: `o` may be inherent ô; engine emits a variant candidate. |
| `flags.ngAsAnusvara` | `ng` final / before consonant = ং/ं (বাংলা, रंग). |
| `flags.digitsNative` | Map 0-9 to native digit glyphs. |
| `consonants` | Roman token → letter. Longest token wins (`chh` > `ch` > `c`). Uppercase tokens are optional Shift forms (T=ট, D=ড, Sh=ষ); plain lowercase always works. |
| `vowels` | Roman token → `[independent, matra]`. |
| `signs` | Roman token → sign glyph (anusvara). |
| `digits` | Native glyphs for 0-9 in order. |
| `punctuation` | Punctuation map (`.` → । danda; applied by UI policy in slice 2, e.g. double-space). |
| `dictionary` | Authored common words: roman → native. Decides ambiguous spellings. |
| `aliases` | Chat spellings → canonical roman (`kmon` → `kemon`, `valo` → `bhalo`). |
| `englishGuard` | English words that stay English in mixed typing. **Heuristic** — a guard list, not language detection; the transliteration is still offered as a candidate. |
| `requiresEngine` | Optional. Absent = Indic virama/matra strategy. `"arabic-abjad-v1"` (Urdu) selects the abjad strategy; generated as `engineStrategy`. |
| `direction` | Optional. `"rtl"` for Urdu, else `"ltr"`. Native text is always emitted in logical order. |

## Engine semantics (shared Indic logic, not per-language code)

1. Tokenize longest-match; `ng` becomes anusvara when final or pre-consonant.
2. Group consonant clusters with their vowel; clusters join with virama
   (golp → গল্প, namaste → नमस्ते स्त). Word-final bare consonant renders
   without halant (কেমন, बहुत) per Indic orthography.
3. Vowel after consonant = matra; vowel alone/after vowel = independent form.
   Matra visual reordering (ি, ि) is done by the platform text shaper.
4. Lookup order: alias resolves first; if the canonical form is an English
   guard word it stays English, else dictionary, else English guard, else
   rules (+ o-variant candidate where the pack enables it) → raw roman as
   last candidate. Dictionary therefore wins over rules, and a guard word
   must never also be a dictionary key in the same pack.
5. **WYSIWYG:** preview is candidate #1; commit returns exactly the preview.
6. **arabic-abjad-v1 (Urdu):** same lookup order; the rule path emits letters only —
   short a/i/u unwritten (initial carrier ا), long vowels positional
   (aa=ا, ee/ii=ی, oo/uu/o/au/ou=و, e/ai=ے final / ی medial, initial آ/ای/او/اے),
   aspirates are consonant+ھ digraphs from the table, word-final -n after a vowel
   nasalises to ں, pronounced `ng` stays نگ. Rules never invent hamza (ء ؤ ئ),
   izafat, or homophone loan letters (ص ث ذ ض ظ ط ح) — dictionary decides those.
   Punctuation maps on commit (. → ۔, ? → ؟, , → ،, ; → ؛). Logical order only;
   the platform shaper joins, Android bidi owns visual order.
6. Incremental `Session` recomputes preview per keystroke from the roman
   buffer, so backspace and mid-word edits stay consistent.

## Adding a language

Copy a pack JSON, fill the tables, add dictionary/aliases from authored
common words, add test words, regenerate with
`python3 docs/phonetic/tools/generate_packs.py`. No engine change.
Dictionary coverage, sourcing and ambiguous-spelling decisions are recorded
in `DICTIONARY.md`. <!-- wave2:status -->Wave-2 shipped so far: Assamese (2026-12-19), then Nepali, Marathi, Urdu, Punjabi, Gujarati, Tamil, Telugu, Malayalam, Kannada, Odia (2026-12-20, cumulative batches). Urdu runs on the `arabic-abjad-v1` strategy (below); all other Wave-2 packs are pure table+dictionary work on the Indic engine.<!-- /wave2:status -->
