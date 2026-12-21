#!/usr/bin/env python3
"""Design-law checks for staged TypeMova surfaces (docs/DESIGN-LAW.md).
Verifies canon tokens, WCAG contrast of brand pairs, theme registration,
and EN/BN/HI string parity. Run from repo root or staging root."""
import os, re, sys
ROOT = sys.argv[1] if len(sys.argv) > 1 else '.'
def read(p):
    with open(os.path.join(ROOT, p), encoding='utf-8') as f: return f.read()
fails = []
def check(name, ok):
    print(('PASS' if ok else 'FAIL'), name)
    if not ok: fails.append(name)

def lum(hexs):
    rgb = [int(hexs[i:i+2], 16)/255 for i in (1, 3, 5)]
    rgb = [c/12.92 if c <= 0.03928 else ((c+0.055)/1.055)**2.4 for c in rgb]
    return 0.2126*rgb[0] + 0.7152*rgb[1] + 0.0722*rgb[2]
def contrast(a, b):
    la, lb = lum(a), lum(b)
    return (max(la, lb)+0.05)/(min(la, lb)+0.05)

pairs = [('#34D399', '#020617', 4.5, 'emerald on deep navy'),
         ('#E8EEF7', '#0B1530', 4.5, 'ink on key navy card'),
         ('#9FB0C9', '#020617', 4.5, 'muted on deep navy'),
         ('#047857', '#FFFFFF', 4.5, 'emerald-deep on white'),
         ('#022C22', '#34D399', 4.5, 'dark ink on emerald button')]
for fg, bg, need, name in pairs:
    r = contrast(fg, bg)
    check(f'contrast {name}: {r:.2f} >= {need}', r >= need)

css = read('website/assets/style.css')
for tok in ['--emerald:#34d399', '--navy:#020617', '--text-base', '--space-5',
            'prefers-reduced-motion', 'Noto Sans Bengali', 'tabular-nums']:
    check(f'css token {tok}', tok in css)
check('css no external requests', 'http://' not in css and 'https://' not in css and '@import' not in css)
check('css keycap not inverted', 'background:var(--navy-2);color:var(--emerald)' in css)

kt = read('app/src/main/java/helium314/keyboard/keyboard/KeyboardTheme.kt')
for anchor in ['THEME_TYPEMOVA_EMERALD = "typemova_emerald"',
               'simple("#34D399", "#020617", "#0B1530", "#162257"']:
    check(f'theme anchor {anchor[:40]}', anchor in kt)
check('theme listed first', kt.index('THEME_TYPEMOVA_EMERALD,\n            if (!isNight)') > 0)
check('theme in NEWER_THEMES guard', kt.count('THEME_TYPEMOVA_EMERALD') >= 4)

for loc in ['values', 'values-bn', 'values-hi']:
    s = read(f'app/src/main/res/{loc}/strings_typemova_design.xml')
    check(f'{loc} theme name string', 'theme_name_typemova_emerald' in s)

theme = read('app/src/main/java/helium314/keyboard/settings/Theme.kt')
check('settings brand scheme, no wallpaper dynamic', '0xFF34D399' in theme and 'dynamic' not in theme.lower().replace('wallpaper-dynamic', ''))
colors = read('app/src/main/res/values/colors.xml')
check('accent is emerald-deep, not Google blue', '<color name="accent">#047857</color>' in colors)

print(f'\n{len(fails)} failures' if fails else '\nALL DESIGN CHECKS PASS')
sys.exit(1 if fails else 0)
