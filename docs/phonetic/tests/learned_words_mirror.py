# SPDX-License-Identifier: GPL-3.0-only
"""Python mirror of app.typemova.keyboard.phonetic.LearnedWords.

Same constants, guard, ranking/promotion rule, cap/eviction, decay and
JSON format as the Kotlin core, so the logic is verifiable without an
Android/JVM toolchain. Keep in lockstep with LearnedWords.kt; the JUnit
LearnedWordsTest asserts the same cases.
"""
import json
import re
import time

DEFAULT_CAP_PER_PACK = 2000
FORMAT_VERSION = 1
HALF_LIFE_DAYS = 180.0
PROMOTE_EXPLICIT_AUTHORED = 3.0
PROMOTE_EXPLICIT_RULE = 2.0
DAY_MS = 86_400_000.0
STALE_AGE_MS = 365 * 86_400_000
STALE_SCORE = 0.5
MAX_LEARNED_CANDIDATES = 3

COMMIT = "COMMIT"
EXPLICIT_PICK = "EXPLICIT_PICK"
AUTHORED_SOURCES = {"DICTIONARY", "ALIAS", "ENGLISH"}

_ROMAN_OK = re.compile(r"[a-z][a-z'\-]*\Z")
_DIGIT_RUN = re.compile(r"\d{4,}")


def should_learn(roman, native, ctx):
    if ctx.get("password") or ctx.get("incognito") or ctx.get("no_learning"):
        return False
    if not ctx.get("personalized", True):
        return False
    if _DIGIT_RUN.search(roman) or _DIGIT_RUN.search(native):
        return False
    if not (2 <= len(roman) <= 32) or not _ROMAN_OK.match(roman):
        return False
    if not native or len(native) > 64:
        return False
    if any(c.isspace() or c.isdigit() or ord(c) < 32 or ord(c) == 127 for c in native):
        return False
    return True


def decay_factor(last_used_ms, now_ms):
    age_days = max(0, now_ms - last_used_ms) / DAY_MS
    return 0.5 ** (age_days / HALF_LIFE_DAYS)


def score(entry, now_ms):
    return (entry["count"] + 2.0 * entry["explicit"]) * decay_factor(entry["last"], now_ms)


def normalize_pair(roman, native):
    tail = len(roman) - len(roman.rstrip("0123456789"))
    letters = roman[: len(roman) - tail].lower() if tail else roman.lower()
    if not letters or len(native) <= tail:
        return None
    native_core = native[: len(native) - tail] if tail else native
    if not native_core:
        return None
    return letters, native_core


