#!/usr/bin/env python3
"""Generate Kotlin pack objects from packs/*.json (single source of truth).
Run after editing a pack: python3 tools/generate_packs.py"""
import json, os

ROOT = os.path.join(os.path.dirname(__file__), '..')

def kt_str(s):
    return '"' + s.replace('\\', '\\\\').replace('"', '\\"') + '"'

def kt_map(m, indent='        '):
    if not m:
        return 'emptyMap()'
    items = ',\n'.join(f'{indent}    {kt_str(k)} to {kt_str(v)}' for k, v in m.items())
    return 'mapOf(\n' + items + ',\n' + indent + ')'

def generate(name, obj_name):
    with open(os.path.join(ROOT, 'packs', name + '.json'), encoding='utf-8') as f:
        p = json.load(f)
    fl = p['flags']
    def b(key):
        return 'true' if fl.get(key) else 'false'
    vowels = ',\n'.join(
        f'            {kt_str(k)} to PhoneticPack.VowelForms({kt_str(v[0])}, {kt_str(v[1])})'
        for k, v in p['vowels'].items())
    guard = ', '.join(kt_str(w) for w in p['englishGuard'])
    out = f'''// SPDX-License-Identifier: GPL-3.0-only
// GENERATED from packs/{name}.json by tools/generate_packs.py — edit the JSON, not this file.
package app.typemova.keyboard.phonetic

/** {p['name']} phonetic rule-pack ({p['locale']}, {p['script']} script). Data only; see PACK-FORMAT.md. */
val {obj_name}: PhoneticPack = PhoneticPack(
    id = {kt_str(p['id'])},
    name = {kt_str(p['name'])},
    locale = {kt_str(p['locale'])},
    script = {kt_str(p['script'])},
    virama = {kt_str(p['virama'])},
    flags = PhoneticPack.Flags(
        aMedialInherent = {b('aMedialInherent')},
        riAsVowel = {b('riAsVowel')},
        oVariantInherent = {b('oVariantInherent')},
        ngAsAnusvara = {b('ngAsAnusvara')},
        digitsNative = {b('digitsNative')},
    ),
    consonants = {kt_map(p['consonants'])},
    vowels = mapOf(
{vowels},
        ),
    signs = {kt_map(p['signs'])},
    digits = {kt_str(p['digits'])},
    punctuation = {kt_map(p['punctuation'])},
    dictionary = {kt_map(p['dictionary'])},
    aliases = {kt_map(p['aliases'])},
    englishGuard = setOf({guard}),
)
'''
    path = os.path.join(ROOT, 'engine', obj_name + '.kt')
    with open(path, 'w', encoding='utf-8') as f:
        f.write(out)
    print('wrote', path, len(out), 'bytes')

if __name__ == '__main__':
    generate('kothon', 'KothonPack')
    generate('hindi', 'HindiPack')
