# TypeMova Privacy Policy

*Plain words, no fine print tricks. Last updated: 21 December 2026.
Applies to TypeMova version 0.1.0 (early release).*

TypeMova is a free, open-source keyboard. The short version: **we do not
collect your data, because there is no "we" server to collect it on.**
There is no TypeMova account, no sign-up, no advertising, and no
telemetry (no usage tracking, no analytics, no crash reporting sent to
us). The source code is public under the GNU GPL v3.0, so anyone can
check these claims.

## What stays on your device

Everything the keyboard learns or stores stays on your phone, in the
app's private storage:

- Your typing, suggestions and personal dictionary (words you add or the
  keyboard learns from your typing, where learning is enabled).
- Clipboard history, folders and Snippets you save.
- Your settings, themes and layouts.
- API keys you paste for optional AI/GIF features. Cloud-AI keys are
  stored in encrypted storage in the Standard flavour; GIF keys are
  stored in encrypted storage inside the GIF plugin app — the keyboard
  itself keeps no copy of a GIF key. If encrypted storage ever becomes
  unavailable, keys are treated as not saved and you are told; they are
  never quietly stored without encryption instead. (Older versions could leave a plain
  copy of a key in the keyboard's settings; updating removes any such
  copy automatically, once, without touching the real key, and restoring
  an old backup cannot bring a plain copy back.) Keys are sent only to
  the provider they belong to, as part of your own request. If you
  export a backup and explicitly include API keys, your cloud-AI keys
  are written into that backup file — treat such a backup like the keys
  themselves, and delete old backups you no longer need (a backup made
  by an older version may also contain a GIF key; GIF keys are not
  included in new backups, so after restoring on a new phone you paste
  the GIF key into the plugin again). The one-file backup can contain
  your clipboard history, snippets, personal dictionary and learned
  words for the categories you select. By default the backup is
  protected with a passphrase you set (AES-256-GCM encryption; the
  passphrase is never stored by the app, and if you forget it nobody —
  including us — can open the backup). You can turn passphrase
  protection off, but then the backup file is not encrypted and anyone
  who gets the file can read everything in it, including API keys if
  you included them. The app warns you before saving an unencrypted
  backup.

We cannot see any of this. There is no account to log into and no sync
to our servers — we do not run servers for TypeMova.

## The two flavours

- **Offline flavour** (`app.typemova.keyboard.offline`) has **no internet
  permission at all**. Android itself prevents it from going online.
  Everything in it — typing, phonetic packs, clipboard, Snippets,
  rule-based fixes, on-device AI models — works without a network.
- **Standard flavour** (`app.typemova.keyboard`) has internet permission
  for optional features **you** switch on: checking for updates,
  downloading dictionaries, plugins, language/sound/emoji packs and
  models, and cloud AI using **your own** API key. Opening a settings
  screen does not check anything online by itself: plugin, dictionary,
  sound-pack and model version checks wait until you tap
  "Check for updates" on that screen, or until you turn on automatic
  update checking (opt-in, off by default) in Updates settings. When a
  check does run, it sends your IP address and app version to
  GitHub/Codeberg, never your typed text. If you want a guarantee
  instead of a promise, use the Offline flavour.

## When text can leave your device (only by your explicit action)

Nothing you type is sent anywhere in the background. Text leaves the
device only in these cases, each started by you tapping an action:

1. **Cloud writing help (Standard flavour, your own key).** If you add
   an API key for Gemini, Groq, or an OpenAI-compatible provider and tap
   a writing action (grammar, tone, rewrite), the text you selected for
   that action is sent to **that provider**, under **that provider's**
   privacy policy and your account with them. TypeMova always shows a
   preview before applying any change. If you use an on-device model
   (GGUF) or the rule-based fixes instead, nothing is sent anywhere.
2. **Cloud voice transcription (Standard flavour, your own key).** If
   you use cloud voice typing, the audio you record is sent to the
   provider whose key you provided (Gemini, Groq, or an
   OpenAI-compatible endpoint) to be turned into text, under that
   provider's policy. On-device voice models send nothing.
3. **GIF search (separate plugin app, your own key).** GIFs live in a
   separate app, *TypeMova GIF Plugin* (`app.typemova.keyboard.gif`),
   which holds its own internet permission so the core keyboard does
   not need one for GIFs. When you search, your search words go to KLIPY
   or GIPHY (whichever key you provided) under their policies. The
   plugin is optional; without it, there is no GIF feature and no GIF
   network traffic.

**Hard blocks, in every flavour:** password fields, one-time codes
(OTPs), and incognito/private typing are never sent to any AI or GIF
service, and are not learned from.

