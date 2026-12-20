# Prediction dictionaries for phonetic languages

## Seam map (verified at main 3a31693)
- Binary dicts: `app/src/main/assets/dicts/main_<lang>.dict` (19 present incl. bn;
  missing hi/as/ne/mr/ur/pa/gu/ta/te/ml/kn/or). `DictionaryFactory.createMainDictionaryCollection`
  picks best locale match per type from assets/cache; `BinaryDictionary` (native, format v402/403)
  reads them. Files <1024 bytes or with unparseable headers are deleted on load.
- Missing-dict prompt: `SuggestionStripView` shows a download prompt when
  `isMainDictionaryMissing()` (DictionaryUtils) — true here because no asset matches AND
  `dictionaries_in_dict_repo.csv` lists a downloadable `main_<lang>` for all 12.
  `LanguageScreen` shows `MissingDictionaryDialog` on enabling such a subtype.
- Phonetic suggestions already work without a binary dict: `InputLogic.phoneticSuggestedWords`
  puts `PhoneticInputManager.candidates()` (authored pack dictionary + rules) on the strip.
  Missing were: prefix completions, and freedom from the missing-dict prompt/dialog.

## Binary generation feasibility: NOT in this VM, honestly
No Java/JDK/kotlinc in the VM; the repo's `latin/makedict/` package is header/format
classes only (no writer, no main); AOSP `dicttool` is not vendored. Writing a v403
binary writer from scratch in Python is possible in principle but unverifiable here
(no native reader to test against) — a subtly wrong binary would be deleted or crash
the loader, so it is not shipped. Path: `build_dicts.py` regenerates wordlists anywhere;
on a machine with a JDK + AOSP dicttool.jar it runs, per language:
`java -jar dicttool.jar makedict -s docs/dicts/wordlists/main_<lang>.combined -d app/src/main/assets/dicts/main_<lang>.dict`
(verify flags via `makedict -h` first; device-smoke before shipping).

## Wordlists
`wordlists/main_<lang>.combined` — AOSP combined format, generated ONLY from our
authored pack dictionaries (native forms; no external wordlist consulted).
Frequency heuristic: linear 240→40 by authored dictionary order (common words
authored first), +20 (cap 255) for alias targets, duplicates keep max.
644–977 words/language, 10,656 total. This is a starter dictionary, far smaller
than main_bn.dict (2.96 MB) — coverage grows by authoring, not copying.

## Interim suggestion source (ships now)
`PackSuggestionProvider` (pure Kotlin): roman-prefix completions from the authored
pack dictionary + aliases, ranked by authored order, appended after exact candidates
in `InputLogic.phoneticSuggestedWords`. Missing-dict prompt (strip) and dialog
(language settings) are suppressed on phonetic subtypes only — native-script
subtypes of the same locale still prompt, correctly. When binary dicts land, the
provider remains the roman-prefix layer a native dictionary cannot provide.
