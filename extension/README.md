# TypeMova Writing — browser extension (0.3.1: BYOK AI + 13 packs + AI-text check)

Free, open-source writing help in any web text field, by SyncOps Studio.
The browser surface of the [TypeMova keyboard](https://typemova.web.app).

**No account, no tracking, no TypeMova server.** Grammar rules and phonetic
typing run 100% on-device. AI is optional and bring-your-own-key (BYOK):
your text goes only to the provider you chose, only after a pre-send
disclosure you confirm, and every result is preview-before-apply.

## What it does

- **Grammar & spelling underlines** in text inputs, textareas and
  contentEditable fields: common typos, repeated words, sentence
  capitalization, spacing, punctuation, a/an. Click an underline → preview
  card → Accept or Dismiss. Your text never changes without your tap.
  This on-device layer is always available, offline, labelled
  "On-device rules (no AI)" whenever it stands in for AI.
- **Phonetic typing chip in 13 languages**: type roman chat spelling, tap
  the chip to use native script — Bangla (Kothon) `kemon acho → কেমন আছো`,
  chat spelling `kmon → কেমন`, Hindi `kaise ho → कैसे हो`, plus Assamese,
  Nepali, Marathi, Urdu (right-to-left), Punjabi, Gujarati, Tamil, Telugu,
  Malayalam, Kannada and Odia. English guard words (`please`, `online`…)
  stay English. Packs are lazy-loaded per language from `packs/*.json`
  (subsets of the keyboard repo's `docs/phonetic/packs/`, the single
  source of truth).
- **Optional AI with your own key**: fix, formal/friendly/short/confident
  tone, synonyms, translate EN/BN/HI — via Google Gemini, Groq, or any
  OpenAI-compatible HTTPS endpoint (your server counts). Side panel is the
  long-text workspace. Before anything is sent, a disclosure names the
  provider and the exact character/word count; the approval is one-shot
  and bound to that exact text. No key (or a locked key) is not an error:
  you get the on-device rules, labelled as such.
- **Key storage honesty**: `chrome.storage.local` is not encrypted, so a
  key is either session-only (`chrome.storage.session`, dies with the
  browser) or passphrase-wrapped (AES-GCM, PBKDF2 600k, unlocked per
  session, held in worker memory only). Keys never enter sync storage,
  are never logged, and are sent only to their own provider.
- **AI-text check (estimate, not proof)**: right-click any selected text →
  "Check with TypeMova", use the popup check button, or paste text in the
  side-panel **Detect** tab. On-device signals (sentence rhythm/burstiness,
  vocabulary diversity, formulaic transitions, word predictability,
  personal voice, punctuation, repeated starters) give a 0–100 AI-leaning
  estimate with every signal shown: Likely human / Mixed signals / Likely
  AI. Works offline, nothing is sent. Under 50 words is flagged unreliable;
  signals are tuned on English and weaker for Bangla/Hindi. **No detector
  can prove authorship** — the result is never an accusation, and the copy
  report always carries that disclaimer. Optional AI second opinion uses
  your own key through the same privacy guard + pre-send disclosure, and is
  labelled a model opinion.
- **Private by design**: activates per tab when you tap the toolbar button
  (activeTab); all-sites access is an optional grant in Settings, and a
  custom AI endpoint asks permission for that one origin only. Password,
  one-time-code and payment fields are never read or sent; AI is off in
  incognito. Site allow/deny lists in Settings.

Honest limits: Google Docs canvas and closed shadow-DOM editors are not
supported; rule-based checks are a helpful floor, not Grammarly-depth
English; AI quality, price and privacy are your provider's, under your
account with them. If the browser restarts the background worker, a
wrapped key locks again and a pending disclosure expires — you simply
unlock/confirm again.

## Install (unpacked, for testing)

1. Open `chrome://extensions` (Edge: `edge://extensions`).
2. Turn on **Developer mode**.
3. **Load unpacked** → select this `extension/` folder.
4. Pin **TypeMova Writing**, open any page with a text field, tap the icon,
   then **Activate on this tab**. Type `teh kemon acho` to see both systems.
   To check text: select a paragraph, right-click → **Check with TypeMova**.
5. Optional AI: open **Options**, pick a provider, paste your own key,
   choose session-only or passphrase-wrapped storage.

## Develop

- `src/rules.js` — pure rules + phonetic engine (no DOM, unit-tested).
- `src/content.js` — field detection, overlay underlines, preview card, chip.
- `src/ai.js` — BYOK providers (Gemini/Groq/OpenAI-compatible), prompt
  fencing, honest key-free errors; `TMWAI.run/start`.
- `src/keystore.js` — session keys + passphrase wrap/unwrap; never sync.
- `src/privacy.js` — field/text guard + one-shot disclosure tokens.
- `src/detect.js` — pure on-device AI-text estimate (signals, bands,
  model-verdict parsing, copy report); calibration fixtures in
  `tests/detect.test.js` print the honest hit rate on authored samples.
- `src/background.js` — MV3 service worker: injection, side panel, and the
  `tmw-disclosure` / `tmw-ai` / `tmw-unlock` / `tmw-lock` /
  `tmw-ai-status` / `tmw-open-sidepanel` message protocol (documented at
  the top of the file). Disclosure tokens are minted in the worker because
  `privacy.js` keeps them in module memory — mint and verify must share it.
- `packs/*.json` — 13 phonetic pack subsets (minified, lazy-loaded).
- `pages/` — popup, options, side panel.
- Tests: `node --test extension/tests/`
- Store zip: `extension/tools/build-zip.sh` (validates, then zips to
  `extension/dist/`). Listing + review prep: `STORE-LISTING.md` here and
  `docs/STORE.md` in the repo.

## Privacy

No telemetry, no analytics, no ads, no account — ever. Network traffic
exists only when you tap an AI action with your own key: that exact text,
to that provider, after disclosure. Full policy:
https://typemova.web.app/privacy

Licence: GPL-3.0, same as the keyboard.


Shortcuts (v0.3.1): Alt+T checks selected text; Alt+W opens the side panel. First install opens a welcome page.
