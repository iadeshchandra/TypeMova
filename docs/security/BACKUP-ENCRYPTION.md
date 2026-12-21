# Encrypted backup — design and honest limits (queue 3, audit H3)

Status: staged 2026-12-21, not yet pushed. Device backup/restore is
**unverified** until an owner phone test (create encrypted backup,
restore it, wrong-passphrase attempt, plain old ZIP restore).

## What the user sees

- Backup dialog: "Protect backup with a passphrase (recommended)" is
  **on by default**, with a plain-words note (EN/BN/HI). Backup then
  asks for a passphrase twice (masked, minimum 8 characters, mismatch
  and too-short messages inline) and saves `TypeMova_backup_<date>.tmbackup`.
- Turning protection off shows a note in the dialog, and tapping
  Backup opens a warning dialog before anything is written: the file
  is not encrypted, anyone who gets it can read the selected clipboard
  history / typing history / personal dictionary / snippets / settings,
  and API keys too if that category was selected (keys are only ever
  included when the user explicitly opts in, as before). Buttons:
  Cancel / "Save without passphrase". Plain backups stay `.zip`,
  byte-for-byte the old format.
- Restore accepts both `.zip` and `.tmbackup` and auto-detects by file
  header, not by name. Encrypted files ask for the passphrase. A wrong
  passphrase (or a changed/damaged file — encryption cannot tell those
  apart, and the message says so) restores nothing and deletes nothing:
  the first restore pass drains and authenticates the whole file
  before any existing data is touched.

## Cryptography (real, no new dependency)

- AES-256-GCM (`AES/GCM/NoPadding`, 128-bit tag), random 16-byte salt
  and 12-byte IV per file from `SecureRandom`.
- Key: PBKDF2-HMAC-SHA256, **600,000 iterations** (OWASP 2023
  recommendation for HMAC-SHA256), passphrase encoded as UTF-8 so
  Bangla/Hindi passphrases work identically everywhere. Implemented
  directly on `javax.crypto.Mac` because the JCA name
  `PBKDF2WithHmacSHA256` only exists from Android API 26 and the app
  supports API 23, and `PBEKeySpec` does not do UTF-8.
- Argon2 was checked: no Argon2/BouncyCastle/Tink dependency exists in
  the build. Adding a heavy/native dependency was not done silently;
  PBKDF2-600k is the shipped choice. Revisit if a vetted Argon2
  dependency is ever adopted for other reasons.
- Format v1: magic `TMOVABK`, version byte, KDF id byte, iteration
  count (uint32 BE), salt, IV, then ciphertext+tag. The whole header
  is the GCM additional authenticated data, so tampering with version,
  KDF parameters, salt or IV fails authentication. Overhead is
  43-byte header + 16-byte tag = 59 bytes.
- Reading rejects iteration counts above 5,000,000 before deriving, so
  a crafted header cannot hang restore (the header is untrusted until
  the tag verifies).
- Streaming both ways: the ZIP is encrypted/decrypted as a stream, so
  large clipboard-image backups are never held whole in memory and no
  decrypted temp file ever touches storage. Restore decrypts twice
  (authenticate-then-restore, then restore), so key derivation runs
  twice per encrypted restore.
- The passphrase is never stored, logged, put in preferences or
  saved-instance state, or included in error messages. It lives in
  plain `remember` state / a `CharArray` that is wiped after use.
  Honest residue: the Compose text field holds it as a `String` while
  typing, which cannot be wiped; this is the same exposure as any
  password field in the app.

## Verification done

- Python mirror (`docs/security/tests/backup_crypto_mirror_test.py`,
  `cryptography` 51.0.1): **25/25 checks pass** — RFC 7914 PBKDF2
  vectors, AES-256-GCM known vector, round-trips (incl. Bangla
  passphrase, empty payload), wrong/empty passphrase, tamper of tag /
  ciphertext / iterations / salt / IV, truncation, bad version/KDF,
  iteration-DoS header. PBKDF2-600k took 0.59 s on the build VM; a
  low-end phone will be slower (unmeasured).
- Kotlin unit tests (`BackupCryptoTest`, 15 tests) run in CI,
  including decrypting a fixed vector produced by the Python mirror
  and re-encrypting it byte-for-byte — proving the two implementations
  agree. They have **not** been run locally (no JDK in the build VM);
  first proof is the CI run after push.

## Honest limits

- Forgotten passphrase = backup is unrecoverable, by design. There is
  no reset, no escrow, no back door. The UI and privacy policy say so.
- Encryption protects the file, not the phone: a backup created or
  restored on a compromised device, or a passphrase typed where
  someone can see it, is not protected. The passphrase fields are
  masked, but `FLAG_SECURE` on these dialogs is queue 5 (M6), not
  done here.
- File size and creation date (in the filename) are visible without
  the passphrase; category contents are not.
- Old plain `.zip` backups remain readable forever by design
  (restore auto-detect); encryption only protects new backups.
- Default-selected clipboard/typing-history categories were **not**
  changed (audit suggested considering default-off; that is a product
  call for the owner, now lower-risk because the default backup is
  encrypted).
- If the backup file were swapped between the authenticate pass and
  the restore pass (seconds apart, same SAF document), the second
  pass's tag check runs after files are written; the "nothing was
  restored" wording assumes the normal same-file case.
