# TypeMova — Competitor Teardown: Phonetic Keyboards

Date: 2026-12-20. Scope: TypeMova (free, open-source; Bangla/Hindi/Assamese phonetic live; adding Nepali, Marathi, Urdu, Tamil, Telugu, Malayalam, Kannada, Gujarati, Punjabi, Odia) vs Gboard, Microsoft SwiftKey, Indic Keyboard (open source), and the leading local phonetic keyboard per target language.

## Method and evidence discipline (REA teardown skill)

- Read `~/workspace/custom-skills/rea-competitor-teardown/SKILL.md` first. Its law applies: understand the mechanism, rebuild better, never copy; separate **observed / inferred / unknown**; never present an inference as an observation.
- Limits honoured: **no APK decompilation** (no JADX/Java in this sandbox), **no live browser / no hands-on device walk** in this run. Evidence is public web search + fetched page text only: store listings, official help pages, official project sites/repos, and secondary install trackers (AppBrain/AndroidRank/AppCurves) where the store itself only shows a bucket.
- **No data, rules, or wordlists were copied** from any competitor. Where a mechanic is worth borrowing, it is described at behaviour level only, to be rebuilt from TypeMova's own rules and corpora.
- Store copy is marketing. Claims like "most popular / fastest / superior predictions" are recorded as *claims*, not facts. Install buckets and ratings are the closest thing to a popularity fact available without a device.
- Dates: listings below were crawled/updated Nov–Dec 2026 in search results. Features move fast (Indic Keyboard 4.0, Sep 2026, is a ground-up rebuild); re-verify before quoting externally.

### Headline findings

1. **The local-phonetic market is one company.** For Tamil, Telugu, Malayalam, Kannada, Marathi, Gujarati, Punjabi and Odia, the leading dedicated phonetic app found is a **Desh Keyboard** (ClusterDev) single-language app — each 1M–10M+ installs, 4.6–4.9★, ~60 MB, ads + one-time Premium to remove them. The two exceptions are **Urdu** (Easy Urdu Keyboard by Pakdata, plus a smaller Desh Global Urdu app) and **Nepali** (Hamro Nepali Keyboard by Hamro Patro). Nobody else is close in installs for a dedicated phonetic app.
2. **The real competitor is the pre-installed default.** Gboard (10B+ installs) already ships transliteration for all ten target languages and is on the phone before the user chooses anything. SwiftKey (1B+) ships transliteration for nine of the ten (Nepali is absent from Microsoft's own list). TypeMova does not win by "having phonetic Tamil"; it wins where defaults are weak: privacy proof, offline guarantee, chat-spelling respect, and no ads/account.
3. **Indic Keyboard 4.0 is now the closest philosophical rival** — free, open source, no ads/tracking, 31 languages/96 layouts, predictive transliteration (Varnam), companion typing (transliteration suggestions while typing English, no layout switch), gesture typing on transliteration layouts, clipboard history, and an offline build with no internet permission. It is the benchmark for "open source done well"; its weaknesses are discoverability (1M+ installs, 3.7★ on one listing crawl), no GIF/AI layer, and layout sprawl.
4. **Mixed-English is where phonetic keyboards still hurt.** SwiftKey's multi-script prediction bar (Latin + native candidates side by side, no mode switch) and Indic's new companion typing are the two serious answers. Desh apps mostly make the user toggle a language key; Gboard auto-corrects across enabled languages but its transliteration layout still commits to script.
5. **Nobody in this set offers TypeMova's combination**: preview-before-apply AI, bring-your-own-key, OTP-aware clipboard, a no-internet-permission offline flavour as a first-class product, and open source — in one keyboard. Each rival has at most two of those.

---

## 1. Gboard (Google)

### Observed
- Play listing: 10B+ downloads, 4.5★, ~19M reviews; glide typing, voice typing, handwriting, multilingual typing ("auto-correct and suggest from any of your enabled languages"), Google Translate in-keyboard. Language list in the listing includes Assamese, Bengali, Gujarati, Hindi, Kannada, Malayalam, Marathi, Nepali, Odia, Punjabi, Tamil, Telugu, Urdu. [1]
- Google's 2017 announcement: 22 Indic languages **with transliteration support** including Hindi, Bengali, Telugu, Marathi, Tamil, Urdu, Gujarati; full list also names Assamese, Kannada, Malayalam, Marathi (Devanagari), Nepali (Devanagari), Odia, Punjabi (Gurmukhi, Arabic), Urdu (Arabic); QWERTY layout for transliteration, "spell words phonetically" (example: `aapko holi ki hardik shubhkamnay` → Devanagari). [2]
- Official Gboard page: Emoji Kitchen mashups, GIF/sticker media search, clipboard manager, Translate, Autofill; Gemini-era features (Rambler voice cleanup, advanced writing tools) on select devices. [3]
- Secondary review (Nov 2026): AI writing tools limited to supported phones and 9 languages (none of them Indic); clipboard has pinning, no cross-device sync; iOS app unupdated since May 2022. [4]

### Inferred
- Dictionary/chat-spelling: Gboard's strength is a large learned language model + personal dictionary, not a transparent rule set. Hinglish variant handling (e.g. `nahi/nhi/nai/nahee` mapping to one internal form while returning the user's spelling) is described in secondary analysis of Google's federated-learning work — plausible, not directly observed here. [5]
- Mixed-English: multilingual auto-correct across enabled languages is observed; how gracefully it interleaves Latin Hinglish/Tanglish *inside* a transliteration layout (vs forcing script) is not documented in the sources read.