class LearnedWords:
    def __init__(self, cap_per_pack=DEFAULT_CAP_PER_PACK):
        self.cap = cap_per_pack
        self.packs = {}  # pack -> roman -> [entry]

    def learn(self, pack_id, roman, native, kind, now_ms, ctx):
        if not should_learn(roman, native, ctx):
            return False
        pack = self.packs.setdefault(pack_id, {})
        entries = pack.setdefault(roman, [])
        for e in entries:
            if e["native"] == native:
                e["count"] += 1
                if kind == EXPLICIT_PICK:
                    e["explicit"] += 1
                e["last"] = now_ms
                break
        else:
            entries.append({
                "roman": roman, "native": native, "count": 1,
                "explicit": 1 if kind == EXPLICIT_PICK else 0, "last": now_ms,
            })
        self._prune_stale(pack, now_ms)
        self._evict_over_cap(pack, now_ms)
        return True

    def lookup(self, pack_id, roman, now_ms):
        entries = self.packs.get(pack_id, {}).get(roman, [])
        return sorted(entries, key=lambda e: score(e, now_ms), reverse=True)

    def erase_pack(self, pack_id):
        self.packs.pop(pack_id, None)

    def erase_all(self):
        self.packs.clear()

    def pack_size(self, pack_id):
        return sum(len(v) for v in self.packs.get(pack_id, {}).values())

    def total_size(self):
        return sum(self.pack_size(p) for p in self.packs)

    def _prune_stale(self, pack, now_ms):
        for roman in list(pack):
            pack[roman] = [e for e in pack[roman]
                           if not (now_ms - e["last"] > STALE_AGE_MS
                                   and score(e, now_ms) < STALE_SCORE)]
            if not pack[roman]:
                del pack[roman]

    def _evict_over_cap(self, pack, now_ms):
        excess = sum(len(v) for v in pack.values()) - self.cap
        if excess <= 0:
            return
        victims = sorted(
            (e for entries in pack.values() for e in entries),
            key=lambda e: (score(e, now_ms), e["last"]),
        )
        for victim in victims:
            if excess <= 0:
                break
            entries = pack.get(victim["roman"], [])
            if victim in entries:
                entries.remove(victim)
                excess -= 1
            if victim["roman"] in pack and not pack[victim["roman"]]:
                del pack[victim["roman"]]

    def serialize(self):
        packs = {}
        for pack_id in sorted(self.packs):
            pack = self.packs[pack_id]
            if not pack:
                continue
            out = []
            for roman in sorted(pack):
                for e in sorted(pack[roman], key=lambda x: x["native"]):
                    out.append({"r": e["roman"], "n": e["native"], "c": e["count"],
                                "x": e["explicit"], "t": e["last"]})
            packs[pack_id] = out
        return json.dumps({"version": FORMAT_VERSION, "packs": packs},
                          ensure_ascii=False, separators=(",", ":"))

    @classmethod
    def deserialize(cls, text, cap_per_pack=DEFAULT_CAP_PER_PACK):
        store = cls(cap_per_pack)
        try:
            root = json.loads(text)
        except Exception:
            return store
        if not isinstance(root, dict) or root.get("version") != FORMAT_VERSION:
            return store
        packs_node = root.get("packs")
        if not isinstance(packs_node, dict):
            return store
        permissive = {"personalized": True}
        for pack_id, entries_node in packs_node.items():
            if not isinstance(pack_id, str) or not pack_id or len(pack_id) > 64:
                continue
            if not isinstance(entries_node, list):
                continue
            pack = store.packs.setdefault(pack_id, {})
            for node in entries_node:
                if not isinstance(node, dict):
                    continue
                roman, native = node.get("r"), node.get("n")
                if not isinstance(roman, str) or not isinstance(native, str):
                    continue
                if not should_learn(roman, native, permissive):
                    continue
                count = node.get("c", 1)
                count = max(1, min(100_000, int(count))) if isinstance(count, (int, float)) else 1
                explicit = node.get("x", 0)
                explicit = max(0, min(count, int(explicit))) if isinstance(explicit, (int, float)) else 0
                last = node.get("t", 0)
                last = max(0, int(last)) if isinstance(last, (int, float)) else 0
                lst = pack.setdefault(roman, [])
                if all(e["native"] != native for e in lst):
                    lst.append({"roman": roman, "native": native, "count": count,
                                "explicit": explicit, "last": last})
            if not pack:
                store.packs.pop(pack_id, None)
            else:
                store._evict_over_cap(pack, int(time.time() * 1000))
        return store


def merge_candidates(candidates, learned, now_ms):
    """candidates: [(text, source, score)]; learned: entry dicts."""
    if not candidates or not learned:
        return list(candidates)
    ordered = sorted(learned, key=lambda e: score(e, now_ms), reverse=True)
    ordered = ordered[:MAX_LEARNED_CANDIDATES]
    top = candidates[0]
    best = ordered[0]
    learned_cands = [(e["native"], "LEARNED", 0.85) for e in ordered]
    rest = [c for c in candidates[1:] if all(e["native"] != c[0] for e in ordered)]
    extra = [lc for lc in learned_cands[1:] if all(c[0] != lc[0] for c in candidates)]
    if best["native"] == top[0]:
        return [top] + extra + rest
    threshold = (PROMOTE_EXPLICIT_AUTHORED if top[1] in AUTHORED_SOURCES
                 else PROMOTE_EXPLICIT_RULE)
    decayed_explicit = best["explicit"] * decay_factor(best["last"], now_ms)
    top_entry = next((e for e in ordered if e["native"] == top[0]), None)
    top_score = score(top_entry, now_ms) if top_entry else 0.0
    promoted = decayed_explicit >= threshold and score(best, now_ms) >= 0.5 * top_score
    if promoted:
        return [(learned_cands[0][0], "LEARNED", 1.0), top] + extra + rest
    return [top, learned_cands[0]] + extra + rest


# ---------------- tests ----------------

NOW = 1_800_000_000_000
DAY = 86_400_000
OK = {"personalized": True}
CHECKS = 0


def check(cond, label):
    global CHECKS
    CHECKS += 1
    assert cond, label


def entry(native, count, explicit, last=NOW, roman="kemon"):
    return {"roman": roman, "native": native, "count": count,
            "explicit": explicit, "last": last}


