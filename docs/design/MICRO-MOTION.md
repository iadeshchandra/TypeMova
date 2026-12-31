# TypeMova micro-motion — premium, speed first

Base: fresh main `4fc59dd`. Staged only; CI + device must prove.

## Audit (before)
- Key preview: show instant (correct, kept), dismiss 35 ms alpha fade.
- Candidate strip / toolbar / emoji / clipboard panels: 60 ms alpha fade
  from 0.5 — too abrupt to feel premium; panel `translationY` was set
  0 → 0, so no slide existed despite the code shape.
- External suggestion: 100 ms alpha + scale (scale redraws text).
- Settings navigation: 250 ms full-width slide, system scale only,
  ignored the in-app animation pref.
- Wizard: no step motion at all; progress segments snapped colour.
- Reduced motion: keyboard ignored system transition/animator scales
  (only settings nav + gesture preview read them). A user who turned
  system animation off still got keyboard animation.
- Low-end: no RAM tier; every device animated identically.
- Loading pulses (voice/OCR/proofread border) are infinite
  ValueAnimators — left as-is: they signal work, stop on hide, and now
  sit behind the same reduced-motion policy for future gating.
- IME window animations already 0 (correct: keyboard appears instantly).

## Policy (`app.typemova.keyboard.motion.MotionPolicy`, pure Kotlin)
- Strip 140 ms, panel 160 ms, settings/wizard 180 ms, popup 90/60 ms,
  key-preview exit 35 ms. Hard ceiling 180 ms at any scale.
- Alpha + translation only. No layout animation, no text scale.
- Nothing animates on the per-keystroke path: candidate content replaces
  instantly; only strip/panel visibility changes animate. Key press
  feedback remains same-frame.
- Reduced motion: app scale off OR system transition scale 0 OR system
  animator scale 0 → every duration 0.
- Floor-proof: low-RAM device (`ActivityManager.isLowRamDevice` or
  totalMem ≤ 2.5 GB, cached once) caps all durations at 90 ms.
- `Settings.getAnimationDuration` is the single gate; all call sites now
  pass named MotionPolicy constants (toolbar chevron flip stays 60 ms,
  deliberately snappy).

## Changes staged
- New MotionPolicy + MotionPolicyTest (5 tests).
- Settings: policy gate, low-RAM cache, `getMotionTier()`/`isReducedMotion()`.
- SuggestionStripView: strip/pinned 140 ms fade + 4 dp rise; external
  suggestion scale → translation.
- KeyboardSwitcher: emoji/clipboard/return-to-keyboard panels 160 ms
  fade + 6 dp rise; touchpad 140 ms.
- PopupKeysPanel 90/60, KeyPreviewChoreographer exit constant,
  one-handed slide 200 → 160 ms.
- SettingsNavHost: 250 ms full slide → 180 ms quarter slide + fade.
- WelcomeWizard: step card fade + rise (same composition, state kept),
  progress segment colour transition, both honour system scale.

## Proof / limits
- Python mirror 22/22 PASS (`mirror_test.py` in staging root, not pushed).
- Kotlin not compiled locally (no JDK in VM); CI must prove.
- Feel (140 vs 160 ms, 4-6 dp rise) needs owner device judgement on a
  2 GB-class phone; constants are one-line tunable in MotionPolicy.
