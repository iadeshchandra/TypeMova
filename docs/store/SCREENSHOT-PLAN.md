# TypeMova Screenshot Plan (Play / F-Droid / README)

**Law: no faked images.** Every screenshot is a real capture from the
owner's own phone running the actual release build. No mock-ups, no
emulator renders presented as device shots, no edited-in text. If a
feature cannot be shown honestly yet, its shot waits.

Owner captures these later, after the device test passes, on the release
build (v0.1.0 or later). This plan makes that sitting mechanical: exact
setup, exact text to type, exact caption per shot.

## Sizes & rules

- **Google Play (phone):** PNG or JPEG, 16:9 or 9:16, each side between
  320 px and 3840 px; practically, capture at the phone's native
  resolution (1080×1920 or taller, e.g. 1080×2400) in portrait. Play
  allows 2–8 phone screenshots; we ship 8. Feature graphic 1024×500 is a
  separate asset (not a screenshot) — design it later from the brand, do
  not fake a device shot into it.
- **F-Droid:** fastlane metadata images under
  `fastlane/metadata/android/<locale>/images/phoneScreenshots/`
  (`1.png` … `8.png` in display order). Same captures, no caption bars
  burned in — F-Droid shows them raw. Keep each file reasonably small
  (PNG from the phone is fine).
- **README / GitHub:** reuse the F-Droid raw captures (3–4 best).
- **Captioned variants (Play):** if caption bars are added, they go
  *above/below* the untouched capture, never over the keyboard, and the
  caption must describe only what the shot actually shows. Keep a raw
  copy of every shot before captioning.
- **Privacy hygiene before capturing:** use a clean test profile/notes app;
  no real chats, names, phone numbers, OTPs, or clipboard contents in any
  shot. Clipboard/Snippets shots use only the staged sample text below.
  Turn on Do Not Disturb so no notification photobombs a shot. Battery/
  clock in the status bar are fine as-is (honest), or capture with the
  keyboard full-screen where the app allows.
- **Consistency:** same phone, same theme (default TypeMova theme), same
  keyboard height for all 8; light theme for shots 1–7, dark theme only
  where the shot is about themes (shot 8) — or all-light if dark looks
  unfinished. Decide once, note it here after capture.

## The 8 shots

### 1. Kothon hero — Bangla from chat spelling
- Setup: Notes app, empty note, Kothon (Bangla phonetic) layout active,
  suggestion/preview bar visible.
- Type exactly: `kemon acho` — capture **before** pressing space, so the
  preview shows কেমন আছো above the keys; note already contains one
  committed line: `আমি বাংলায় টাইপ করি` (type `ami banglay type kori` +
  space first).
- Caption EN: "Type kemon acho — get কেমন আছো. Bangla the way you chat."
- Caption BN: "kemon acho লিখুন — পান কেমন আছো। চ্যাটের ভাষাতেই বাংলা।"
- Caption HI: "kemon acho लिखें — पाएँ কেমন আছো। चैट की भाषा में बांग्ला।"

### 2. Hindi phonetic
- Setup: same note app (new note), Hindi phonetic layout active.
- Type exactly: `namaste dost` — capture with preview showing
  नमस्ते दोस्त before committing; committed line above:
  `आप कैसे हैं` (type `aap kaise hain` + space first).
- Caption EN: "Hindi phonetic too — type how you speak, send Devanagari."
- Caption BN: "হিন্দি ফোনেটিকও আছে — যেভাবে বলেন, সেভাবেই লিখুন।"
- Caption HI: "हिंदी फ़ोनेटिक भी — जैसे बोलते हैं, वैसे ही लिखें।"

### 3. Smart clipboard — pins & folders
- Setup: clipboard panel open. Pre-stage exactly these clips (copy them
  one by one beforehand): pin `আসসালামু আলাইকুম, কেমন আছেন?`, pin
  `Meeting at 5 pm, don't forget`, one link clip `https://example.com`,
  one number clip `01700000000` (clearly a dummy), and a folder named
  `Replies` visible. No real personal clips.
- Capture: clipboard grid with pins + folder row visible.
- Caption EN: "Smart clipboard — pins that never expire, folders, search."
- Caption BN: "স্মার্ট ক্লিপবোর্ড — পিন কখনো হারায় না, ফোল্ডার আর সার্চ।"
- Caption HI: "स्मार्ट क्लिपबोर्ड — पिन कभी नहीं मिटते, फ़ोल्डर और सर्च।"