def main():
    # guard: context blocks
    for ctx in ({"password": True}, {"incognito": True}, {"no_learning": True},
                {"personalized": False}):
        check(not should_learn("kemon", "কেমন", {**OK, **ctx}), f"guard ctx {ctx}")
    check(should_learn("kemon", "কেমন", OK), "guard ok")
    # guard: OTP / digit / shape
    for roman, native in [("otp1234", "x"), ("kemon", "১২৩৪"), ("kemon", "কেমন ১"),
                          ("a", "আ"), ("ke mon", "কেমন"), ("kemon", ""),
                          ("kemon", "কেমন আছো"), ("x" * 33, "ক")]:
        check(not should_learn(roman, native, OK), f"guard shape {roman!r} {native!r}")
    check(should_learn("online", "online", OK), "english identity allowed")

    # normalize digit tail
    check(normalize_pair("bangla123", "বাংলা১২৩") == ("bangla", "বাংলা"), "normalize tail")
    check(normalize_pair("Kemon", "কেমন") == ("kemon", "কেমন"), "normalize case")
    check(normalize_pair("1234", "১২৩৪") is None, "normalize all digits")
    check(normalize_pair("bangla12", "১২") is None, "normalize short native")

    # learn / lookup / counts
    store = LearnedWords()
    check(store.learn("kothon", "kemon", "কেমন", COMMIT, NOW, OK), "learn commit")
    check(store.learn("kothon", "kemon", "ক্যামন", EXPLICIT_PICK, NOW, OK), "learn pick")
    check(store.learn("kothon", "kemon", "ক্যামন", EXPLICIT_PICK, NOW, OK), "learn pick 2")
    got = store.lookup("kothon", "kemon", NOW)
    check([e["native"] for e in got] == ["ক্যামন", "কেমন"], "lookup order explicit weighs more")
    check(got[0]["count"] == 2 and got[0]["explicit"] == 2, "counts")
    check(store.lookup("hindi", "kemon", NOW) == [], "per-pack isolation")
    check(not store.learn("kothon", "kemon", "কেমন", COMMIT, NOW,
                          {**OK, "incognito": True}), "learn refused incognito")
    check(store.pack_size("kothon") == 2 and store.total_size() == 2, "sizes")

    # score decay: half-life 180d
    e = entry("কেমন", 4, 0, last=NOW - 180 * DAY)
    check(abs(score(e, NOW) - 2.0) < 1e-9, "half-life score")
    check(abs(decay_factor(NOW, NOW) - 1.0) < 1e-9, "decay now")

    # merge: no learned / empty candidates unchanged
    dict_cands = [("কেমন", "DICTIONARY", 1.0), ("কেমোন", "RULE", 0.6)]
    check(merge_candidates(dict_cands, [], NOW) == dict_cands, "merge no learned")
    check(merge_candidates([], [entry("ক্যামন", 1, 1)], NOW) == [], "merge no candidates")

    # merge: 1-2 explicit picks vs dictionary -> first alternate, not preview
    for picks in (1, 2):
        merged = merge_candidates(dict_cands, [entry("ক্যামন", picks, picks)], NOW)
        check(merged[0][0] == "কেমন" and merged[1] == ("ক্যামন", "LEARNED", 0.85),
              f"dictionary holds after {picks} picks")
    # 3 explicit picks -> promoted over dictionary
    merged = merge_candidates(dict_cands, [entry("ক্যামন", 3, 3)], NOW)
    check(merged[0] == ("ক্যামন", "LEARNED", 1.0) and merged[1][0] == "কেমন",
          "promoted over dictionary at 3")
    # commits alone never promote
    merged = merge_candidates(dict_cands, [entry("ক্যামন", 50, 0)], NOW)
    check(merged[0][0] == "কেমন", "commits never promote")
    # rule preview: 2 picks promote, 1 does not
    rule_cands = [("কেমোন", "RULE", 0.9), ("kemon", "ENGLISH", 0.3)]
    check(merge_candidates(rule_cands, [entry("কেমন", 1, 1)], NOW)[0][0] == "কেমোন",
          "rule holds after 1")
    check(merge_candidates(rule_cands, [entry("কেমন", 2, 2)], NOW)[0][0] == "কেমন",
          "promoted over rule at 2")
    # english guard is authored: needs 3
    eng_cands = [("online", "ENGLISH", 1.0), ("অনলাইন", "RULE", 0.4)]
    check(merge_candidates(eng_cands, [entry("অনলাইন", 2, 2, roman="online")], NOW)[0][0] == "online",
          "english guard holds after 2")
    check(merge_candidates(eng_cands, [entry("অনলাইন", 3, 3, roman="online")], NOW)[0][0] == "অনলাইন",
          "promoted over english guard at 3")
    # usually-accepted preview not hijacked: top committed 50x, alternate picked 3x
    both = [entry("কেমন", 50, 0), entry("ক্যামন", 3, 3)]
    check(merge_candidates(dict_cands, both, NOW)[0][0] == "কেমন",
          "score-share guard blocks hijack")
    # learned agrees with preview: order unchanged, no duplicate
    merged = merge_candidates(dict_cands, [entry("কেমন", 5, 0)], NOW)
    check([c[0] for c in merged] == ["কেমন", "কেমোন"], "agreeing learned no dup")
    # decayed promotion lapses: 3 picks 360 days ago -> explicit 0.75 < 3
    old = entry("ক্যামন", 3, 3, last=NOW - 360 * DAY)
    check(merge_candidates(dict_cands, [old], NOW)[0][0] == "কেমন", "promotion decays")

    # cap + eviction: lowest score evicted
    small = LearnedWords(cap_per_pack=3)
    for roman, native in [("aa", "নক"), ("bb", "নখ"), ("cc", "নগ")]:
        small.learn("p", roman, native, COMMIT, NOW, OK)
    small.learn("p", "aa", "নক", COMMIT, NOW, OK)  # reinforce aa
    small.learn("p", "dd", "নঘ", COMMIT, NOW, OK)  # over cap -> evict a weakest (bb/cc tie)
    check(small.pack_size("p") == 3, "cap enforced")
    check(small.lookup("p", "aa", NOW) and small.lookup("p", "dd", NOW), "strong kept")
    # stale prune: >365d and negligible score
    stale = LearnedWords()
    stale.learn("p", "oldword", "পুরনো", COMMIT, NOW - 400 * DAY, OK)
    stale.learn("p", "newword", "নতুন", COMMIT, NOW, OK)
    check(stale.lookup("p", "oldword", NOW) == [], "stale pruned")
    check(stale.pack_size("p") == 1, "stale size")

    # erase
    store.erase_pack("kothon")
    check(store.total_size() == 0, "erase pack")
    store.learn("kothon", "kemon", "কেমন", COMMIT, NOW, OK)
    store.learn("hindi", "namaste", "नमस्ते", COMMIT, NOW, OK)
    store.erase_all()
    check(store.total_size() == 0, "erase all")

    # serialize / deserialize roundtrip + format shape
    store.learn("kothon", "kemon", "ক্যামন", EXPLICIT_PICK, NOW, OK)
    store.learn("hindi", "namaste", "नमस्ते", COMMIT, NOW, OK)
    text = store.serialize()
    parsed = json.loads(text)
    check(parsed["version"] == 1 and set(parsed["packs"]) == {"kothon", "hindi"},
          "serialize shape")
    back = LearnedWords.deserialize(text)
    check(back.total_size() == 2, "roundtrip size")
    e = back.lookup("kothon", "kemon", NOW)[0]
    check((e["native"], e["count"], e["explicit"], e["last"]) == ("ক্যামন", 1, 1, NOW),
          "roundtrip entry")
    check(back.serialize() == text, "roundtrip deterministic")

    # deserialize: corrupt / wrong version / smuggled entries
    check(LearnedWords.deserialize("not json").total_size() == 0, "corrupt empty")
    check(LearnedWords.deserialize('{"version":99,"packs":{}}').total_size() == 0,
          "wrong version empty")
    smuggled = json.dumps({"version": 1, "packs": {"kothon": [
        {"r": "otp1234", "n": "x", "c": 5, "x": 5, "t": NOW},
        {"r": "kemon", "n": "১২৩৪", "c": 5, "x": 5, "t": NOW},
        {"r": "kemon", "n": "কেমন", "c": 999999999, "x": 999999999, "t": NOW},
        {"r": "bhalo", "n": "ভালো", "c": 2, "x": 1, "t": NOW},
        "garbage",
    ]}}, ensure_ascii=False)
    cleaned = LearnedWords.deserialize(smuggled)
    check(cleaned.total_size() == 2, "smuggled entries dropped")
    e = cleaned.lookup("kothon", "kemon", NOW)[0]
    check(e["count"] == 100_000 and e["explicit"] == 100_000, "counts clamped")
    # deserialize cap enforcement
    many = {"version": 1, "packs": {"p": [
        {"r": f"word{i:03d}", "n": f"শ{i}", "c": 1, "x": 0, "t": NOW}
        for i in range(10)]}}
    # native with digits is guard-dropped; use digit-free natives instead
    many["packs"]["p"] = [{"r": f"word{chr(97 + i)}x", "n": "শব্দ", "c": i + 1,
                           "x": 0, "t": NOW} for i in range(10)]
    check(LearnedWords.deserialize(json.dumps(many), cap_per_pack=4).pack_size("p") == 4,
          "deserialize cap")

    print(f"learned_words_mirror: {CHECKS} checks passed")


if __name__ == "__main__":
    main()
