# Batch E — accessibility + robustness audit

Scope: our surfaces only (phonetic strip, clipboard panel, writing preview
strip, settings we added/touched, GIF plugin settings/service). Upstream
keyboard-core accessibility (key delegate, touch exploration) was read for
context, not re-audited. Method: source audit at main `3a31693`; no JDK or
device in this environment, so every fix is code-level and **TalkBack /
large-text / RTL still need a phone pass** before claiming compliance.

## 1. TalkBack / contentDescription findings → fixes staged

| Surface | Finding | Fix |
|---|---|---|
| Phonetic strip | Candidate announced native word only; roman typed form inaudible | `SuggestedWordInfo.mAccessibilityLabel` (new, never committed/displayed); `InputLogic.phoneticSuggestedWords` sets "native, typed roman"; strip helper prefers it |
| Phonetic strip | Clickable TextView, no button role, not focusable | Button role delegate + `isFocusable` on strip word views |
| Clipboard filter/folder chips | ~28dp TextViews, no role, selected state colour-only, folder long-press undiscoverable | 48dp min target, button role, `isSelected` + stateDescription, folder chip label gains "long press for options", unselected alpha 0.65→0.85 (contrast) |
| Clip cards | No merged label; children were separate stops, pin icon carried wrong "pinned first" label; pinned/selected/type unannounced; OTP read aloud in full | One merged label per card (pinned/selected/type/text≤200/long-press hint), children `IMPORTANT_FOR_ACCESSIBILITY_NO`, OTP masked to last 2 digits (tap still pastes), selected stateDescription |
| Snippet/reply cards | Label was title only; kind and inserted body inaudible | "Saved reply/Snippet: title. body≤200", button role |
| Pinned header | Fold state was a ▶/▼ glyph only | Label + stateDescription "Pinned clips, N, Expanded/Collapsed", button role |
| Action pill | Folder/entity TextViews no role; all targets 42dp | Button role; layout 42dp→48dp |
| Selection mode | Count changes silent | Count is a polite live region; pin/select-all labels already updated in code (kept) |
| Writing preview | Appeared silently; title not a heading; disclosure truncated at 2 lines (privacy text!) | Polite live region, accessibility heading, disclosure 4 lines, chips 40dp→48dp |
| Learned words | Every delete button announced just "Delete" | "Delete learned word X"; current sort marked ✓ in menu |
| GIF plugin settings | Hint-only fields, px padding, no scroll, key visible as plain text | Visible labels + `labelFor`, password input type, dp padding, ScrollView, 48dp targets |

Already good (kept, verified in source): writing Apply/Discard are real
48dp Buttons with labels; clipboard selection/pill icon buttons carry
labels that update with state; empty suggestion slots announce
"empty suggestion" under touch exploration; settings switches/list
preferences use the shared Compose preference components (role/state from
Material3).

## 2. Large text / touch targets

- Fixed: chips/pill/writing chips to 48dp (above). Chip rows grow the
  clipboard panel ~20dp/row — honest cost, noted in code.
- Suggestion strip height is 40dp portrait / 36dp landscape
  (`res/values/config.xml`, `values-land`) and toolbar edge keys 36dp —
  **below 48dp**. This is upstream strip geometry shared by every subtype;
  resizing it changes keyboard height for all users and needs a design +
  device decision, so Batch E flags it instead of silently changing it.
  Recommendation: owner decision — 48dp strip (taller keyboard) vs
  documented exception (strip words are wide targets; height is the miss).
- Clip card text scales with system font × clipboard font-scale setting
  (0.5–1.5); 4-line ellipsize at large text truncates sooner — the merged
  TalkBack label still carries 200 chars.
- Writing result ellipsizes at 4 lines by design; preview text handed to
  layout/TalkBack is now capped at 4,000 chars (Apply inserts full text).
- Plugin settings now scroll; learned-words rows wrap (no fixed heights).

## 3. RTL (Urdu) strip check

Chain verified: subtype `ur_PK` → `ScriptUtils.script()` = Arab →
`isRtlSubtype` → `LatinIME` calls `setSuggestions(…, isRtl)` /
`setRtl(…)`. **Bug found:** `SuggestionStripView.setRtl` only applied RTL
when variable-toolbar-direction was on; with it off — or toolbar hidden,
which forces it false — it used `LAYOUT_DIRECTION_LOCALE` (LTR on an
English phone) and left the `direction` field stale from the previous
subtype. Urdu candidates would lay out LTR with wrong toolbar animation
direction. Fix staged: RTL subtype always wins; `direction` always set.
Also: each candidate view gets `TEXT_DIRECTION_FIRST_STRONG` (Urdu word
RTL, roman alternate LTR, in the same strip), and the writing diff line
wraps removed/added parts in bidi isolates (U+2068/U+2069).
Engine side was already correct: logical-order output, no reversal,
Urdu punctuation mapping; device check of composing underline/cursor in
host apps remains owed (already noted in `InputLogic`).

