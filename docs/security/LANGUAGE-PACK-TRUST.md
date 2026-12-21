# Language-pack trust (H4) — design and staged state, 2026-12-21

Queue 4 of the 2026-12-21 security audit. Base: main `bd56e39`.

## The risk, in plain words

A language pack is a resource-only APK whose strings overlay the app's
own strings through Android's `ResourcesLoader`. That means whoever
made the pack controls almost every word the app shows — including
consent messages, API-key instructions and delete warnings. Before
this change a pack was checked only for: same package name, same
resource-table checksum as the running build, and "holds only
strings". No signature check, no size cap, no warning. A shared pack
file could reword a consent dialog into its opposite.

## What is staged now

1. **Size caps** (`LanguagePacks.kt`), grounded in real numbers
   measured 2026-12-21: 1,721 English strings, longest 3,647 chars
   (Hindi), ~55k chars total, one locale per pack.
   - whole file ≤ 8 MiB (import copy and download both stream-capped;
     a declared `Content-Length` over the cap is refused before reading;
     download timeouts 10s connect / 20s read added);
   - present entries (string/plurals/array) ≤ 4,096;
   - any single string ≤ 8,192 chars; string-pool total ≤ 1,000,000 chars;
   - zip entries must be exactly `AndroidManifest.xml` +
     `resources.arsc`, each declared size ≤ cap before decompression
     (zip-bomb guard). Over-cap packs return `Result.TOO_LARGE` with
     its own EN/BN/HI message.
2. **Explicit trust warning before install**, for import *and*
   download (HTTPS alone is not trust). The pack is staged and
   inspected first; nothing installs until the user confirms.
   The warning names the consent/API-key/delete rewording risk and,
   when the pack carries protected strings, the exact count.
   Its text is **hard-coded EN/BN/HI in code, not a string resource** —
   a resource-based warning could itself be reworded by a pack that is
   already installed. Other app languages see the English text; that
   is a named limit, not a silent one.
3. **Protected-string blocklist** (`PROTECTED_STRING_IDS`, 39 ids):
   consent/disclosure, API-key entry, delete confirmations, backup
   warnings, permission prompts, and the language-pack UI itself.
   `inspect()` parses the pack's `resources.arsc` type chunks and
   counts how many protected entries the pack actually carries
   (entry-index match inside the `string` type; packs reuse this
   build's ids via `--stable-ids` and the checksum check proves it).
4. **Signer inspection**: signing-certificate SHA-256 digests are read
   from the staged file and compared with the pinned LeanBitLab keys
   in `PluginTrust.CERTIFICATES` (now `internal`, one list, no drift).
   The warning wording changes when a pack is officially signed.

## Why unsigned/protected packs are warned about, not rejected (yet)

Every existing pack is unsigned (`tools/build_language_pack.py` runs
`aapt2 link` with no signing step) and translates *all* strings,
protected ones included — that is what a translation is. Rejecting
packs that touch protected ids, or requiring a signature today,
would break every existing pack and every non-English user. So this
step makes the trust decision explicit and informed; enforcement
waits for signed official packs to exist.

`ResourcesLoader` also cannot blank individual entries: the provider
overlays the whole table. Rewriting the arsc to mark protected
entries `NO_ENTRY` before loading is technically possible but
unproven on a real device (compressed/stored entry and alignment
behaviour of `ResourcesProvider.loadFromApk`), so it is **not**
staged blind. It becomes the enforcement option for unsigned packs
once device-tested: protected strings would fall back to the
built-in text while the rest of the translation applies.

## Signature pinning: the path to enforcement

1. Release process signs official packs with the TypeMova release
   key (`tools/build_language_pack.py --keystore …` now supports
   optional `apksigner` signing; the key itself stays with the owner,
   never in the repo).
2. That certificate's SHA-256 is added to `PluginTrust.CERTIFICATES`
   in a normal app release (same rotation rule as plugins: a new key
   needs an app release before packs signed with it are "official").
3. Once signed packs are published for the supported locales, flip
   enforcement in one release: officially signed packs install after
   the informational warning; unsigned packs keep the strong warning
   (community translations stay possible) **or**, if the owner
   decides, unsigned packs get protected entries blanked / are
   refused. That last step is an owner decision because it trades
   community translations against consent-text integrity.
4. Key rotation/compromise follows the plugin rule: ship an app
   release with the new pin first, then sign packs with the new key;
   a compromised key is removed from the pin list in an app release,
   after which its packs fall back to the unsigned warning path.

## Honest limits

- A user who taps "I trust it" on a malicious pack still gets
  reworded consent/delete/key text everywhere except the warning
  itself. The warning reduces, not removes, the risk until step 3.
- Protected count is entry presence, not value comparison: a pack
  carrying a faithful translation of a protected string counts the
  same as a malicious rewording. That is deliberate — the app cannot
  judge translation faithfulness.
- Warning text exists in EN/BN/HI only; other locales read English.
- Caps stop exhaustion files, not small malicious ones.
- No device test in this staging: arsc parsing mirrors the existing
  `resourceTypes`/`stringPool` parser and is covered by the Python
  mirror tests, but a real pack install on a phone is still owed
  before this is called proven.
