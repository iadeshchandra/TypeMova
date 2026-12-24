# Website design notes (fix3, 2026-12-24)

Owner screenshots: feature icons sat small at top-left; footer bottom line
isolated at left with uneven columns; product cards had no logos/marks.

## Best practice applied (researched)

- **Feature cards:** one icon style/size/colour per grid, icons help scanning,
  same vertical rhythm across cards, icon ~32–40px+ in a consistent tile.
  Applied: 58px emerald tile, icon + heading + copy centered (owner asked
  icons center; centered stack keeps one alignment axis, no mixed edges).
  Sources: https://withicons.com/blog/icons-on-landing-pages.html ·
  https://kage.design/component/ai-observability-by-openobserve-feature-grid
- **Footer:** brand column (logo repeated = bookending) + 3–4 grouped link
  columns + quiet full-width bottom/legal bar last (copyright + legal),
  generous column spacing, same footer every page, nav landmarks with labels.
  Applied: logo brand column, Site/Project/Ecosystem columns on an even grid,
  bottom bar spread full width (© left, free/no-tracking line right),
  stacks 2-col then 1-col on phones.
  Sources: https://illos.dev/guides/website-footer-design ·
  https://www.blakfy.com/en/post/website-footer-design ·
  https://thanor.ai/blog/website-footer-design
- **Product hub marks:** consistent mark size/placement atop each card so
  products scan as a family. Only TypeMova has a real logo file
  (`website/assets/logo.png`, Keycap-T, already in repo). No Pixel Lens /
  XTRIVO / SyncOps Studio logo files exist in the workspace, so those cards
  use clean inline SVG monogram **marks** (lens, X, pulse, pen-T) in the
  house emerald/navy — placeholders in one system, not claimed official
  logos. Replace each mark with the real logo file when one is approved;
  markup is one `<div class="mark">` per card.

## Changes

1. 8 feature cards: centered 58px icon tile, centered heading/copy.
2. Footer redesigned on all 25 pages (identical): brand+logo column,
   balanced grid columns, full-width bottom bar, duplicate ecosystem
   links deduped, © 2026 SyncOps Studio line added.
3. Products page (5 cards) + homepage studio strip (4 cards): centered
   logo/mark on top, centered heading/pill/copy, card links pinned to
   bottom for equal-height rows (fixes uneven studio-strip text).
4. Zero JS/trackers kept; GSC verification meta preserved exactly.

## Assets

No new binary files. `logo.png` already in repo — do not re-push.
All changes are text (25 HTML + style.css + this doc).
