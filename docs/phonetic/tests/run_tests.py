"""Phase 2 acceptance tests — mirror execution (see engine_mirror.py).
Exit code 0 only if every case passes."""
import sys, os
sys.path.insert(0, os.path.dirname(__file__))
from engine_mirror import load_pack, preview, commit, transliterate, transliterate_text, Session

KOTHON = load_pack('kothon')
HINDI = load_pack('hindi')

# (pack, input, expected preview) — published list, mirrored in ../testwords.md
WORD_CASES = [
    # Blueprint examples (must never regress)
    (KOTHON, 'kemon', 'কেমন'), (KOTHON, 'acho', 'আছো'),
    (KOTHON, 'kmon', 'কেমন'), (KOTHON, 'korsi', 'করছি'),
    (KOTHON, 'golp', 'গল্প'), (KOTHON, 'shobd', 'শব্দ'),
    # Kothon rules
    (KOTHON, 'ami', 'আমি'), (KOTHON, 'tumi', 'তুমি'),
    (KOTHON, 'bhalo', 'ভালো'), (KOTHON, 'bangla', 'বাংলা'),
    (KOTHON, 'amar', 'আমার'), (KOTHON, 'tomar', 'তোমার'),
    (KOTHON, 'tar', 'তার'), (KOTHON, 'ki', 'কি'),
    (KOTHON, 'na', 'না'), (KOTHON, 'rat', 'রাত'),
    (KOTHON, 'din', 'দিন'), (KOTHON, 'pani', 'পানি'),
    (KOTHON, 'khabar', 'খাবার'), (KOTHON, 'bhat', 'ভাত'),
    (KOTHON, 'machh', 'মাছ'), (KOTHON, 'maya', 'মায়া'),
    (KOTHON, 'hoy', 'হয়'), (KOTHON, 'onek', 'অনেক'),
    (KOTHON, 'iskul', 'ইস্কুল'), (KOTHON, 'khela', 'খেলা'),
    (KOTHON, 'jay', 'জায়'), (KOTHON, 'khay', 'খায়'),
    (KOTHON, 'valo', 'ভালো'), (KOTHON, 'rong', 'রং'),
    # Kothon dictionary (ambiguous spelling, authored common words)
    (KOTHON, 'kotha', 'কথা'), (KOTHON, 'dhaka', 'ঢাকা'),
    (KOTHON, 'bhasha', 'ভাষা'), (KOTHON, 'krishi', 'কৃষি'),
    (KOTHON, 'boi', 'বই'), (KOTHON, 'ekhon', 'এখন'),
    (KOTHON, 'dhonnobad', 'ধন্যবাদ'), (KOTHON, 'bondhu', 'বন্ধু'),
    (KOTHON, 'manush', 'মানুষ'), (KOTHON, 'bhalobasha', 'ভালোবাসা'),
    (KOTHON, 'bangladesh', 'বাংলাদেশ'), (KOTHON, 'somoy', 'সময়'),
    # Mixed English stays English (guard list heuristic)
    (KOTHON, 'please', 'please'), (KOTHON, 'thanks', 'thanks'),
    (KOTHON, 'coffee', 'coffee'), (KOTHON, 'plz', 'please'),
    # Hindi — same engine, Devanagari pack
    (HINDI, 'namaste', 'नमस्ते'), (HINDI, 'kaise', 'कैसे'),
    (HINDI, 'ho', 'हो'), (HINDI, 'dhanyavaad', 'धन्यवाद'),
    (HINDI, 'mera', 'मेरा'), (HINDI, 'naam', 'नाम'),
    (HINDI, 'hai', 'है'), (HINDI, 'kya', 'क्या'),
    (HINDI, 'shukriya', 'शुक्रिया'), (HINDI, 'dost', 'दोस्त'),
    (HINDI, 'pyaar', 'प्यार'), (HINDI, 'dil', 'दिल'),
    (HINDI, 'kitaab', 'किताब'), (HINDI, 'paani', 'पानी'),
    (HINDI, 'khana', 'खाना'), (HINDI, 'ghar', 'घर'),
    (HINDI, 'raat', 'रात'), (HINDI, 'din', 'दिन'),
    (HINDI, 'bahut', 'बहुत'), (HINDI, 'accha', 'अच्छा'),
    (HINDI, 'zindagi', 'ज़िंदगी'), (HINDI, 'please', 'please'),
]

TEXT_CASES = [
    (KOTHON, 'kemon acho', 'কেমন আছো'),
    (KOTHON, 'ami bhalo achi please', 'আমি ভালো আছি please'),
    (KOTHON, '2026', '২০২৬'),
    (HINDI, 'kaise ho', 'कैसे हो'),
    (HINDI, 'mera naam', 'मेरा नाम'),
    (HINDI, '2026', '२०२६'),
]

def main():
    passed = failed = 0
    failures = []
    def check(label, got, expected):
        nonlocal passed, failed
        if got == expected:
            passed += 1
        else:
            failed += 1
            failures.append(f'{label}: got {got!r}, expected {expected!r}')
    for pack, word, expected in WORD_CASES:
        check(f"{pack['id']}:{word}", preview(word, pack), expected)
        # WYSIWYG law: commit == preview, always
        check(f"{pack['id']}:{word}:wysiwyg", commit(word, pack), preview(word, pack))
    for pack, text, expected in TEXT_CASES:
        check(f"{pack['id']}:text:{text}", transliterate_text(text, pack), expected)
    # Candidates: dictionary word still offers rule output as alternate
    cands = transliterate('kotha', KOTHON)
    check('candidates:kotha:top', cands[0].text, 'কথা')
    check('candidates:kotha:count>=2', str(len(cands) >= 2), 'True')
    # Incremental session: type k-e-m-o-n, preview ends at কেমন, commit matches
    s = Session(KOTHON)
    last = ''
    for ch in 'kemon':
        last = s.on_key(ch)
    check('session:kemon:preview', last, 'কেমন')
    check('session:kemon:commit', s.on_commit(), 'কেমন')
    s2 = Session(HINDI)
    for ch in 'namaste':
        last = s2.on_key(ch)
    check('session:namaste:preview', last, 'नमस्ते')
    check('session:backspace', s2.on_backspace(), preview('namast', HINDI))
    print(f'PASS {passed}  FAIL {failed}  TOTAL {passed + failed}')
    for f in failures:
        print('FAIL:', f)
    return 0 if failed == 0 else 1

if __name__ == '__main__':
    sys.exit(main())
