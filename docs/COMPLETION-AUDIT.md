# TypeMova completion audit (Batch E)

Audited 2026-12-20 against repo main `3a31693` (Wave-2 batch 4). The task
brief said `308902a`; the clone HEAD is `3a31693`, and this audit uses the
clone as truth. Blueprint: **LeanType body + Banglu engine + Gboard speed +
Grammarly brain**. Status words are strict:

- **Shipped** = code wired into the product path + tests, CI-gated.
- **Partial** = real code, but a named piece (UI wiring, device proof, live
  provider proof, owning a dependency) is missing.
- **Deferred** = not built; reason stated. Nothing below is called shipped
  on the strength of a doc alone.

Evidence is file paths in this repo. "Device-owed" means no real-phone
verification exists in this environment (no JDK/device here; CI + Python
mirrors are the local proof, per prior phases).

## 1. Body (LeanType/HeliBoard foundation)

| Feature | Status | Evidence |
|---|---|---|
| Fork + rebrand, app id `app.typemova.keyboard`, v0.1.0 | Shipped | `app/build.gradle.kts`, `README.md`, `NOTICE.md` |
| Standard + Offline flavours; Offline has no INTERNET permission | Shipped | `app/src/standard/AndroidManifest.xml` (only INTERNET declaration), flavour block in `app/build.gradle.kts` |
| Layouts, themes, toolbar, gesture typing (non-phonetic), voice, handwriting, translation, CJK, math, text expander | Shipped (upstream) | `app/src/main/java/helium314/keyboard/…`, `docs/FEATURES.md` (upstream guide, still LeanType-branded — see §7) |
| Settings search, first-run wizard | Shipped (upstream) | `settings/SearchScreen.kt`, `settings/WelcomeWizard.kt`, `settings/SettingsContainer.kt` |
| Backup/export/import (incl. clipboard folders remap) | Shipped | `settings/preferences/BackupRestorePreference.kt`, `docs/clipboard/README.md` |
| Learned words: view/search/sort/delete single + clear all | Shipped | `settings/screens/LearnedWordsScreen.kt`, `latin/DictionaryFacilitatorImpl.kt` (`getLearnedWords`/`removeLearnedWord`) |
| Incognito pauses learning + clipboard | Shipped | `latin/ClipboardHistoryManager.kt`, writing guard §4 |
| CI: unit tests + Standard/Offline debug APKs + GIF plugin APK | Shipped | `.github/workflows/build-debug-apk.yml`, `build-gif-plugin.yml` |

## 2. Banglu engine (phonetic)

| Feature | Status | Evidence |
|---|---|---|
| Language-generic engine (Indic virama/matra + Urdu arabic-abjad-v1), WYSIWYG preview==commit | Shipped | `app/typemova/keyboard/phonetic/PhoneticEngine.kt`, `PhoneticInputManager.kt` |
| 13 packs: Kothon Bangla, Hindi, Assamese, Nepali, Marathi, Urdu, Punjabi, Gujarati, Tamil, Telugu, Malayalam, Kannada, Odia | Shipped | `docs/phonetic/packs/*.json` (13), generated `*Pack.kt` (13), 13 `PhoneticPack=` subtypes in `res/xml/method.xml` |
| Dictionary/alias/English-guard per pack | Shipped | pack JSON: dictionary 646–1,201 words/pack, aliases 61–258, guard 440–472 (counted 2026-12-20) |
| Candidates in strip, native digits, mixed Bangla–English, দাঁড়ি/punctuation per pack | Shipped | `latin/inputlogic/InputLogic.kt` (`phoneticSuggestedWords`, `composingDisplayText`), engine `transliterateText` |
| Test proof | Shipped | Python mirror 18,447 PASS / 0 FAIL (run 2026-12-20); JUnit `PhoneticEngineTest` (5) + `PhoneticInputManagerTest` (7) in CI |
| Urdu RTL strip | Partial → fixed in Batch E, device-owed | subtype `ur_PK` + `ScriptUtils.isScriptRtl`; strip layout-direction bug fixed in Batch E (see `docs/ACCESSIBILITY-ROBUSTNESS-AUDIT.md`); composing underline/cursor in host apps still needs a phone |
| Gesture typing on phonetic subtypes | Deferred (owner decision, v1) | disabled in `InputLogic.kt` / `LatinIME.kt` |
| Next-word prediction / learned-word boosting for phonetic | Partial | learned words exist for dictionary subtypes; phonetic candidates are engine-only (no personalization ranking yet) |
| Wave-3 packs, community pack format | Partial | `docs/phonetic/PACK-FORMAT.md` + generator exist; no community submission flow |

