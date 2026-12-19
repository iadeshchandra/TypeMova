# TypeMova Release Plan (Phase 6)

Status at writing: `main` = `04064f0`, `versionName 0.1.0`, `versionCode 1`,
Phases 1–5 merged and CI-green. **No release has been cut. The device test
has NOT been done yet** — that is the gate before any public tag (see §7).

This plan covers the first public release (`v0.1.0`) and the repeatable
process after it. Distribution order: **GitHub Releases first, F-Droid
planned, Google Play later.** Nothing here requires Play Console.

---

## 1. Signing, in plain words

Every Android app carries a digital signature, like a wax seal stamped by
one specific key. Android remembers which key signed the copy already on a
phone:

- An update signed with the **same** key installs over the old copy and
  keeps all user data (dictionaries, clipboard, snippets, settings).
- An update signed with a **different** key is refused. The user would have
  to uninstall first — losing everything the keyboard learned — and Android
  shows a scary warning.
- An **unsigned** APK does not install at all on a normal phone.

So the release key is not a formality: it is the identity of TypeMova on
every user's phone, forever. It must be created once, by the owner, kept
private, and backed up. Nobody else — not an AI agent, not a contributor —
should ever generate or hold it. That is why this document gives the owner
exact steps instead of a ready-made key.

The build is already wired for it: `app/build.gradle.kts` reads
`keystore.properties` (alias, passwords, store file) if present and applies
it to the release build type with V1+V2+V3 signing. The release workflow
creates that file from GitHub secrets at build time (see §5). The keystore
itself is never committed to the repo.

**Warning found in audit:** today, if the `RELEASE_KEYSTORE` secret is
missing, the workflow silently builds **unsigned** release APKs and would
publish them on a tag. The proposed workflow
(`build-release-apk.yml.proposed`) fails the run instead. Do not tag
`v0.1.0` until the secrets exist and the cleaned workflow is in place.

## 2. Owner-hand: create the keystore (once, on your own machine)

Do this yourself, on your own computer, never in a chat, never through an
agent, never on a shared/online tool.

1. Install a JDK 17 (the same major version CI uses) if `keytool` is not
   already available. Check: `keytool` with no arguments prints usage.
2. Choose two strong, unique passwords (store password + key password; they
   may be the same value, but two different ones are better). Use a password
   manager to generate and store them. **Write them into the password
   manager before running the command** — if you lose them, the keystore
   file is a brick (see §4).
3. Run (adjust the name/organisation answers to your real details; validity
   ~30 years so the key outlives the app):

   ```bash
   keytool -genkeypair -v \
     -keystore typemova-release.jks \
     -alias typemova \
     -keyalg RSA -keysize 4096 \
     -validity 10950 \
     -storetype PKCS12
   ```

   It asks for the store password, your name/organisation/city/country
   (these become part of the public certificate — use "SyncOps Studio" /
   your name and country `BD`), then the key password.
4. Verify what you made (prints the certificate fingerprint — this
   fingerprint is public information and safe to publish in the README
   later so users can verify downloads):

   ```bash
   keytool -list -v -keystore typemova-release.jks -alias typemova
   ```

   Record the **SHA-256 certificate fingerprint** in the release notes /
   README once the first release is out.
5. **Back up in at least two separate places**, e.g. (a) your password
   manager as a secure file attachment, and (b) an encrypted USB drive or
   encrypted archive stored offline. The passwords live in the password
   manager; do not store the only copy of the passwords in the same single
   place as the only copy of the file.
6. **Never** commit `typemova-release.jks` or `keystore.properties` to git,
   never email/message the file or passwords to anyone, never upload it to
   a "sign my APK online" service. (Check `.gitignore` covers `*.jks` and
   `keystore.properties` before the first release push — add them if absent.)

### Put the key into GitHub secrets (owner-hand)

The workflow expects exactly these four repository secrets
(Settings → Secrets and variables → Actions → New repository secret):

| Secret name | Value |
|---|---|
| `RELEASE_KEYSTORE` | Base64 of the whole `.jks` file (one line) |
| `RELEASE_KEY_ALIAS` | `typemova` (the alias from step 3) |
| `RELEASE_KEY_PASSWORD` | The key password |
| `RELEASE_STORE_PASSWORD` | The store password |

Base64-encode the file on your own machine and paste the result as the
secret value:

```bash
# Linux / macOS
base64 -w0 typemova-release.jks        # macOS: base64 -i typemova-release.jks
# Windows PowerShell
[Convert]::ToBase64String([IO.File]::ReadAllBytes("typemova-release.jks"))
```

