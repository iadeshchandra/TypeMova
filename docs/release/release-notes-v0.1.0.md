<!-- DRAFT for owner approval. At release time this file must ALSO be copied to
     docs/releasenote/release_notes_v0.1.0.md — that is the path
     docs/scripts/generate_release_notes.py reads. The script injects real
     APK sizes into the table below. Delete this comment in the copy. -->

## TypeMova 0.1.0 — first early release

**Type in your language.** Type how you speak. Send how you meant it.

This is the first public release of TypeMova: a free, open-source
(GPL-3.0), privacy-first keyboard for Android. It is an **early release** —
the features below are built and CI-tested, but TypeMova has not yet had
wide real-device testing. Please treat it as a preview, keep your current
keyboard installed as a fallback, and tell us what breaks
([issues](https://github.com/iadeshchandra/TypeMova/issues)).

### What's inside

- **Kothon — Bangla phonetic typing.** Type the way you chat and get proper
  Bangla: `kemon acho` → কেমন আছো, `kmon` → কেমন. Conjuncts, mixed
  Bangla–English sentences, Bangla digits, and দাঁড়ি on double space.
  Space commits exactly what the preview shows.
- **Hindi phonetic pack** (Devanagari), proving the same language-generic
  engine. More languages are planned as packs.
- **Smart clipboard + Snippets.** Searchable history with type filters,
  pins that never expire, and folders. One-tap actions for phone numbers,
  links and addresses (call / WhatsApp / Maps). OTP codes are detected for
  one-tap paste and then auto-deleted; sensitive clips expire fast.
  Snippets unify saved clips, text expanders and saved replies.
- **GIF plugin (separate app).** Search, trending, categories, recents and
  favourites with one-tap insert — in a separate plugin so the core
  keyboard itself needs no internet permission. Bring your own
  KLIPY/GIPHY key. The Offline flavour uses local emoji/kaomoji/stickers
  only.
- **Writing layer (preview-before-apply).** Proofread, rewrite and tone
  actions that always show a preview first — nothing is changed without
  your tap. Bring your own AI key (Standard) or keep AI off entirely; the
  keyboard is complete with AI switched off, and typing never waits on it.
- **Privacy by construction.** No account, no tracking, no ads.
  Incognito mode pauses learning and clipboard saving. One tap erases
  everything learned.
- **Two flavours.** **Standard** allows opt-in cloud features through
  plugins. **Offline** has **no internet permission at all** — nothing can
  leave the device, by construction, not by promise.

### Which APK do I install?

| Flavor | File | Internet | Best for | Size |
|:---|:---|:---|:---|:---:|
| **Standard** (recommended) | `1-TypeMova_0.1.0-standard-release.apk` | Optional (plugins/AI only) | Most people; GIF plugin + bring-your-own-key AI | - |
| **Offline** | `2-TypeMova_0.1.0-offline-release.apk` | None — no internet permission | Maximum privacy; everything on-device | - |

Both can be installed side by side. Android 6.0 (API 23) or newer.
After installing, enable TypeMova in Android Settings → Languages & input
→ On-screen keyboard, then select it as your current keyboard.

### Verify your download

Download `SHA256SUMS.txt` with the APKs, then in that folder run
`sha256sum -c SHA256SUMS.txt` (macOS: `shasum -a 256 -c SHA256SUMS.txt`;
Windows: compare `Get-FileHash` output). Every line must say `OK`.

### Known limits in 0.1.0

- Early release: limited real-device testing so far. Expect rough edges;
  please report them with your phone model and Android version.
- Writing layer is English-first; Bangla/Hindi writing help is planned.
- GIF search needs the separate plugin app and your own KLIPY/GIPHY key.
- No Google Play or F-Droid listing yet — GitHub Releases is the only
  official source for now. F-Droid is planned; Play comes later.
- Dictionaries/language data download on demand in Standard; Offline
  relies on what ships in the APK and local packs.

### Lineage & licence

TypeMova is a fork of [LeanType](https://github.com/LeanBitLab/LeanType),
built on [HeliBoard](https://github.com/Helium314/HeliBoard),
[OpenBoard](https://github.com/dslul/openboard) and the AOSP LatinIME
keyboard — thank you to those projects. TypeMova is free software under
the **GNU General Public License v3.0**, and always will be: no paywall,
no premium tier, no ads. If it helps you, voluntary donations (channel to
be announced) and bug reports are the ways to support it.

Built by **SyncOps Studio** — *Work that proves itself.*