## 3. Gboard speed (everyday tools)

| Feature | Status | Evidence |
|---|---|---|
| Smart clipboard: classify (text/link/email/phone/OTP/address/date/image), type filter chips | Shipped | `app/typemova/keyboard/clipboard/ClipClassifier.kt`, `ClipboardAdapter.kt`, `ClipboardHistoryView.kt` |
| Pins never expire; folders (All/Pinned/Unfiled/user/New, rename/delete, move-to-folder) | Shipped | `ClipFolders.kt` (DB v3 additive migration), panel chips + action pill |
| OTP: detect, masked paste chip, one-tap paste, auto-delete after paste, expiry 1/5/15 min even when pinned | Shipped | `SmartClipPolicy.kt`, `ClipboardHistoryManager.kt`, `PreferencesScreen.kt` OTP setting |
| Sensitive/incognito/password clips never stored | Shipped | `SmartClipPolicy.shouldStore`, `ClipboardHistoryManager.kt` |
| Entity actions (call/WhatsApp/link/email/maps/calendar/paste-code), up to 2 in pill | Shipped | `EntityActions.kt`, `ClipboardHistoryView.kt` |
| Unified Snippets: pins + expander + `reply:` saved replies, one search, `,,` opener | Shipped | `SnippetSearch.kt`, `ClipboardAdapter.loadSnippets`, `PreferencesScreen.kt` |
| Clipboard tests | Shipped | mirrors 69 + 120 PASS (2026-12-20); JUnit `SmartClipboardTest` (14) + `ClipFoldersTest` (23) |
| GIF plugin (own app): KLIPY+GIPHY BYOK, search/trending/stickers/memes/animated-emoji kinds, cache cap + clear, key settings | Partial | `plugin/` (service, clients, parsing, thumb provider); **live provider calls unverified** (no user key here), release-cert pinning + 2 GB device test owed (`docs/gif/README.md`) |
| GIF favourites / recents | Partial | recents upstream; `GifFavourites.kt` core + tests exist but **no panel wiring found** in `app/src/main` (grep 2026-12-20) |
| Emoji search seed (240 emoji, 968 Banglish/Bangla/Hindi terms) + kaomoji (69) | Partial | `app/typemova/keyboard/emoji/EmojiSearchSeed.kt`, `KaomojiSeed.kt` + tests/mirror (6,314 checks); **no UI wiring found** — data only today |
| Sticker packs in plugin | Partial | kinds declared; `listPacks`/`getPack` return honest empty (V2) in `GifEngineService.kt` |
| Screenshot suggestion + screenshot/camera OCR | Partial (upstream) | `latin/ocr/` (camera, pipeline, screenshot helper, plugin loader with `PluginTrust`); OCR engine is a **downloaded LeanBitLab plugin**, default script `latin` — Bangla-script OCR coverage is **not proven** and must be verified before claiming it |
| Sticker mashups (Emoji-Kitchen-style) | Deferred | assessed below |

### Sticker mashups — honest assessment

Not buildable *well* in this batch, deferred to V2. What exists: sticker
kinds in the GIF contract and provider stickers. What a mashup needs:
(1) a two-emoji/sticker picker UI inside the panel, (2) a local compose
pipeline (Canvas overlay/split, transparent background, 512×512 WebP for
WhatsApp-spec stickers), (3) licensed emoji artwork — rendering the system
emoji font to bitmap is device-dependent and inconsistent; bundling an
open emoji set (e.g. Noto Emoji, OFL) adds megabytes against the floor
budget, and Google's Emoji Kitchen combinations/artwork are proprietary
and cannot be copied, (4) `commitContent` insertion + fallback per host
app, (5) device verification of all of it. A cheap half-version (two
system-emoji bitmaps overlapped) would look broken on exactly the low-end
phones we target. Recommendation: V2, open-artwork pack downloaded
on demand (plugin pattern), compose on-device, no server.

### Screenshot OCR chip — honest assessment

The chip largely **already exists upstream**: recent-screenshot suggestion
plus an OCR action backed by a downloadable plugin (`latin/ocr/`,
`docs/FEATURES.md` §14/§24). Remaining TypeMova work is ownership and
coverage, not invention: own/replace the OCR plugin (same pattern as the
GIF plugin), verify which scripts it truly recognizes (Bangla above all —
do not claim it until a Bangla screenshot round-trips on a phone), and
confirm the pill's TalkBack labels. Until then: Partial.

