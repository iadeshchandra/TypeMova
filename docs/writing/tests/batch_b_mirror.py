"""Python mirror of the Batch B pure cores (no JDK in the build VM).

Mirrors, case for case:
  - WritingSendPolicyTest.kt   (pre-send disclosure + no-key fallback)
  - ClipBulkMoveTest.kt        (bulk move-to-folder planning)
  - EmojiSeedSearchTest.kt     (ranked seed search + dictionary merge)

The emoji seed is parsed from the real EmojiSearchSeed.kt in the repo, so
the numbers below are the shipped seed's numbers, not a copy. A green run
is evidence the logic is right; it is NOT evidence the Kotlin compiles.
Run from the repo root:  python3 docs/writing/tests/batch_b_mirror.py
Exit code 0 = all pass.
"""
import os
import re
import sys
from enum import Enum
from pathlib import Path

passed = failed = 0
failures = []


def check(name, actual, expected):
    global passed, failed
    if actual == expected:
        passed += 1
    else:
        failed += 1
        failures.append(f"{name}: expected {expected!r}, got {actual!r}")


def check_true(name, cond):
    check(name, bool(cond), True)


# ---------------------------------------------------------- WritingSendPolicy
class Kind(Enum):
    FIX, STYLE, TRANSLATE, CUSTOM = range(4)


class Decision(Enum):
    SEND, CONFIRM, RULE_FIX, OFFER_RULE_FIX, NEEDS_KEY = range(5)


def kind_of(action):
    return {"FIX": Kind.FIX, "TRANSLATE": Kind.TRANSLATE,
            None: Kind.CUSTOM}.get(action, Kind.STYLE)


def decide(kind, on_device, has_key, disclosure):
    if on_device:
        return Decision.SEND
    if not has_key:
        return {Kind.FIX: Decision.RULE_FIX,
                Kind.STYLE: Decision.OFFER_RULE_FIX}.get(kind, Decision.NEEDS_KEY)
    return Decision.CONFIRM if disclosure else Decision.SEND


def char_count(t):
    return len(t)  # code points, matching Kotlin codePointCount


def word_count(t):
    return len([w for w in re.split(r"\s+", t) if w])


def pre_send(provider, text, has_selection):
    scope = ("This is your selected text." if has_selection
             else "Nothing is selected, so this is the whole text field.")
    return (f"Send {char_count(text)} characters ({word_count(text)} words) "
            f"to {provider}?\n{scope}\n"
            "Avoid using AI writing for passwords or one-time codes.")


def no_key_offer(provider, label):
    return (f'No API key is set for {provider}, so "{label}" cannot run. '
            "On-device rules can still fix spelling, grammar and punctuation "
            "without sending your text anywhere — they cannot rewrite style "
            "or give synonyms.")


check("kind fix", kind_of("FIX"), Kind.FIX)
check("kind translate", kind_of("TRANSLATE"), Kind.TRANSLATE)
check("kind synonyms style", kind_of("SYNONYMS"), Kind.STYLE)
check("kind formal style", kind_of("FORMAL"), Kind.STYLE)
check("kind custom", kind_of(None), Kind.CUSTOM)
for kind in Kind:
    for has_key in (True, False):
        for disclosure in (True, False):
            check(f"on-device {kind.name} key={has_key} disc={disclosure}",
                  decide(kind, True, has_key, disclosure), Decision.SEND)
    check(f"cloud confirm {kind.name}", decide(kind, False, True, True), Decision.CONFIRM)
    check(f"cloud no-disc {kind.name}", decide(kind, False, True, False), Decision.SEND)
for disclosure in (True, False):
    check(f"nokey fix {disclosure}", decide(Kind.FIX, False, False, disclosure), Decision.RULE_FIX)
    check(f"nokey style {disclosure}", decide(Kind.STYLE, False, False, disclosure), Decision.OFFER_RULE_FIX)
    check(f"nokey translate {disclosure}", decide(Kind.TRANSLATE, False, False, disclosure), Decision.NEEDS_KEY)
    check(f"nokey custom {disclosure}", decide(Kind.CUSTOM, False, False, disclosure), Decision.NEEDS_KEY)
sel = pre_send("Gemini", "hello world", True)
check_true("presend length+provider", "Send 11 characters (2 words) to Gemini?" in sel)
check_true("presend selected scope", "selected text" in sel)
whole = pre_send("Groq", "hello world", False)
check_true("presend whole scope", "whole text field" in whole)
check_true("presend warning", "passwords or one-time codes" in whole)
check("chars emoji codepoint", char_count("a😂b"), 3)
check("chars empty", char_count(""), 0)
check("words", word_count("  one  two\nthree "), 3)
check("words blank", word_count("   "), 0)
check("words bangla", word_count("কেমন আছো"), 2)
msg = no_key_offer("Gemini", "Synonyms")
check_true("offer provider", "No API key is set for Gemini" in msg)
check_true("offer action", '"Synonyms" cannot run' in msg)
check_true("offer honest limit", "cannot rewrite style" in msg)
check_true("offer on-device", "without sending your text anywhere" in msg)

