# TypeMova setup wizard + first run (Batch A)

## Seam map — what already existed (verified in repo @ 3a31693)

There was no LeanType "SetupWizard" class; the inherited first-run flow is:

| Seam | Where | Behaviour before Batch A |
|---|---|---|
| Launcher entry | `AndroidManifest.xml` → `SettingsActivity` (MAIN/LAUNCHER; `SettingsActivity2` duplicate for old Android) | App icon opens Settings; wizard overlays it |
| Auto-show gate | `SettingsActivity.onCreate` | Shows `WelcomeWizard` when not launched from IME, `setup_wizard_dismissed` pref is false, and IME is not enabled **or** not current; `open_setup_wizard` intent extra / `reopenWelcomeWizard()` force-shows |
| Wizard pages | `settings/WelcomeWizard.kt` (855 lines, Compose Material3) | 0 welcome features → 1 enable (deep link `Settings.ACTION_INPUT_METHOD_SETTINGS`, result launcher) → 2 select default (`imm.showInputMethodPicker()` + 50 ms poll) → 3 languages (enabled list + `MultiListPickerDialog` over **all** subtypes + dictionary downloads) → 4 libraries → 5 appearance → 6 correction → 7 AI/finish |
| Entry step | `determineStep()` in WelcomeWizard | not enabled → 0, enabled not current → 2, current → 3 |
| Skip/finish | callbacks into `SettingsActivity` | Both set `setup_wizard_dismissed=true`; finish also `finish()`es the activity; gesture/AI plugin loads set `requiresRestart` → process exit on any exit path |
| Subtype enabling | `latin/utils/SubtypeSettings.kt` | `getAllAvailableSubtypes()`, `getEnabledSubtypes(fallback)`, `addEnabledSubtype(prefs, subtype)`, `removeEnabledSubtype(ctx, subtype)`; persisted in `enabled_subtypes` pref; Language screen (`screens/LanguageScreen.kt`) toggles the same way |
| Phonetic subtypes | `res/xml/method.xml` | Exactly 13 subtypes carry `PhoneticPack=<id>` extra (bn_BD/kothon … or_IN/odia; Hindi is locale `hi`, layout `qwerty`, others `qwerty_<pack>`) |
| Phonetic engine | `app.typemova.keyboard.phonetic.PhoneticInputManager.forPackId(id)` | Pure transform roman → preview/candidates/commit; WYSIWYG commit; registry covers all 13 ids |
| Preferences | `Context.prefs()` (device-protected) | Same store the wizard now persists resume state in |

Gaps Batch A closes: no explicit privacy promise, phonetic packs buried in
the all-subtypes dialog, no try-it moment, and skip was amnesiac — reopening
restarted from `determineStep()` with no memory of page or picks.

## What Batch A adds

New package `app.typemova.keyboard.setup`:

- **`SetupStateMachine.kt`** — pure-Kotlin flow core (no Android imports).
  9 steps: WELCOME (welcome + privacy promise) → ENABLE (system settings
  deep link) → SELECT (default keyboard) → LANGUAGES (13 phonetic packs
  first) → DEMO (try your first word) → LIBRARIES → APPEARANCE →
  CORRECTION → FINISH (inherited pages kept). System pages advance only on
  `SystemState` facts, never on Next. Skip keeps the page; reopen resumes
  there, re-validating ENABLE/SELECT against reality; completed reopens
  fresh at the first unsatisfied page. Versioned tolerant `encode/decode`.
- **`SetupLanguages.kt`** — the 13 packs as data: id, English/native name,
  method.xml subtype locale + layout, dictionary-proven example word
  (`kemon → কেমন`, `namaste → नमस्ते`, `vanakkam → வணக்கம்`, …), Urdu RTL flag.
- **`SetupStore.kt`** — persists state in `typemova_setup_state_v1` pref on
  every transition (blocking commit on finish). Complements, not replaces,
  the `setup_wizard_dismissed` auto-show gate: a skipped wizard does not
  nag on every app open; it resumes when reopened from Settings (main
  screen card when IME inactive, About → Setup wizard) or the
  `open_setup_wizard` intent.
- **`SetupLanguagePicker.kt`** — 13 phonetic switches first on the language
  page, matched to subtypes by `PhoneticPack` extra (never locale, which
  would hit native layouts too), same `SubtypeSettings` add/remove as the
  Language screen; last enabled subtype is never removed. Note points to
  native layouts below / Settings → Language & layouts.
- **`SetupDemo.kt`** — roman field + live preview from the real
  `PhoneticInputManager` (the exact InputLogic transform), alternates row,
  pack chips (picked packs, else all 13), tap-to-try example chip, RTL
  preview for Urdu. If TypeMova phonetic is already the active keyboard,
  typing converts in-field — the note says so honestly; the example chip
  always demonstrates conversion.
- **`WelcomeWizard.kt`** (modified, +~95 lines net) — renders machine state,
  feeds events, privacy card on page 0, picker on page 3, demo page 4,
  progress 8 segments, resume banner, finish summary, system-back =
  back-where-allowed else skip-with-resume-point. Restart-on-plugin-load
  behaviour untouched.
- **Strings** — `strings_setup_typemova.xml` in `values`, `values-bn`,
  `values-hi` (16 keys each, authored; other locales fall back to EN).
- **Tests** — `SetupWizardTest.kt`: entry points, system-page guards, full
  walk, back rules, skip/resume/revalidate, pack/demo fallbacks,
  encode/decode + garbage rejection, catalog = 13 unique, every pack
  resolves in the engine registry, every demo example previews exactly as
  shown for all 13 packs.
- **`tools/setup_wizard_check.py`** — Python mirror of the transition table
  (same scenarios) + artifact cross-checks (catalog ↔ method.xml locale/
  layout, examples ↔ pack dictionaries incl. alias resolution, EN/BN/HI
  key + placeholder parity). Runs without a JVM:
  `python3 tools/setup_wizard_check.py` (overlay roots via `--root`).

## Verified vs not

Verified here (Python mirror, real numbers): 50 state-machine assertions;
catalog 13 = method.xml phonetic subtypes 13 with locale+layout match
13/13; demo examples dictionary-proven 13/13; strings en=16 bn=16 hi=16
with key/placeholder parity.

**Not verified:** Kotlin/Compose compilation (no JVM in the build VM — CI
unit tests + build are the proof), on-device behaviour (system-settings
deep link return, input-method picker, subtype toggling, demo field with
TypeMova active, RTL rendering, wide/landscape layout), and Bangla/Hindi
string quality (authored, native review pending). First device pass
should walk: fresh install → enable → select → pick 2 packs → demo both →
skip at libraries → reopen from About → resumes at libraries → finish →
reopen → fresh at languages.
