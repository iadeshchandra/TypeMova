#!/usr/bin/env python3
"""Mirror of PackSuggestionProvider + wordlist validation over pack JSONs.
Run: python3 docs/dicts/tests/mirror_test.py  (paths relative to repo root layout)"""
import json, os, re, sys
HERE = os.path.dirname(os.path.abspath(__file__))
STAGE = os.path.join(HERE, "..", "..", "..")
REPO = os.path.expanduser("~/workspace/typemova-build/repo")
PACKS = {"hi":"hindi","as":"assamese","ne":"nepali","mr":"marathi","ur":"urdu","pa":"punjabi",
         "gu":"gujarati","ta":"tamil","te":"telugu","ml":"malayalam","kn":"kannada","or":"odia"}

def completions(pack, prefix, exclude=(), limit=6):
    if len(prefix) < 2 or limit <= 0: return []
    seen, out = set(exclude), []
    for roman, native in pack["dictionary"].items():
        if len(out) >= limit: break
        if len(roman) <= len(prefix) or not roman.startswith(prefix) or native in seen: continue
        seen.add(native); out.append(native)
    for alias, canonical in pack["aliases"].items():
        if len(out) >= limit: break
        native = pack["dictionary"].get(canonical)
        if len(alias) <= len(prefix) or not alias.startswith(prefix) or not native or native in seen: continue
        seen.add(native); out.append(native)
    return out

fails = 0
def check(cond, msg):
    global fails
    if not cond: fails += 1; print("FAIL", msg)

total_words = 0
for lang, name in PACKS.items():
    pack = json.load(open(f"{REPO}/docs/phonetic/packs/{name}.json", encoding="utf-8"))
    # wordlist validation
    lines = open(f"{STAGE}/docs/dicts/wordlists/main_{lang}.combined", encoding="utf-8").read().splitlines()
    check(lines[0].startswith(f"dictionary=main:{lang},locale={lang},"), f"{lang} header")
    words, freqs = [], []
    for ln in lines[1:]:
        m = re.fullmatch(r" word=([^,= ]+),f=(\d+)", ln)
        check(m is not None, f"{lang} line format: {ln!r}")
        if m: words.append(m.group(1)); freqs.append(int(m.group(2)))
    check(len(words) == len(set(words)), f"{lang} dedup")
    check(all(0 <= f <= 255 for f in freqs), f"{lang} freq range")
    check(freqs == sorted(freqs, reverse=True), f"{lang} freq sorted")
    check(set(words) <= set(pack["dictionary"].values()), f"{lang} only authored words")
    total_words += len(words)
    # provider behavior: every 2-letter prefix of a long key yields completions or none validly
    hits = sum(1 for k in pack["dictionary"] if len(k) >= 4 and completions(pack, k[:2]))
    check(hits > 0, f"{lang} completions exist")
    check(completions(pack, "z") == [], f"{lang} short prefix")
    ex = completions(pack, "ka", limit=3)
    check(len(ex) <= 3, f"{lang} limit")
    check(not set(completions(pack, "ka", exclude=ex)) & set(ex), f"{lang} exclude")
    print(f"{lang} {name}: wordlist {len(words)} words, completion-hit keys {hits}, sample ka->{completions(pack,'ka')[:3]}")

hi = json.load(open(f"{REPO}/docs/phonetic/packs/hindi.json", encoding="utf-8"))
print("hi nam ->", completions(hi, "nam"))
check(len(completions(hi, "nam")) > 0, "hi nam completions")
print(f"TOTAL wordlist words: {total_words}; FAILURES: {fails}")
sys.exit(1 if fails else 0)
