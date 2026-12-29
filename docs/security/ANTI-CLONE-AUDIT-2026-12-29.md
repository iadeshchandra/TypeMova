# Anti-Clone Audit — 2026-12-29 (main 84e37f5)

Honest frame: GPL-3.0 **allows** forks, including commercial ones.
Code cannot be un-cloned. What protects TypeMova is identity:
trademark/brand law, signing keys, package IDs, and official-channel
proof users can check. Every measure below serves that, not secrecy.

## Already strong
- NOTICE.md: name/logo declared not GPL (now + fork-rename pointer).
- README/website: "anything on a store today is not us" (Play, Writing).
- Main app release: R8 minify + shrink + proguard-optimize, debuggable off.
- Release signing secret-only, CI fails on missing RELEASE_* secrets,
  apksigner verify + SHA256SUMS in release workflow.
- debug.keystore public by design, labelled in gradle, TESTING.md,
  test workflow notes; .gitignore blocks *.jks/*.keystore/*.pem/*.p12/
  *.key/google-services.json/.env* with only debug.keystore exception.
- Secret scan (2,448 tracked files): no real credentials. Hits were
  pref-key name constants + test fixtures only.
- Extension: homepage_url typemova.web.app, least-privilege manifest,
  store listing names SyncOps Studio; website JSON-LD author/publisher.
- F-Droid draft correctly flags offline id rename; fastlane title
  "TypeMova Keyboard".

## Gaps fixed in this staging
1. No TRADEMARK.md → root policy: protected marks, fork rules
   (own name/icon/package), official channels, verify steps,
   impersonation reporting. Registration still pending (BD→IN brief).
2. No SECURITY.md → reporting + signing/official-release policy.
3. README had no official-proof block / no typemova.web.app link →
   added before Install, links TRADEMARK/SECURITY.
4. GIF + AI plugins: release had NO minify/shrink → enabled + AIDL
   keep rules (CI must prove; reflection risk low, contract kept).
5. No secret scanner → tools/check_secrets.py (passes on main;
   wire into CI via browser workflow edit — connector cannot).
6. Website download page: no anti-impersonation section → added
   "Is this the real TypeMova?" with verify + report route.
7. Extension manifest: no author → "SyncOps Studio".

## Remaining risks / owner-hand
- Trademark unregistered; PH merch collision known. File BD first,
  IN within Paris window; word mark before logo. Until then brand
  protection = use + passing-off, weaker abroad.
- Release cert fingerprint unpublished (no release key yet): publish
  in TRADEMARK.md + website at first release; never change silently.
- Play ($25) / Chrome Web Store ($5) listings don't exist: first
  mover wins the name in store search — claim listings early, link
  from website before announcing. Developer account name should be
  SyncOps Studio consistently.
- F-Droid signs with their key: fingerprint differs from GitHub
  release — document both when live, users must not mix sources.
- Public debug key: anyone can sign a look-alike test APK with same
  signature; applicationId .debug + test labelling mitigate; never
  distribute debug builds as releases.
- R8 is size/obfuscation hygiene, not clone protection: GPL source
  is public, decompilation is moot. Do not invest in anti-tamper.
- Donation impersonation: no live channel yet; TRADEMARK.md pins
  future links to website/repo only.
- Domains/handles beyond typemova.web.app unclaimed (typemova.*
  socials) — claim cheap/free handles when convenient.
