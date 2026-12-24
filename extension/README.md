# TypeMova Writing — browser extension (E1 core)

Free, open-source writing help in any web text field, by SyncOps Studio.
The browser surface of the [TypeMova keyboard](https://typemova.web.app).

**E1 is 100% on-device rules — no AI, no account, no tracking.** Nothing you
type leaves your browser. Cloud AI with your own key (BYOK), tone/rewrite and
synonyms arrive in E2, always preview-before-apply with a pre-send disclosure.

## What E1 does

- **Grammar & spelling underlines** in text inputs, textareas and
  contentEditable fields: common typos, repeated words, sentence
  capitalization, spacing, punctuation, a/an. Click an underline → preview
  card → Accept or Dismiss. Your text never changes without your tap.
- **Phonetic typing chip**: type roman chat spelling, tap the chip to use
  native script — Bangla (Kothon) `kemon acho → কেমন আছো`, chat spelling
  `kmon → কেমন`, Hindi `kaise ho → कैसे हो`. English guard words
  (`please`, `online`…) stay English. More of the keyboard's 13 languages
  in later phases.
- **Private by design**: activates per tab when you tap the toolbar button
  (activeTab); all-sites access is an optional grant in Settings.
  Password, one-time-code and payment fields are never read. Site
  allow/deny lists in Settings. Settings live only in `chrome.storage.local`.

Honest limits: Google Docs canvas and closed shadow-DOM editors are not
supported; rule-based checks are a helpful floor, not Grammarly-depth English.

## Install (unpacked, for testing)

1. Open `chrome://extensions` (Edge: `edge://extensions`).
2. Turn on **Developer mode**.
3. **Load unpacked** → select this `extension/` folder.
4. Pin **TypeMova Writing**, open any page with a text field, tap the icon,
   then **Activate on this tab**. Type `teh kemon acho` to see both systems.

## Develop

- `src/rules.js` — pure rules + phonetic engine (no DOM, unit-tested).
- `src/content.js` — field detection, overlay underlines, preview card, chip.
- `src/background.js` — MV3 service worker, injection on activation.
- `packs/*.json` — phonetic pack subsets copied from `docs/phonetic/packs/`
  (single source of truth in the keyboard repo).
- Tests: `node --test extension/tests/`

## Privacy

No telemetry, no analytics, no ads, no account — ever. E1 makes zero network
requests. Full policy: https://typemova.web.app/privacy

Licence: GPL-3.0, same as the keyboard.
