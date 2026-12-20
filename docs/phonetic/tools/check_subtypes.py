#!/usr/bin/env python3
"""Collision proof for method.xml subtypes (Wave-2).

Checks: subtype count, unique subtypeIds, zero (locale, MAIN layout)
duplicates, and for every PhoneticPack=<id> subtype: layout asset exists,
label string is defined. Exit 1 on any collision.
    python3 docs/phonetic/tools/check_subtypes.py [repo-root]
"""
import os, re, sys

ROOT = sys.argv[1] if len(sys.argv) > 1 else os.path.normpath(
    os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', '..', '..'))
xml = open(os.path.join(ROOT, 'app/src/main/res/xml/method.xml'), encoding='utf-8').read()
xml = re.sub(r'<!--.*?-->', '', xml, flags=re.S)  # ignore commented-out subtypes
blocks = re.findall(r'<subtype\b.*?/>', xml, flags=re.S)
strings = open(os.path.join(ROOT, 'app/src/main/res/values/strings.xml'), encoding='utf-8').read()
defined = set(re.findall(r'<string name="([^"]+)"', strings))

ids, pairs, phonetic, problems = {}, {}, [], []
for b in blocks:
    def attr(name):
        m = re.search(name + r'="([^"]*)"', b)
        return m.group(1) if m else ''
    sid, locale, extra, label = (attr('android:subtypeId'), attr('android:imeSubtypeLocale'),
                                 attr('android:imeSubtypeExtraValue'), attr('android:label'))
    if sid in ids: problems.append(f'duplicate subtypeId {sid}: {ids[sid]} vs {locale}')
    ids[sid] = locale
    m = re.search(r'KeyboardLayoutSet=MAIN:([^,|]+)', extra)
    layout = m.group(1) if m else '(none)'
    if (locale, layout) in pairs:
        problems.append(f'duplicate locale+layout {locale}+{layout}')
    pairs[(locale, layout)] = sid
    pm = re.search(r'PhoneticPack=([^,]+)', extra)
    if pm:
        phonetic.append((pm.group(1), locale, layout, sid))
        asset = os.path.join(ROOT, 'app/src/main/assets/layouts/main', layout + '.txt')
        if not os.path.exists(asset): problems.append(f'{pm.group(1)}: missing layout asset {layout}.txt')
        if label.startswith('@string/') and label[8:] not in defined:
            problems.append(f'{pm.group(1)}: label {label} not defined in values/strings.xml')

print(f'subtypes: {len(blocks)}  unique ids: {len(ids)}  unique locale+layout: {len(pairs)}')
for pid, locale, layout, sid in phonetic:
    print(f'  phonetic {pid}: {locale} {layout} {sid}')
if problems:
    print('COLLISIONS:'); [print(' ', p) for p in problems]; sys.exit(1)
print('OK: zero id duplicates, zero locale+layout duplicates, phonetic assets+labels present')
