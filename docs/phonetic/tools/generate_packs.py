#!/usr/bin/env python3
"""Generate Kotlin pack objects from docs/phonetic/packs/*.json.

The JSON packs are the single source of truth. Run after editing a pack:
    python3 docs/phonetic/tools/generate_packs.py

Output goes to the app source tree:
    app/src/main/java/app/typemova/keyboard/phonetic/{Kothon,Hindi,Assamese,Nepali,Marathi,Urdu,Punjabi,Gujarati,Tamil,Telugu,Malayalam,Kannada,Odia}Pack.kt

Large maps (dictionary/aliases) are emitted as chunked private functions
(200 entries each) merged with buildMap, so no single generated method
approaches the JVM 64 KB method-size limit as dictionaries grow.
"""
import json
import os

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..')
REPO = os.path.normpath(os.path.join(ROOT, '..', '..'))
OUT_DIR = os.path.join(
    REPO, 'app', 'src', 'main', 'java', 'app', 'typemova', 'keyboard', 'phonetic')
CHUNK = 200


def kt_str(s):
    return '"' + s.replace('\\', '\\\\').replace('"', '\\"') + '"'


def kt_map(m, indent='        '):
    if not m:
        return 'emptyMap()'
    items = ',\n'.join(
        f'{indent}    {kt_str(k)} to {kt_str(v)}' for k, v in m.items())
    return 'mapOf(\n' + items + ',\n' + indent + ')'


def kt_chunked_map(m, fn_prefix):
    """Return (expression, [private function definitions])."""
    items = list(m.items())
    if len(items) <= CHUNK:
        return kt_map(m), []
    chunks = [dict(items[i:i + CHUNK]) for i in range(0, len(items), CHUNK)]
    fns = []
    calls = []
    for i, chunk in enumerate(chunks, 1):
        fn = f'{fn_prefix}{i}'
        calls.append(f'            putAll({fn}())')
        fns.append(
            f'private fun {fn}(): Map<String, String> = '
            + kt_map(chunk, indent='    '))
    expr = 'buildMap {\n' + '\n'.join(calls) + '\n        }'
    return expr, fns


def kt_set(words, indent='        '):
    if not words:
        return 'emptySet()'
    lines, line = [], indent + '    '
    for w in words:
        token = kt_str(w) + ', '
        if len(line) + len(token) > 100:
            lines.append(line.rstrip())
            line = indent + '    '
        line += token
    lines.append(line.rstrip())
    return 'setOf(\n' + '\n'.join(lines) + '\n' + indent + ')'


def generate(name, obj_name):
    with open(os.path.join(ROOT, 'packs', name + '.json'), encoding='utf-8') as f:
        p = json.load(f)
    fl = p['flags']

    def b(key):
        return 'true' if fl.get(key) else 'false'

    vowels = ',\n'.join(
        f'            {kt_str(k)} to PhoneticPack.VowelForms({kt_str(v[0])}, {kt_str(v[1])})'
        for k, v in p['vowels'].items())
    dict_expr, dict_fns = kt_chunked_map(p['dictionary'], f'{name}Dictionary')
    alias_expr, alias_fns = kt_chunked_map(p['aliases'], f'{name}Aliases')
    helpers = '\n\n'.join(dict_fns + alias_fns)
    if helpers:
        helpers = '\n' + helpers + '\n'
    out = f'''// SPDX-License-Identifier: GPL-3.0-only
// GENERATED from docs/phonetic/packs/{name}.json by docs/phonetic/tools/generate_packs.py — edit the JSON, not this file.
package app.typemova.keyboard.phonetic

/** {p['name']} phonetic rule-pack ({p['locale']}, {p['script']} script). Data only; see docs/phonetic/PACK-FORMAT.md. */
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
    dictionary = {dict_expr},
    aliases = {alias_expr},
    englishGuard = {kt_set(p['englishGuard'])},
    engineStrategy = {kt_str(p.get('requiresEngine', 'indic'))},
    direction = {kt_str(p.get('direction', 'ltr'))},
)
{helpers}'''
    os.makedirs(OUT_DIR, exist_ok=True)
    path = os.path.join(OUT_DIR, obj_name + '.kt')
    with open(path, 'w', encoding='utf-8') as f:
        f.write(out)
    print('wrote', path, len(out.encode('utf-8')), 'bytes',
          f"(dictionary {len(p['dictionary'])}, aliases {len(p['aliases'])}, "
          f"guard {len(p['englishGuard'])})")


if __name__ == '__main__':
    generate('kothon', 'KothonPack')
    generate('hindi', 'HindiPack')
    generate('assamese', 'AssamesePack')
    generate('nepali', 'NepaliPack')
    generate('marathi', 'MarathiPack')
    generate('urdu', 'UrduPack')
    generate('punjabi', 'PunjabiPack')
    generate('gujarati', 'GujaratiPack')
    generate('tamil', 'TamilPack')
    generate('telugu', 'TeluguPack')
    generate('malayalam', 'MalayalamPack')
    generate('kannada', 'KannadaPack')
    generate('odia', 'OdiaPack')
