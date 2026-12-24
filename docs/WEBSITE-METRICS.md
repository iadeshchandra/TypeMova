# TypeMova website metrics — traffic without tracking

Owner ask (24 Dec 2026): design best practices + all metrics including SEO,
huge traffic for the studio and others. This doc is the system. The law that
shapes it: **no trackers, no analytics JavaScript, CSP `script-src 'none'`**
stays. We measure with aggregate, platform-side numbers that never identify a
visitor. That is not a limitation to apologise for — "this website does not
track you" is itself a ranking-and-trust asset for a privacy keyboard.

## Where the numbers come from (all free, all aggregate)

| Source | What it tells us | Who sets it up |
|---|---|---|
| Google Search Console | Queries, impressions, clicks, position, index coverage, per language page | Owner verify (below), Muse reads/reports |
| Bing Webmaster Tools | Same for Bing/DuckDuckGo-family traffic | Owner verify (import from Search Console) |
| Firebase Hosting console | Aggregate requests/bandwidth per day (Usage tab) | Already live; Muse checks in sittings |
| GitHub repo Insights → Traffic | Repo views, clones, referrers (14-day window) | Nothing; Muse checks weekly |
| GitHub Releases | APK download counts per release | Automatic at first release |
| Studio site enquiries | The money metric: "how did you hear of us?" | Owner notes source on every enquiry |

No cookies are set by typemova.web.app. No consent banner is needed because
there is nothing to consent to. That sentence is marketing copy we can say
truthfully and competitors cannot.

## Owner step: Search Console verification (one sitting, ~5 minutes)

1. Go to search.google.com/search-console, sign in with the studio Google
   account.
2. Add property → **URL prefix** → `https://typemova.web.app`.
3. Choose **HTML tag** verification. Copy the meta tag Google shows you and
   send it to Muse (it is a public verification string, not a secret — safe
   in chat). Muse adds it to `website/index.html`, pushes, auto-deploy runs,
   then you click **Verify**.
   - Alternative if you prefer: **HTML file** verification — send Muse the
     file name/content and it ships the same way.
   - Do NOT remove the tag later; verification is re-checked.
4. In Search Console → Sitemaps, submit `https://typemova.web.app/sitemap.xml`.
5. Bing: bing.com/webmasters → sign in → **Import from Google Search
   Console** (one click, no second verification), submit the same sitemap.

Note: the SyncOps Studio site has its own Search Console verification meta in
its index.html — never remove that one either. Two properties, two tags,
no conflict.

## UTM discipline (our own promotion links only)

When *we* post a link (YouTube description, Facebook post, Fiverr profile,
studio site), tag it so Search Console/referrers can attribute it:

`https://typemova.web.app/?utm_source=youtube&utm_medium=video&utm_campaign=launch`

Rules: lowercase, hyphens not spaces; never tag APK/download links (breaks
checksum trust); never tag links other people share for us; UTMs are read in
aggregate only — there is no analytics script collecting them per visitor.

## Weekly scorecard (Muse fills, owner glances — 10 minutes)

| Week of | GSC clicks | GSC impressions | Top query | Top language page | Repo views | Release downloads | Studio enquiries (source) |
|---|---|---|---|---|---|---|---|
| | | | | | | | |

Decision rules, so numbers turn into actions:
- A language page with impressions but low clicks → improve its title/meta.
- A query we rank 8–20 for → that language/guide gets the next content hour.
- Repo views up, downloads flat → download page friction; check it on a phone.
- Any studio enquiry mentioning TypeMova → record it; that is the funnel proof.

## SEO structure now live in v2

- 21 indexable URLs: home, 13 language pages, languages index, guides index,
  Bangla guide, download, privacy, FAQ, donate. 404 is `noindex`.
- Unique title + meta description + canonical per page; OG/Twitter cards;
  JSON-LD: SoftwareApplication + Organization (SyncOps Studio) on home,
  download and language pages; FAQPage on FAQ + each language page; Article
  on the guide. (JSON-LD is a data block, not executable script — the
  `script-src 'none'` CSP and zero-JS promise are intact.)
- `robots.txt` allows all and points at the sitemap; sitemap lists all 21.
- Internal linking: nav (Languages/Guides), home language cards → language
  pages, language pages cross-link each other, footer ecosystem column.
- Semantic HTML, one h1 per page, alt text, skip link, focus-visible,
  reduced-motion, AA contrast on the navy/emerald canon, zero web fonts,
  zero external requests — Core Web Vitals are near-free wins at this weight
  (CSS ~7 KB, one 24 KB logo, no JS at all).

## hreflang plan (deliberately not yet)

Language pages are English pages *about* each language, so hreflang would be
a lie today. When a page is genuinely translated (BN/HI first, authored —
never machine-filled, per Design Law), add reciprocal hreflang pairs
(`en`, `bn`, `hi`, `x-default`) between the translations and list them in
the sitemap. Until then: no hreflang, honest structure.

## Traffic roadmap (in order)

1. Search Console + Bing verified, sitemap submitted (owner sitting above).
2. First release → GitHub Release notes link home; F-Droid/Play listings
   link home; in-app About links home.
3. One real guide a month (next: Hindi/Hinglish, then Urdu roman), examples
   always real pack entries.
4. BN/HI authored translations of home + Bangla/Hindi pages → hreflang on.
5. Share moments: language pages are the shareable unit ("send this to
   someone who types Nepali in roman").