**Translation packs.** A downloaded or imported translation pack can
reword almost every text in the app, including consent messages and
delete warnings — that is how translations work, and also why the app
shows a trust warning naming that risk before any pack installs, and
refuses oversized pack files. Only install packs from sources you
trust. A pack never gets your typed text; it only changes words the
app shows you.

**Downloads.** Dictionaries, plugins, sound/language/emoji packs and
models are fetched over HTTPS only, with size limits, and a checksum
from the publisher's manifest is verified whenever the manifest provides
one. A download that redirects to an insecure or local-network address
is refused.

**Custom AI endpoints.** If you point TypeMova at your own server
(Ollama, LM Studio, self-hosted), "Allow insecure connections" applies
only to that one server host you approved — never to built-in providers
(Gemini/Groq/OpenAI), whose certificates are always checked, and never
to any other host.

**Automation.** Other apps cannot switch your keyboard language or
layout unless you turn on "Allow automation broadcasts" (off by
default), and the clipboard panel can never be opened that way.

**Logs.** If you save or share a log from About, API keys, tokens and
secret-bearing links are scrubbed out of it first.

## Clipboard and OTP handling

- Clipboard history is stored only on your device.
- **Sensitive clips are skipped by default:** content marked
  confidential by the app you copied from (including images), and
  one-time codes — even inside a sentence like "Your code is 123456" —
  are not saved to history unless you change that setting ("Don't keep
  passwords and codes", on by default). Pasting still works.
- Detected one-time codes are shown as a **masked chip** (the digits are
  hidden) and are **auto-deleted** after use/short expiry instead of
  sitting in your history. If you turn the skip setting off and a code
  is kept, it still expires on time — pinning cannot make a code live
  forever.
- If you dismiss a paste suggestion, only a scrambled fingerprint
  (hash) of that clip is remembered so it is not suggested again — the
  clip text itself is not kept for that.
- Screenshot suggestions are off unless you turn them on (and grant
  the media permission). When on, a fresh screenshot can be copied
  into clipboard history on your device; only actual screenshots are
  matched, not your other photos.
- Incognito typing pauses learning and clipboard saving.
- You can view, pin, organise (folders) and delete clips and Snippets
  at any time inside the keyboard.
- **Key-entry screens are protected:** API key and backup-passphrase
  fields are masked while you type (with a Show/Hide button), and
  those screens block screenshots and screen recording.

## Permissions, in plain words

Core keyboard (both flavours): vibrate (key feedback), read/write user
dictionary (your personal words), receive boot completed (restore state
after restart), and — for optional upstream features such as voice
typing, camera OCR and screenshot suggestions — microphone, camera and
media/images access, each asked for only when you use that feature.
Standard flavour additionally: internet and network state, for the
optional features above. Offline flavour: no internet permission.
The GIF plugin: internet only.

TypeMova does not ask for contacts or location.

## Deleting your data

Because everything is on your device, you are in full control:

- Delete individual clips, Snippets and learned words inside the app.
- Use the app's erase/reset options to clear learned data.
- Clearing the app's storage in Android Settings, or uninstalling the
  app, removes everything TypeMova stored, including saved API keys.
  (Uninstall the GIF plugin separately to remove its data and key.)

There is nothing to delete on our side, because we never received it.
Data you sent to an AI/GIF provider with your own key is governed by
that provider; delete it through your account with them.

## Children

TypeMova is a general-purpose keyboard, not directed at children, and
collects no data from anyone, children included.

## Changes and contact

If this policy changes, the new version will be published in this file
in the public repository, with the date updated above.

Questions: iadeshchandra@gmail.com
or open an issue at https://github.com/iadeshchandra/TypeMova/issues

---

## সংক্ষেপে বাংলায় (Bangla summary)

TypeMova একটি ফ্রি, ওপেন-সোর্স কীবোর্ড। সহজ কথায়: **আমরা আপনার কোনো
তথ্য সংগ্রহ করি না, কারণ তথ্য জমা রাখার মতো আমাদের কোনো সার্ভারই নেই।**
কোনো অ্যাকাউন্ট নেই, বিজ্ঞাপন নেই, ট্র্যাকিং নেই।

- আপনার টাইপিং, শেখা শব্দ, ক্লিপবোর্ড ইতিহাস, স্নিপেট আর সেটিংস — সবই
  থাকে শুধু আপনার ফোনে। আমরা সেগুলো দেখতে পাই না।
- **Offline সংস্করণে** ইন্টারনেট অনুমতিই নেই; অ্যান্ড্রয়েড নিজেই এটিকে
  অনলাইনে যেতে দেয় না।
- **Standard সংস্করণে** ইন্টারনেট অনুমতি আছে শুধু আপনার নিজে চালু করা
  ঐচ্ছিক ফিচারের জন্য (আপডেট যাচাই, অভিধান ডাউনলোড, নিজের API কী দিয়ে
  ক্লাউড AI)।
- লেখা ফোনের বাইরে যায় শুধু তখনই, যখন আপনি নিজে কোনো AI বা GIF
  অ্যাকশনে ট্যাপ করেন — তখন লেখাটি যায় আপনার বেছে নেওয়া সেবায়
  (Gemini/Groq/OpenAI-উপযোগী, অথবা GIF-এর জন্য KLIPY/GIPHY), তাদের
  নিজস্ব নীতিমালা অনুযায়ী। ফোনেই চলা মডেল (GGUF) বা নিয়ম-ভিত্তিক
  সংশোধন ব্যবহার করলে কিছুই বাইরে যায় না।
- পাসওয়ার্ডের ঘর, OTP আর ইনকগনিটো টাইপিং কখনো কোথাও পাঠানো হয় না,
  সেগুলো থেকে শেখাও হয় না।
- সংবেদনশীল ক্লিপ ডিফল্টভাবে সংরক্ষণ হয় না (ছবিসহ, এবং বাক্যের ভেতরে
  থাকা OTP-ও); OTP ঢাকা চিপ হিসেবে এসে নিজে নিজে মুছে যায়। API কী ও
  ব্যাকআপ পাসফ্রেজ লেখার ঘর ঢাকা থাকে এবং ওই স্ক্রিনে স্ক্রিনশট নেওয়া
  যায় না।
- GIF থাকে আলাদা প্লাগইন অ্যাপে, নিজের ইন্টারনেট অনুমতি নিয়ে, যাতে মূল
  কীবোর্ডের তা না লাগে। প্লাগইনটি সম্পূর্ণ ঐচ্ছিক।
- তথ্য মোছা আপনার হাতেই: অ্যাপের ভিতরে ক্লিপ/স্নিপেট/শেখা শব্দ মুছুন,
  অথবা অ্যান্ড্রয়েড সেটিংস থেকে অ্যাপের স্টোরেজ মুছে ফেলুন বা অ্যাপটি
  আনইনস্টল করুন — সংরক্ষিত API কী-সহ সব মুছে যাবে। আমাদের কাছে মোছার
  মতো কিছু নেই, কারণ আমরা কখনো কিছু পাইনি।

প্রশ্ন থাকলে: উপরের ইংরেজি অংশে দেওয়া যোগাযোগের ঠিকানা (প্রকাশের আগে
যোগ করা হবে) অথবা https://github.com/iadeshchandra/TypeMova/issues

---

## Appendix: Google Play Data safety draft (for later — no Play action taken)

*Draft answers for the Play Console "Data safety" form, prepared so the
form can be filled consistently later. Not submitted anywhere. Re-check
against the exact build/flavour before use; if both flavours are ever
listed, Play sees one listing per package, so answer per flavour.*

| Play question | Draft answer | Why |
|---|---|---|
| Does your app collect or share any of the required user data types? | **No** (Offline flavour). **Standard flavour: declare carefully — see note below.** | No account, telemetry, ads or first-party server; nothing is collected by us. |
| Data collected (by us) | None | No server, no analytics SDK. |
| Data shared | None by us. User-initiated sending to the user's own AI/GIF provider is the user's action with their own key/account. | Play may still expect disclosure of user-initiated transfers in the Standard flavour; safest is to declare the relevant type (e.g. "Other user-generated content" / app activity text) as *shared, optional, user-initiated* for Standard, and "no data collected or shared" for Offline. Decide at submission with the final build in hand. |
| Is all user data encrypted in transit? | Yes, for the optional provider calls (HTTPS; plugin disallows cleartext) | BYOK calls go over TLS to the chosen provider. |
| Can users request data deletion? | Data is on-device only; deletion = in-app erase / clear storage / uninstall. No account exists. | Provide this policy URL as the deletion explanation. |
| Data types on device only (not collected) | Typed text, clipboard, snippets, learned dictionary, settings, user-pasted API keys | Stored in app-private storage; keys encrypted in Standard flavour. |
| Sensitive permissions to justify | Microphone/camera/media (optional voice/OCR/screenshot features, runtime-requested); internet (Standard only, optional BYOK features) | Offline flavour needs no internet declaration. |
| Ads / tracking | No ads; no advertising ID use; no third-party tracking SDKs | — |
| Target audience / children | General audience; not directed at children; no data collected from anyone | Confirm in the target-audience section at submission. |
