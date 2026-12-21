# Design audit vs DESIGN-LAW.md — 2026-12-21

Base: main `224066a` (connector-verified; staged files diffed against
connector read-back of main, identical before edits). Security staging at
`~/workspace/typemova-build/security/` untouched — note it also stages
`WelcomeWizard.kt`, so this batch deliberately changes wizard *strings only*,
never that file.

## Evidence — where the brand actually lived

- Brand colours `#34D399`/`#020617` appeared in the app only in the launcher
  background drawable. The keyboard defaulted to wallpaper-dynamic / light,
  settings to dynamic colour schemes, and `R.color.accent` was an alias of
  Google blue `#1A73E8` (its own comment said "todo: remove / replace").
- Theme list offered LeanBitLab light/dark near the top; no TypeMova theme
  existed. Suggestion-strip colours therefore never wore the brand.
- Website was already closest to canon (emerald/navy, mono roman, real
  examples, zero external requests) but: logo key was inverted (emerald
  block, dark T — the Keycap-T is navy keycap, emerald T), hero carried a
  radial glow competing with the demo, sizes were one-off values, native
  script line-height 1.35 was tight for conjuncts.
- Wizard copy was already warm and honest EN/BN/HI; one awkward
  "language(s)" plural in English.

## Changes staged (before → after, why)

1. **Keyboard theme preset "TypeMova Emerald"** (`KeyboardTheme.kt`, first in
   list, `NEWER_THEMES`-guarded so a user theme of the same name is kept):
   accent/autocorrect emerald `#34D399`, background deep navy `#020617`,
   keys `#0B1530`, functional key navy `#162257`, ink `#E8EEF7`, hint/muted
   `#9FB0C9`, typed-word warm amber `#F0B429` (the one functional contrast in
   the strip), suggestions ink. *Why:* the signature surface finally has a
   signature theme; offered first, never forced — defaults unchanged
   (owner decision if night default should become Emerald).
2. **Settings wear the brand** (`settings/Theme.kt`): wallpaper-dynamic
   schemes → navy/emerald dark scheme and emerald-deep light scheme; title
   letter-spacing tightened. *Why:* recognisable at a glance; keyboard theme
   stays user-chosen. Trade-off named: settings no longer follow wallpaper.
3. **Accent colour** (`colors.xml`): Google-blue alias → emerald-deep
   `#047857` (5.48:1 on white). Affects platform accent + user-theme auto
   accent. Light keyboard theme gesture colour unchanged.
4. **Theme name strings** EN/BN/HI (`strings_typemova_design.xml` ×3).
5. **Website CSS**: type/spacing token scale; logo key corrected to navy
   keycap + emerald T; hero glow removed (demo card is the one signature
   element, now with an emerald left rule); native-script font fallbacks +
   line-height 1.55; tabular numbers; selection colour; RTL alignment;
   print rules. Zero external requests preserved.
6. **Wizard copy**: "language(s)" → clean count phrasing (EN only; BN/HI
   already natural, meaning unchanged).

## Checks

`tools/design_check.py` on the staging tree: **21/21 PASS** — contrast
emerald/navy 10.49, ink/key-navy 15.47, muted/navy 9.15, emerald-deep/white
5.48, button ink/emerald 7.88 (all ≥ AA 4.5); canon tokens, no external
requests, theme registration anchors, EN/BN/HI parity.

## Honest limits

Kotlin uncompiled locally (no JDK) — CI is the compile gate. No device
screenshots: theme/settings/wizard visuals unverified on hardware; strip
rendering, settings contrast in situ, and BN/HI native review remain
device/human checks. Inter/JetBrains Mono are not bundled (size + licence
hygiene); Latin UI uses system font until a font-bundling decision.
