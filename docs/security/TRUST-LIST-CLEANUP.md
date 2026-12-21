# Trust-list cleanup + release signing (security queue 7)

Status: **proposal + staged signing config, 2026-12-21, base `acba73c`.**
No certificate is removed by this queue. Read §2 before touching any pin:
removing the debug/legacy pins today, before the SyncOps release keystore
exists, leaves **no** installable GIF plugin that a release keyboard
trusts. Cleanup happens at keystore time, in the order in §3.

## 1. What is trusted today (verified in source)

### GIF plugin — `GifPluginManager.kt:53-60`

`PINNED_PLUGIN_CERTS` (SHA-256 of signing certs), checked in
`installStatus()` (`GifPluginManager.kt:337-344`, any-match) against the
installed `app.typemova.keyboard.gif` package:

| Digest (prefix) | Comment in code | What it is |
|---|---|---|
| `ac7360ae…` | `release` | Legacy release cert, provenance undocumented in repo; not in `PluginTrust.CERTIFICATES`. |
| `ca2d7663…` | `debug` | One machine's Android **debug** cert. |
| `01cfc721…` | `plugin-release.jks` | The upstream LeanBitLab plugin cert — same digest as `PluginTrust.kt:27` ("CJK, GIF, translation"). |

Plus, debug keyboards only: `allowedCerts()` (`GifPluginManager.kt:329-336`)
adds the keyboard's own signing cert when `BuildConfig.DEBUG`, so a debug
keyboard + debug plugin signed on the same machine trust each other
without any pin. The plugin side mirrors this with a same-signer check
(`GifEngineService.kt:44-53`, `checkSignatures`): keyboard and plugin
must share a signing key or GIF fails loudly with `ERR_DENIED`.

### Dex plugins + language packs — `PluginTrust.kt:26-44`

`CERTIFICATES` holds three upstream LeanBitLab certs (`01cfc721…` CJK/
GIF/translation, `963156a0…` handwriting/OCR/offline-AI, `6479a4c6…`
swipe), enforced for every dex plugin loader and reused as the
language-pack signer pin (`LanguagePacks.kt:345`). `UNSIGNED_RELEASES`
holds 10 file hashes of the unsigned handwriting plugin 1.0.0–1.0.6.
Debug builds accept any plugin (`PluginTrust.kt:67`).

### Voice plugin — `VoicePluginManager.kt:465`

One pinned upstream cert (`c537f494…`), release builds only
(`VoicePluginManager.kt:145-152`).

### AI plugin — no pin yet

`AiEngineService.kt:32-37` checks caller **package name only** (audit
Low). Its own header says signature pinning joins when the release
keystore exists. Not changed in this queue (see §3 step 5).

## 2. Why nothing is removed now — exactly what would break

- **GIF plugin has no release signing until this queue's config is used
  with a real keystore.** Before queue 7, `plugin/app/build.gradle.kts`
  and `ai-plugin/app/build.gradle.kts` had no signing config at all, so
  their release APKs were unsigned (uninstallable) and the only
  installable plugin builds were debug-signed. The owner has not created
  the SyncOps keystore yet (`docs/release/RELEASE-PLAN.md` §2 is
  owner-hand; no release has been cut).
- Removing `ca2d7663…` (debug) + `ac7360ae…` + `01cfc721…` from
  `PINNED_PLUGIN_CERTS` now ⇒ a **release** keyboard trusts no plugin
  build that exists ⇒ GIF is dead for release users until a keystore is
  created, its digest pinned, and a new keyboard released. Debug
  keyboards would keep working via the dynamic own-cert rule — which is
  exactly why this breakage would be easy to miss in development.
- The debug pin is still a real (Low) risk while it stays: a release
  keyboard will trust a plugin signed with that debug key, and debug
  keys have a publicly known password (`android`) — anyone who obtains
  that debug keystore file can sign a "trusted" GIF plugin that receives
  the user's BYOK API keys via `getCredential`. It must go; it just must
  go **in the same change that adds the SyncOps digest**, not before.
- Removing the three `PluginTrust.CERTIFICATES` upstream certs now ⇒
  every currently distributed dex plugin (CJK, handwriting, OCR,
  offline-AI, translation, swipe) is rejected by release keyboards, and
  officially-signed language packs stop reading as official. Those
  plugins are upstream-signed; TypeMova-signed replacements do not exist
  yet. This is a per-plugin migration, not a blanket delete.
- Removing `UNSIGNED_RELEASES` now ⇒ handwriting plugin 1.0.0–1.0.6
  (unsigned by design) stops loading for anyone still on it.
- Removing the voice pin now ⇒ the upstream voice plugin stops working
  in release builds; there is no TypeMova-signed voice plugin yet.

## 3. Cleanup sequence at keystore time (owner-hand + one keyboard release)

