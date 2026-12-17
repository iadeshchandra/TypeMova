# Phase 2 slice 2 — keyboard integration plan

Slice 1 (this staging) is engine + packs + tests only. Slice 2 wires it into
the keyboard. Findings from the clone at main `6ba6f9b`:

## Integration seam (verified in source)

- **Composing flow:** `latin/inputlogic/InputLogic.kt` (3,883 lines) owns
  composition. `handleNonSeparatorEvent` (~line 1226) feeds events into
  `WordComposer`, then `setComposingTextInternal(getTextWithUnderline(typedWord), 1)`
  shows the composing region; `handleSeparatorEvent` (~line 1530) commits on
  space/separator; `getSuggestedWords` (~line 3216) + `Suggest.kt` feed the
  suggestion strip (`SuggestedWords`/`SuggestedWordInfo`).
- **Existing precedent 1 — combiners:** `event/CombinerChain.kt` runs
  per-event combiners selected by subtype extra `CombiningRules=...`;
  `event/BnKhiproCombiner.kt` (253 lines) already does Bengali phonetic
  combining for the `bn_BD` Khipro subtype in `res/xml/method.xml`
  (qwerty layout + `CombiningRules=bn_khipro`). Our engine is word-level
  with candidates/dictionary, so it should NOT squeeze into the per-event
  combiner; instead follow precedent 2. (Khipro subtype stays untouched.)
- **Existing precedent 2 — CJK:** `latin/cjk/ICjkEngine.kt` +
  `CjkInputManager.kt` + candidate strip: a composition engine producing
  pre-edit text + candidates, selected per language. Phonetic Indic is the
  same shape, in-process and pure Kotlin.
- **Layouts/subtypes:** 85 layout JSONs in `assets/layouts/main/`, including
  `bengali_unijoy/akkhor/inscript/probhat/baishakhi` and
  `hindi/hindi_compact/hindi_phonetic` (native-script layouts). Subtypes are
  declared in `res/xml/method.xml` with `KeyboardLayoutSet=MAIN:<layout>`
  extras. Phonetic typing needs a QWERTY layout + pack selection, like the
  Khipro subtype does.
- **Tests:** `app/src/test` exists, JUnit 4.13.2 already a
  `testImplementation` in `app/build.gradle.kts`. Engine tests drop in as-is.
- **Dictionaries:** existing `DictionaryFacilitator`/dictionary-pack system
  serves native-script suggestion; phonetic pack dictionary is separate data
  (slice 1) and later merges with user-learned words.

## Slice 2 file plan

New (package `app.typemova.keyboard.phonetic`, note app code currently lives
under `helium314.*` — decide: new package is cleaner branding but mixed;
alternative `helium314.keyboard.latin.phonetic` matches tree. Owner/parent
call, one-line change either way):
1. `engine/PhoneticPack.kt`, `PhoneticEngine.kt`, `KothonPack.kt`,
   `HindiPack.kt` → `app/src/main/java/.../phonetic/`
2. `PhoneticInputManager.kt` (new): owns `Session`, maps candidates to
   `SuggestedWords`, exposes preview/commit to InputLogic.
3. `tests/PhoneticEngineTest.kt` → `app/src/test/java/.../phonetic/`

Touched:
4. `latin/inputlogic/InputLogic.kt`: in `handleNonSeparatorEvent`, when the
   active subtype has a phonetic pack, set composing text to engine preview
   instead of raw typed word; in `handleSeparatorEvent`, commit preview
   (WYSIWYG); suggestion strip shows candidates 2..n; picking a candidate
   commits it. Guard autocorrect/capitalization paths for phonetic subtypes.
5. `res/xml/method.xml`: two new subtypes — `bn_BD` "Kothon (phonetic)"
   and `hi_IN` "Hindi (phonetic)", QWERTY layout, extra
   `PhoneticPack=kothon|hindi`, `isAsciiCapable=true`. New subtypeIds,
   label strings in `res/values/strings.xml` (+ locale fallback).
6. Settings: toggle per pack (enable/disable, digits native on/off,
   danda on double-space) in existing settings screens; defaults on.
7. CI: add unit-test step to `build-debug-apk.yml`
   (`./gradlew testStandardDebugUnitTest` before assemble) — workflow file
   edit goes via browser, as before. Acceptance gate: test-word list 100%.

## Risks

- InputLogic is dense with special cases (text expander, emoji search,
  URL detection, batch/gesture input): phonetic branch must be narrow and
  subtype-gated; gesture typing on phonetic subtypes = disable or treat as
  English in v1, decide explicitly.
- Composing-region behavior in web editors (existing belated-update code)
  needs a real-device pass.
- Suggestion strip currently assumes dictionary suggestions; candidate
  plumbing is the main unknown — spike first with candidates 2..n.
- Learned-word feedback (user picks alternate → remember) is Phase 3;
  slice 2 keeps dictionary static.
