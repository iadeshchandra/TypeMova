"""Python mirror of the Kotlin PhoneticEngine — identical algorithm, used to
execute the test suite in environments without a JDK. The Kotlin files under
../engine are the deliverable; keep the two in lock-step."""
import json, os

BASE = os.path.join(os.path.dirname(__file__), '..', 'packs')

def load_pack(name):
    with open(os.path.join(BASE, name + '.json'), encoding='utf-8') as f:
        return json.load(f)

class Candidate:
    def __init__(self, text, source, score):
        self.text, self.source, self.score = text, source, score
    def __repr__(self):
        return f'Candidate({self.text!r},{self.source},{self.score})'

def _tokenize(word, pack):
    cons, vows = pack['consonants'], pack['vowels']
    flags = pack['flags']
    units, i, n = [], 0, len(word)
    while i < n:
        # anusvara: 'ng' word-final or before a consonant letter
        if flags.get('ngAsAnusvara') and word[i:i+2].lower() == 'ng':
            nxt = word[i+2] if i + 2 < n else ''
            if not nxt or nxt.lower() not in 'aeiou':
                units.append(('sign', 'ng', pack['signs']['ng'])); i += 2; continue
        matched = None
        for length in (3, 2, 1):
            sub = word[i:i+length]
            if len(sub) < length:
                continue
            for cand in (sub, sub.lower()):
                if cand in cons:
                    matched = ('cons', cand, cons[cand]); break
                if cand in vows and (cand != 'ri' or flags.get('riAsVowel')):
                    matched = ('vowel', cand, vows[cand]); break
            if matched:
                break
        if matched:
            units.append(matched); i += len(matched[1])
        else:
            units.append(('literal', word[i], word[i])); i += 1
    return units

def _syllables(units):
    """Group units into (cluster, vowel_token, vowel_forms) / sign / literal."""
    out, cluster = [], []
    for typ, tok, val in units:
        if typ == 'cons':
            cluster.append(val)
        elif typ == 'vowel':
            out.append(('syll', cluster, tok, val)); cluster = []
        elif typ == 'sign':
            if cluster:
                out.append(('bare', cluster, None, None)); cluster = []
            out.append(('sign', val, None, None))
        else:
            if cluster:
                out.append(('bare', cluster, None, None)); cluster = []
            out.append(('literal', val, None, None))
    if cluster:
        out.append(('bare', cluster, None, None))
    return out

def _render_abjad(word, pack):
    """arabic-abjad-v1 mirror of PhoneticEngine.renderAbjad — keep in lock-step."""
    cons, vows = pack['consonants'], pack['vowels']
    out, i, prev_nasal = [], 0, False
    while i < len(word):
        matched, mlen, nasal = None, 0, None
        for length in (3, 2, 1):
            sub = word[i:i+length]
            if len(sub) < length:
                continue
            for cand in (sub, sub.lower()):
                if cand in cons:
                    matched, mlen = cons[cand], length; break
                if cand in vows and cand != 'ri':
                    independent, matra = vows[cand]
                    if not out:
                        matched = independent
                    elif cand in ('e', 'ai') and i + length < len(word):
                        matched = 'ی'
                    else:
                        matched = matra
                    mlen = length
                    if cand not in ('a', 'i', 'u'):
                        nasal = cand in ('e', 'ai', 'o', 'au', 'ou')
                    break
            if matched is not None:
                break
        if matched is None:
            out.append(word[i]); prev_nasal = False; i += 1
        else:
            if matched == cons.get('n') and prev_nasal and i + mlen == len(word):
                matched = pack['signs']['ng']
            out.append(matched)
            if nasal is not None:
                prev_nasal = nasal
            elif matched in cons.values():
                prev_nasal = False
            i += mlen
    return ''.join(out)

def _render(word, pack, o_inherent_variant=False):
    if pack.get('requiresEngine') == 'arabic-abjad-v1':
        return _render_abjad(word, pack)
    units = _tokenize(word, pack)
    sylls = _syllables(units)
    flags = pack['flags']
    parts = []
    for idx, (typ, cluster, vtok, vforms) in enumerate(sylls):
        is_last = idx == len(sylls) - 1
        if typ == 'sign' or typ == 'literal':
            parts.append(cluster); continue
        if typ == 'bare':
            parts.append(pack['virama'].join(cluster)); continue
        # syllable with vowel
        independent, matra = vforms
        if not cluster:
            parts.append(independent); continue
        if vtok == 'a' and flags.get('aMedialInherent') and not is_last:
            matra = ''
        if vtok == 'o' and flags.get('oVariantInherent'):
            nxt = sylls[idx + 1][0] if idx + 1 < len(sylls) else None
            if nxt == 'sign' or (o_inherent_variant and not is_last):
                matra = ''
        parts.append(pack['virama'].join(cluster) + matra)
    return ''.join(parts)

def transliterate(word, pack):
    if not word:
        return []
    lower = word.lower()
    cands = []
    def add(text, source, score):
        if text and all(c.text != text for c in cands):
            cands.append(Candidate(text, source, score))
    canonical = pack['aliases'].get(lower, lower)
    if canonical in pack['englishGuard']:
        add(canonical, 'ENGLISH', 1.0)
        add(_render(canonical, pack), 'RULE', 0.4)
        return cands
    if canonical in pack['dictionary']:
        add(pack['dictionary'][canonical],
            'ALIAS' if lower in pack['aliases'] else 'DICTIONARY', 1.0)
        add(_render(canonical, pack), 'RULE', 0.6)
        return cands
    if lower in pack['englishGuard']:
        add(lower, 'ENGLISH', 1.0)
        add(_render(lower, pack), 'RULE', 0.4)
        return cands
    add(_render(lower, pack), 'RULE', 0.9)
    if pack['flags'].get('oVariantInherent'):
        add(_render(lower, pack, o_inherent_variant=True), 'VARIANT', 0.7)
    add(lower, 'ENGLISH', 0.3)
    return cands

def preview(word, pack):
    c = transliterate(word, pack)
    return c[0].text if c else ''

def commit(word, pack):
    # WYSIWYG law: space commits exactly the preview, by construction.
    return preview(word, pack)

def transliterate_text(text, pack):
    out, buf = [], ''
    def flush():
        nonlocal buf
        if buf:
            out.append(preview(buf, pack)); buf = ''
    for ch in text:
        if ch.isalpha() or ch == '-':
            buf += ch
        elif ch.isdigit() and pack['flags'].get('digitsNative'):
            flush(); out.append(pack['digits'][int(ch)])
        elif pack.get('requiresEngine') == 'arabic-abjad-v1' and ch in pack['punctuation']:
            flush(); out.append(pack['punctuation'][ch])
        else:
            flush(); out.append(ch)
    flush()
    return ''.join(out)

class Session:
    """Incremental per-keystroke composition."""
    def __init__(self, pack):
        self.pack, self.buffer = pack, ''
    def on_key(self, ch):
        self.buffer += ch
        return preview(self.buffer, self.pack)
    def on_backspace(self):
        self.buffer = self.buffer[:-1]
        return preview(self.buffer, self.pack)
    def on_commit(self):
        text = commit(self.buffer, self.pack)
        self.buffer = ''
        return text
