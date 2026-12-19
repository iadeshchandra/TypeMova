# Phase 5 — AI writing layer (TypeMova)

Grammarly-style writing help, open way: AI runs on the user's own key or on
the phone. No TypeMova server, no account, no telemetry. Core keyboard is
complete with AI off; keys never wait on AI (async, cancelable, second tap
cancels). Text leaves the device only after the user taps an AI action, and
the result preview names the provider. Offline flavor: on-device only.

## Seam map — what LeanType already had (verified in source, main bccd19a)

- **One AI door, flavor-split implementation, same API:**
  `ProofreadHelper.proofreadAsync / translateAsync / customAsync`
  (`app/src/{standard,offline}/java/helium314/keyboard/latin/utils/`).
- **Standard providers (BYOK):** Gemini (SDK), Groq, OpenAI-compatible
  (custom endpoint — Ollama/LM Studio/self-hosted work through it) in
  `ProofreadService.kt` (standard, 1,228 lines). Keys in
  EncryptedSharedPreferences. Model fetch, max-tokens, insecure-connection
  opt-in for local servers. Standard core declares INTERNET (upstream:
  updates/dictionary/AI) — removal audit still an owner decision.
- **Offline:** GGUF via downloadable plugin (`OfflineAiLoader`,
  `IOfflineAiProvider`, chat-format params), model path in settings.
  Plugin APK + models currently come from LeanBitLab releases — dependency
  to own later, same pattern as the GIF plugin. Offline flavor has no
  INTERNET permission; no cloud provider exists behind the door.
- **UI:** toolbar PROOFREAD / TRANSLATE / CUSTOM_AI_1..10 keys
  (`InputLogic.handleProofread/handleTranslate/handleCustomAIKey`),
  translate language selector, custom keys with user prompts + keyword tags
  (#proofread/#paraphrase/#summarize/#expand/#toneshift/#append...),
  settings in `AIIntegrationScreen` + `CustomAIKeysScreen`.
- **Safety already present:** async + cancel, editor/text-changed checks
  before insert, cut-off result rejection (`AiResultChecks`), preamble
  stripping for translations.

## Gaps vs blueprint that this slice closes

1. Results **auto-replaced** text with no preview → diff preview strip,
   Apply/Discard, never auto-replace. Undo remains the toolbar UNDO key
   (Ctrl+Z) plus Discard before apply.
2. No built-in rewrite styles/tone → Formal/Friendly/Short/Confident/Tone
   chips on the preview, strict prompt contracts EN/BN/HI, structured tone
   result (tone / how it reads / softer version).
3. No send guard → password fields, OTP-like text, and incognito mode
   block every AI action before dispatch (cloud and on-device).
4. No provider disclosure on result → preview names Gemini/Groq/
   OpenAI-compatible or "on-device model".
5. No no-AI basics → rule-based fixer (capitalization, punctuation spacing,
   double words, 161 authored typos + contractions, Bangla/Hindi danda
   spacing), labelled "On-device rules (no AI)", offered as fallback when
   an AI result is blank/cut-off/invalid. Both flavors, instant, offline.

## New pure core (`app.typemova.keyboard.writing`, no Android imports)

WritingAction/WritingPrompts (strict output contracts, injection guard,
preserve names/numbers/links/emoji, do-not-translate unless TRANSLATE),
WritingResponseParser (fence/preamble/quote stripping, per-action cut-off
guards, tone/synonym parsing), RuleBasedFixer, WritingPrivacyGuard,
WritingDiff, WritingLanguage (script detection). Tests:
`WritingCoreTest` (JUnit, in CI filter `app.typemova.keyboard.*`) +
Python mirror in `docs/writing/tests/` (131 cases).

## Honest limits

- Kotlin uncompiled locally (no JDK in VM); mirror tests are the local
  proof, CI JUnit + assemble is the gate. Live AI calls unverified — no
  user key in this environment; endpoints/prompts follow existing
  provider code paths.
- Preview strip can grow the IME window (~260dp worst case); results
  over 4 lines ellipsize — device check owed.
- Disclosure shows on the preview (after send); pre-send confirmation
  dialog was deliberately not added (tap = consent, provider named in
  settings + preview). Owner may revisit.
- Rule-based fallback is not offered when no API key is configured
  (helper toasts first) — follow-up slice.
- Synonyms action exists in core; no chip reaches it yet (needs a
  word-selection entry point). Translate-as-you-type remains the existing
  translate key + language selector; no live per-keystroke translation
  (would send partial text continuously — against the privacy law).
- On-device model choice/download UX unchanged from upstream; owning the
  offline-AI plugin is a later phase decision.