1. **Owner creates the keystore** (`docs/release/RELEASE-PLAN.md` §2),
   sets the four `RELEASE_*` GitHub secrets, and records the SHA-256
   certificate fingerprint (`keytool -list -v`, or
   `apksigner verify --print-certs` on a signed APK). The fingerprint is
   public; the keystore and passwords never enter the repo or a chat.
2. **Additive pin first.** In one keyboard change, *add* the SyncOps
   digest to `PINNED_PLUGIN_CERTS` and to `PluginTrust.CERTIFICATES`
   (the latter also makes SyncOps-signed language packs read as
   official). Remove nothing yet. Ship that keyboard build.
3. **Sign everything with the one key.** App, GIF plugin and AI plugin
   now share identical signing config (queue 7): untracked
   `keystore.properties` at each Gradle root, or the
   `TYPEMOVA_KEYSTORE_FILE` / `TYPEMOVA_KEYSTORE_PASSWORD` /
   `TYPEMOVA_KEY_ALIAS` / `TYPEMOVA_KEY_PASSWORD` environment variables.
   Same keystore + alias for all three, so the same-signer checks
   (`GifEngineService`, `ThumbProvider`) pass and users see one
   publisher identity. Verify each APK with
   `apksigner verify --print-certs` — all three digests identical and
   equal to the pinned value.
4. **Device-test the signed trio** (release keyboard + release GIF
   plugin: connect, search, `getCredential` round-trip; AI plugin bind).
   Only after this passes:
5. **Removal change.** Delete `ca2d7663…` (debug) and `ac7360ae…`
   (legacy release) from `PINNED_PLUGIN_CERTS`, and `01cfc721…` from
   that set too (the GIF manager only ever queries the TypeMova plugin
   package, so the upstream cert has no legitimate GIF use once our
   plugin is SyncOps-signed). In the same change, switch
   `AiEngineService.callerAllowed()` from package-name-only to a
   same-signer `checkSignatures` check mirroring
   `GifEngineService.kt:44-53`. Update the `TODO(owner)` comment at
   `GifPluginManager.kt:54-55` — it is done at this point.
   - Before deleting `ac7360ae…`, confirm no distributed plugin APK was
     signed with it that users still rely on (none should exist: no
     release has been cut). If one exists, keep the pin until that
     build is superseded and note the date here.
   - This removal is one-way for users who update the keyboard: a
     debug-signed plugin is then rejected (`UNTRUSTED_PLUGIN`) — that
     is the intended end state, and the settings screen already
     explains it (`gif_error_untrusted`).
6. **Per-plugin upstream migration (later, separate changes).** As each
   dex plugin gets a TypeMova-signed build, its upstream cert can leave
   `PluginTrust.CERTIFICATES` once the old build is superseded; same
   for the voice pin and, eventually, `UNSIGNED_RELEASES` when
   handwriting 1.0.0–1.0.6 support is dropped. Do not batch these with
   step 5 — each removal breaks a different installed base.
7. **Debug flow after cleanup:** unchanged. Debug keyboard + debug
   plugin on one machine trust via the dynamic own-cert rule; a debug
   plugin on a *release* keyboard is rejected, by design.

## 4. V1 signing review (queue 7)

`enableV1Signing = true` stays in all three modules, deliberately:

- `minSdk = 23` everywhere (`app/build.gradle.kts:29,48,53`,
  `plugin/app/build.gradle.kts:12`, `ai-plugin/app/build.gradle.kts:11`).
  The V2 signature scheme needs Android 7.0 / API 24+; an APK signed
  V2/V3-only **does not install on API 23 at all**. Disabling V1 today
  would silently drop every API 23 device — the floor devices TypeMova
  explicitly supports.
- V1's weakness (JAR signing does not cover every file, the Janus-era
  concern) is mitigated because V2+V3 are also present and are what
  API 24+ devices verify; V1 is only the fallback for API 23.
- `enableV4Signing = false` is now explicit in all three: V4 exists for
  Play incremental delivery (`.idsig` sidecar); TypeMova ships direct
  APKs.
- **Trigger to revisit:** if/when `minSdk` rises to 24, set
  `enableV1Signing = false` in app + plugin + ai-plugin in one change
  and note it here. That is an owner product call (dropping API 23),
  not a security unilateral.

## 5. What queue 7 staged (and what it did not)

Staged: identical env/secret-driven signing config in app, plugin and
ai-plugin (partial credential set = hard Gradle error; no credentials =
unsigned local/F-Droid build, by design); proposed release workflow
that **fails if any `RELEASE_*` secret is missing**, verifies signatures
with `apksigner`, and gates the Offline APK; proposed Offline
permission-gate workflow for push/PR; `tools/check_offline_permissions.py`
(aapt2 dump, fail-closed) + mirror tests.

Not done, honestly: no keystore created (owner-hand), no cert removed
(§2), workflows not applied (connector cannot push
`.github/workflows/*` — browser apply, see the `.proposed` headers), no
APK built or device-tested in this queue, AI-plugin signature check
still package-only until step 5 above.
