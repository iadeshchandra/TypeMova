# INTERNET audit — Standard core

Audited at repo HEAD `3a31693` (clone provided as main `308902a`; the clone
had moved on — evidence below is from the tree as read). Method: every
`HttpURLConnection`/`openConnection` call site, every hard-coded `https://`
host, both manifests, and the network security config. No OkHttp/Retrofit/
WebView networking exists in the core; all traffic is hand-rolled
`HttpURLConnection` plus Coil image loading for GIF thumbnails.

## Where the permission lives

| Flavor | INTERNET | Evidence |
|---|---|---|
| standard | **yes** (+ ACCESS_NETWORK_STATE) | `app/src/standard/AndroidManifest.xml` (only place in the app) |
| offline | **no** | No `app/src/offline/AndroidManifest.xml` exists; main manifest declares no INTERNET; `applicationIdSuffix=".offline"` in `app/build.gradle.kts`. The offline flavor physically cannot open a socket — verified by manifest inspection (no merged-manifest build was run in this batch). |
| GIF plugin (`plugin/`) | yes, in the plugin | `plugin/app/src/main/AndroidManifest.xml` — by design; core only binds AIDL (`GifPluginManager.kt:47-48,369`). |

Network hardening already present: `res/xml/network_security_config.xml`
pins system CAs + HTTPS-only for groq/googleapis/openai/huggingface/github/
codeberg/google hosts; cleartext + user CAs remain allowed in the base
config for user-entered self-hosted AI endpoints (Ollama/LM Studio), gated
in code by the "allow insecure connections" setting
(`standard/.../ProofreadService.kt:614-620,727`). No analytics/crash SDKs.

## Every use, mapped

Trigger key: **AUTO** = fires without a tap on that feature ·
**OPEN** = fires when a settings screen/dialog opens · **TAP** = explicit
user action on that feature · **BYOK** = only with the user's own API key.

### 1. Updates
| What | Evidence | Trigger | Verdict |
|---|---|---|---|
| App + 8 plugin release checks vs `api.github.com` | `settings/updates/AppUpdatesManager.kt` (`PLUGINS` list, `fetchLatestTag:276`); called from `MainSettingsScreen.kt:114` on every settings open, throttled by frequency pref (default 7 days) | **AUTO — was default ON**, and queried all 8 plugins installed or not | **REDUCED in this batch** (below) |
| Per-plugin "latest tag" fetch | `settings/preferences/PluginUpdateHelper.kt:32`, called in `LaunchedEffect` of each `Load*PluginPreference.kt` (CJK, handwriting, OCR, offline-AI, translation) | OPEN | KEEP for now — user opened that plugin's page; move to tap-to-check in a later batch if desired. Note it reveals interest in that plugin to GitHub even if never installed. |

### 2. Dictionaries & language data
| What | Evidence | Trigger | Verdict |
|---|---|---|---|
| Main dictionaries from Codeberg `Helium314/aosp-dictionaries` | `latin/common/Constants.kt:8`, `latin/utils/DictionaryUtils.kt:217,264-296` | TAP (download row) | KEEP — core value, user-initiated, upstream host. Long-term: mirror under TypeMova. |
| LeanType dictionary manifest + packs | `latin/dictionary/LeanTypeDictionaries.kt:22-58` (`LeanBitLab/LeanType-Dictionaries`); manifest fetched when the dictionary dialog opens (`settings/dialogs/LeanTypeDictionarySection.kt:63`, offline-gated) | OPEN (manifest) / TAP (install) | MOVE — host under TypeMova; manifest fetch should become tap-to-refresh. Not changed here: needs the new repo/host to exist first. |
| Language packs (APK-as-zip) | `latin/utils/LanguagePacks.kt:43,147` (`LeanBitLab/LeanType-Language-Packs`) | TAP | MOVE host to TypeMova when packs are re-hosted. |
| Emoji CLDR dictionary | `keyboard/emoji/EmojiPalettesView.kt:587,1242,1612` (Codeberg, standard-flavor check) | TAP (download button) | KEEP |

### 3. Cloud AI (Standard flavor only)
| What | Evidence | Trigger | Verdict |
|---|---|---|---|
| Proofread / translate / transcribe via Gemini, Groq, OpenAI-compatible custom endpoint | `app/src/standard/java/.../ProofreadService.kt` (1,228 lines; endpoints in `res/values/strings.xml:747-751`); offline flavor has a separate local-only `ProofreadService.kt` | BYOK + TAP | KEEP in Standard — this is Standard's reason to exist. Text leaves the phone only to the provider the user configured. |
| Model-list fetches for Gemini/Groq | `ProofreadService.kt:137-171` | OPEN (AI settings, needs key) | KEEP |