### Unknown
- Per-language transliteration quality (chat spellings, names, code-mixed words) for the ten target languages; whether every listed language offers a transliteration layout on every device/region (secondary sources say layouts vary by device, locale, Android version). [6]
- Exact current data flows. Google states typed content is not transmitted (searches/voice/usage stats are); independent analyses cited by Wikipedia report device metadata/identifiers sent. Both are second-hand here; no network capture was done. [4]

### Privacy / ads / paywall
- Free, no ads, no paywall observed. Privacy posture is "trust Google + federated learning", closed source, account-ecosystem adjacent (Translate/Autofill/Search surfaces in the keyboard). Data-safety label (via a Tamil-keyboard comparison checked 2 Nov 2026): may collect audio, app activity and 2 other types; none shared. [7]

### Gaps TypeMova can exploit
- No open source, no offline-permission guarantee a user can verify, no BYOK, AI writing tools gated to premium phones and non-Indic languages, clipboard is basic (pin/recent; no OTP awareness observed), transliteration is one layout among hundreds — chat-spelling behaviour is opaque and not user-correctable in any documented way.

## 2. Microsoft SwiftKey

### Observed
- Microsoft Support (official): transliteration = type phonetically on QWERTY, tap native-script predictions in the prediction bar. Supported transliteration languages listed: **Bangla, Hindi, Gujarati, Kannada, Malayalam, Marathi, Odia, Persian, Punjabi, Tamil, Telugu, Urdu — Nepali is not listed.** QWERTY layout shows both Latin and native predictions; native layout shows native only; swipe/hold spacebar to switch layouts; Tamil native layout follows Tamil 99; expanded prediction area via arrow; transliteration can be toggled off in Typing settings. [8]
- **Critical documented limitation:** "Microsoft SwiftKey will still learn words you type and add them to your dictionary (or language model), but currently will not learn new transliteration maps" — teach it a new Hindi word and it cannot match it from phonetic QWERTY entry. [8]
- Play listing: 1B+ downloads, 4.3★, **contains ads**; Copilot built in ("ask AI anything in your favourite apps"), emoji/GIF/sticker search, AI image/meme creation; data safety: no data shared, may collect location, personal info and 4 other types, encrypted in transit, deletion requestable. [9]
- Microsoft's own story: multi-script transliteration — type `namaskar`, prediction bar shows Latin, Tamil and Hindi simultaneously; next-word prediction and correction in both English and the native language, enabling mixed Tamil+English without changing keyboard. [10]

### Inferred
- Mixed-English handling is the best-documented in this set: candidates in both scripts, user picks per word. The cost is prediction-bar crowding (hence the expand arrow) and dependence on Microsoft's language models.
- Dictionary/chat-spelling: strong learned prediction, but the "won't learn transliteration maps" limit means personal/chat vocabulary (names, slang spellings) is exactly where it cannot adapt phonetically.

### Unknown
- Current Copilot behaviour inside Indic-language typing (does tone-rewrite work in Tamil/Urdu script?); ad placement/frequency in the keyboard; whether cloud sync (Microsoft account/OneDrive) is effectively required for the good experience. Secondary review says data stays on device without an account, sync optional. [11]

