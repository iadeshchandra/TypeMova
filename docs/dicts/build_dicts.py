#!/usr/bin/env python3
"""Regenerate AOSP combined wordlists from authored phonetic packs, and
build binary main_<lang>.dict when Java + AOSP dicttool are available.

Wordlists come ONLY from docs/phonetic/packs/*.json authored dictionaries
(no external wordlist). Frequency heuristic (documented, judgement-based):
linear 240 -> 40 by authored dictionary order (common words authored
first), +20 (cap 255) if the word is an alias target (chat-common),
duplicate native forms keep the max. AOSP combined format:
  dictionary=main:hi,locale=hi,description=...,date=<epoch>,version=1
   word=<native>,f=<0-255>

Binary build (needs a JDK and dicttool from AOSP LatinIME tools/dicttool,
NOT vendored in this repo — the in-repo makedict/ package is header/format
classes only, no writer):
  java -jar dicttool.jar makedict -s docs/dicts/wordlists/main_hi.combined \
      -d app/src/main/assets/dicts/main_hi.dict
Verify flags with `java -jar dicttool.jar makedict -h` on first use, then
smoke-test on device: DictionaryFactory deletes dicts <1024 bytes or that
fail header parse, and a bad binary must never ship untested.
"""
import json, os, shutil, subprocess, sys

ROOT = os.path.join(os.path.dirname(__file__), "..", "..")
PACKS = {"hi": "hindi", "as": "assamese", "ne": "nepali", "mr": "marathi",
         "ur": "urdu", "pa": "punjabi", "gu": "gujarati", "ta": "tamil",
         "te": "telugu", "ml": "malayalam", "kn": "kannada", "or": "odia"}
DATE = 1766275200  # fixed for reproducible wordlists; bump on re-authoring

def wordlist(lang, name):
    d = json.load(open(os.path.join(ROOT, "docs/phonetic/packs", name + ".json"), encoding="utf-8"))
    dic = list(d["dictionary"].items()); targets = set(d["aliases"].values()); best = {}
    for rank, (roman, native) in enumerate(dic):
        if not native.strip() or any(c in native for c in " ,="):
            continue
        f = round(240 - 200 * rank / max(1, len(dic) - 1))
        if roman in targets:
            f = min(255, f + 20)
        best[native] = max(f, best.get(native, 0))
    lines = [f"dictionary=main:{lang},locale={lang},description=TypeMova authored {name} pack wordlist,date={DATE},version=1"]
    lines += [f" word={w},f={f}" for w, f in sorted(best.items(), key=lambda kv: -kv[1])]
    return "\n".join(lines) + "\n", len(best)

def main():
    out_dir = os.path.join(ROOT, "docs/dicts/wordlists"); os.makedirs(out_dir, exist_ok=True)
    for lang, name in PACKS.items():
        text, n = wordlist(lang, name)
        open(os.path.join(out_dir, f"main_{lang}.combined"), "w", encoding="utf-8").write(text)
        print(f"main_{lang}.combined: {n} words")
    jar = os.environ.get("DICTTOOL_JAR", "dicttool.jar")
    if not shutil.which("java") or not os.path.exists(jar):
        print("\nBinary build skipped: needs a JDK on PATH and AOSP dicttool.jar "
              "(set DICTTOOL_JAR). Exact command per language:\n"
              "  java -jar dicttool.jar makedict -s docs/dicts/wordlists/main_<lang>.combined "
              "-d app/src/main/assets/dicts/main_<lang>.dict")
        return 0
    dest = os.path.join(ROOT, "app/src/main/assets/dicts")
    for lang in PACKS:
        subprocess.run(["java", "-jar", jar, "makedict",
                        "-s", os.path.join(out_dir, f"main_{lang}.combined"),
                        "-d", os.path.join(dest, f"main_{lang}.dict")], check=True)
        print(f"built main_{lang}.dict")
    return 0

if __name__ == "__main__":
    sys.exit(main())
