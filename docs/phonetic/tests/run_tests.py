"""Phase 2 acceptance tests — mirror execution (see engine_mirror.py).
Exit code 0 only if every case passes.

Cases mirror the published list in ../testwords.md and the Kotlin JUnit
suite (PhoneticEngineTest.kt) — keep them in lock-step. Slice 3 added a
deterministic sample across the grown Kothon/Hindi dictionaries, aliases
and English guard (156 new word cases).
"""
import sys, os
sys.path.insert(0, os.path.dirname(__file__))
from engine_mirror import load_pack, preview, commit, transliterate, transliterate_text, Session

KOTHON = load_pack('kothon')
HINDI = load_pack('hindi')

# (pack, input, expected preview) — published list, mirrored in ../testwords.md
WORD_CASES = [
    (KOTHON, 'kemon', 'কেমন'),
    (KOTHON, 'acho', 'আছো'),
    (KOTHON, 'kmon', 'কেমন'),
    (KOTHON, 'korsi', 'করছি'),
    (KOTHON, 'golp', 'গল্প'),
    (KOTHON, 'shobd', 'শব্দ'),
    (KOTHON, 'ami', 'আমি'),
    (KOTHON, 'tumi', 'তুমি'),
    (KOTHON, 'bhalo', 'ভালো'),
    (KOTHON, 'bangla', 'বাংলা'),
    (KOTHON, 'amar', 'আমার'),
    (KOTHON, 'tomar', 'তোমার'),
    (KOTHON, 'tar', 'তার'),
    (KOTHON, 'ki', 'কি'),
    (KOTHON, 'na', 'না'),
    (KOTHON, 'rat', 'রাত'),
    (KOTHON, 'din', 'দিন'),
    (KOTHON, 'pani', 'পানি'),
    (KOTHON, 'khabar', 'খাবার'),
    (KOTHON, 'bhat', 'ভাত'),
    (KOTHON, 'machh', 'মাছ'),
    (KOTHON, 'maya', 'মায়া'),
    (KOTHON, 'hoy', 'হয়'),
    (KOTHON, 'onek', 'অনেক'),
    (KOTHON, 'iskul', 'ইস্কুল'),
    (KOTHON, 'khela', 'খেলা'),
    (KOTHON, 'jay', 'যায়'),
    (KOTHON, 'khay', 'খায়'),
    (KOTHON, 'valo', 'ভালো'),
    (KOTHON, 'rong', 'রং'),
    (KOTHON, 'kotha', 'কথা'),
    (KOTHON, 'dhaka', 'ঢাকা'),
    (KOTHON, 'bhasha', 'ভাষা'),
    (KOTHON, 'krishi', 'কৃষি'),
    (KOTHON, 'boi', 'বই'),
    (KOTHON, 'ekhon', 'এখন'),
    (KOTHON, 'dhonnobad', 'ধন্যবাদ'),
    (KOTHON, 'bondhu', 'বন্ধু'),
    (KOTHON, 'manush', 'মানুষ'),
    (KOTHON, 'bhalobasha', 'ভালোবাসা'),
    (KOTHON, 'bangladesh', 'বাংলাদেশ'),
    (KOTHON, 'somoy', 'সময়'),
    (KOTHON, 'please', 'please'),
    (KOTHON, 'thanks', 'thanks'),
    (KOTHON, 'coffee', 'coffee'),
    (KOTHON, 'plz', 'please'),
    (HINDI, 'namaste', 'नमस्ते'),
    (HINDI, 'kaise', 'कैसे'),
    (HINDI, 'ho', 'हो'),
    (HINDI, 'dhanyavaad', 'धन्यवाद'),
    (HINDI, 'mera', 'मेरा'),
    (HINDI, 'naam', 'नाम'),
    (HINDI, 'hai', 'है'),
    (HINDI, 'kya', 'क्या'),
    (HINDI, 'shukriya', 'शुक्रिया'),
    (HINDI, 'dost', 'दोस्त'),
    (HINDI, 'pyaar', 'प्यार'),
    (HINDI, 'dil', 'दिल'),
    (HINDI, 'kitaab', 'किताब'),
    (HINDI, 'paani', 'पानी'),
    (HINDI, 'khana', 'खाना'),
    (HINDI, 'ghar', 'घर'),
    (HINDI, 'raat', 'रात'),
    (HINDI, 'din', 'दिन'),
    (HINDI, 'bahut', 'बहुत'),
    (HINDI, 'accha', 'अच्छा'),
    (HINDI, 'zindagi', 'ज़िंदगी'),
    (HINDI, 'please', 'please'),
    (KOTHON, 'aain', 'আইন'),
    (KOTHON, 'alu', 'আলু'),
    (KOTHON, 'asbo', 'আসবো'),
    (KOTHON, 'baccha', 'বাচ্চা'),
    (KOTHON, 'beche', 'বেঁচে'),
    (KOTHON, 'bhabun', 'ভাবুন'),
    (KOTHON, 'bhulbo', 'ভুলবো'),
    (KOTHON, 'bisshobidyaloy', 'বিশ্ববিদ্যালয়'),
    (KOTHON, 'bolchi', 'বলছি'),
    (KOTHON, 'bolun', 'বলুন'),
    (KOTHON, 'bosechi', 'বসেছি'),
    (KOTHON, 'bujhcho', 'বুঝছো'),
    (KOTHON, 'byasto', 'ব্যস্ত'),
    (KOTHON, 'chailo', 'চাইলো'),
    (KOTHON, 'cheyeche', 'চেয়েছে'),
    (KOTHON, 'chhuti', 'ছুটি'),
    (KOTHON, 'cholchen', 'চলছেন'),
    (KOTHON, 'cholun', 'চলুন'),
    (KOTHON, 'darai', 'দাঁড়াই'),
    (KOTHON, 'dekhechen', 'দেখেছেন'),
    (KOTHON, 'dey', 'দেয়'),
    (KOTHON, 'dhoro', 'ধরো'),
    (KOTHON, 'dilo', 'দিলো'),
    (KOTHON, 'dosh', 'দশ'),
    (KOTHON, 'ekhoni', 'এখনই'),
    (KOTHON, 'esechi', 'এসেছি'),
    (KOTHON, 'gelam', 'গেলাম'),
    (KOTHON, 'ghumalam', 'ঘুমালাম'),
    (KOTHON, 'giyecho', 'গিয়েছো'),
    (KOTHON, 'har', 'হাড়'),
    (KOTHON, 'hasun', 'হাসুন'),
    (KOTHON, 'holam', 'হলাম'),
    (KOTHON, 'hoyni', 'হয়নি'),
    (KOTHON, 'jama', 'জামা'),
    (KOTHON, 'janle', 'জানলে'),
    (KOTHON, 'jhor', 'ঝড়'),
    (KOTHON, 'kache', 'কাছে'),
    (KOTHON, 'kede', 'কেঁদে'),
    (KOTHON, 'khaccho', 'খাচ্ছো'),
    (KOTHON, 'khelechi', 'খেলেছি'),
    (KOTHON, 'khola', 'খোলা'),
    (KOTHON, 'khunji', 'খুঁজি'),
    (KOTHON, 'kini', 'কিনি'),
    (KOTHON, 'komola', 'কমলা'),
    (KOTHON, 'korecho', 'করেছো'),
    (KOTHON, 'koto', 'কত'),
    (KOTHON, 'lago', 'লাগো'),
    (KOTHON, 'likhche', 'লিখছে'),
    (KOTHON, 'ma', 'মা'),
    (KOTHON, 'mithya', 'মিথ্যা'),
    (KOTHON, 'nak', 'নাক'),
    (KOTHON, 'nibo', 'নেবো'),
    (KOTHON, 'niye', 'নিয়ে'),
    (KOTHON, 'ontoto', 'অন্তত'),
    (KOTHON, 'paccho', 'পাচ্ছো'),
    (KOTHON, 'pare', 'পারে'),
    (KOTHON, 'pathai', 'পাঠাই'),
    (KOTHON, 'pere', 'পেরে'),
    (KOTHON, 'porbe', 'পড়বে'),
    (KOTHON, 'porishkar', 'পরিষ্কার'),
    (KOTHON, 'puja', 'পূজা'),
    (KOTHON, 'rakhi', 'রাখি'),
    (KOTHON, 'rekhechi', 'রেখেছি'),
    (KOTHON, 'shafollo', 'সাফল্য'),
    (KOTHON, 'shob', 'সব'),
    (KOTHON, 'shordi', 'সর্দি'),
    (KOTHON, 'shunchi', 'শুনছি'),
    (KOTHON, 'shustho', 'সুস্থ'),
    (KOTHON, 'table', 'টেবিল'),
    (KOTHON, 'thakche', 'থাকছে'),
    (KOTHON, 'theke', 'থেকে'),
    (KOTHON, 'tokhon', 'তখন'),
    (HINDI, 'aa', 'आ'),
    (HINDI, 'aao', 'आओ'),
    (HINDI, 'aath', 'आठ'),
    (HINDI, 'ameer', 'अमीर'),
    (HINDI, 'baat', 'बात'),
    (HINDI, 'baithne', 'बैठने'),
    (HINDI, 'bas', 'बस'),
    (HINDI, 'bhi', 'भी'),
    (HINDI, 'bolo', 'बोलो'),
    (HINDI, 'chaabi', 'चाबी'),
    (HINDI, 'chalo', 'चलो'),
    (HINDI, 'chhatra', 'छात्र'),
    (HINDI, 'dard', 'दर्द'),
    (HINDI, 'dekhoge', 'देखोगे'),
    (HINDI, 'dheere', 'धीरे'),
    (HINDI, 'dukaan', 'दुकान'),
    (HINDI, 'gaon', 'गाँव'),
    (HINDI, 'haath', 'हाथ'),
    (HINDI, 'hogi', 'होगी'),
    (HINDI, 'intezaar', 'इंतज़ार'),
    (HINDI, 'jangal', 'जंगल'),
    (HINDI, 'ka', 'का'),
    (HINDI, 'kam', 'कम'),
    (HINDI, 'karti', 'करती'),
    (HINDI, 'kharch', 'ख़र्च'),
    (HINDI, 'khelkar', 'खेलकर'),
    (HINDI, 'khushi', 'ख़ुशी'),
    (HINDI, 'kyun', 'क्यों'),
    (HINDI, 'lekar', 'लेकर'),
    (HINDI, 'likhne', 'लिखने'),
    (HINDI, 'lunga', 'लूँगा'),
    (HINDI, 'matlab', 'मतलब'),
    (HINDI, 'milo', 'मिलो'),
    (HINDI, 'mushkil', 'मुश्किल'),
    (HINDI, 'naukri', 'नौकरी'),
    (HINDI, 'padegi', 'पड़ेगी'),
    (HINDI, 'padhunga', 'पढ़ूँगा'),
    (HINDI, 'parivaar', 'परिवार'),
    (HINDI, 'pita', 'पिता'),
    (HINDI, 'rahi', 'रही'),
    (HINDI, 'rehti', 'रहती'),
    (HINDI, 'sadak', 'सड़क'),
    (HINDI, 'samajhta', 'समझता'),
    (HINDI, 'sarkar', 'सरकार'),
    (HINDI, 'shahar', 'शहर'),
    (HINDI, 'somvaar', 'सोमवार'),
    (HINDI, 'suna', 'सुना'),
    (HINDI, 'suraj', 'सूरज'),
    (HINDI, 'thanda', 'ठंडा'),
    (HINDI, 'tumhari', 'तुम्हारी'),
    (HINDI, 'uski', 'उसकी'),
    (HINDI, 'uthti', 'उठती'),
    (KOTHON, 'aage', 'আগে'),
    (KOTHON, 'bolsi', 'বলছি'),
    (KOTHON, 'des', 'দেশ'),
    (KOTHON, 'hocchhi', 'হচ্ছি'),
    (KOTHON, 'jonne', 'জন্য'),
    (KOTHON, 'kinso', 'কিনছো'),
    (KOTHON, 'nimu', 'নেবো'),
    (KOTHON, 'shunen', 'শোনেন'),
    (KOTHON, 'about', 'about'),
    (KOTHON, 'chair', 'chair'),
    (KOTHON, 'everything', 'everything'),
    (KOTHON, 'holiday', 'holiday'),
    (KOTHON, 'message', 'message'),
    (KOTHON, 'possible', 'possible'),
    (KOTHON, 'social', 'social'),
    (KOTHON, 'tonight', 'tonight'),
    (HINDI, 'achha', 'अच्छा'),
    (HINDI, 'beemar', 'बीमार'),
    (HINDI, 'dhanyavad', 'धन्यवाद'),
    (HINDI, 'han', 'हाँ'),
    (HINDI, 'kese', 'कैसे'),
    (HINDI, 'kyon', 'क्यों'),
    (HINDI, 'namaskar', 'नमस्ते'),
    (HINDI, 'pyar', 'प्यार'),
    (HINDI, 'about', 'about'),
    (HINDI, 'chair', 'chair'),
    (HINDI, 'everyone', 'everyone'),
    (HINDI, 'holiday', 'holiday'),
    (HINDI, 'mine', 'mine'),
    (HINDI, 'price', 'price'),
    (HINDI, 'sometimes', 'sometimes'),
    (HINDI, 'try', 'try'),
]

TEXT_CASES = [
    (KOTHON, 'kemon acho', 'কেমন আছো'),
    (KOTHON, 'ami bhalo achi please', 'আমি ভালো আছি please'),
    (KOTHON, '2026', '২০২৬'),
    (HINDI, 'kaise ho', 'कैसे हो'),
    (HINDI, 'mera naam', 'मेरा नाम'),
    (HINDI, '2026', '२०२६'),
    (KOTHON, 'ami online achi', 'আমি online আছি'),
    (KOTHON, 'tumi kothay jachho', 'তুমি কোথায় যাচ্ছো'),
    (HINDI, 'main ghar ja raha hun', 'मैं घर जा रहा हूँ'),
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
