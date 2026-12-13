# TypeMova Roadmap

TypeMova is built in phases. A phase is "done" only when its acceptance
checks pass — including on a 2 GB RAM floor-test profile.

## Phase 0 — Foundations & gates
- Formal trademark check/filing (Bangladesh + India first) before launch
- Public repository, GPL-3.0 licence, lineage attribution
- Brand assets (icon set, adaptive-icon layers, monochrome variant)
- CI (GitHub Actions) building debug APKs on every push

## Phase 1 — Fork & rebrand
- Fork LeanType (GPL-3.0); rebrand to TypeMova
- Two flavours kept: **Standard** and **Offline** (no internet permission)
- Acceptance: CI-built APK installs and types on the 2 GB floor profile

## Phase 2 — Phonetic engine + Kothon
- Language-generic phonetic rule-pack engine (rules as data, not code)
- **Kothon** — Bangla pack #1: chat spelling, conjuncts, WYSIWYG preview
  (space commits exactly the preview), mixed Bangla–English, Bangla digits,
  দাঁড়ি on double space
- Hindi pack #2 (phonetic + Devanagari) proving the generic engine
- Acceptance: published test-word list passes 100%

## Phase 3 — Smart clipboard + Snippets
- Searchable history, type filters, never-expiring pins, folders
- Entity actions (call / WhatsApp / Maps / open link)
- OTP detection → one-tap paste → auto-delete; sensitive-clip fast expiry
- Incognito pauses clipboard saving; image clips stored in app files
- Unified Snippets: clipboard + text expander + saved replies, one system
- Acceptance: 500-clip scroll/search smooth on floor profile; OTP auto-delete
  and incognito proofs pass

## Phase 4 — GIF plugin (Standard flavour)
- Separate plugin app; core keyboard keeps no internet permission
- Search, trending, categories, recents, favourites, one-tap insert
- Offline flavour: local emoji / kaomoji / sticker packs only (stated plainly)
- Acceptance: GIF panel does not jank typing on the floor profile

## Phase 5 — AI writing layer
- Bring-your-own-key cloud providers (Standard) or on-device models (Offline)
- Proofread, rewrite and tone — English first
- Async and cancelable; never blocks keys; complete keyboard with AI off
- Acceptance: typing latency unchanged with AI on; no text leaves the device
  in the Offline flavour (network-log proof)

## Phase 6 — Floor test & release
- Full floor-test pass (2 GB RAM, weak network, clipboard, GIF, incognito, OTP)
- Accessibility basics, settings search, first-run wizard
- One-file backup / export / import
- Release: GitHub Releases + F-Droid first; Play Store later

## Later (V2 / V3)
- Multilingual writing layer; Wave 2/3 language packs (community-contributed)
- Open sticker-mashup packs; screenshot OCR chip
- Tablet/foldable excellence; community theme & pack ecosystem