### 4. Plugin APK downloads into the keyboard process (DexClassLoader)
All TAP (download button in the plugin's settings page; handwriting also
from an in-keyboard overlay button, `HandwritingView.kt:464`), all HTTPS
with redirect-to-HTTPS enforced, all from LeanBitLab repos:

| Plugin | Evidence |
|---|---|
| Offline AI | `latin/ai/OfflineAiLoader.kt:33-76` → `LeanBitLab/LeanType-Offline-AI-Plugin` |
| CJK | `latin/cjk/CjkPluginLoader.kt:77-100` |
| Handwriting (+ ML Kit model zips from `dl.google.com`) | `latin/handwriting/HandwritingLoader.kt:148`, `HandwritingModelImporter.kt:387` |
| OCR | `latin/ocr/OcrPluginLoader.kt:84` |
| Translation (+ model downloads via plugin) | `latin/translation/TranslationLoader.kt:60` |
| Swipe/gesture | `latin/gesture/SwipeDecoder.kt:32`, `latin/utils/GestureLibraryDownloader.kt:26` (also pulls the gesture `.so` from `erkserkserks/openboard` raw GitHub) |
| Voice models (whisper .bin) | `latin/voice/VoiceModelRegistry.kt:27-82` (`LeanBitLab/leantype-whisper-models`), `VoiceDownloadDispatcher.kt:83` (permission-checked, browser fallback) |
| Emoji library | `settings/preferences/LoadEmojiLibPreference.kt:104` |

Verdict: **MOVE, one by one, to TypeMova-owned installed-app plugins**
(AIDL, like GIF) — downloading third-party code into the keyboard process
is the deepest dependency on LeanBitLab and the worst trust story, even
with `PluginTrust` checks. Offline AI is first (`docs/OFFLINE-AI-PLUGIN.md`,
`ai-plugin/` in this batch). Until each moves, TAP-gating + HTTPS-only
redirects keep it acceptable in Standard; Offline flavor cannot download
any of them (import-from-file paths remain).

### 5. Content packs
| What | Evidence | Trigger | Verdict |
|---|---|---|---|
| Sound packs index + zips | `latin/sound/SoundPackUrls.kt:23` (`LeanBitLab/LeanType-SoundPacks`), index fetched on dialog open (`SoundPackDownloadDialog.kt:94`), install on tap (`SoundPackImporter.kt:438`) | OPEN / TAP | MOVE host to TypeMova; index fetch → tap-to-refresh later. |
| GIF search/trending/thumbnails | Core: `latin/gif/GifPluginManager.kt` (AIDL bind only, no sockets); thumbnails via Coil (`GifImageLoader.kt`) from plugin-provided URIs. Provider calls live in `plugin/` (`ProviderClients.kt:31`, KLIPY/GIPHY BYOK) | TAP | KEEP — already the model pattern. Note: Coil in core will fetch whatever URI the plugin returns; the cert-pinned plugin is the trust boundary. |

## Reduction implemented in this batch (safe, no feature removed)

1. **Auto update check is now opt-in.** `PREF_AUTO_CHECK` default
   `true → false` in `AppUpdatesManager.checkUpdatesIfNeeded` and in
   `UpdatesScreen` (so the toggle shows the true state). Existing users who
   explicitly enabled it keep it; everyone else stops phoning GitHub on
   settings-open until they opt in. Manual "check now" is untouched.
2. **Update checks only query installed plugins.**
   `checkAllUpdates` previously fetched latest tags for all 8 plugins
   (comment said: so a later-installed plugin shows state early) — 8
   GitHub calls revealing the full plugin catalogue interest. Now filtered
   by `getInstalledVersion(context) != null`.

Not changed, deliberately: OPEN-trigger fetches (plugin pages, dictionary
manifest, sound-pack index) — each needs a small UX decision (tap-to-check
button + stale-state copy) and belongs in its own batch with device proof;
host moves (LeanBitLab → TypeMova) need the destination repos to exist.

## End state this audit points to

Standard = the connected flavor (cloud BYOK AI, downloads, opt-in update
checks). Offline = no INTERNET, everything arrives by file import or an
installed plugin app. Each LeanBitLab download either re-hosts under
TypeMova or becomes an owned AIDL plugin; when the last one moves, the
Standard core's remaining traffic is only what the user explicitly asked
for, to hosts TypeMova controls or the user's own providers.
