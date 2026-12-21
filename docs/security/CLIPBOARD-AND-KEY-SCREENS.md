# Clipboard capture + key screens — security queue 5 (2026-12-21)

Audit findings M6, M7, M8, M9. Base `acba73c`. All claims below were
verified in source before editing; line references are to that base.

## What was wrong (proven in source)

- **M7 capture narrower than policy.** `SmartClipPolicy.shouldStore`
  existed and was unit-tested, but no production code called it.
  `ClipboardHistoryManager.fetchPrimaryClip` (base :461-462) skipped a
  clip only when the skip-sensitive setting was on **and** the clip had
  no image **and** it was IS_SENSITIVE-flagged or a bare 4–8 digit code
  (`isOneTimeCode`, standalone regex). Consequences: an OTP embedded in
  a sentence ("Your OTP is 483920") was stored; a sensitive-flagged
  **image** clip was stored (and copied into `filesDir/clipboard_images`
  before any check); the screenshot harvest (:198-231) matched any
  recent image under `Pictures/` or `DCIM/`, not just screenshots, and
  re-stored the same screenshot on every scan, refreshing its timestamp.
- **M8 dismissed clip plaintext.** Dismissing the paste suggestion wrote
  the full clip text to `last_dismissed_clipboard_text` prefs (:796),
  kept indefinitely and exported in backups (CLIPBOARD category).
- **M9 expiry sweep-only.** Expired OTPs were deleted only on input-view
  start (:326) and panel prepare (:617). No timer. A sensitive non-OTP
  clip stored while the skip setting was off carries no persisted
  sensitive flag (the clipboard table has no such column), so if pinned
  it never expired.
- **M6 key fields unmasked, no FLAG_SECURE anywhere** (grep: zero hits).
  Core AI key dialogs (AdvancedScreen Gemini/Groq/Hugging Face), the
  setup wizard key fields (via TextInputPreference → TextInputDialog,
  which also held the value in `rememberSaveable` — i.e. saved-instance
  state), and the GIF settings key field all showed keys in clear text.
  Already good, verified: backup passphrase fields were masked
  (queue 3) and the GIF plugin's KeySettingsActivity fields already
  used password input type — both lacked only the secure window.

## What queue 5 does

### Capture gate (M7)
`SmartClipPolicy.shouldStore` is now the single production gate, called
via `ClipboardHistoryManager.captureAllowed` from every history write:
copied text, copied image, screenshot harvest, screenshot suggestion.
The user's "Don't keep passwords and codes" setting (default on) maps
to `skipSensitive = setting, storeOtp = !setting`:

| Clip | Setting ON (default) | Setting OFF (explicit opt-in) |
|---|---|---|
| Incognito | never stored | never stored |
| IS_SENSITIVE text or image | skipped | stored |
| Bare OTP `483920` | skipped | stored, expires |
| Embedded OTP "Your OTP is 483920" | skipped | stored, expires |
| Ordinary text / image | stored | stored |
| Blank text, no image | skipped | skipped |

The image gate runs **before** the image is copied into app storage.
Screenshot harvest now matches screenshots only (name/path containing
"Screenshot(s)"; bare `Pictures/`/`DCIM/` no longer qualifies), stores
only a newly seen screenshot, and goes through the same gate. It stays
behind its existing opt-ins: suggest-screenshots is off by default,
needs the media permission, history on, not incognito, < 5 minutes old.

### Dismissed clip hash-only (M8)
Only `SHA-256("typemova-dismissed-v1:" + text)` hex is persisted
(`last_dismissed_clipboard_hash`). A legacy plaintext marker is
converted to its hash and deleted on first read. The legacy key is in
`neverRestoredKeys`, so it is never exported or restored; the hash
travels only under the CLIPBOARD backup category.

### Expiry timer (M9)
After every sweep, `SmartClipPolicy.nextSweepDelayMillis` computes the
next expiry among stored clips and a main-thread timer is armed for
that moment (minimum 1 s), so an OTP kept under the opt-in is deleted
on time while the keyboard is open — pinned or not, embedded or bare
(classify is embedded-aware). Storing a clip re-arms it.

### Masked fields + FLAG_SECURE (M6)
- `TextInputDialog(isSecret = true)`: password transformation with a
  Show/Hide toggle (EN/BN/HI), password keyboard type, value in plain
  `remember` (never saved-instance state), dialog window
  `SecureFlagPolicy.SecureOn` (FLAG_SECURE: no screenshots, recording,
  or recents thumbnail). Used by the three core AI key dialogs and,
  via `TextInputPreference(isSecret)`, the three wizard key fields.
- GIF settings key field: same masking/toggle; its dialog is SecureOn.
- Backup passphrase dialog: SecureOn (fields were already masked).
- GIF plugin `KeySettingsActivity`: whole window `FLAG_SECURE`
  (fields already password-type).

## Honest limits

- **No DB schema change.** The clipboard table still has no sensitive
  flag column. A sensitive non-OTP clip stored while the skip setting
  was off (or by an older version) and then pinned still does not
  expire; OTPs (bare/embedded) always do. Adding the column is a
  migration decision for a later queue.
- **Timer runs while the keyboard is open.** Hiding the keyboard
  cancels pending callbacks (existing cleanup); a code expiring while
  hidden is deleted at the next input-view start / panel open, before
  it can be shown. It is never displayed past expiry in the panel
  because panel prepare sweeps first.
- **Dismissed hash is unsalted.** It stops readable disclosure in
  prefs/backups; a short code could still be guessed offline by
  someone who already holds the prefs file. It is not encryption.
- **Embedded-OTP detection is heuristic** (keyword near a 4–8 digit
  run, bounded scan — see ClipClassifier). A code with no keyword
  nearby in prose is kept as ordinary text; order numbers with an OTP
  keyword nearby may be skipped. Pasting always works either way.
- **Screenshot content is not inspected.** With suggest-screenshots
  opted in, a fresh screenshot is copied to history without OCR
  checking what it shows. Narrowing the match and the opt-ins bound
  this; content inspection is not attempted.
- **Custom endpoint field is not masked** (it is a URL, not a key
  field); a key pasted into a URL there would be visible. Keys belong
  in the key fields.
- Device verification (screenshot actually blocked, timer firing on a
  real phone) is unverified until the owner phone test. CI/unit proof
  only.

## Tests

- `SmartClipCaptureTest` (Kotlin): capture matrix, hash vectors,
  timer-delay numbers.
- `docs/security/tests/mirror_test_queue5.py`: Python mirror of the
  same logic + static wiring checks (shouldStore called in production,
  hash-only dismissed write, isSecret ×6, SecureOn/FLAG_SECURE sites,
  EN/BN/HI strings, audit markers clean).
