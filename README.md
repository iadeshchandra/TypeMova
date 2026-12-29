# TypeMova

**Type in your language.**
*Type how you speak. Send how you meant it.*

TypeMova is a free, open-source, privacy-first keyboard for Android — built
so everyone can type the way they actually speak, in their own language,
and send it the way they meant it.

> **Status: early release in preparation (v0.1.0).** Phases 1–5 are built
> and CI-green: rebrand, phonetic engine (Kothon Bangla + Hindi), smart
> clipboard + Snippets, GIF plugin, and the writing layer. The first
> public release is being prepared on GitHub Releases (see
> [docs/release/RELEASE-PLAN.md](docs/release/RELEASE-PLAN.md)); wide
> real-device testing is still ahead, so expect rough edges and please
> report them. The full phase plan is in [ROADMAP.md](ROADMAP.md).

<!-- Screenshots: none yet. Real device captures are planned in
     docs/store/SCREENSHOT-PLAN.md — we do not publish mock-ups as if they
     were the app. This section will show actual screenshots once taken. -->

## Why TypeMova

Most keyboards make you adapt to them: switch languages manually, fight
autocorrect, give up your typing data, or pay for the good features.
TypeMova takes the opposite side:

- **Type how you speak** — a phonetic engine that understands chat
  spelling. The first language pack is **Kothon** (Bangla): type
  `kemon acho` and get কেমন আছো, `kmon` and get কেমন — conjuncts, mixed
  Bangla–English sentences and all. Space commits exactly what the preview
  shows. The engine is language-generic by design; Hindi is pack #2, and
  more languages are planned as packs.
- **Send how you meant it** — a writing layer (proofread, rewrite, tone)
  with **preview-before-apply**: nothing changes without your tap. It
  runs with *your own* AI key (Standard) or stays off; the keyboard is
  complete with AI switched off, and keys never wait on the AI.
- **Your words stay yours** — two flavours: **Standard** (opt-in cloud
  features through separate plugins) and **Offline** (no internet
  permission at all). No account, no tracking, no ads. Incognito mode
  pauses learning and clipboard saving; one tap erases everything learned.
- **The everyday tools, done properly** — a smart clipboard with pins
  that never expire, folders, OTP detection with auto-delete, entity
  actions (call, WhatsApp, Maps), and one unified Snippets system for
  clips, expanders and saved replies. A GIF system (search, trending,
  recents, favourites; bring your own KLIPY/GIPHY key) lives in a separate
  plugin so the core keyboard keeps no internet permission.
- **Fast on real phones** — designed for 2 GB RAM devices and weak
  networks. Keys never wait on the engine or the AI.
- **100% free and open source, forever** — no paywall, no premium tier,
  no ads. Development is supported by voluntary donations only.

## Features at a glance

| Feature | Standard | Offline |
|:---|:---:|:---:|
| Kothon Bangla phonetic typing | ✅ | ✅ |
| Hindi phonetic typing | ✅ | ✅ |
| Smart clipboard (pins, folders, search) | ✅ | ✅ |
| Snippets (clips + expanders + saved replies) | ✅ | ✅ |
| OTP one-tap paste + auto-delete | ✅ | ✅ |
| Incognito (pauses learning + clipboard) | ✅ | ✅ |
| GIF search (separate plugin, your own key) | ✅ | ❌ local emoji/stickers only |
| Writing layer (your own AI key, preview-first) | ✅ | ❌ AI off / on-device planned |
| Internet permission | Optional, plugins/AI only | **None at all** |

Honest limits today: writing layer is English-first; GIF search needs the
plugin app plus your own KLIPY/GIPHY key; real-device testing is still
narrow (early release).

## Official downloads — verify before you install

TypeMova is open source, so anyone can fork the code — but only these
channels are official:

- **Website:** https://typemova.web.app
- **Source & releases:** https://github.com/iadeshchandra/TypeMova
- **Studio:** https://syncopsstudio.web.app

Anything claiming to be TypeMova on a store or download site that is
not linked from the website is not us. Verify release APKs against
`SHA256SUMS.txt`; test/debug APKs use a public debug key and are not
official releases. The TypeMova name and logo are **not** covered by
the GPL licence of the code — forks must use their own name and icon.
See [TRADEMARK.md](TRADEMARK.md) and [SECURITY.md](SECURITY.md).

## Install

1. **GitHub Releases (first, official):**
   [github.com/iadeshchandra/TypeMova/releases](https://github.com/iadeshchandra/TypeMova/releases)
   — download `1-TypeMova_<version>-standard-release.apk` (recommended)
   or `2-TypeMova_<version>-offline-release.apk`, plus `SHA256SUMS.txt`,
   and verify with `sha256sum -c SHA256SUMS.txt` before installing.
   Android 6.0 (API 23) or newer.
2. **F-Droid: planned.** Submission follows the first GitHub release and
   device testing. Note for later: F-Droid-signed and GitHub-signed
   copies cannot update over each other — pick one source and stay with it.
3. **Google Play: later.** No Play listing yet; anything claiming to be
   TypeMova on a store today is not us.

After installing, enable TypeMova in Android Settings → Languages & input
→ On-screen keyboard, then select it as your current keyboard. Keep your
previous keyboard installed while TypeMova is in early release.

## Support / donations

TypeMova is free forever. If it saves you time every day, voluntary
donations keep development going — the donation channel is being set up
(see [docs/DONATIONS.md](docs/DONATIONS.md)); links will appear here once
live. Until then, the best support is a bug report with your phone model
and Android version, a language pack, or telling a friend who types
Bangla/Hindi in chat spelling.

## Roadmap

The full phase plan — foundations, fork & rebrand, phonetic engine +
Kothon, smart clipboard, GIF plugin, writing layer, floor test & release —
is in [ROADMAP.md](ROADMAP.md). Releases land on GitHub Releases first,
then F-Droid; Play later.

## Contributing

Contributions are welcome — code, language packs, dictionaries, testing
on real devices, translations and documentation. Start with
[CONTRIBUTING.md](CONTRIBUTING.md).

## Lineage & licence

TypeMova is a fork of [LeanType](https://github.com/LeanBitLab/LeanType),
itself built on [HeliBoard](https://github.com/Helium314/HeliBoard),
[OpenBoard](https://github.com/dslul/openboard) and the AOSP LatinIME
keyboard. We are grateful to those projects and their contributors; see
[NOTICE.md](NOTICE.md) for attribution. TypeMova is licensed under the
**GNU General Public License v3.0** (see [LICENSE](LICENSE)), like its
ancestors.

## About

TypeMova is built by **SyncOps Studio** — *Work that proves itself.*