## 4. Crash guards (nulls / corrupt data / huge input)

Pure-core bounds, all with JUnit + mirror coverage
(`RobustnessGuardTest`, `RobustnessParsingTest`,
`docs/robustness/tests/run_tests.py` — 53 PASS):

- Phonetic: roman >96 chars stays verbatim (preview==commit preserved);
  one-entry memo (preview/strip/commit transliterate once per keystroke);
  corrupt pack (short digit table, missing `ng` sign) falls back instead
  of `getValue`/index crash; session buffer capped 128; abjad consonant
  lookup is a precomputed set, not a per-token collection scan.
- Clipboard: `classify` bounded to 4,096 chars (whole-clip types are
  short by definition; address heuristic runs on the head), `extractOtp`
  bounded head scan, `entities` scans ≤16,384 chars, ≤64 entities, linear
  overlap resolution (was O(n²) `kept.none`), phone/date reject >32 chars
  before regex, snippet body scan ≤4,096 without lowercase copy, folder
  name regex input bounded, maps query ≤512 chars, expiry uses saturating
  add (corrupt timestamp cannot wrap), adapter stale-position guards
  (`getOrNull`), missing image file clears recycled bitmap/label.
- Writing: rule fixer refuses >20,000 chars unchanged (no partial edit),
  parser rejects >200,000-char provider responses as `too-large`, diff
  summary copies capped 512, OTP guard scan bounded 8,192 (residual: code
  buried past the bound in a huge document; password/incognito blocks
  still apply), preview display capped 4,000.
- GIF plugin (exported surfaces = untrusted input): **caller signer check**
  on the engine service and thumbnail provider — previously any app could
  bind and read the user's BYOK key via `getCredential`; downloads are
  https-only, private/loopback host literals rejected, timeouts set,
  streamed to disk with caps (media 25 MB, thumbs 5 MB) instead of
  `readBytes()` into RAM; provider JSON read capped 2M chars, conversion
  depth-capped, items ≤100, dims clamped 1–4096, non-https media URLs
  dropped; pagination/limit/query clamped.
- Learned words: sort memoized; delete write moved off main thread.

Residual risks (labelled): DNS-rebinding to a public hostname resolving
private (needs resolve-and-pin to fully close); debug keyboard + debug
plugin must share a signing key or GIF fails with ERR_DENIED (loud, by
design — verify in the device pass); bounded scans can miss matches past
the bound in huge clips/documents (trade-off documented at each site).

## 5. Main-thread heavy-work audit

| Path | Before | Batch E |
|---|---|---|
| Phonetic per keystroke | preview + candidates + commit each transliterated | memo: once per buffer; >96-char token verbatim |
| Clipboard refresh / type filter / expiry sweep | `classify` regexes over every clip's full text | classify bounded 4,096 chars/clip |
| Clipboard search keystroke | `contains` over full clip text | head scan 8,192 chars/clip |
| Clip card bind | label absent; image decode already IO | label uses bounded OTP check only |
| Writing rule fix | 10 regex passes over up to ~120k chars (readAiInput 60k×2) on callback thread | >20k refused unchanged; parser/diff/preview caps |
| Learned words | sort every recomposition; delete flush on main | memoized sort; IO delete |
| Plugin settings | cache `walkTopDown` + `deleteRecursively` on main | background thread |
| GIF fetch/thumbs | unbounded `readBytes`, no timeouts, any scheme | capped streaming https download |
| Already correct | adapter image decode on IO; GIF service IO pool (3); learned-words load on IO; AI async + cancel | kept |

Still main-thread by design (bounded, noted): snippet load on panel open
(upstream prefs read), folder chip rebuild, `WritingLanguage.detect`
linear scan of the AI input (cheap loop, ≤120k).

## 6. Verification status

- Python mirrors: phonetic 18,447, clipboard 69+120, writing 131, GIF 17,
  Batch E robustness 53 — all PASS (2026-12-20, against staged sources for
  the new mirror; existing mirrors unchanged).
- Kotlin: **not compiled locally** (no JDK in VM). CI unit tests
  (`app.typemova.keyboard.*`, plugin tests) + assemble are the gate, same
  as prior phases. New JUnit: 15 + 3 tests.
- Device-owed: TalkBack pass (strip, chips, cards, preview), 2× font
  scale pass, Urdu RTL strip + composing cursor, GIF signer check with
  real debug/release keys, floor-device jank check with chip height growth.
