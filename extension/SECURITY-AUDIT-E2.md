# E2 security audit (own code, 2026-12-24)
- XSS: only innerHTML is static shadow style; user/AI text textContent. CSP script-src 'self'.
- Keys: session storage or AES-GCM/PBKDF2-600k wrapped local; never sync, never logged, masked, errors redacted, unlock options-sender only, memory cache dies on worker restart.
- Disclosure: background-minted one-shot token bound text+provider+action, 60s, replay blocked (harness 10/10).
- Privacy guard: password/OTP/payment/incognito/deny/OTP-text/card blocked before disclosure.
- Network: host_permissions only Gemini+Groq; custom endpoint https-only + origin grant check; 30s timeout/cancel; 8k cap.
- Prompt injection: delimited data fence + system instruction; user words preserved.
Residual: live provider calls unverified (no key); browser load-unpacked walk owed; worker restart re-locks wrapped key (honest).

# Detect addition audit (0.3.0, own code)
- On-device estimate (`src/detect.js`) is pure: no network, no storage, no
  logging. Result labelled estimate/not proof everywhere (popup, side
  panel, copy report, model verdict); bands never accuse.
- New permission `contextMenus`: one selection-context item only. Selected
  text stashed in `chrome.storage.session` (never local/sync), capped
  20k chars, read once by the panel then removed; incognito/site-denied
  flags travel with it so the AI second opinion stays blocked there.
- AI second opinion reuses the E2 path unchanged: privacy guard
  (password/OTP/payment/incognito/deny/secret patterns) -> background
  disclosure -> one-shot token bound to exact text+provider+action
  "detect" -> BYOK provider. Prompt fences text as data; model must
  return JSON; verdict parsed/clamped, reasons rendered via textContent.
- Popup/side-panel rendering: all user/model text via textContent; gauge
  width is a clamped number. No new innerHTML, no eval, CSP unchanged.
- Calibration honesty: authored fixtures only (human avg ~18, AI-style
  avg ~65; human not-flagged-AI 8/8, AI-style not-flagged-human 8/8,
  strict bands 7/8 + 3/8, rest Mixed). Not a real-world accuracy claim;
  formal human and non-native writing can score Mixed — stated in UI.
Residual: real Chrome load-unpacked walk (context menu -> panel,
disclosure -> verdict) and live provider call still owed; no key used.
