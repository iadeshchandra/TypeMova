# TypeMova website — deploy runbook (owner-hand)

The site in `website/` is plain static HTML/CSS: **no build step, no
JavaScript, no analytics, no trackers, no external fonts or CDNs**
(Inter/JetBrains Mono render only if already installed on the visitor's
device; otherwise the system font stack is used). It is hosted on
**Firebase Hosting, project `typemova`, Spark (free, $0) plan** — static
hosting only, no functions/database, so nothing here can bill.

Expected live address: **https://typemova.web.app**
(canonical/OG/sitemap URLs in the pages already use this address; if the
project's default site name differs, update those URLs before deploying).

## One-time setup (owner, ~5 minutes)

1. Confirm the Firebase project `typemova` exists and is on the **Spark**
   plan (Firebase Console → project settings → Usage and billing).
   Do **not** upgrade to Blaze for this site; it is never needed.
2. In the console, open **Build → Hosting** and click **Get started**
   once (this creates the default site). You can close the wizard after
   the site exists; the deploy below does the rest.
3. Install the Firebase CLI on the machine you deploy from (once):
   `npm install -g firebase-tools`, then `firebase login` and sign in
   with the account that owns the `typemova` project.

## Deploy (every time)

From the repository root (where `firebase.json` and `.firebaserc` live):

```bash
firebase deploy --only hosting --project typemova
```

That uploads the `website/` folder as-is. `cleanUrls` is on, so
`/download`, `/privacy`, `/faq`, `/donate` work without `.html`;
unknown paths serve `website/404.html`. Security headers and cache
rules are in `firebase.json` (HTML revalidates, `/assets/` caches a week).

## Verify after deploy (2 minutes)

1. Open https://typemova.web.app — hero, 13 language cards, footer.
2. Click through Download / Privacy / FAQ / Donate and one bogus URL
   (e.g. `/nope`) to see the 404 page.
3. Check on your phone at phone width (the layout is responsive;
   desktop-only checks miss the phone view).
4. Optional: paste the URL into any link-preview checker to confirm the
   Open Graph card (`/assets/og.png`) shows.

## Updating content

- Edit the `.html` files in `website/` directly — there is no build.
- Privacy page must stay faithful to `docs/PRIVACY.md`; update both
  together, and bump the "Last updated" date in both.
- Language examples on the home page come from
  `docs/phonetic/testwords.md` / the pack dictionaries — only publish
  examples that exist there.
- Donations page: add a link **only** when a channel is live and
  verified (see `docs/DONATIONS.md` decision, 2026-12-19). No
  placeholder links, no personal payment details.
- After adding/removing a page, update `website/sitemap.xml` and the
  nav/footer links in every page.

## Rollback

Firebase Console → Hosting → release history → **Rollback** on the
previous release. Instant, no redeploy needed.

## Costs / limits (Spark)

Static hosting on Spark includes a free monthly transfer/storage quota
that this site (well under 1 MB total) will not approach. No card is
required and no Blaze upgrade is needed — if any screen asks for one,
stop; something is configured beyond static hosting.
