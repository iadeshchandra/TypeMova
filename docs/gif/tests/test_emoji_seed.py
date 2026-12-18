#!/usr/bin/env python3
"""Python mirror test for the TypeMova emoji / kaomoji Kotlin seeds.

Parses EmojiSearchSeed.kt and KaomojiSeed.kt with regex (no Kotlin
toolchain needed) and asserts the same checks as EmojiSearchSeedTest.kt.
Run:  python3 test_emoji_seed.py
Exits non-zero on the first failure; prints exact pass counts.
"""
import os
import re
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
passed = 0


def check(condition, message):
    global passed
    if not condition:
        print(f"FAIL: {message}")
        sys.exit(1)
    passed += 1


def unescape(s):
    return s.replace("\\\\", "\\").replace('\\"', '"').replace("\\$", "$")


def parse_emoji_seed():
    text = open(os.path.join(HERE, "..", "..", "..", "app", "src", "main", "java", "app", "typemova", "keyboard", "emoji", "EmojiSearchSeed.kt"), encoding="utf-8").read()
    check("package app.typemova.keyboard.emoji" in text, "emoji package")
    check("import android" not in text, "emoji seed must have no Android imports")
    terms = {}
    # Lines like:        "hashi" to listOf("😂", "😄"),
    for term, body in re.findall(
        r'^\s*"((?:[^"\\]|\\.)*)"\s+to\s+listOf\((.*)\),\s*$', text, re.M
    ):
        emoji = [unescape(e) for e in re.findall(r'"((?:[^"\\]|\\.)*)"', body)]
        check(unescape(term) not in terms, f"duplicate term {term!r}")
        terms[unescape(term)] = emoji
    return terms


def parse_kaomoji_seed():
    text = open(os.path.join(HERE, "..", "..", "..", "app", "src", "main", "java", "app", "typemova", "keyboard", "emoji", "KaomojiSeed.kt"), encoding="utf-8").read()
    check("package app.typemova.keyboard.emoji" in text, "kaomoji package")
    check("import android" not in text, "kaomoji seed must have no Android imports")
    groups = {}
    current = None
    for line in text.splitlines():
        m = re.match(r'\s*"((?:[^"\\]|\\.)*)"\s+to\s+listOf\(\s*$', line)
        if m:
            current = unescape(m.group(1))
            groups[current] = []
            continue
        m = re.search(r'Entry\("((?:[^"\\]|\\.)*)",\s*"((?:[^"\\]|\\.)*)"\)', line)
        if m:
            check(current is not None, "kaomoji entry outside a group")
            groups[current].append((unescape(m.group(1)), unescape(m.group(2))))
    return groups


def main():
    terms = parse_emoji_seed()
    groups = parse_kaomoji_seed()
    distinct = sorted({e for v in terms.values() for e in v})
    kaomoji = [e for v in groups.values() for e in v]

    # Known terms resolve (mirrors the JUnit tests)
    check("😂" in terms.get("hashi", []) or "😄" in terms.get("hashi", []),
          "hashi contains 😂 or 😄")
    check("❤️" in terms.get("bhalobasha", []), "bhalobasha contains ❤️")
    check("🌧️" in terms.get("brishti", []), "brishti contains 🌧️")
    for term, emoji in {
        "kanna": "😢", "rag": "😡", "obak": "😲", "ghum": "😴",
        "bhat": "🍚", "cha": "🍵", "mishti": "🍬", "rod": "☀️",
        "chaand": "🌙", "biral": "🐱", "kukur": "🐶", "taka": "💰",
        "eid": "🕌", "puja": "🕉️", "biye": "💍", "jonmodin": "🎂",
        "poribar": "👪", "bari": "🏠", "dhonnobad": "🙏",
        "হাসি": "😂", "ভালোবাসা": "❤️", "বৃষ্টি": "🌧️", "ভাত": "🍚",
        "baarish": "🌧️", "gussa": "😡", "dil": "❤️",
    }.items():
        check(emoji in terms.get(term, []), f"{term} contains {emoji}")
    check(bool(terms.get("চা")), "চা resolves")
    check(bool(terms.get("pyaar")), "pyaar resolves")

    # Structural invariants
    check(len(distinct) >= 120, f"distinct emoji >= 120 (got {len(distinct)})")
    for term, emoji in terms.items():
        check(term == term.lower(), f"term lowercase: {term!r}")
        check(term.strip() == term and term != "", f"term not blank/padded: {term!r}")
        check(len(emoji) > 0, f"no empty list: {term!r}")
        check(len(set(emoji)) == len(emoji), f"no duplicates in list: {term!r}")
        check(all(e.strip() for e in emoji), f"no blank emoji: {term!r}")
    roman_reachable = {e for t, v in terms.items() if t.isascii() for e in v}
    for emoji in distinct:
        check(emoji in roman_reachable, f"{emoji} reachable by a roman term")
    # Bangla-script coverage exists (not roman-only)
    bangla_terms = [t for t in terms if any("\u0980" <= c <= "\u09ff" for c in t)]
    check(len(bangla_terms) >= 50, f"Bangla-script terms >= 50 (got {len(bangla_terms)})")

    # Kaomoji count / groups / labels
    check(len(kaomoji) >= 60, f"kaomoji >= 60 (got {len(kaomoji)})")
    for group in ["happy", "sad", "love", "angry", "surprised",
                  "shrug", "table-flip", "cat", "bear"]:
        check(group in groups, f"kaomoji group present: {group}")
        check(len(groups.get(group, [])) >= 5, f"kaomoji group {group} >= 5")
    labels = [label for label, _ in kaomoji]
    check(len(set(labels)) == len(labels), "kaomoji labels unique")
    check(len({k for _, k in kaomoji}) == len(kaomoji), "kaomoji texts unique")
    for label, text_ in kaomoji:
        check(label == label.lower() and label.isascii(),
              f"kaomoji label lowercase roman: {label!r}")
        check(bool(text_.strip()), f"kaomoji non-blank: {label!r}")
    check(any("ツ" in k for label, k in kaomoji if label == "janina"),
          "janina shrug contains ツ")

    print(f"PASS: {passed} checks")
    print(f"emoji: {len(distinct)} distinct, {len(terms)} terms "
          f"({len(bangla_terms)} Bangla-script)")
    print(f"kaomoji: {len(kaomoji)} in {len(groups)} groups: "
          + ", ".join(f"{g}={len(v)}" for g, v in groups.items()))


if __name__ == "__main__":
    main()
