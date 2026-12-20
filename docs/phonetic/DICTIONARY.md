# Phonetic dictionary coverage (Phase 2 slice 3)

## Counts

| Pack | Dictionary | Aliases | English guard |
|---|---|---|---|
| Kothon (Bangla) | 80 → **1,201** | 10 → **232** | 41 → **462** |
| Hindi | 34 → **646** | 4 → **61** | 27 → **472** |

## Sourcing — honest statement

All entries were authored from the builders' own Bangla/Hindi language
knowledge and standard frequency judgement, plus regular verb morphology
(paradigms generated from authored stems, irregulars written explicitly).
**No wordlist was copied or consulted from Banglu, Ridmik, Gboard or any
other keyboard, and no external frequency corpus was used.** Coverage is
therefore "authored-common", not corpus-proven: ordering/coverage choices
are judgement, and real chat testing will find gaps and wrong priorities
that only usage can reveal.

## Coverage

- **Kothon:** verb forms are the largest block (~685: 8 core verbs in full
  ami/tumi/se/apni paradigms, 13 secondary verbs reduced, explicit
  irregulars khawa/jawa/asa/dewa/newa/howa/chawa/pawa, negatives,
  imperatives); function words ~133; numbers/time ~55; people, body/health,
  food, home/clothing, nature/animals, places/travel, work/tech/society,
  adjectives/feelings/colors. Aliases cover chat variants (-si/-so/-se and
  -chhi/-chho/-chhe continuous spellings, dialectal -tesi/-mu, valo/vlo,
  kemne, taile…).
- **Hindi:** verbs ~244 (hai/hain/ho/hun, tha/thi/the, karta/karti/karte,
  perfects, futures, imperatives, -kar/-ne forms for ~20 common verbs,
  irregulars gaya/aaya/diya/liya/hua); pronouns/postpositions, questions,
  numbers, time, family, body, food, home, travel, work/money,
  adjectives/feelings/colors.
- **English guard (shared, per-pack filtered):** tech/social, work/money,
  school, travel, home, food, feelings, time, health, common verbs and
  adjectives — words Bangladesh/India users mix into chat that should stay
  Latin. A guard word is never also a dictionary key in the same pack
  (guard lookup would win); loanwords users expect in native script
  (bus/train/bank/hotel/ticket…) are dictionary entries instead.

## Ambiguous roman — decisions (dictionary wins over rules)

- Bangla: `bon` = বোন (sister, everyday chat) over বন; `ki` = কি, `kii` = কী;
  `jay` = যায় (dictionary spelling; slice-1 test expected rule output জায়);
  `asi/aso/ase` alias to আছি/আছো/আছে (আসি/আসো/আসে unreachable directly,
  `asen` = আসেন kept); `shona` = শোনা vs `sona` = সোনা; `pore` = পরে;
  `keno` = কেন; `ghora` = ঘোড়া; `pora` = পড়া; `at` = আট, `tin` = তিন,
  `char` = চার (Bangla readings win over English at/tin/char in Kothon).
- Hindi: `the` = थे and `use` = उसे are dictionary keys, so English the/use
  convert in Hindi mode and are excluded from guard; `hi` stays English
  greeting (ही = `hii`); `main` = मैं, `me` = में (`mein` aliases to it);
  `door` = दूर, `char` = चार, `roti` = रोटी, `school` = स्कूल (dictionary
  wins; in Kothon `school` stays English via guard).
- 787/1,201 Kothon and 393/646 Hindi dictionary entries differ from pure
  rule rendering — that is the dictionary doing its job on ambiguous
  spelling (o/ô, শ/স/ষ, vowel length, conjuncts), verified entry-by-entry:
  every dictionary, alias and guard entry preview-checks to its intended
  output in the slice-3 validation run (1,895 + 1,179 checks).

## Known limits / next candidates

- Bangla months, numbers 11/13/14/17/18/19, secondary-verb apni/perfect
  sets, causatives beyond ghumano/pathano.
- Hindi feminine futures (karungi), aap-imperatives (kijiye/dijiye),
  feminine/plural perfects (gayi/aayi/boli…).
- Single-token keys only (plus a few hyphenated phrases); no multiword
  phrases, no learned-word feedback yet.
- Guard list is judgement-curated, not frequency-measured; device testing
  with real chat sentences is the next proof.

## Assamese pack (Wave-2, 2026-12-19)

- 867 dictionary entries, 180 aliases, 460 English-guard words, authored
  from Assamese language knowledge; no wordlist copied or consulted.
- Script: Bengali-Assamese with Assamese ৰ (U+09F0) and ৱ (U+09F1);
  Bengali র never used. Chat `x` = স/শ sound (axom অসম, xomoy সময়);
  `khy`/`ksh` = ক্ষ, `gy` = জ্ঞ, `ch` = চ, `chh` = ছ, `w` = ৱ.
- Decisions: `loi` = লৈ (postposition; verb লয় keyed `loy`), `xowa` = শোৱা
  canonical for sleeping (ghumowa aliases in), `sari` = চাৰি (four) vs
  `xari` = শাৰী, `paisa` = পাইছা vs `poisa` = পইচা, `he`/`no` are Assamese
  (হে/নয়) so excluded from the English guard.
- 669/867 entries differ from pure rule rendering (o/ô, শ/স/ষ, ণ/ন,
  vowel length); every dictionary/alias/guard entry preview-checked
  (1,507 checks, 0 fails). Mirror suite 750/750.
