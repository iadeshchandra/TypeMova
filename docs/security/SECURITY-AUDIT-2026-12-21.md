# TypeMova deep security pass — 2026-12-21 (main 224066a)

Method: source audit, observed/inferred/unknown discipline. No live probing.
Verdict scope: no Critical; architecture strong (signature-pinned plugins,
no WebView, no secrets in repo/history, allowBackup=false everywhere,
Offline source-proven no-INTERNET). Findings below are proven in source
unless marked inferred/unknown.

## High
- H1 Wizard key entry wrote plaintext key copy to main prefs, displayed it,
  delete didn't remove it (WelcomeWizard.kt:587-606, TextInputPreference.kt:36,42).
  FIX STAGED: persistToPrefs=false + showValue=false for key fields.
  Residual: existing installs may already hold plaintext copies — needs a
  one-time migration wipe of gemini/groq/huggingface pref keys (proposal).
  QUEUE 2 STAGED: PlaintextKeyMigration (versioned flag, both pref stores,
  encrypted store untouched, idempotent, tests) + backup restore/export
  never carries plaintext key copies, so old backups cannot re-import them.
- H2 GIF keys mirrored plaintext in keyboard prefs, exported in default
  backup as GENERAL_SETTINGS (GifSettingsScreen.kt:310-320,415-418;
  BackupRestorePreference.kt:702-704). FIX STAGED (partial): secret-shaped
  keys categorised API_KEYS (opt-in+warning). Residual: stop mirroring keys
  into keyboard prefs at all (proposal — UI reads via plugin instead).
  QUEUE 2 STAGED: mirror read/writes removed from GifSettingsScreen (field
  filled via plugin getCredential only), existing gif_cred_* mirrors wiped
  by the same migration; backup categorisation unchanged.
- H3 Default one-file backup = unencrypted ZIP with clipboard DB/images,
  history, personal dictionary, snippets, no sensitivity warning
  (BackupRestorePreference.kt:77-88,239-295). FIX STAGED (partial):
  privacy policy now states it plainly. Proposal: warning dialog +
  optional passphrase encryption; consider default-off clipboard/history.
  QUEUE 3 STAGED 2026-12-21: passphrase encryption is now the default
  (AES-256-GCM, PBKDF2-HMAC-SHA256 600k, .tmbackup; see
  docs/security/BACKUP-ENCRYPTION.md), unencrypted save requires an
  explicit warning dialog (EN/BN/HI), restore auto-detects encrypted
  vs plain ZIP. Default-off clipboard/history NOT done (product call).
  Device restore unverified until owner phone test.
- H4 Language packs overlay all UI strings, no signature check
  (LanguagePacks.kt:193-211) — consent UI can be reworded by a shared pack
  file. Proposal: PluginTrust-style cert pinning or explicit trust warning
  on import; size cap + timeouts on download/import.
- H5 Privacy policy omitted cloud voice audio upload
  (VoiceInputManager.kt:843, ProofreadService.kt:864). FIX STAGED in policy.
- H6 Policy "permission goes unused" false: settings screens fetch
  plugin/dictionary/model version info on open (PluginUpdateHelper.kt:29-36
  et al.). FIX STAGED in policy. Proposal: gate screen-open checks behind
  the update opt-in or a tap.

## Medium
- M1 Offline no-INTERNET merged-manifest-unproven, no guardrail.
  FIX STAGED: offline manifest tools:node="remove". Proposal: CI aapt2
  permission-dump gate on Offline APK.
- M2 Cleartext + user-CA base config; custom endpoint + insecure toggle =
  trust-all TLS/cleartext for any host (network_security_config.xml:8-13,
  ProofreadService.kt:615-769). Proposal: per-endpoint insecure opt-in,
  LAN-only cleartext.
- M3 Exported automation receiver: any app can switch language/open
  clipboard panel (LatinIME.kt:2710-2729,293). Proposal: opt-in toggle,
  default off; never allow clipboard mode via broadcast.
- M4 EncryptedSharedPreferences silent plaintext fallback
  (ProofreadService.kt:1055-1076). Proposal: fail closed + user notice.
- M5 GIF plugin keys plaintext prefs (GifEngineService.kt:30). Proposal:
  EncryptedSharedPreferences in plugin.
- M6 Key fields unmasked, no FLAG_SECURE anywhere (TextInputDialog.kt:57-95).
  Proposal: password transformation + FLAG_SECURE on key/clipboard screens.