### Privacy / ads / paywall
- Free with ads on Android; no paywall observed. Closed source; Microsoft account sync optional per secondary sources; data collection broader than Indic/TypeMova (location + personal info categories declared). [9][11]

### Gaps TypeMova can exploit
- Nepali transliteration absent; personal words don't become phonetically typeable; ads in a keyboard; Copilot is Microsoft's AI on Microsoft's terms (no BYOK, no preview-before-apply guarantee documented); closed source.

## 3. Indic Keyboard (open source) — the philosophical rival

### Observed
- Official site + Play listing (v4.0, Sep/Oct 2026): **31 languages, 96 layouts, 21 scripts**; free and open source (Apache 2.0 per repo), **no ads, no tracking, "does not collect anything you type"**; Play data label: no data collected or shared (per comparison checked 2 Nov 2026). 1M+ downloads. [12][13][7]
- Layouts per target language include, variously: transliteration, predictive transliteration, phonetic, Inscript, compact — e.g. Gujarati (Phonetic/Inscript/Transliteration/Predictive), Kannada (KaGaPa/Inscript/Compact/Transliteration/Predictive), Malayalam (Lalitha/Compact/Inscript/Transliteration/Swanalekha/Predictive…), Marathi (Inscript/Transliteration/Phonetic/Predictive), Nepali (Romanized/Traditional/Transliteration/Inscript/Predictive), Odia (Inscript/Transliteration/Lekhani/Phonetic/Predictive), Punjabi (Phonetic/Inscript/Jhelum/Transliteration/Predictive), Tamil (Phonetic/Tamil 99/Compact/Inscript/Transliteration/Predictive), Telugu (Phonetic/KaChaTaThaPa/Apple/Compact/Inscript/Transliteration/Predictive), Urdu (Navees/Windows/Transliteration — note: **no predictive transliteration listed for Urdu**). [13]
- New in 4.0: **companion typing** (type on English keyboard, transliterated suggestions appear, no switching — e.g. `namaste` → नमस्ते as a suggestion); **gesture typing on transliteration layouts** (claimed first); **predictive transliteration via Varnam** for 13 languages, "learns your words and suggests the right spelling", language packs on demand; next-word prediction in 20 languages; spell check; clipboard history; password-manager autofill; emoji search; Material You themes; **offline build: all language packs bundled, no internet permission**; transliteration backspace edits key-by-key, option to show the typed Latin word. [12][14]

### Inferred
- Dictionary/chat-spelling: Varnam predictive transliteration + learned words is the closest open-source analogue to Desh/Gboard suggestion quality; quality per language will vary with pack/corpus maturity (unknown, not tested).
- Mixed-English: companion typing is a genuinely good mechanic — English stays English, native script is one tap away. It is suggestion-led, so speed depends on candidate ranking.

### Unknown
- Real candidate quality for chat spellings in each language; GIF support (none observed in listings — emoji search only); any AI writing layer (none observed); how the 3.7★ crawl vs 4.0 rebuild reviews settle.

### Privacy / ads / paywall
- Best-in-set alongside TypeMova: no ads, no tracking, no data collection declared, open source, F-Droid + Play + APK, offline build without internet permission. [12][13][14]

### Gaps TypeMova can exploit
- No GIF/sticker layer, no AI writing tools, no BYOK, no OTP-aware clipboard observed; 96 layouts is power-user sprawl that can bury a first-time phonetic user; Urdu lacks predictive transliteration; discoverability/ratings lag far behind Desh/Gboard. TypeMova must match Indic's privacy/offline honesty and beat it on guidance, chat-spelling, clipboard intelligence and AI-with-consent — not on layout count.


## 4. Leading local phonetic keyboards, per target language

### The Desh pattern (read once, applies to eight languages)

**Observed** across Desh listings: one app per language; modes = transliteration (type English letters, get native words), voice typing, handwriting, alphabet grid, English toggle via a key left of the spacebar (long-press for mode); themes/custom photos, personal dictionary, number row, emoji row, long-press symbols, stickers/GIFs; "top words are available offline… turn on internet for additional words"; free with ads, one-time Premium removes ads; ~60 MB per app; updated Dec 2026. [15][16][17]
**Inferred:** the dictionary is tiered — a bundled frequent-word core for offline, a larger server-side set when online. That implies typed prefixes leave the device for the "additional words" path (mechanism not documented; treat as a privacy question, not a proven leak).
**Unknown:** exact data-safety declarations per app (one comparison notes Desh Tamil Android "may share device IDs with third parties" [7]); chat-spelling coverage; clipboard depth (Manglish secondary listing mentions clipboard snippets [18]); any AI writing feature (none observed; voice/handwriting are the "smart" layer).

