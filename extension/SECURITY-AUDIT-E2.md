# E2 security audit (own code, 2026-12-24)
- XSS: only innerHTML is static shadow style; user/AI text textContent. CSP script-src 'self'.
- Keys: session storage or AES-GCM/PBKDF2-600k wrapped local; never sync, never logged, masked, errors redacted, unlock options-sender only, memory cache dies on worker restart.
- Disclosure: background-minted one-shot token bound text+provider+action, 60s, replay blocked (harness 10/10).
- Privacy guard: password/OTP/payment/incognito/deny/OTP-text/card blocked before disclosure.
- Network: host_permissions only Gemini+Groq; custom endpoint https-only + origin grant check; 30s timeout/cancel; 8k cap.
- Prompt injection: delimited data fence + system instruction; user words preserved.
Residual: live provider calls unverified (no key); browser load-unpacked walk owed; worker restart re-locks wrapped key (honest).