- M7 Clipboard capture narrower than policy: shouldStore never called in
  production; embedded OTP + image clips stored; screenshot harvest broad
  (ClipboardHistoryManager.kt:418,460-462,198-231). Proposal: wire
  SmartClipPolicy into capture incl. embedded-OTP/image checks.
- M8 Dismissed clip text persisted indefinitely + exported
  (ClipboardHistoryManager.kt:796). FIX STAGED (partial): backup category
  CLIPBOARD. Proposal: store hash only.
- M9 OTP expiry sweep-only; sensitive non-OTP clips can become immortal
  pinned (ClipboardHistoryManager.kt:340,614-643). Proposal: timer sweep.
- M10 Keys in URLs (Gemini/GIPHY query, KLIPY path) + full AI response
  logged on parse failure, share-log exports it (ProofreadService.kt:137,836;
  AboutScreen.kt:269-359). Proposal: redact URLs/bodies in logs.
- M11 Manifest-driven downloads: arbitrary http URLs, optional sha256,
  no caps/timeouts (LeanTypeDictionaries.kt:23-88, SoundPackImporter.kt:437,
  DictionaryUtils.kt:262-296, plugin downloaders). Proposal: https-only +
  host allowlist + caps + mandatory hash where available.
- M12 GIF SafeDownload residuals: IPv6/non-canonical IP forms, redirect
  checked after request, no host allowlist (SafeDownload.kt:27-62).
  Proposal: resolve-and-check, disable auto-redirect, allowlist provider CDNs.

## Low
- AI plugin package-name-only caller check (AiEngineService.kt:32-37) —
  add signature check like GIF plugin; no core client binds it yet.
- Settings deep-link to sensitive screens; .dict import uncapped copy
  (SettingsActivity.kt:103,172,275-282) — size cap.
- ThumbProvider null-caller bypass — FIX STAGED (fail closed).
- V1 signing enabled; plugin/ai-plugin no release signing config; CI
  release builds unsigned if secret missing (app/build.gradle.kts:64,
  build-release-apk.yml:27-36).
- Broad dangerous permissions both flavours (media/camera/mic) — runtime
  gated, feature-mapped; photo-picker narrowing possible.
- .gitignore gaps — FIX STAGED.
- Update switch showed ON while opt-in OFF — FIX STAGED (default false).
- Learned-words erase async/not durable; .tmp residue
  (LearnedWordsFileStore.kt:71-114) — synchronous erase + tmp cleanup.
- Re-copy without IS_SENSITIVE flag (ClipboardHistoryView.kt:1722,1739).
- World-readable extracted plugin libs (ProcessAbis.kt:42-43).
- GIF thumb cache never evicted; 32-bit hash filenames.
- Trust list includes debug cert + old plugin cert TODO
  (GifPluginManager.kt:53-60) — clean at release keystore time.

## Proven good
No WebView/deep links; IME/spellchecker signature-guarded; FileProvider
exported=false scoped paths; GIF AIDL same-signer every method incl.
getCredential; Dex plugins cert-pinned pre-load; update check opt-in
installed-only; built-in AI hosts exempt from TLS bypass; pre-send
disclosure default on; no telemetry/ads/crash SDKs; no secrets in tree
or history; learning guards wired (password/incognito/OTP never learn);
skip-sensitive default on; OTP masked + expiry even pinned.

## Fix queue order
1. Staged set (this folder) — push + CI.
2. Migration wipe of plaintext key prefs on existing installs; stop GIF
4. Language-pack trust; screen-open network gating.
||||||| base/docs/security/SECURITY-AUDIT-2026-12-21.md
4. Language-pack trust; screen-open network gating.
=======
4. Language-pack trust; screen-open network gating. STAGED 2026-12-21
   (queue 4, base bd56e39): pack size/entry/string caps, staged
   inspect + hard-coded EN/BN/HI trust warning naming consent/API-key/
   delete rewording with protected-override count, signer pinning
   check against PluginTrust certs (warn-not-reject while official
   packs are unsigned — see LANGUAGE-PACK-TRUST.md); plugin (CJK/
   handwriting/OCR/offline-AI/translation/voice), dictionary and
   sound-pack fetches behind auto-check opt-in or explicit
   "Check for updates" tap, AI model-list fetches behind the opt-in,
   cached versions shown without fetching.
5. Clipboard capture wiring (M7/M8/M9) + FLAG_SECURE/masking.
6. Download hardening (M11/M12), insecure-endpoint scoping (M2),
   automation receiver opt-in (M3), encrypted-prefs fail-closed (M4/M5).
7. Release signing hygiene + CI permission gate + trust-list cleanup.