### 4. Snippets / text expander
- Setup: Snippets list or the expander in action. Pre-stage snippet:
  trigger `addr` → `Pirganj, Rangpur` (or a generic `Dhaka, Bangladesh`
  if preferred — owner's call, keep it non-private either way) and
  trigger `thanks` → `ধন্যবাদ! আবার কথা হবে।`
- Type exactly: `thanks` in the note and capture the snippet suggestion
  chip/bar before tapping it.
- Caption EN: "Snippets — type a shortcut, send the full reply."
- Caption BN: "স্নিপেট — ছোট্ট শর্টকাট লিখুন, পুরো উত্তর পাঠান।"
- Caption HI: "स्निपेट्स — छोटा शॉर्टकट लिखें, पूरा जवाब भेजें।"

### 5. Writing layer — preview before apply
- Setup: Standard flavour, writing layer enabled with owner's own key
  (or rule-based fixer if that is what ships). Note contains exactly:
  `i dont know if this is correct please check it once`
- Action: select the sentence / open writing actions → Proofread.
  Capture the **preview strip** showing the corrected version with
  Apply/Dismiss visible — the preview-before-apply promise is the shot.
- Caption EN: "Writing help that asks first — preview, then apply."
- Caption BN: "লেখার সাহায্য, আগে প্রিভিউ — আপনার ট্যাপ ছাড়া কিছু বদলায় না।"
- Caption HI: "लिखने में मदद, पहले प्रीव्यू — आपके टैप के बिना कुछ नहीं बदलता।"
- Honesty check: only ship this shot if the preview in the capture is the
  real output for that exact sentence. If output differs, caption stays,
  sentence in shot is whatever it really produced.

### 6. GIF plugin
- Setup: Standard flavour + GIF plugin installed, owner's own KLIPY/GIPHY
  key configured. Open GIF panel, search exactly: `thank you`
- Capture: results grid loaded (real results), keyboard/panel chrome
  visible. If results contain anything inappropriate or a recognisable
  private person, re-search `celebration` and use that instead.
- Caption EN: "GIF search in a separate plugin — the core stays private."
- Caption BN: "GIF সার্চ আলাদা প্লাগইনে — মূল কীবোর্ড থাকে প্রাইভেট।"
- Caption HI: "GIF सर्च अलग प्लगइन में — कोर कीबोर्ड प्राइवेट रहता है।"

### 7. Offline privacy — settings proof
- Setup: Offline flavour installed. Open Android Settings → Apps →
  TypeMova (Offline) → Permissions (or the in-app About/privacy screen if
  it states the flavour plainly). Capture the screen showing **no
  internet permission** / "No permissions requested" style state,
  whichever the real screen shows.
- Caption EN: "Offline flavour: no internet permission at all. By construction."
- Caption BN: "অফলাইন সংস্করণ: ইন্টারনেট পারমিশনই নেই। গঠনগতভাবেই নিরাপদ।"
- Caption HI: "ऑफ़लाइन संस्करण: इंटरनेट अनुमति ही नहीं। बनावट से ही सुरक्षित।"
- Honesty check: caption must match what the captured screen actually
  proves. If the screen only lists granted permissions, caption becomes
  "Offline flavour — check its permissions yourself: no internet."

### 8. Themes / customisation
- Setup: Settings → Appearance (or theme picker) with the theme grid
  visible; or keyboard shown in dark theme with the note containing
  `TypeMova — type in your language`.
- Capture whichever is real and finished; if the theme picker looks
  unfinished, use the dark-theme keyboard shot.
- Caption EN: "Make it yours — themes, layouts, key height."
  (only list options visible in the shot)
- Caption BN: "নিজের মতো সাজান — থিম, লেআউট, কী-এর উচ্চতা।"
- Caption HI: "अपने हिसाब से सजाएँ — थीम, लेआउट, कुंजी की ऊँचाई।"

## Capture sitting checklist (owner, ~30 min)

1. Install the exact release APKs (Standard + Offline) + GIF plugin.
2. Clean note app, Do Not Disturb on, brightness up, default theme.
3. Stage clipboard clips + snippets (shots 3–4) before capturing.
4. Capture 1→8 in order; review each immediately for private data,
   notifications, or unfinished UI. Re-shoot on the spot.
5. Copy raws to `fastlane/metadata/android/en-US/images/phoneScreenshots/`
   as `1.png`–`8.png`; BN/HI locale folders reuse the same images with
   localised captions where the store supports them (Play: per-language
   listing; F-Droid: per-locale screenshot folders if desired).
6. Record phone model + Android version + app version in the commit/PR
   description so future re-shoots can match.