GitHub secrets are write-only (nobody, including you, can read them back),
which is exactly right — your backups in step 5 are the real copies.

## 3. The GIF plugin signs with the same key

The GIF plugin is a separate app (`app.typemova.keyboard.gif`, currently
`0.1.0` / code `1`) so the core keyboard can keep no internet permission.
Its release APK must be signed with **the same keystore and alias** as the
keyboard:

- Users then see one consistent publisher identity for both apps.
- Android signature-level trust between keyboard and plugin (if ever used)
  only works with a shared key.
- One key to back up, one fingerprint to publish.

Audit note: `plugin/app/build.gradle.kts` has **no signing config yet** and
`.github/workflows/build-gif-plugin.yml` builds only a debug APK. Before
the plugin is released publicly, mirror the keyboard's
`keystore.properties` signing block into the plugin build and add a release
job using the same four secrets. Until then, do not publish the debug
plugin APK as a "release".

## 4. If the key is lost

Be clear-eyed about this; it is the single most expensive mistake in
Android publishing:

- **Lost keystore or lost passwords = that app identity is dead.** No
  update signed with a new key will install over existing users' copies.
  Every existing user must uninstall (losing learned words, clipboard,
  snippets) and reinstall manually; most simply never come back, and the
  "update" looks like a different, untrusted app.
- On Google Play (later), Play App Signing softens this: Google holds the
  final signing key and a lost *upload* key can be reset through support.
  That safety net does **not** exist for GitHub Releases / F-Droid direct
  APKs — there, your key is the only key.
- F-Droid note: F-Droid normally builds from source and signs with
  F-Droid's own key (a separate identity again), unless reproducible-build
  + developer-signature verification is set up. Decide consciously when
  submitting; users cannot cross-update between F-Droid-signed and
  GitHub-signed copies without uninstalling. State this plainly in install
  docs whichever way it goes.
- Prevention is the whole strategy: two backups, passwords in a manager,
  fingerprint recorded. If compromise (not loss) is ever suspected, treat
  it as an emergency: a leaked key lets anyone sign malware as TypeMova.

## 5. Workflow audit (`.github/workflows/build-release-apk.yml` at `04064f0`)

What it does today: triggers on `workflow_dispatch` and tags `v*` /
`beta-*`; JDK 17 + Gradle; decodes `RELEASE_KEYSTORE` (base64) to
`leantype-release.jks` and writes `keystore.properties` from
`RELEASE_KEY_ALIAS` / `RELEASE_KEY_PASSWORD` / `RELEASE_STORE_PASSWORD`;
builds `assembleStandardRelease assembleOfflineRelease`; builds a second,
English-only (`-PenglishOnly`) pair renamed `*-lite-release.apk`; runs
`docs/scripts/generate_release_notes.py`; uploads artifact
`LeanType-Release-APKs`; on a tag, creates a GitHub Release
(`softprops/action-gh-release@v2`, prerelease when the tag contains
beta/alpha/rc) with the APKs; then two upstream steps (below).

Findings, in order of importance:

1. **Unsigned-release trap (fix before tagging).** The decode step is
   conditional (`if: env.RELEASE_KEYSTORE != ''`) and nothing later checks
   signing. With no secrets set, a `v*` tag would publish unsigned,
   uninstallable APKs as the official release. Proposed workflow fails
   fast when the secret is absent.
2. **Telegram step must go.** `Post to Telegram` (stable tags only,
   `continue-on-error`) uses `TELEGRAM_BOT_TOKEN` / `TELEGRAM_CHAT_ID` and
   `docs/scripts/telegram_post.py` — that is LeanBitLab's channel, not
   TypeMova's. With no secrets it no-ops, but it must be removed so a
   future secret mix-up can never post TypeMova releases to the upstream
   channel. (`post-telegram.yml` is a second copy of the same problem;
   delete/disable it in the same browser sitting.)
