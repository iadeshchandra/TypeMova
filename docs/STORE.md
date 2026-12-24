# TypeMova Writing — Chrome Web Store runbook (E3)

Status: **prep only. Nothing submitted, no fee paid.** Listing copy,
privacy text, permission justifications, screenshot plan and data-safety
answers are copy-paste ready in `extension/STORE-LISTING.md`. This file is
the process: gates, money, checklist, review risks.

## The $5 fee — owner-hand, NOT paid

- Chrome Web Store developer registration is a **one-time US $5 fee per
  Google account** (account-level, not per extension). One paid account
  can publish multiple extensions.
- **It has not been paid for TypeMova Writing, and Muse must not pay it.**
  Money decisions come to the owner first, with amount and purpose.
- Before paying anything, check whether the intended publisher Google
  account is *already* a registered developer (e.g. if Pixel Lens
  registration was completed on the same account, TypeMova Writing adds
  $0). Paying twice on two accounts splits the catalogue and the trust.
- Registration also requires: 2-Step Verification on the account, a
  publisher display name, and a verified contact email. New publishers
  have historically started with a small extension-count limit — confirm
  the current limit in the dashboard before planning a third extension
  on the same account.
- Decision needed from owner: which Google account is the publisher
  (brand account preferred over personal), and approval of the $5 if the
  account is not yet registered.

## Pre-submit gates (all must be true)

1. **Real-browser test of 0.3.0**: load unpacked in Chrome, walk popup →
   activate → grammar preview → phonetic chip (Bangla + one more pack +
   Urdu RTL) → disclosure → AI fix with a real key (Gemini and Groq) →
   side panel tone → options key save (session + wrapped + unlock) →
   deny-list site → incognito. No "finished" claim before this walk.
2. **Tests green**: `node --test extension/tests/` and
   `extension/tools/build-zip.sh` completes (it validates manifest, JS
   syntax, pack shape, referenced files, no eval).
3. **Privacy policy live**: the extension section from
   `extension/STORE-LISTING.md` published at
   https://typemova.web.app/privacy and reachable without login. The
   store form needs this URL; a 404 or keyboard-only policy is a
   rejection risk because BYOK text transfer must be disclosed.
4. **Assets from the real build**: 6 screenshots 1280×800 per the plan in
   `STORE-LISTING.md`, 128 icon, 440×280 promo tile. Clean profile, dummy
   masked key, no personal text.
5. **Version discipline**: manifest version (0.3.0) is higher than any
   previously uploaded package; zip built from the exact tree tested.

## Submit checklist (dashboard, in order)

- [ ] Owner: publisher account chosen; $5 paid **only if** account not
      already registered; 2-Step Verification on.
- [ ] Developer dashboard → New item → upload
      `extension/dist/typemova-writing-0.3.0.zip` (from `build-zip.sh`).
- [ ] Store listing tab: name/summary/description from `STORE-LISTING.md`
      (English), category Productivity, homepage + support URLs, icon,
      screenshots, promo tile.
- [ ] Add Bangla and Hindi localized listings from the same file.
- [ ] Privacy practices tab: single-purpose statement, one justification
      per permission (copy from `STORE-LISTING.md`), remote code = No,
      data collection = authentication info + website content (BYOK rows
      only), Limited Use certification ticked, privacy policy URL set.
- [ ] Distribution: public, all regions (phonetic wedge is global;
      no reason to geo-limit), free.
- [ ] Submit for review. Expect extra scrutiny on optional `<all_urls>`
      + AI data disclosure; the justifications are written for that.
- [ ] While in review: do not upload a replacement zip unless asked —
      each upload restarts the clock. Answer reviewer mail within a day.
- [ ] On approval: verify the live listing (name, summary, screenshots,
      privacy link), install from the store in a clean profile, repeat
      the gate-1 walk on the store build, then announce (website download
      centre + keyboard cross-link). Record version + date here.

## Review risks and our answers

| Risk | Mitigation already in the build/listing |
|---|---|
| Broad host permissions | `<all_urls>` is **optional**, off by default; default flow is activeTab per-tab. Custom AI endpoint requests only its single origin. Justification says so. |
| AI / user-text transfer | Declared openly in data-safety answers + privacy policy; pre-send disclosure, one-shot token, preview-before-apply. Under-declaring is the rejection; we declare. |
| Remote code | None: all JS + pack JSON bundled; build script greps for eval. |
| Single purpose | One purpose (writing assistance); phonetic + grammar + BYOK rewrite are facets of it, stated in the form. |
| Keyword/trademark spam | No competitor names anywhere in listing or screenshots. |
| Misleading "free AI" | Listing states provider may charge the user's own account; TypeMova is free. |
| Key handling | Session/wrapped storage, never sync, never logged; described in listing + privacy section. |

## After launch (E3+)

- Edge Add-ons and Firefox ports from the same MV3 tree (check sidePanel
  API differences on Firefox before promising it).
- Watch review feedback themes; permission or disclosure complaints get
  fixed in copy first, code second.
- Every release: bump version, rebuild zip via `build-zip.sh`, update
  screenshots only if UI changed, keep this file's status line honest.