# ---------------------------------------------------------- ClipBulkMove
def plan(selected, target, known_folders, current):
    target_valid = target is None or target in known_folders
    to_move, already, unknown = [], [], []
    for i in dict.fromkeys(selected):
        if i not in current:
            unknown.append(i)
        elif not target_valid:
            pass
        elif current[i] == target:
            already.append(i)
        else:
            to_move.append(i)
    return to_move, already, unknown, target_valid


folders = {10, 20}
current = {1: None, 2: 10, 3: 20, 4: None}
check("bulk move", plan([1, 2, 3], 10, folders, current), ([1, 3], [2], [], True))
check("bulk unfile", plan([1, 2, 3], None, folders, current), ([2, 3], [1], [], True))
check("bulk unknown target", plan([1, 2], 99, folders, current), ([], [], [], False))
check("bulk unknown+dedupe", plan([3, 77, 1, 3, 77], 10, folders, current),
      ([3, 1], [], [77], True))
check("bulk empty", plan([], 10, folders, current), ([], [], [], True))
check("bulk already there", plan([2], 10, folders, current), ([], [2], [], True))

# ---------------------------------------------------------- EmojiSeedSearch
repo = Path(os.environ.get("TYPEMOVA_REPO") or Path(__file__).resolve().parents[3])
seed_src = (repo / "app/src/main/java/app/typemova/keyboard/emoji/"
            "EmojiSearchSeed.kt").read_text(encoding="utf-8")
terms = {}
for m in re.finditer(r'"([^"]+)" to listOf\(([^)]*)\)', seed_src):
    terms[m.group(1)] = re.findall(r'"([^"]+)"', m.group(2))
all_emoji = list(dict.fromkeys(e for v in terms.values() for e in v))
print(f"seed: {len(terms)} terms, {len(all_emoji)} distinct emoji")
check_true("seed terms >= 900", len(terms) >= 900)
check_true("seed emoji == 240", len(all_emoji) == 240)


def search(query, limit=60):
    q = re.sub(r"\s+", " ", query.strip().lower())
    if not q or limit <= 0:
        return []
    out = []

    def add_tier(term_list):
        for t in term_list:
            for e in terms.get(t, []):
                if e not in out:
                    out.append(e)
            if len(out) >= limit:
                return

    add_tier([q])
    add_tier(sorted((t for t in terms if len(t) > len(q) and t.startswith(q)),
                    key=lambda t: (len(t), t)))
    tokens = [t for t in q.split(" ") if t]
    if len(tokens) > 1:
        add_tier(tokens)
        for tok in tokens:
            add_tier(sorted((t for t in terms
                             if len(t) > len(tok) and t.startswith(tok)),
                            key=lambda t: (len(t), t)))
    if len(q) >= 2:
        add_tier(sorted((t for t in terms if q in t and not t.startswith(q)),
                        key=lambda t: (len(t), t)))
    return out[:limit]


def merge(query, dictionary, limit=60):
    if limit <= 0:
        return []
    out = search(query, limit)
    for e in dictionary:
        if len(out) >= limit:
            break
        if e not in out:
            out.append(e)
    return out[:limit]


check("exact hashi", search("hashi")[0], "😂")
check("exact bangla hashi", search("হাসি")[0], "😂")
check("exact bhalobasha", search("bhalobasha")[0], "😍")
check("exact bangla bhalobasha", search("ভালোবাসা")[0], "😍")
check("normalised", search("  HASHI "), search("hashi"))
check_true("prefix bhalo", "😍" in search("bhalo"))
check_true("prefix hash", "😂" in search("hash"))
check("exact beats prefix prem", search("prem")[0], "😍")
check_true("multi-word token", "😄" in search("ami khushi"))
check_true("substring ashi", "😂" in search("ashi"))
check("single char no flood", search("z"), [])
check("empty query", search(""), [])
check("blank query", search("   "), [])
check("unknown query", search("qqqqqq"), [])
check_true("limit", len(search("a", limit=5)) <= 5)
b = search("bhalobasha")
check("deduped", b, list(dict.fromkeys(b)))
merged = merge("hashi", ["😂", "🦄", "😄"])
check("merge seed first", merged[0], "😂")
check("merge deduped", merged, list(dict.fromkeys(merged)))
check_true("merge keeps dict-only", "🦄" in merged)
check_true("merge dict after seed", merged.index("🦄") > merged.index("😄"))
check("merge no dict", merge("হাসি", [])[0], "😂")
print(f"sample: hashi->{search('hashi')[:6]} bhalo->{search('bhalo')[:6]} "
      f"ashi->{search('ashi')[:6]}")

print(f"\n{passed} passed, {failed} failed")
for f in failures:
    print("FAIL", f)
sys.exit(1 if failed else 0)
