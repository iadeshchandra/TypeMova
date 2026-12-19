# TypeMova — store listing notes

Prepared 2026-12-19 against main `04064f0`, version 0.1.0 (versionCode 1).
Status honesty: this is an **early/beta** release. On-device testing by the
owner has **not** happened yet, so no listing copy claims floor-testing,
device coverage, ratings, download counts or user numbers. Copy says
"early release" in all three locales.

## Identity

| Field | Value |
|---|---|
| App name | TypeMova Keyboard |
| Package (Standard) | `app.typemova.keyboard` (has INTERNET permission) |
| Package (Offline) | `app.typemova.keyboard.offline` (no INTERNET permission) |
| GIF plugin (separate app) | `app.typemova.keyboard.gif` |
| Version | 0.1.0, versionCode 1 |
| Min Android | API 23 (Android 6.0); target API 35, compile API 36 |
| Licence | GPL-3.0-only (see LICENSE / NOTICE.md); free forever, donations only |
| Developer | SyncOps Studio |
| Source | https://github.com/iadeshchandra/TypeMova |
| Privacy policy | `docs/PRIVACY.md` (needs a public URL + contact email before any submission) |

## Categories and tags

- **Google Play:** category **Tools** (keyboard apps sit in Tools;
  Productivity is the acceptable alternative — Tools is the more accurate
  shelf for an input method and where comparable keyboards live). Tags
  (Play allows up to 5, chosen from Play's fixed list at submission):
  pick the closest available equivalents of *keyboard*, *typing*,
  *language*, *productivity*, *customization* — verify against the live
  tag list in Play Console, it changes.
- **F-Droid:** categories `Keyboard & IME` and `Writing` (set in
  `docs/fdroid/app.typemova.keyboard.yml`; offline flavour recommended —
  see that file for the applicationId rename and AntiFeatures reasoning).
- **GitHub Releases** (first release channel): no category system; use
  the changelog text from `fastlane/.../en-US/changelogs/1.txt`.

## Listing copy status

| Locale | Title | Short (≤80) | Full (≤4000) | Changelog 1 (≤500) |
|---|---|---|---|---|
| en-US | TypeMova Keyboard (17) | 70 chars | 2,865 chars | 488 chars |
| bn-BD | TypeMova কীবোর্ড (16) | 65 chars | 2,874 chars | 496 chars |
| hi-IN | TypeMova कीबोर्ड (16) | 66 chars | 2,926 chars | 498 chars |

Character counts are Unicode code points, verified by script at staging
time. bn-BD is a new locale; hi-IN replaces the inherited LeanType copy;
en-US full description replaces the inherited LeanType copy (title/short
were already TypeMova and are staged unchanged).

**Stale locales — owner decision needed, NOT staged for deletion:**
de-DE, es-ES, fr-FR, it-IT, ja-JP, nl-NL, pl-PL, pt-BR, ru-RU, tr-TR,
uk, zh-CN still carry upstream LeanType title/short/full copy. Publishing
them as-is would advertise the wrong app. Options: delete them until real
translations exist (recommended), or commission translations. They are
left untouched in the repo by this staging; do not submit a listing that
includes them unchanged.

**Upstream changelogs:** en-US `changelogs/` contains inherited files for
versionCodes 1001–4xxx. Ours is versionCode 1, staged as `changelogs/1.txt`
in each of the three locales. The inherited files should be removed before
any fastlane/F-Droid submission so stores do not show another app's release
history — flagged here, not staged as deletions.

## Graphics status

| Asset | Spec | Status |
|---|---|---|
| App icon (Play/F-Droid) | 512×512 PNG, ≤1 MB | `fastlane/.../en-US/images/icon.png` exists, 512×512. **Unverified visually** — confirm it is the Keycap-T TypeMova icon, not an upstream LeanType icon, before submission. |
| Phone screenshots | Play: 2–8, 16:9 or 9:16, 320–3840 px/side; F-Droid reads `phoneScreenshots/` | 9 files exist (`1.png`–`9.png`). **Unverified** — likely inherited upstream shots; do not publish until replaced with real TypeMova screenshots from a device (owner device test pending). Play accepts at most 8, so one must go regardless. |
| Feature graphic (Play only) | 1024×500 PNG/JPG | **Missing.** Needs creating (brand art exists in repo `art/`; export at spec). Not required for F-Droid/GitHub. |
| Tablet screenshots | Optional on Play | None; skip for 0.1.0. |
| Promo video | Optional | None; skip. |

## Content rating notes

- No user-generated content is hosted or shared by us; no social features,
  no chat, no location sharing, no purchases, no ads, no gambling, no
  violence/sexual content in the app itself.
- Expected Play rating: **Everyone** (IARC questionnaire: answer No across
  violence/sexuality/language/controlled substances/gambling; "users can
  interact / share content" — the keyboard itself provides no interaction
  channel; optional BYOK AI/GIF calls go to the user's own provider
  account. If the questionnaire's "shares user-generated content with
  third parties" is read strictly for the Standard flavour, declare it
  there and let IARC decide; the Offline flavour has no such path.)
- GIF plugin note: GIF results come from KLIPY/GIPHY under the user's own
  key; content filtering is the provider's. If the plugin is ever listed
  separately, its rating must reflect third-party GIF content — do not
  assume Everyone for the plugin.

## Target audience

- General audience (Play target age: 13+ is the safe declaration for a
  keyboard with optional third-party AI/GIF; not designed for children,
  not in Designed-for-Families). Primary early users: Bangla speakers who
  chat in Roman Bangla, Hindi phonetic typists, and privacy-conscious
  users who want a free open-source keyboard.
- No account, so no age gate is implemented or needed for the core app.

## Pre-submission checklist (owner-hand items)

1. Device test on a real phone; replace screenshots with real ones.
2. Verify icon.png is the TypeMova Keycap-T mark.
3. Decide stale locales + inherited changelogs (delete recommended).
4. Add public contact email to `docs/PRIVACY.md`; publish policy URL.
5. Create 1024×500 feature graphic if/when going to Play.
6. F-Droid: rename metadata to `app.typemova.keyboard.offline.yml` for
   the offline build, set the release commit, submit MR to fdroiddata.
7. Play (later, separate decision): developer account, Data safety form
   (draft in `docs/PRIVACY.md` appendix), IARC questionnaire, tags.
