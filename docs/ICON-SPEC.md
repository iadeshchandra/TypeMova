# Launcher icon spec — flat Keycap-T

## What was wrong

- Adaptive **monochrome** layer pointed at the full-colour 3D raster
  (`ic_launcher_foreground_raster.png`, opaque RGB, no alpha). Themed
  icons (Android 13+) tint by alpha, so this renders as a solid blob.
- The existing monochrome vector (`ic_launcher_monochrome_vector.xml`)
  is the old LeanType mark (L / translate / B keys + incognito glasses),
  and nothing referenced it.
- `drawable-v24/ic_launcher_background.xml` drew a **circle** on a
  transparent canvas; adaptive backgrounds must fill the whole 108dp
  canvas or squircle/rounded masks show transparent corners.
- The foreground was the opaque 3D render inset by 7dp
  (`ic_launcher_foreground_scaled.xml`) — its own baked background fought
  the adaptive background, and content sat outside the safe zone.

## The flat mark

One keycap, one T-wave — drawn, not rendered:

| Element | Value |
|---|---|
| Background | `#020617` deep navy, full-bleed |
| Keycap | rounded square, radius 20% of keycap width, fill `#14215C`, edge `#5870C4` |
| T-wave glyph | alpha mask extracted from the brand icon's green T (`art/launcher_icon/keycap_t_mask.png`, 458×349), filled flat emerald `#10B981` |
| Monochrome | same geometry, black keycap outline (thicker) + black T, transparent fill — Android tints by alpha |

Source: `~/workspace/your_files/typemova-brand/icon/typemova-icon-1024.png`
(green-dominance mask, bbox 290,342–748,691). The mask is committed under
`art/launcher_icon/` so regeneration never needs the brand folder.

## Layers & sizes (all generated, all verified)

Generator: `tools/icon/generate_launcher_icons.py` (Pillow only,
supersampled 4×). Run from repo root; writes exactly these files.

| File | Size | Notes |
|---|---|---|
| `drawable/ic_launcher_foreground_raster.png` | 432×432 RGBA | adaptive foreground, keycap at 62% (67dp of 108dp canvas — inside the 66dp safe-zone circle's visual mass, well inside the 72dp visible viewport), transparent surround |
| `drawable/ic_launcher_monochrome.png` | 432×432 RGBA | themed-icon silhouette, single colour + alpha |
| `drawable-v24/ic_launcher_background.xml` | vector 108dp | full-canvas navy rect (replaces the circle) |
| `mipmap-anydpi-v26/ic_launcher.xml` + `ic_launcher_round.xml` | — | background + foreground + **monochrome** wired; foreground no longer inset-scaled (padding is baked in) |
| `mipmap-{mdpi,hdpi,xhdpi,xxhdpi,xxxhdpi}/ic_launcher.png` | 48/72/96/144/192 | legacy composite, keycap 84% |
| `mipmap-*/ic_launcher_round.png` | same | circular mask, keycap 76% |
| `art/launcher_icon/preview-flat-512.png`, `preview-monochrome-512.png` | 512×512 | review only, not in APK |

The base `drawable/ic_launcher_background.xml` (`<color #020617>`) is
unchanged and still correct for pre-v24.

## Delete on landing (obsolete, unreferenced after this change)

- `app/src/main/res/drawable/ic_launcher_foreground_scaled.xml`
- `app/src/main/res/drawable/ic_launcher_monochrome_vector.xml`
  (LeanType mark — must not ship in TypeMova)

## Honest limits

- The T-wave is a traced mask of a raster, not a hand-drawn vector;
  edges are clean at icon sizes (supersampled) but a true vector redraw
  remains the long-term brand asset.
- Flat replaces 3D everywhere including legacy mipmaps — a deliberate
  brand decision in this batch (flat reads better at 48px and themes
  correctly); the 3D art remains the store/brand artwork.
- Verified by dimension/mode/alpha assertions + visual preview, not on a
  device launcher. First device proof: themed-icon mode on Android 13+
  and a squircle-mask launcher.
