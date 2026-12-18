# TypeMova Phase 3 — Smart Clipboard Core

Pure-Kotlin core (no Android imports) in package
`app.typemova.keyboard.clipboard`, staged under `phase3/` mirroring repo
paths. The Android layer (clipboard listener, Room storage, Compose UI,
Intent dispatch) is a later slice; this core only decides and describes.

## Files

| File | Role |
| --- | --- |
| `ClipClassifier.kt` | `ClipType`, whole-clip `classify()`, embedded `entities()`, `extractOtp()`, `parseDateMillis()` |
| `SmartClipPolicy.kt` | store/expiry/filter policy (`ClipFilter`) |
| `EntityActions.kt` | pure action descriptors (`tel:`, `wa.me`, `mailto:`, `geo:`, calendar, paste-OTP) |
| `SnippetSearch.kt` | unified pin/expander/reply search |
| `SmartClipboardTest.kt` | JUnit4 acceptance (lock-step with the Python mirror) |
| `docs/clipboard/tests/` | Python mirror + runner — executable spec without a JDK |

## Classification priority

`IMAGE > OTP > LINK/EMAIL/PHONE (whole clip) > DATE > ADDRESS > TEXT`.
`entities()` separately finds embedded link/email/phone/date/OTP inside
longer text, non-overlapping, in document order.

## Heuristics (labelled limits)

- **OTP standalone** is exactly `^\d{4,8}$` on the trimmed clip. A bare year
  (`2026`) or bare 4–8 digit amount is OTP by this rule — unresolvable from
  digits alone, and it matches pre-existing behaviour. Prices with
  currency/decimals and phone numbers (9+ digits or `+`-prefixed) never match.
- **OTP embedded** needs a keyword (`otp`, `code`, `verification`, `verify`,
  `pin`, `passcode`, `one-time`, `2fa`, `auth`) within 40 chars before / 20
  after a 4–8 digit run that is not part of a longer number, so order
  numbers and phone numbers in prose stay out. Extraction returns digits only.
- **Phone**: BD mobile `01[3-9]xxxxxxxx`, `+` international 7–15 digits, or a
  plain 9–15 digit run; separators `space - ( )` tolerated. Short runs
  (≤8 digits) are never phone. `wa.me` links add `880` for BD local numbers;
  other local numbers lack a country code (documented limit).
- **Date**: `yyyy-MM-dd`, `dd/MM/yyyy`, `dd-MM-yyyy`, `d MMM yyyy`,
  `MMM d, yyyy`, `MMMM d, yyyy` (English month names), strict validation,
  UTC midnight epoch millis. minSdk is 23, so `java.time` (API 26+) is not
  used — `SimpleDateFormat`/`Calendar`-era APIs only.
- **Address** is conservative: a street-word (`road`, `house`, `flat`,
  `thana`, …) plus digits/letters, or ≥3 comma segments containing a digit.
  It will miss rural addresses and may flag comma-heavy lists with digits.

## Expiry / storage policy

- Never store: incognito, password-field, or OS sensitive-flagged clips.
- OTP clips stored only when the caller passes `storeOtp = true`.
- OTP and sensitive clips expire 5 minutes after capture **even if pinned** —
  a pin must never immortalise a one-time code.
- Ordinary pinned clips never expire under this policy; unpinned retention
  caps belong to the storage layer.

## Snippets & the `reply:` convention

Pins, expander entries, and canned replies share one search
(title-prefix > title-contains > body-contains, case-insensitive, stable).
An expander trigger starting with `reply:` (e.g. `reply:thanks`) is a canned
reply; `effectiveKind()`/`displayTitle()` apply the convention so storage
needs no schema change, and search matches the stripped trigger too.

## Phase 3.5 — folders, settings, i18n labels, second entity action

- **Folders (DB v3):** `CLIPBOARD_FOLDERS` table + nullable `CLIPBOARD.FOLDER_ID`
  + index, additive-only migration planned by pure `FolderMigration`
  (unit-tested statements; `SQLiteOpenHelper` transaction; no clip row
  rewritten, existing clips read as unfiled). Downgrade keeps the v3 schema —
  older builds query explicit columns and ignore the extra table/column, so
  no crash and no data loss; re-upgrade statements are idempotent. Folder
  chips: All / Pinned / Unfiled / user folders / New; long-press a folder
  chip to rename/delete (delete unfiles clips, never deletes them); long-press
  a clip → Folder to file/unfile/create. Folder-name typing reuses the panel
  edit strip (an EditText dialog cannot receive keys from our own IME).
  Backup restore recreates folders and remaps ids; old backups restore as before.
- **Settings:** sensitive-skip toggle already existed (Phase 3); added
  `,,` snippets toggle and one-time-code expiry choice (1/5/15 min, default 5,
  sanitized in `SmartClipPolicy`). OTP expiry still applies even when pinned;
  sensitive-flag expiry stays fixed at 5 minutes. Ordinary pins never expire.
- **i18n:** filter/folder chip labels and entity-action pill labels now come
  from string resources (English source; translations TODO).
- **Second entity action:** pill shows up to two actions (Call + WhatsApp).
- Snippets show in the All folder view only. Folder + type + search filters combine.
