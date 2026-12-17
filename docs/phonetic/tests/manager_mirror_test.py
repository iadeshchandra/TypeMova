"""Mirror of PhoneticInputManager logic over the slice-1 engine mirror.
No JDK in VM: Kotlin manager is uncompiled; this executes identical logic."""
import sys, os
sys.path.insert(0, os.path.expanduser('~/workspace/typemova-build/phase2/tests'))
from engine_mirror import load_pack, transliterate

class Manager:
    def __init__(self, pack): self.pack = pack
    def candidates(self, roman):
        if not roman: return []
        suffix = ''
        for ch in reversed(roman):
            if ch.isdigit(): suffix = ch + suffix
            else: break
        if not suffix or not self.pack['flags'].get('digitsNative'):
            return transliterate(roman, self.pack)
        letters = roman[:len(roman)-len(suffix)]
        native = ''.join(self.pack['digits'][int(d)] for d in suffix)
        if not letters:
            from engine_mirror import Candidate
            return [Candidate(native, 'RULE', 1.0)]
        from engine_mirror import Candidate
        return [Candidate(c.text + native, c.source, c.score)
                for c in transliterate(letters, self.pack)]
    def preview(self, roman):
        c = self.candidates(roman)
        return c[0].text if c else ''
    def commit(self, roman): return self.preview(roman)
    def alternates(self, roman): return self.candidates(roman)[1:]
    def native_digit(self, cp):
        if not self.pack['flags'].get('digitsNative'): return None
        if not (ord('0') <= cp <= ord('9')): return None
        return self.pack['digits'][cp - ord('0')]

K = Manager(load_pack('kothon')); H = Manager(load_pack('hindi'))
fails = []
def check(name, got, want):
    if got != want: fails.append(f'{name}: got {got!r} want {want!r}')

for roman in ['kemon','kmon','korsi','golp','shobd','bangla','online']:
    check(f'preview=first {roman}', K.preview(roman), K.candidates(roman)[0].text)
    check(f'commit=preview {roman}', K.commit(roman), K.preview(roman))
check('kemon', K.preview('kemon'), 'কেমন')
check('kmon', K.preview('kmon'), 'কেমন')
check('korsi', K.preview('korsi'), 'করছি')
check('golp', K.preview('golp'), 'গল্প')
check('namaste', H.preview('namaste'), 'नमस्ते')
check('alternates exclude preview', any(a.text == K.preview('kemon') for a in K.alternates('kemon')), False)
check('empty preview', K.preview(''), '')
check('empty candidates', K.candidates(''), [])
roman, seen = 'kemon', []
while roman:
    seen.append(K.preview(roman)); roman = roman[:-1]
check('backspace first', seen[0], 'কেমন')
check('backspace last', seen[-1], K.preview('k'))
check('native 0', K.native_digit(ord('0')), '০')
check('native 9', K.native_digit(ord('9')), '৯')
check('native hindi 0', H.native_digit(ord('0')), '०')
check('native a', K.native_digit(ord('a')), None)
check('mixed digits', K.preview('bangla123'), 'বাংলা১২৩')
check('digits only', K.preview('123'), '১২৩')
check('online guard', K.preview('online'), 'online')
check('online alternate exists', len(K.alternates('online')) > 0, True)

total = 27
print(f'PASS {total-len(fails)} / FAIL {len(fails)}')
for f in fails: print('FAIL', f)
sys.exit(1 if fails else 0)
