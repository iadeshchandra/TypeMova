# TypeMova website

Static site for TypeMova — plain HTML/CSS, **no build step, no
JavaScript, no analytics/trackers, no external fonts/CDNs** (Inter and
JetBrains Mono are used only if already installed on the visitor's
device; otherwise the system font stack renders). Brand: emerald
`#34D399` on deep navy `#020617`.

Pages: `index.html` (home + 13-language showcase), `download.html`,
`privacy.html` (faithful to `../docs/PRIVACY.md`), `faq.html`,
`donate.html` (placeholder per `../docs/DONATIONS.md` — no live channel,
no fake links), `404.html`, plus `robots.txt`, `sitemap.xml` and
`assets/` (CSS, favicon, OG image).

Preview locally: `python3 -m http.server -d website 8000` from the repo
root, then open http://localhost:8000 (note: clean URLs like `/download`
are a Firebase Hosting feature; locally use `/download.html`).

Deploy: Firebase Hosting, project `typemova`, Spark ($0) — see
`../docs/WEBSITE-DEPLOY.md` for the owner-hand runbook.
