# TypeMova offline-AI plugin — plan

## Why

Today "offline AI" means the keyboard downloads LeanBitLab's
`ai_plugin-<abi>.apk` from GitHub and loads its code into the keyboard
process with `DexClassLoader` (`latin/ai/OfflineAiLoader.kt:33-76,148-175`,
interface `latin/ai/IOfflineAiProvider.kt`). That is the opposite of
ownership: third-party code, third-party release cadence, inside the most
sensitive process on the phone. The GIF plugin already proved the better
pattern in this repo: a separate installed app, explicit-package AIDL bind,
cert pinning, BYOK. This plan applies the same pattern to offline AI.

## What this batch stages (`ai-plugin/`, mirroring `plugin/`)

- `ai-plugin/` — standalone Gradle project (AGP 8.7.3 / Kotlin 2.0.21, same
  as the GIF plugin), `applicationId = app.typemova.keyboard.ai`,
  minSdk 23, ABIs arm64-v8a + x86_64.
- **No INTERNET permission** in its manifest. Models cannot be downloaded
  by the plugin even if it wanted to.
- AIDL contract v1 (`IAiEngine`/`IAiCallback`), staged identically on both
  sides: `ai-plugin/app/src/main/aidl/...` and
  `app/src/main/aidl/app/typemova/keyboard/ai/...`. Tasks: proofread,
  translate, rewrite. Async oneway + callback, cancel by request id,
  honest error codes (`ERR_NO_MODEL`, `ERR_ENGINE_NOT_BUILT`, …).
- Bring-your-own GGUF: `ModelPickerActivity` (system file picker) →
  `ModelStore` copies into private storage via a `.part` file, validates
  the GGUF header (`GgufHeader.kt`, v2/v3), enforces size/RAM/storage
  guardrails (`ModelGuard`), records SHA-256. The keyboard never sees the
  model file or its path — only a display name.
- `PromptBuilder` (ChatML, user text fenced against template-token
  breakout), `EngineCore` (request/cancel/state above the bridge),
  `AiEngineService` (caller-package allowlist: the four TypeMova keyboard
  applicationIds).
- Unit tests (`AiPluginTest`): GGUF parsing, guard thresholds, prompt
  fencing, engine wiring, and the honest-failure paths.
- **No fake inference.** The native bridge is `UnavailableNativeBridge`:
  generation returns `ERR_ENGINE_NOT_BUILT` and the picker screen says so.
  A keyboard must never present invented text as an AI result.

## Contract with the core (seam map for the wiring batch)

Not wired in this batch — deliberately, because switching the core before
the native engine exists would remove a working feature. When the engine
lands, the core change is:

1. `latin/ai/OfflineAiLoader.kt` → replaced by an `AiPluginManager`
   modelled on `latin/gif/GifPluginManager.kt` (bind
   `Intent("app.typemova.keyboard.ai.ENGINE").setPackage("app.typemova.keyboard.ai")`,
   cert-digest pinning, `<queries>` entry in the main manifest).
2. `ProofreadHelper` (both flavors) calls the AIDL engine for
   proofread/translate/rewrite when the user selects "on-device model";
   cloud BYOK (Standard) and rule-based fallback stay as they are.
3. `LoadOfflineAiPluginPreference` becomes an install/status page (like
   the GIF settings page) instead of a download-into-process page; the
   LeanBitLab URL and `PluginUpdateHelper` call for offline-AI are deleted,
   and `AppUpdatesManager.PLUGINS` points at the TypeMova AI plugin repo.
4. Works in **both** flavors: the Offline core gains real on-device AI
   without gaining INTERNET — the plugin holds the model, neither app
   holds the network.

## The native engine (next batch, the real work)

- llama.cpp via JNI behind `NativeBridge` (load/generate/unload already
  shaped for it), built in CI per ABI, `.so` inside the plugin APK.
  Pin a llama.cpp tag; vendor or submodule — decide with the build batch.
  License: MIT, compatible; keep notices.
- Prefer the chat template embedded in GGUF metadata; `PromptBuilder`
  ChatML is the fallback.
- Streaming tokens over the callback (contract v2: `onPartial`) once
  generation is real; v1 returns the finished text, matching today's
  proofread UX.
- Signing: same release keystore family as core/GIF plugin (owner-hand);
  then enable cert pinning on both sides.

## Model hosting — honest position

**TypeMova hosts no models.** Reasons: model files are 0.4–5 GB (hosting
+ bandwidth cost against the $0 envelope), licences vary per model and
some forbid redistribution, and a hosted catalogue makes TypeMova the
publisher of whatever a model says. Bring-your-own-file keeps cost at
zero, licence responsibility with the user who chose the model, and the
privacy story absolute. The picker screen and docs may *name* known-good
GGUF families and where their publishers distribute them (e.g. Hugging
Face model pages) — linking is not hosting — but the plugin itself can
never fetch them (no INTERNET). If a curated one-tap catalogue is ever
wanted, it belongs in the Standard core as an explicit download into the
plugin via a shared URI, not in the plugin.

## Size & device limits (tell users plainly)

| Model class (Q4 quant) | File size | Realistic device |
|---|---|---|
| 0.5–1.5B params | ~0.4–1.0 GB | 3–4 GB RAM phones; proofread/short rewrite OK, translation basic |
| 3B params | ~1.9 GB | 6 GB+ RAM; the sweet spot for proofread/translate |
| 7–8B params | ~4.1–4.9 GB | 8–12 GB RAM flagships only; slow on keyboard timescales |

- `ModelGuard` enforces this: model >75% of total RAM is refused at
  import, 45–75% imports with a "large for this phone" warning.
- 32-bit ARM is excluded (address space); arm64 + x86_64 only.
- Generation speed on phone CPUs is roughly 5–25 tokens/sec for 1–3B
  models — proofreading a paragraph takes seconds, not milliseconds.
  The UI must show progress and allow cancel (contract already does).
- Bangla/Hindi quality depends entirely on the chosen model; small
  English-first models will disappoint. Docs should recommend
  multilingual instruct models and say so honestly.
- Battery/heat: sustained generation is the heaviest thing the keyboard
  ecosystem does; unload on trim/idle (core already has `onTrimMemory`
  discipline in `OfflineAiLoader:286` to carry over).

## What is NOT proven yet

This batch is a skeleton: it has not been compiled (no JDK/Android SDK in
the staging environment), not run on a device, and contains no inference.
Tests are staged for CI (`./gradlew test` in `ai-plugin/`); GGUF fixture
logic was mirror-checked in Python. First proof owed: CI build of
`ai-plugin/` + install beside the keyboard + bind + honest
`ERR_ENGINE_NOT_BUILT` round-trip, before any llama.cpp work.