| Language | Leading local phonetic app found | Installs / rating (source) | Notes |
|---|---|---|---|
| Tamil | **Desh Tamil Keyboard** | 10M+ bucket; ~24M tracked, 4.7★, 205K ratings (AppBrain) [19] | Tanglish + voice + handwriting + alphabet in one app; ads + IAP; may share device IDs [7] |
| Telugu | **Desh Telugu Keyboard** | 10M+; ~17M tracked, 4.81★ (AppBrain) [20] | GIFs/emojis headline; top words offline, internet for more |
| Malayalam | **Manglish Keyboard** (Desh family) | 10M+; ~33M tracked, 4.8★, 481K reviews [21][22] | The single biggest Desh app; FAQ teaches swipe-suggestions and splitting compound words; English via toggle key |
| Kannada | **Desh Kannada Keyboard** | 10M+; ~19M tracked, 4.65★ (AppBrain) [23] | Next-word prediction mentioned in reviews; one review reports banking apps flagging the keyboard (anecdote, unverified) |
| Marathi | **Desh Marathi Keyboard** | 10M+; ~19M tracked, 4.9★ (AppBrain) [24] | "Minglish" positioning in older listing text; voice/handwriting/stickers |
| Gujarati | **Desh Gujarati Keyboard** | 5M+ bucket, 4.8★ [25][26] | Older copy said "offline support coming soon" — current offline depth unknown |
| Punjabi | **Desh Punjabi Keyboard** | 1M+; ~2.3M tracked, 4.83★ (AppBrain) [27] | Gurmukhi transliteration; smallest Desh footprint — Gboard/SwiftKey likely stronger here (inferred) |
| Odia | **Desh Odia Keyboard** | 5M+ bucket, 4.6★ [26] | Least-documented Desh app in sources read; assume pattern, verify before quoting |
| Urdu | **Easy Urdu Keyboard** (Pakdata) — see below; Desh Global Urdu Keyboard is smaller (1M+, 4.8★) [28] | Easy Urdu: 4.2★, ~120K reviews [29] | Roman Urdu → Nastaleeq is the headline mechanic |
| Nepali | **Hamro Nepali Keyboard** (Hamro Patro) — see below | 10M+ bucket; ~21.7M lifetime tracked (AppCurves, 7 Dec 2026) [30] | No Desh Nepali app in the current Desh catalogue found |

Install counts from trackers exceed Play buckets because buckets are floors; treat tracker numbers as order-of-magnitude, not exact.

### Urdu — Easy Urdu Keyboard (Pakdata) + Desh Urdu
- **Observed:** Roman Urdu typing converts to Nastaleeq Urdu automatically; optional Urdu alphabet layout; Urdu speech-to-text and Urdu-speech-to-English translation; offline word suggestions, "works offline most of the time"; English keyboard with dictionary/correction; emoji keyboard; photo editor with Urdu text; Urdu news feature; free with ads, purchase removes ads (EasyPaisa option for Pakistan). [29][31]
- **Inferred:** Nastaleeq rendering quality and Roman-Urdu chat spellings (`kese ho`, `theek hai` variants) are the whole game in Urdu; a generic Arabic-script transliteration (Gboard/Indic) competes on layout, Pakdata competes on Urdu-specific conversion + editor/news extras.
- **Unknown:** suggestion quality, data collection, clipboard/GIF/AI (none observed beyond emoji/editor).
- **Gap for TypeMova:** Urdu needs RTL + Nastaleeq-aware shaping and Roman-Urdu variant tolerance; none of the open-source rivals document predictive Urdu transliteration (Indic lists Urdu without it [13]). A private, offline, ad-free Roman-Urdu mode is open territory.

### Nepali — Hamro Nepali Keyboard (Hamro Patro)
- **Observed:** three layouts — Unicode transliteration (type by sound), Romanized layout based on Madan Puraskar Pustakalaya, Traditional; emoji + numeric keypad; themes/wallpapers; English auto-correct. [32][33] Secondary review: **no clipboard function and no voice typing**; includes a transliteration chart (learning aid). [34]
- **Inferred:** Hamro wins on trust/brand (Hamro Patro ecosystem) and layout familiarity (Traditional/Preeti-adjacent habits), not on prediction. SwiftKey has no Nepali transliteration [8]; Gboard lists Nepali [1] but depth unknown.
- **Unknown:** dictionary/prediction quality, ads/data posture in current build, chat-spelling (Roman Nepali) handling.
- **Gap for TypeMova:** Nepali is the softest target — leader lacks clipboard/voice, SwiftKey absent, Indic present but obscure. A modern phonetic Nepali with strong clipboard + privacy could be a flagship win, not a checkbox.