3. **Language-pack dispatch must go.** `Start language pack build` fires
   `gh workflow run build-packs.yml -R LeanBitLab/LeanType-Language-Packs`
   with our tag. TypeMova has no such pack repo; dispatching into upstream
   with a `v0.1.0` tag is wrong on every level (and would fail or, worse,
   confuse upstream's automation). Remove the step and the
   `PACKS_DISPATCH_TOKEN` reference entirely.
4. **English-only "lite" APKs: drop for v0.1.0.** The lite pair exists so
   upstream's language-pack repo can supply UI translations as packs. We
   have no pack pipeline, so a lite APK here is just a smaller,
   English-UI-only build that doubles the download matrix and support
   questions ("which one do I pick?") for zero user benefit at launch.
   Proposed workflow builds exactly two APKs. Re-adding lite later is a
   five-line change if a real pack system ever exists.
5. **Stale LeanType names.** Artifact `LeanType-Release-APKs` →
   `TypeMova-Release-APKs`; keystore file `leantype-release.jks` →
   `typemova-release.jks` (filename only — the secrets contract is
   unchanged). Related, outside this workflow: `update-badges.yml` still
   points at `LeanBitLab/LeanType` and `LeanType_` asset names — disable or
   rewrite it before it touches the README.
6. **Secrets interpolated into shell.** The decode step embeds
   `${{ secrets.* }}` directly in the `run:` script. It works and GitHub
   masks values in logs, but passing secrets via `env:` is the safer,
   standard pattern (avoids shell-quoting accidents with special
   characters in passwords). Proposed workflow uses `env:` throughout.
7. **No checksums.** Nothing lets a user verify a download. Proposed
   workflow adds a `SHA256SUMS.txt` step and attaches it to the release
   (see §6).
8. **Release-notes script behaviour** (`docs/scripts/generate_release_notes.py`):
   - Version comes from the tag (`v0.1.0` → `0.1.0`; `beta-*` handled
     specially), else from `versionName` in `app/build.gradle.kts`.
   - It looks for **`docs/releasenote/release_notes_v<version>.md`** — note
     the path. The human draft in `docs/release/release-notes-v0.1.0.md`
     must be copied to `docs/releasenote/release_notes_v0.1.0.md` in the
     release commit, or the script silently writes a one-line fallback
     ("Release notes for version 0.1.0") and the release ships with empty
     notes. The proposed workflow adds a guard step that fails the run if
     the expected notes file is missing.
   - It injects real APK sizes into the flavor/download table (matched by
     filename, then by flavor keyword) — so keep the table in the notes
     with exact APK filenames and a `Size` column (or let it insert one).
   - Leftover upstream branding: the beta-header regex rewrites
     `## 🧪 LeanType … Beta` — harmless for stable tags, wrong for our
     betas. Fix the regex to `TypeMova` in the same push as the notes.
   - The repo still carries ~120 upstream `docs/releasenote/release_notes_v3.x–v4.4.4.md`
     files. They are LeanType's history, not TypeMova's; archive or delete
     them before launch so nobody mistakes them for our changelog (keep
     attribution in `NOTICE.md`, which is where lineage belongs).
9. **Dispatch runs are dry-runs.** `workflow_dispatch` builds and uploads
   the artifact but creates no release — good for rehearsing. With the
   fail-fast secret check, a dispatch run also proves the secrets decode
   and signing works before any tag exists. Use it that way (§7).
10. Minor: action versions (`checkout@v4`, `setup-java@v5`,
    `setup-gradle@v4`, `upload-artifact@v4`, `action-gh-release@v2`) are
    current enough; pinning to SHAs is optional hardening, not a blocker.

The cleaned workflow is staged as
`docs/release/build-release-apk.yml.proposed` — **not** under
`.github/workflows/`, because the GitHub connector cannot push workflow
files (App token lacks the Workflows permission; proven 2026-12-05). The
owner/parent applies it via the GitHub web UI (edit
`.github/workflows/build-release-apk.yml`, paste the proposed content,
commit), then the staged copy can be deleted from `docs/release/`.

## 6. Checksums

Proposed workflow step (after APKs are in `dist/`):

```bash
cd dist && sha256sum *.apk > SHA256SUMS.txt && cat SHA256SUMS.txt
```

`SHA256SUMS.txt` is uploaded with the artifact and attached to the GitHub
Release alongside the APKs.

Verify instructions to publish in every release note:

```bash
# Linux / macOS — run in the folder containing the downloads
sha256sum -c SHA256SUMS.txt        # macOS: shasum -a 256 -c SHA256SUMS.txt
# Windows PowerShell (compare the printed hash with SHA256SUMS.txt)
Get-FileHash .\1-TypeMova_0.1.0-standard-release.apk -Algorithm SHA256
```

Every line must say `OK`. A mismatch means the download is corrupt or
tampered with — delete it and re-download from the official release page.
Checksums prove the file matches what CI published; the signing
fingerprint (§2 step 4) proves it is really ours. Publish both.

## 7. Versioning, tags, and the v0.1.0 sequence

### Version scheme

- `versionName`: semantic versioning `MAJOR.MINOR.PATCH`.
  - `0.x.y` while pre-1.0: MINOR for feature phases, PATCH for fixes.
    `0.1.0` = first public early release (Phases 1–5). `1.0.0` is reserved
    for "device-tested, floor-tested, store-ready" — do not spend it early.
  - After 1.0: MAJOR for breaking changes (data format, removed features),
    MINOR for features, PATCH for fixes.
- `versionCode`: a plain integer that **only ever increases**, +1 per
  published release (including betas that users may install):
  `0.1.0 → 1`, next release `→ 2`, and so on. Simple beats clever; the
  code never needs to encode the versionName. (Both flavors share the
  code; they are different `applicationId`s — `app.typemova.keyboard` and
  `app.typemova.keyboard.offline` — so they can coexist on one phone.)
- The plugin versions independently but in lockstep for now
  (`0.1.0` / code `1`); bump its code on every plugin release.
- Beta tags: `beta-<code>-<n>` (e.g. `beta-2-1`) already have handling in
  the build (`BETA_SUFFIX` shown in About; versionName stays the stable
  one) and produce prereleases. Use betas for device-test builds instead
  of burning stable tags.

### APK naming (already implemented in `app/build.gradle.kts`)

```
1-TypeMova_0.1.0-standard-release.apk
2-TypeMova_0.1.0-offline-release.apk
```

Leading number = recommended order (Standard first). Keep this scheme;
only the version segment changes per release.

### Tag flow for v0.1.0 (in order — do not skip the gates)

1. **Device test first.** Install a CI debug/beta build on a real phone;
   type Bangla (Kothon) and Hindi, exercise clipboard/snippets, GIF
   plugin, writing layer, incognito. No public tag before this passes.
   (Install failure from 2026-12-14 is still unexplained — close that
   first; it may have been the debug-signing/flavor, and we must know.)
2. Owner creates keystore + backups + four GitHub secrets (§2).
3. Apply the proposed workflow via GitHub web UI; delete/disable
   `post-telegram.yml` and fix/disable `update-badges.yml` in the same
   sitting.
4. Release commit: copy notes draft to
   `docs/releasenote/release_notes_v0.1.0.md`, fix the notes script's beta
   regex to TypeMova, confirm `.gitignore` covers `*.jks` +
   `keystore.properties`, README refresh, version fields already
   `0.1.0` / `1` (no bump needed for the first release).
5. **Dry run:** Actions → Build Release APKs → Run workflow
   (`workflow_dispatch`). Confirm: secrets decode, both APKs signed
   (install one on the test phone — it must install as a fresh app and
   show version 0.1.0), `SHA256SUMS.txt` present, sizes injected into
   notes.
6. Tag and push: `git tag v0.1.0 && git push origin v0.1.0` (or create the
   tag in the GitHub UI). The workflow builds, checksums, and creates the
   GitHub Release with notes + 2 APKs + `SHA256SUMS.txt`.
7. Verify the published release like a stranger: download from the release
   page, `sha256sum -c`, install on the phone, confirm About shows 0.1.0
   and the certificate fingerprint matches §2 step 4. Only then announce.
8. Post-release: bump `versionCode` to 2 (and versionName to the next
   planned version) in the next development commit so no two builds ever
   share a code; update README status + fingerprint; file the trademark
   (see `docs/legal/TRADEMARK-BRIEF.md`) if not already filed.

For every later release: bump versionName + versionCode in
`app/build.gradle.kts` (and plugin if it changed), write
`docs/releasenote/release_notes_v<version>.md`, dry-run dispatch, tag
`v<version>`, verify download + checksum + install. Fixes to a published
version are always a new PATCH version — never re-tag or replace assets on
an existing release (checksums and user trust depend on it).

## 8. Owner-hand list (release)

1. Device test on a real phone (and report the exact install error if it
   recurs).
2. Generate the keystore on your own machine; two backups; passwords in a
   manager (§2).
3. Add the four GitHub secrets (§2).
4. Apply the proposed workflow + remove telegram/badges workflows via the
   GitHub web UI (§5).
5. Approve the release-notes draft and the tag moment (§7).
6. Trademark filing decision (`docs/legal/TRADEMARK-BRIEF.md`) and
   donation channel decision (`docs/DONATIONS.md`) — neither blocks the
   GitHub release, both should precede any store launch.