- Limits: authored-common, not corpus-proven; standard (Guwahati-centric)
  Assamese, dialect forms only via aliases; no main_as.dict bundled, so
  enabling may show the missing-dictionary dialog (still enables, as Hindi).

## Nepali + Marathi packs (Wave-2 batch 1, 2026-12-20)

- Nepali (ne_NP): 961 dictionary, 120 aliases, 455 guard. Marathi (mr_IN):
  944 dictionary, 209 aliases, 455 guard. Authored from language knowledge;
  no wordlist copied or consulted.
- Both Devanagari, Hindi flags (`aMedialInherent`, `ngAsAnusvara`, native
  digits, `.` → । danda). No nukta letters (z=ज, f=फ, q=क); Marathi ळ words
  are dictionary-carried (lowercase chat rarely marks ळ; `shala` शाळा).
- Decisions: Nepali `pani` पानी over पनि (`pni`/`panii` for "also"), `tara`
  तर over तारा (`taara`), x-spellings aliased (`xa` छ); Marathi `bara` बरा
  over बारा (`baara`), `keli` केली over केळी (`kelii`).
- Every dictionary/alias/guard entry preview-checked in the mirror sweep;
  guard ∩ dictionary = 0 in both packs.
- Limits: authored-common, not corpus-proven; no main_ne/main_mr prediction
  dictionaries bundled (missing-dictionary dialog may show on enable, as
  Hindi/Assamese); uppercase Shift tokens (T/D/N/R/L/Sh/Th/Dh) are inert
  while the engine lowercases input — dictionary carries those spellings.

## Urdu + Punjabi + Gujarati packs (Wave-2 batch 2, 2026-12-20)

- Urdu (ur_PK, RTL Nastaliq): 922 dictionary, 170 aliases, 444 guard, on the
  new `arabic-abjad-v1` engine strategy (see PACK-FORMAT.md). Punjabi
  (pa_IN, Gurmukhi): 938/170/443. Gujarati (gu_IN): 916/170/443. Authored
  from language knowledge; no wordlist copied or consulted.
- Urdu: dictionary decides homophone loan letters (س/ص/ث, ز/ذ/ض/ظ, ت/ط,
  ہ/ح, خ/کھ, غ/گھ, ق/ک), hamza forms and izafat; rules never invent them.
  Short vowels unwritten, aspirates are consonant+ھ, final nasalisation ں.
  Unknown words get the regular abjad reading + raw roman as alternate.
- Punjabi: tippi ਂ for `ng`; nukta letters in table (ਸ਼ ਖ਼ ਗ਼ ਜ਼ ਫ਼); addak
  gemination has no roman token — common geminated words are dictionary
  entries, unknown ones under-mark (known bounded gap). `.` → । danda.
- Gujarati: no headline; z=ઝ, L=ળ dictionary-carried where chat is plain;
  `.` → । danda.
- Every dictionary/alias/guard entry preview-checked in the mirror sweep;
  guard ∩ dictionary = 0 in all three packs.
- Limits: no main_ur/main_pa/main_gu prediction dictionaries; Urdu RTL
  composing underline/cursor and Nastaliq font rendering need device
  verification in host apps; Shift tokens inert while engine lowercases.

## Tamil + Telugu packs (Wave-2 batch 3, 2026-12-20)

- Tamil (ta_IN): 878 dictionary, 183 aliases, 447 guard. Telugu (te_IN):
  754 dictionary, 258 aliases, 445 guard. Authored from language knowledge;
  no wordlist copied or consulted.
- Inherent short `a` in every position (empty matra); long vowels doubled
  (`aa`/`ee`/`oo`), long e/o via `ae`/`oa` tokens with dictionary carrying
  chat-short spellings. Period stays a period (no danda).
- Tamil collapses aspirate/voiced tokens onto the single Tamil letter
  (kh/gh/g=க, th/dh/d=த); ழ=`zh`; ங is a full consonant (no anusvara rule).
  Telugu sunna via `ngAsAnusvara`, chat m/n spellings dictionary-carried.
- Word-final pulli/sunna is dictionary-carried (rules render the bare final
  consonant without virama) — pronouns/verb forms front-loaded for this.
- Every dictionary/alias/guard entry preview-checked in the mirror sweep;
  guard ∩ dictionary = 0 in both packs.
- Limits: no main_ta/main_te prediction dictionaries; final-virama and
  ற/ள/ண/ட-type distinctions are dictionary-only; Shift tokens inert while
  the engine lowercases input.

## Malayalam + Kannada + Odia packs (Wave-2 batch 4, 2026-12-20)

- Malayalam (ml_IN): 978 dictionary, 185 aliases, 440 guard. Kannada
  (kn_IN): 950/185/440. Odia (or_IN): 940/185/440. Authored from language
  knowledge; no wordlist copied or consulted.
- Inherent `a` pronounced final (empty matra, `aa` long); short/long e/o
  distinct in Malayalam/Kannada with dictionary deciding chat `e/o`; Odia
  has single e/o letters and `.` → । danda (Malayalam/Kannada period).
- Malayalam chillu-final words (അവൻ, അവൾ, ഞാൻ) dictionary-carried with
  atomic chillu codepoints; rules cannot produce final chillu/virama.
  Odia ଡ଼/ଢ଼ chat spellings (plain d/dh) dictionary-carried.
- Every dictionary/alias/guard entry preview-checked in the mirror sweep;
  guard ∩ dictionary = 0 in all three packs.
- Limits: no main_ml/main_kn/main_or prediction dictionaries; final
  virama/chillu dictionary-only; Shift tokens (T/D/N/Sh/R/L/E/O) inert
  while the engine lowercases input.
