# TypeMova Design Law

Owner-adopted Frontend Design principles, adapted to TypeMova and binding on
every surface: keyboard, suggestion strip, settings, setup wizard, website,
store listing. If a change breaks this law, the change is wrong — or the law
is amended deliberately, in this file, with the reason.

## 1. Identity is grounded in the subject

TypeMova is a keyboard for people who chat in their own language with English
letters. Every surface says that before it says anything else.

- **Signature mark:** the Keycap-T — a deep-navy keycap with an emerald T.
  Navy keycap, emerald letter. Never inverted, never recoloured.
- **Colour canon:** emerald `#34D399` on deep navy `#020617`. Supporting:
  navy card `#0B1530`, key navy `#162257`, ink `#E8EEF7`, muted `#9FB0C9`,
  emerald-deep `#047857` where emerald must pass contrast on light ground.
  Emerald is an accent, not a flood: roughly 70% navy/neutral, 20% ink/muted,
  10% emerald.
- **Words of identity:** name-story "Type in your language." Product line
  "Type how you speak. Send how you meant it." Studio line (SyncOps Studio)
  "Work that proves itself." — used sparingly, never as decoration.
- **The one signature element** per surface is the roman → native-script
  conversion itself (`kemon acho → কেমন আছো`). That is the product. Show it;
  do not decorate around it.

## 2. Typography carries personality

- **Inter** for Latin UI text, **JetBrains Mono** for typed roman, code, and
  counts — the chat spelling is mono, the script it becomes is not. That
  contrast *is* the brand voice.
- **Native scripts are respected, never styled down:** system script fonts
  (Noto family fallbacks on web), line-height ≥ 1.5 where conjuncts and
  matras need air, no letter-spacing on complex scripts, RTL handled as a
  first-class direction (Urdu), tabular numbers for counts.
- One type scale and one spacing scale per surface, defined as tokens
  (website: `--text-*`, `--space-*` in `website/assets/style.css`). No
  one-off sizes.
- No web fonts, no trackers, no external requests on the website — Inter and
  JetBrains Mono render when already on the device; the system stack is the
  honest fallback. Performance on a 2 GB phone is a design feature.

## 3. Restraint

- One signature element per surface (above). No glow, gradient, or ornament
  competing with it. If removing an element loses nothing, remove it.
- The keyboard is a tool, not a billboard: brand lives in the theme preset
  ("TypeMova Emerald"), the suggestion strip's autocorrect colour, and the
  spacebar dignity — never in popups, badges, or nags.
- Settings wear the brand (navy/emerald schemes) so the app is recognisable;
  the keyboard theme itself remains fully user-chosen, dynamic colours
  included. Identity is offered first, never forced.
- Motion: functional only, `prefers-reduced-motion` respected, keys never
  wait on animation, engine, or AI.

## 4. Writing is design

- Warm, plain words with Sanatani dignity: a small temple feeling like
  Tirupati, never corporate-cold. Say what happens, in the user's words:
  "Space commits exactly what the preview shows — never a surprise rewrite."
- Honest copy only: early release says early release; offline means no
  internet permission; no feature is described before it ships.
- EN/BN/HI wherever strings exist, authored — never machine-filled filler.
  Other locales fall back to English until a human-quality translation lands.
- Buttons say the action ("Download TypeMova"), errors say the fix, privacy
  copy names exactly what leaves the phone and when.

## 5. Floor-proof is part of the design

Premium-first and floor-proof, flagship to 2 GB Android: contrast ≥ WCAG AA
for text (checked numerically, see `tools/design_check.py`), 48dp touch
targets, TalkBack labels on our surfaces, large-text safe, weak-network
safe. A design that only works on a flagship is not finished.

## Applying the law

New surface or redesign: name its one signature element, check colours
against the canon, check type against the scale, read the copy aloud for
warmth and honesty, run `tools/design_check.py`, and record before/after
rationale in the audit doc of the change.
