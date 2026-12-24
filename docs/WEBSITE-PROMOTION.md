# TypeMova website — how it promotes SyncOps Studio (and everything else)

Plain-words strategy. Owner question, 24 Dec 2026: "by this site how can we
promote our studio and others?"

## The one idea

TypeMova is free forever and carries no ads. So the website never sells the
keyboard — it sells **trust in the people who made it**.

The funnel, in order:

1. **A person needs to type in their language.** They search Google or get a
   link from a friend and land on typemova.web.app.
2. **The keyboard works and respects them.** No account, no ads, no tracking,
   honest limits stated on the page. This is rare, and people notice.
3. **They learn who made it.** Every page says, quietly and clearly: built by
   SyncOps Studio — *Work that proves itself.*
4. **Two kinds of visitor convert, in two different ways:**
   - Most people just **share it** — send the link to family, a language
     community, a Facebook group. Shares are our growth engine; they cost $0.
   - A small number run a store or ads. For them the studio strip is a door:
     "we do server-side tracking and CAPI properly." One client is worth more
     than thousands of keyboard users, and the keyboard is the proof of craft
     that no sales page can fake.

That is the whole model: **free product earns trust → trust earns shares and
clients → clients fund the free product.** The keyboard itself is never the
advertising surface. The website is.

## Where promotion lives on the site (and where it never does)

Safe surfaces — implemented now:

- **Home page studio strip** (bottom, after the product story): studio
  services, TypeMova, Pixel Lens, XTRIVO with honest status each. It comes
  *after* the visitor got value, never before.
- **Download page studio card**: the "thank-you moment". Someone downloading
  is at peak goodwill; one honest paragraph — "TypeMova is free. The studio
  is how we eat." — plus a share ask.
- **Footer ecosystem links on every page**: SyncOps Studio, Pixel Lens &
  studio tools, TypeMova on GitHub. Quiet, always there, never shouting.
- **FAQ / Donate pages** (already linked): FAQ answers "who makes this, why
  free?" honestly; Donate explains donations + sharing until a channel is
  verified live.

Never:

- No ads, popups, banners or sponsored anything **inside the keyboard**.
- No promotion that interrupts typing. Ever. The keyboard is sacred space;
  one ad would kill the trust the whole funnel runs on.
- No dark patterns: no fake download buttons, no countdown timers, no
  "premium" tease, no pre-ticked anything.
- No selling or sharing user data — there is none to sell, by design.
- No fake numbers: no invented user counts, ratings, reviews or "trusted by
  X". Social proof is only ever real (GitHub stars as they are, real
  testimonials with permission, real release notes).

## SEO: 13 languages are 13 doors

People do not search "phonetic keyboard". They search their own pain, in
their own words: "bangla typing keyboard", "type hindi in english letters",
"urdu keyboard roman", and the same in native script. Each language pack is
a search door nobody else is guarding well — especially Nepali and Urdu,
where big keyboards are weak.

Plan (honest, no doorway-page spam):

- **Now:** the home page already carries all 13 languages with real tested
  examples (`kemon acho → কেমন আছো`). Search engines can read every native
  script on the page. Meta/OG tags describe the product truthfully.
- **Next (after first release):** one landing page per language
  (`/bangla`, `/hindi`, `/urdu`, …) with that language's examples, install
  steps and FAQ — genuinely useful pages, not keyword stuffing. Each added
  to `sitemap.xml` in the same push.
- **Later:** native-language versions of the landing pages (Bangla first),
  written properly, not machine-translated mush.
- Every page: one clear title, honest description, canonical URL, OG image.
  No trackers to measure it with — we accept flying partly blind; privacy
  law beats analytics. (Search Console aggregate data is the exception: it
  shows queries without tracking visitors.)

## Links back from everywhere we already are

Each surface points home to typemova.web.app, and the site points back:

- **GitHub repo** README + About website field → typemova.web.app. The site
  links to repo, releases, issues, licence (done).
- **F-Droid listing** (when submitted): website + source links; site download
  page already explains F-Droid status honestly.
- **Play listing** (later, owner's $25 timing): website field →
  typemova.web.app; store description mirrors the site's honest wording.
- **SyncOps Studio site**: TypeMova download centre + flagship mention link
  here; this site links back to studio services and Pixel Lens (done).
- **In-app About screen**: website + studio credit (already in the app;
  keep it one quiet line, never a banner).
- **YouTube/Facebook brands**: description links where relevant — a typing
  tutorial video is content, not an ad.

## Content engine (later, when there is something to say)

Guides people actually search for, published on this site under `/guides/`:

- "How to type Bangla in English letters" (per language, with examples).
- "OTP safety: why your keyboard should delete codes" — our clipboard story.
- "What 'no internet permission' really means" — the Offline flavour story.
- Release notes written for humans, one post per release.

Rules: every guide must help even someone who never installs TypeMova;
no AI-spun filler; examples must be real pack entries; Bangla/Hindi versions
for the flagship guides. One good guide a month beats ten thin ones.

## UTM discipline (measuring without tracking people)

The site has no analytics and keeps `script-src 'none'`. So measurement is
deliberately coarse:

- When *we* post a link (Facebook, YouTube description, studio site), add
  UTM tags to **our own outbound posts** pointing here, e.g.
  `typemova.web.app/?utm_source=facebook&utm_medium=post&utm_campaign=launch`.
  This labels where a visit came from if it ever reaches a log we control;
  it does not follow the person.
- Links from this site to the studio may carry
  `?utm_source=typemova&utm_medium=site` so the studio side can see the
  keyboard sending people — decide once, use everywhere, write it here.
  (Not added yet: studio-side measurement is a studio decision first.)
- Never put UTM or referral codes on download/APK links, and never require
  an account, email or phone number for anything.

## What success looks like (honest metrics)

- Shares and word of mouth in language communities (visible in Search
  Console queries + GitHub traffic, aggregate only).
- GitHub stars, issues from real users, language-pack contributions.
- Studio enquiries that mention TypeMova ("saw your keyboard") — ask every
  new client how they found us; that answer is our analytics.
- Donations once a verified channel exists.

Not metrics: raw pageviews chased with clickbait, fake urgency, or anything
that needs tracking a person.

## Order of work

1. ✅ Logo, studio linkage, footer ecosystem, download card (this batch).
2. Device test + first GitHub release — promotion before the product works
   on real phones is wasted; the site already says "early release" honestly.
3. Per-language landing pages (Bangla, Hindi, Urdu, Nepali first).
4. Guides, one a month, tied to releases.
5. F-Droid, then Play when owner decides — each listing links back here.