### Per-language read (one line each)
- **Tamil:** Tanglish expectations are set by Desh + Gboard; Tamil 99 users are served by Indic/SwiftKey/Keyman [7] — TypeMova phonetic must not alienate either camp.
- **Telugu / Kannada / Marathi:** Desh-scale incumbents (17–19M tracked each); differentiation must be privacy/offline/AI-consent, not "we also transliterate".
- **Malayalam:** Manglish is the strongest local brand in the set (~33M tracked); its FAQ (swipe for variants, split compounds) shows where transliteration still fails users — compound/long words. [21]
- **Gujarati / Odia:** mid-size Desh apps (5M+); SwiftKey + Gboard + Indic all cover transliteration — crowded, quality-led.
- **Punjabi:** smallest Desh app (1M+); Gurmukhi + Shahmukhi (Arabic-script Punjabi, listed by Gboard [2]) is a differentiator nobody local leads with.
- **Urdu:** Nastaleeq + Roman-Urdu variants + RTL; ad-funded incumbents; open-source predictive gap.
- **Nepali:** weakest incumbent feature set; best opening.

---

## 5. Cross-cutting mechanics

### Phonetic / transliteration behaviour
- **Observed models:** (a) commit-as-you-type transliteration layout (Gboard abc→script, Indic transliteration, Desh, Hamro Unicode); (b) prediction-bar transliteration (SwiftKey: type Latin, tap script candidate; Indic predictive/Varnam; Indic companion typing). Model (b) preserves the Latin original and mixed-English; model (a) is faster when confident, painful when wrong.
- **What we do better:** offer both, honestly labelled — a fast commit mode for fluent phonetic typists and a candidate mode where the typed Latin stays visible (Indic's "show the typed Latin word" option [14] proves users want this) — with backspace that re-opens the Latin spelling instead of deleting script glyph-by-glyph blindly. Rebuild rules from our own phonology work; copy no one's tables.

### Dictionary / chat-spelling handling
- **Observed:** Desh = offline top-words + online expansion + personal dictionary [15]; SwiftKey learns words but **not transliteration maps** [8]; Indic Varnam "learns your words" [12]; Gboard personal dictionary + learned model [1][5]; Manglish FAQ admits missing words → split-the-compound workaround [21].
- **What we do better:** chat spellings are first-class, not errors — variant spellings of the same word resolve to the same candidate, the user's own spelling is never silently "corrected" away, and a word the user teaches TypeMova becomes phonetically typeable immediately (the exact SwiftKey gap). Personal dictionary stays on-device, exportable, deletable — and in the Offline flavour it provably never leaves.

### Mixed-English handling
- **Observed:** SwiftKey multi-script bar [10] and Indic companion typing [12] are the serious answers; Gboard multilingual auto-correct [1]; Desh/Hamro = toggle key [15][21].
- **What we do better:** no toggle tax — English words, names, URLs, and code-mixed chat stay Latin unless the user taps the native candidate; per-word choice, remembered per word. This is the daily-life mechanic (Hinglish/Tanglish/Manglish/Roman Urdu/Roman Nepali) and the one defaults handle most opaquely.

### Clipboard
- **Observed:** Gboard clipboard manager with pinning, no sync [3][4]; Indic clipboard history + password-manager autofill [13]; SwiftKey toolbar clipboard, cloud clipboard via sign-in (secondary) [11]; Desh clipboard snippets (secondary, Manglish) [18]; Hamro none [34]. No rival documents OTP-aware handling.
- **What we do better:** **OTP clipboard** — one-time codes surfaced for one-tap paste, then expired/forgotten on a short fuse, never learned, never synced, never in history. Plus pinned snippets/folders that live on-device. A keyboard sees everything; TypeMova's clipboard should be visibly forgetful where it matters.

### GIF / stickers / emoji
- **Observed:** Gboard GIF/sticker search + Emoji Kitchen [3]; SwiftKey GIF/sticker search + AI memes [9]; Desh GIFs/stickers/themes as headline fun [15]; Indic emoji search only [13]; Hamro emoji only [32].
- **What we do better:** GIFs without the tracking/ads bundle — **bring-your-own-key** providers (user's own KLIPY/GIPHY key), core keyboard fully functional with GIFs off, and no ad SDK riding along. Fun is optional; privacy is not.

### AI features
- **Observed:** SwiftKey Copilot in-keyboard [9]; Gboard Gemini writing tools on select phones, 9 non-Indic languages [3][4]; Desh/Hamro/Indic: no AI writing layer observed (voice/handwriting instead).
- **What we do better:** **preview-before-apply AI** — every rewrite/translation/grammar suggestion is shown as a diff the user accepts or rejects; nothing auto-replaces typed text. **BYOK or on-device** models, off by default, works in the user's actual language/script — not gated to flagship phones or English-first language lists. Rule-based fallback keeps the writing layer useful with AI fully off.

### Privacy / ads / paywall
- **Observed:** Indic = no ads/tracking/data, open source, offline build [12][13]; Gboard = free, no ads, closed, metadata questions [4][7]; SwiftKey = ads + broad data categories [9]; Desh = ads + Premium removal, ~60 MB apps, possible device-ID sharing [7][19]; Easy Urdu = ads + paid removal [29]; Hamro = unknown current posture.
- **What we do better:** free and open-source forever, **no ads, no paywall, no account**; an **Offline flavour with no internet permission** as a first-class, verifiable guarantee (match Indic here, then say it louder and simpler); Standard flavour network use is user-initiated only (BYOK AI/GIF), itemised in plain language. Donations, never data.

### Onboarding / size / floor devices
- **Observed:** Desh apps ~60 MB each, one language per install [19][20][24]; Indic language packs on demand + bundled offline build [14]; Gboard/SwiftKey pre-installed or 1B+ defaults.
- **What we do better:** one small keyboard, language packs the user chooses, phonetic-first setup wizard in the user's own language ("type how it sounds" in one screen), floor-proof on low-end Android. Ten languages in one app beats ten 60 MB apps — if setup stays simpler than Indic's 96-layout sprawl.

---

## 6. What TypeMova does better — summary by mechanic

| Mechanic | Best rival today | TypeMova's better |
|---|---|---|
| Phonetic entry | Gboard commit layout; SwiftKey candidate bar | Both modes, Latin always visible/recoverable, own rules |
| Chat spellings | Desh offline+online dictionary | Variants respected, taught words instantly phonetic, on-device only |
| Mixed English | SwiftKey multi-script; Indic companion | No toggle, per-word choice, remembered |
| Clipboard | Gboard pinning; Indic history | OTP one-tap + auto-forget, snippets on-device, never learned/synced |
| GIF/stickers | Gboard/SwiftKey/Desh built-in | BYOK providers, off = fully functional, no ad SDK |
| AI writing | Copilot; Gemini (gated) | Preview-before-apply, BYOK/on-device, Indic languages first-class, off by default |
| Privacy | Indic (no data, open source) | Match Indic + Offline flavour (no internet permission) as headline proof |
| Price | Desh/Easy Urdu ads+Premium; SwiftKey ads | Free forever, no ads, no paywall, donations only |
| Nepali / Urdu depth | Hamro (no clipboard/voice); Pakdata (ads) | Modern phonetic + clipboard + privacy where incumbents are weakest |

## 7. Unknowns that need a device walk before building on them

1. Candidate quality for chat spellings per language (all rivals) — needs hands-on typing tests with a fixed phrase set per language, built by us, not copied.
2. Desh "internet for additional words": what exactly leaves the device, and the current data-safety labels per Desh app.
3. Gboard transliteration layout availability/quality per target language on a low-end device; Nepali depth specifically.
4. Indic 4.0 Varnam/companion quality per language, and Urdu (no predictive listed) behaviour.
5. SwiftKey Copilot + ads behaviour inside Indic-script typing; Hamro current ads/data posture.
6. Nastaleeq rendering expectations for Urdu (font/shaping) on floor devices.

## Sources

1. Gboard Play listing — https://play.google.com/store/apps/details/Gboard_the_Google_Keyboard?id=com.google.android.inputmethod.latin&hl=en_NZ&source=sh/x/srp/wr/m1/4&kgs=10659731dc88b3a9
2. Google blog, Gboard Indic languages + transliteration (2017) — https://blog.google/products-and-platforms/products/search/gboard-android-gets-new-languages-and-tools/
3. Gboard official page — https://www.android.com/gboard/
4. Gboard review/pricing (secondary, Nov 2026) — https://app-duo.com/en/apps/gboard
5. Federated learning / Hinglish analysis (secondary) — https://medium.com/@ayushvarma404/your-keyboard-learned-from-millions-of-phones-without-reading-them-d3604cabd626
6. Hindi/Indic typing guide (secondary) — https://www.itechguides.com/3-ways-to-type-in-hindi-and-other-indian-languages-on-whatsapp/
7. Tamil keyboard comparison, store labels checked 2 Nov 2026 — https://typetamilonline.com/best-tamil-keyboard-apps/
8. Microsoft Support, SwiftKey transliteration — https://support.microsoft.com/en-us/swiftkey-keyboard/which-languages-support-transliteration-and-how-does-it-work-in-microsoft-swiftkey-for-android
9. SwiftKey Play listing — https://play.google.com/store/apps/details/Microsoft_SwiftKey_AI_Keyboard?id=com.touchtype.swiftkey&hl=en-US
10. Microsoft story, SwiftKey Tamil/multi-script — https://ukstories.microsoft.com/features/one-move-swiftkey-made-easier-70-million-people-stay-touch/
11. SwiftKey review/pricing (secondary, Nov 2026) — https://app-duo.com/en/apps/microsoft-swiftkey
12. Indic Keyboard official site — https://indic.app/
13. Indic Keyboard Play listing — https://play.google.com/store/apps/details?id=org.smc.inputmethod.indic
14. Indic Keyboard release notes — https://indic.app/whats-new.html
15. Desh Tamil Keyboard Play listing — https://play.google.com/store/apps/details?id=com.clusterdev.tamilkeyboard
16. Desh Telugu Keyboard Play listing — https://play.google.com/store/apps/details?id=com.telug.keyboard.for.android
17. Desh Marathi Keyboard Play listing — https://play.google.com/store/apps/details?id=com.marathi.keyboard.for.android&hl=en_AU
18. Manglish listing summary (secondary) — https://chrome-stats.com/d/com.clusterdev.malayalamkeyboard
19. Desh Tamil installs (AppBrain) — https://www.appbrain.com/app/desh-tamil-keyboard/com.clusterdev.tamilkeyboard
20. Desh Telugu installs (AppBrain) — https://www.appbrain.com/app/telugu-keyboard/com.telug.keyboard.for.android
21. Manglish Keyboard Play listing — https://play.google.com/store/apps/details?id=com.clusterdev.malayalamkeyboard
22. Manglish installs (secondary tracker) — https://appranktrends.com/app/android/com.clusterdev.malayalamkeyboard?country=in
23. Desh Kannada installs (AppBrain) — https://www.appbrain.com/app/desh-kannada-keyboard/com.kannada.keyboard.for.android
24. Desh Marathi installs (AppBrain) — https://www.appbrain.com/app/marathi-keyboard/com.marathi.keyboard.for.android
25. Desh Gujarati Keyboard Play listing — https://play.google.com/store/apps/details?id=com.gujarati.keyboard.for.android&hl=en
26. Desh catalogue/install buckets (AndroidRank) — https://www.androidrank.org/developer?id=7199570391235334204
27. Desh Punjabi installs (AppBrain) — https://www.appbrain.com/app/punjabi-keyboard/com.punjabi.keyboard.for.android
28. Desh Global Urdu Keyboard Play listing — https://play.google.com/store/apps/details/Urdu_Keyboard?id=com.urdu.keyboard.for.android&hl=en
29. Easy Urdu Keyboard Play listing — https://play.google.com/store/apps/details?id=com.pakdata.easyurdu
30. Hamro Nepali Keyboard downloads (AppCurves) — http://appcurves.com/app/hamro-nepali-keyboard
31. Urdu keyboard comparison, store/help pages checked 26 Nov 2026 — https://www.apnaqalam.com/urdu-keyboard-apps-compared
32. Hamro Keyboard guide/layouts — https://NepaliKeyboard.com/devices/nepali-hamro-keyboard/
33. Hamro Nepali Keyboard listing summary — https://www.androidblip.com/android-apps/com.hamrokeyboard.html
34. Hamro Nepali Keyboard review (secondary) — https://hamro-nepali-keyboard.en.softonic.com/android