## 4. Grammarly brain (writing layer)

| Feature | Status | Evidence |
|---|---|---|
| Preview-before-apply strip (Apply/Discard, diff line, style chips) | Shipped | `app/typemova/keyboard/writing/WritingPreviewStripView.kt`, `KeyboardSwitcher.showWritingPreview`, `InputLogic.showWritingResultPreview` |
| Formal/Friendly/Short/Confident/Tone chips, strict prompt contracts, EN/BN/HI script preservation | Shipped | `WritingAction.kt`, `WritingLanguage.kt` |
| Privacy guard: password/OTP-like/incognito block before dispatch; provider disclosure on preview | Shipped | `WritingPrivacyGuard.kt`, `InputLogic.writingPrivacyAllows` |
| Defensive response parsing (fences/preambles/quotes, cut-off rejection, tone/synonym structure) | Shipped | `WritingResponseParser.kt` |
| Rule-based on-device fixer (161 typos + contractions, double words, danda spacing), labelled no-AI fallback | Shipped | `RuleBasedFixer.kt`, `InputLogic.handleWritingRuleFix` |
| BYOK cloud (Gemini/Groq/OpenAI-compatible) + offline GGUF plugin path | Partial | upstream `ProofreadHelper`/`ProofreadService`; **live AI calls unverified** here; offline plugin/models still LeanBitLab-supplied; rule fixer not offered when no key configured (known gap, `docs/writing/README.md`) |
| Synonyms + Elaborate actions | Partial | core prompts/parser shipped; **no chip/entry point reaches them** |
| Writing tests | Shipped | mirror 131 PASS (2026-12-20); JUnit `WritingCoreTest` (25) |
| Multilingual writing beyond EN/BN/HI, translate-as-you-type | Deferred | translate key exists; per-keystroke translation deliberately rejected (privacy) |

## 5. Store / release readiness

| Item | Status | Evidence |
|---|---|---|
| Fastlane listing EN/BN/HI (+ inherited locales), privacy policy, F-Droid metadata draft, release plan + v0.1.0 notes, donations doc, trademark brief | Shipped (docs) | `fastlane/metadata/`, `docs/PRIVACY.md`, `docs/fdroid/`, `docs/release/`, `docs/DONATIONS.md`, `docs/legal/TRADEMARK-BRIEF.md` |
| Real screenshots | Partial | `docs/store/SCREENSHOT-PLAN.md` exists; README says none published yet, but `fastlane/.../phoneScreenshots/` contains 9 PNGs — **verify they are TypeMova captures, not inherited LeanType shots, before any store submission** |
| Signed release APKs, GitHub Release, F-Droid submission, Play listing | Deferred (owner gates) | keystore/secrets, device test, trademark filing, Play $25 — `docs/release/RELEASE-PLAN.md` |
| Accessibility basics | Partial → Batch E fixes staged, device-owed | `docs/ACCESSIBILITY-ROBUSTNESS-AUDIT.md` |
| 2 GB floor test (typing, clipboard 500 clips, GIF panel, OTP, incognito) | Partial | designed for it, **not yet proven on a floor device** |

## 6. Numbers (counted 2026-12-20)

- Phonetic packs: 13; dictionary words across packs ≈ 11,895.
- Our pure cores: clipboard 598 lines, writing 945, phonetic engine+manager+pack 433 (packs are generated data, ~15.5k lines).
- Tests: mirrors 18,447 + 69 + 120 + 131 + 17 PASS, emoji seed 6,314 checks; JUnit in our packages: 91 `@Test` (phonetic 12, clipboard 37, writing 25, emoji 15, gif 2) + plugin 5, before Batch E additions.
- Version 0.1.0, versionCode 1, minSdk 23, targetSdk 35.

## 7. Known honesty gaps to close before public claims

1. `docs/FEATURES.md` is still the upstream LeanType guide (branding and
   feature claims are LeanType's). Rewrite or clearly mark inherited.
2. README feature table lists only Bangla+Hindi phonetic; 11 more packs
   shipped since. Update before release.
3. Emoji seed, kaomoji, GIF favourites: data/core without UI wiring —
   do not list as user features until wired.
4. GIF + AI live paths unverified without user keys; OCR Bangla unverified.
5. Fastlane screenshots provenance (above).
6. No floor-device or TalkBack-on-phone proof yet; Batch E is code-level.
