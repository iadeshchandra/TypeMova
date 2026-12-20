#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Mirror + checker for the TypeMova setup wizard (Batch A).

Two jobs, no Android SDK needed:
1. Mirror the pure-Kotlin state machine (SetupStateMachine.kt) transition
   table and run the same scenarios as SetupWizardTest.kt, so the flow
   logic is verified even where no JVM is available.
2. Cross-check the shipped artifacts against each other: the 13-pack
   catalog (SetupLanguages.kt) vs res/xml/method.xml phonetic subtypes vs
   docs/phonetic/packs/*.json dictionaries (demo examples), and EN/Bangla/
   Hindi string parity including format placeholders.

Usage:
    python3 tools/setup_wizard_check.py [--root DIR ...]
Roots are searched in order, first hit wins — pass a staging overlay
before the repo to check unmerged files:
    python3 setup_wizard_check.py --root ~/.../complete/batchA --root ~/.../repo
Exit code 0 only if every check passes; prints real counts.
"""
import argparse
import json
import pathlib
import re
import sys
import xml.etree.ElementTree as ET

# --------------------------------------------------------------------------
# 1. State-machine mirror (keep in lockstep with SetupStateMachine.kt)
# --------------------------------------------------------------------------
STEPS = ["WELCOME", "ENABLE", "SELECT", "LANGUAGES", "DEMO",
         "LIBRARIES", "APPEARANCE", "CORRECTION", "FINISH"]
CAN_GO_BACK = {"DEMO", "LIBRARIES", "APPEARANCE", "CORRECTION", "FINISH"}
PACK_IDS = ["kothon", "hindi", "assamese", "nepali", "marathi", "urdu",
            "punjabi", "gujarati", "tamil", "telugu", "malayalam",
            "kannada", "odia"]
DEFAULT_PACK = "kothon"


class State:
    def __init__(self, step="WELCOME", status="IN_PROGRESS", packs=(),
                 demo=DEFAULT_PACK, tried=False):
        self.step, self.status = step, status
        self.packs, self.demo, self.tried = list(packs), demo, tried

    def copy(self, **kw):
        s = State(self.step, self.status, self.packs, self.demo, self.tried)
        for k, v in kw.items():
            setattr(s, k, v)
        return s

    @property
    def terminal(self):
        return self.status == "COMPLETED"

    def __eq__(self, other):
        return (self.step, self.status, self.packs, self.demo, self.tried) == \
               (other.step, other.status, other.packs, other.demo, other.tried)

    def encode(self):
        return "|".join(["v1", self.step, self.status, ",".join(self.packs),
                         self.demo, "1" if self.tried else "0"])

    @staticmethod
    def decode(raw):
        if not raw:
            return None
        parts = raw.split("|")
        if len(parts) != 6 or parts[0] != "v1":
            return None
        if parts[1] not in STEPS or parts[2] not in (
                "IN_PROGRESS", "SKIPPED", "COMPLETED"):
            return None
        packs = []
        for p in parts[3].split(","):
            if p in PACK_IDS and p not in packs:
                packs.append(p)
        demo = parts[4] if parts[4] in PACK_IDS else (
            packs[0] if packs else DEFAULT_PACK)
        return State(parts[1], parts[2], packs, demo, parts[5] == "1")

    @staticmethod
    def initial(enabled, current):
        step = "WELCOME" if not enabled else "SELECT" if not current \
            else "LANGUAGES"
        return State(step=step)

    def on(self, event, *args):
        if event == "Start":
            enabled, current = args
            if self.step != "WELCOME" or self.terminal:
                return self
            target = "ENABLE" if not enabled else "SELECT" if not current \
                else "LANGUAGES"
            return self.copy(step=target, status="IN_PROGRESS")
        if event == "SystemState":
            enabled, current = args
            if self.step == "ENABLE":
                if enabled and current:
                    return self.copy(step="LANGUAGES")
                if enabled:
                    return self.copy(step="SELECT")
                return self
            if self.step == "SELECT" and current:
                return self.copy(step="LANGUAGES")
            return self
        if event == "Next":
            if self.terminal or self.step in ("WELCOME", "ENABLE", "SELECT"):
                return self
            if self.step == "FINISH":
                return self.copy(status="COMPLETED")
            return self.copy(step=STEPS[STEPS.index(self.step) + 1])
        if event == "Back":
            if self.step in CAN_GO_BACK:
                return self.copy(step=STEPS[STEPS.index(self.step) - 1])
            return self
        if event == "Skip":
            return self if self.terminal else self.copy(status="SKIPPED")
        if event == "Finish":
            return self.copy(status="COMPLETED") \
                if self.step == "FINISH" else self
        if event == "Reopen":
            enabled, current = args
            if self.status == "COMPLETED":
                return State.initial(enabled, current)
            step = self.step
            if step == "ENABLE" and enabled and current:
                step = "LANGUAGES"
            elif step == "ENABLE" and enabled:
                step = "SELECT"
            elif step == "SELECT" and current:
                step = "LANGUAGES"
            return self.copy(step=step, status="IN_PROGRESS")
        if event == "TogglePack":
            pack, on = args
            if pack not in PACK_IDS:
                return self
            packs = self.packs + [pack] if on and pack not in self.packs \
                else [p for p in self.packs if p != pack] if not on \
                else self.packs
            demo = self.demo
            if on and not self.packs:
                demo = pack
            elif not on and self.demo == pack:
                demo = packs[0] if packs else DEFAULT_PACK
            return self.copy(packs=packs, demo=demo)
        if event == "SelectDemoPack":
            return self.copy(demo=args[0]) if args[0] in PACK_IDS else self
        if event == "DemoTyped":
            return self.copy(tried=True) if args[0] and not self.tried \
                else self
        raise ValueError(event)


def mirror_scenarios():
    """Same scenarios as SetupWizardTest.kt; returns assertion count."""
    n = 0

    def eq(actual, expected, label):
        nonlocal n
        n += 1
        assert actual == expected, f"{label}: {actual!r} != {expected!r}"

    eq(State.initial(False, False).step, "WELCOME", "initial !enabled")
    eq(State.initial(True, False).step, "SELECT", "initial !current")
    eq(State.initial(True, True).step, "LANGUAGES", "initial current")
    w = State()
    eq(w.on("Start", False, False).step, "ENABLE", "start !enabled")
    eq(w.on("Start", True, False).step, "SELECT", "start !current")
    eq(w.on("Start", True, True).step, "LANGUAGES", "start current")
    e = State(step="ENABLE")
    eq(e.on("SystemState", False, False).step, "ENABLE", "enable stays")
    eq(e.on("SystemState", True, False).step, "SELECT", "enable->select")
    eq(e.on("SystemState", True, True).step, "LANGUAGES", "enable->lang")
    eq(e.on("Next").step, "ENABLE", "next cannot fake enable")
    s = State(step="SELECT")
    eq(s.on("SystemState", True, False).step, "SELECT", "select waits")
    eq(s.on("SystemState", True, True).step, "LANGUAGES", "select->lang")
    eq(s.on("Next").step, "SELECT", "next cannot fake select")
    eq(State(step="DEMO").on("SystemState", False, False).step, "DEMO",
       "later pages ignore system")
    state, seen = State(step="LANGUAGES"), ["LANGUAGES"]
    for _ in range(5):
        state = state.on("Next")
        seen.append(state.step)
    eq(seen, ["LANGUAGES", "DEMO", "LIBRARIES", "APPEARANCE",
              "CORRECTION", "FINISH"], "full walk")
    eq(state.status, "IN_PROGRESS", "not completed before finish")
    state = state.on("Finish")
    eq(state.status, "COMPLETED", "finish completes")
    eq(state.on("Next"), state, "terminal next")
    eq(state.on("Skip"), state, "terminal skip")
    eq(State(step="DEMO").on("Finish").status, "IN_PROGRESS",
       "finish only from finish page")
    eq(State(step="DEMO").on("Back").step, "LANGUAGES", "back demo")
    eq(State(step="LIBRARIES").on("Back").step, "DEMO", "back libraries")
    eq(State(step="LANGUAGES").on("Back").step, "LANGUAGES", "no back lang")
    eq(State(step="ENABLE").on("Back").step, "ENABLE", "no back enable")
    eq(State().on("Back").step, "WELCOME", "no back welcome")
    skipped = State(step="DEMO", packs=["hindi"]).on("Skip")
    eq((skipped.status, skipped.step), ("SKIPPED", "DEMO"), "skip keeps page")
    resumed = skipped.on("Reopen", True, True)
    eq((resumed.status, resumed.step, resumed.packs),
       ("IN_PROGRESS", "DEMO", ["hindi"]), "resume where left")
    se = State(step="ENABLE").on("Skip")
    eq(se.on("Reopen", True, True).step, "LANGUAGES", "reopen revalidate 1")
    eq(se.on("Reopen", True, False).step, "SELECT", "reopen revalidate 2")
    eq(se.on("Reopen", False, False).step, "ENABLE", "reopen revalidate 3")
    eq(State(step="SELECT").on("Skip").on("Reopen", True, True).step,
       "LANGUAGES", "reopen revalidate 4")
    done = State(step="FINISH", status="COMPLETED")
    eq(done.on("Reopen", True, True).step, "LANGUAGES", "completed fresh 1")
    eq(done.on("Reopen", False, False).step, "WELCOME", "completed fresh 2")
    st = State(step="LANGUAGES").on("TogglePack", "tamil", True)
    eq((st.packs, st.demo), (["tamil"], "tamil"), "first pick is demo")
    st = st.on("TogglePack", "hindi", True)
    eq((st.packs, st.demo), (["tamil", "hindi"], "tamil"), "second pick")
    st = st.on("TogglePack", "tamil", False)
    eq((st.packs, st.demo), (["hindi"], "hindi"), "demo fallback picked")
    st = st.on("TogglePack", "hindi", False)
    eq(st.demo, DEFAULT_PACK, "demo fallback default")
    eq(st.on("TogglePack", "klingon", True), st, "unknown pack ignored")
    eq(st.on("SelectDemoPack", "klingon"), st, "unknown demo ignored")
    d = State(step="DEMO")
    eq(d.on("DemoTyped", False).tried, False, "demo not tried empty")
    eq(d.on("DemoTyped", True).on("DemoTyped", False).tried, True,
       "demo tried latches")
    full = State("DEMO", "SKIPPED", ["kothon", "urdu"], "urdu", True)
    eq(State.decode(full.encode()), full, "encode/decode round trip")
    eq(State.decode(State().encode()), State(), "default round trip")
    for garbage in (None, "", "hello", "v2|DEMO|SKIPPED||kothon|0",
                    "v1|NOPE|SKIPPED||kothon|0", "v1|DEMO|NOPE||kothon|0"):
        eq(State.decode(garbage), None, f"decode rejects {garbage!r}")
    filtered = State.decode("v1|DEMO|SKIPPED|kothon,klingon,kothon|klingon|1")
    eq((filtered.packs, filtered.demo, filtered.tried),
       (["kothon"], "kothon", True), "decode filters unknown packs")
    return n


# --------------------------------------------------------------------------
# 2. Artifact cross-checks
# --------------------------------------------------------------------------
def find(roots, rel):
    for root in roots:
        candidate = root / rel
        if candidate.exists():
            return candidate
    raise FileNotFoundError(rel)


def parse_catalog(roots):
    text = find(roots, "app/src/main/java/app/typemova/keyboard/setup/"
                       "SetupLanguages.kt").read_text(encoding="utf-8")
    rows = re.findall(
        r'SetupLanguage\("([^"]+)",\s*"([^"]+)",\s*"([^"]+)",\s*"([^"]+)",'
        r'\s*"([^"]+)",\s*"([^"]+)",\s*"([^"]+)"', text)
    return [dict(zip(
        ("pack", "english", "native", "locale", "layout", "roman",
         "example"), row)) for row in rows]


def check_catalog_vs_method_xml(roots, catalog):
    text = find(roots, "app/src/main/res/xml/method.xml").read_text(
        encoding="utf-8")
    subtypes = {}
    for block in re.findall(r"<subtype\b[^>]*/>", text, re.S):
        extra = re.search(r'imeSubtypeExtraValue="([^"]*)"', block)
        if not extra or "PhoneticPack=" not in extra.group(1):
            continue
        pack = re.search(r"PhoneticPack=([^,]+)", extra.group(1)).group(1)
        layout = re.search(r"KeyboardLayoutSet=MAIN:([^,]+)",
                           extra.group(1)).group(1)
        locale = re.search(r'imeSubtypeLocale="([^"]*)"', block).group(1)
        subtypes[pack] = (locale, layout)
    assert len(catalog) == 13, f"catalog has {len(catalog)} packs, want 13"
    assert len(subtypes) == 13, \
        f"method.xml has {len(subtypes)} phonetic subtypes, want 13"
    for row in catalog:
        assert row["pack"] in subtypes, f"{row['pack']} missing in method.xml"
        locale, layout = subtypes[row["pack"]]
        assert locale == row["locale"], \
            f"{row['pack']} locale catalog={row['locale']} xml={locale}"
        assert layout == row["layout"], \
            f"{row['pack']} layout catalog={row['layout']} xml={layout}"
    assert [r["pack"] for r in catalog] == PACK_IDS, "catalog order/ids drift"
    return len(subtypes)


def check_examples_vs_dictionaries(roots, catalog):
    checked = 0
    for row in catalog:
        pack_json = find(roots, f"docs/phonetic/packs/{row['pack']}.json")
        data = json.loads(pack_json.read_text(encoding="utf-8"))
        dictionary = data.get("dictionary", {})
        # Engine semantics: chat-spelling alias -> canonical -> dictionary.
        canonical = data.get("aliases", {}).get(row["roman"], row["roman"])
        assert dictionary.get(canonical) == row["example"], (
            f"{row['pack']} example {row['roman']!r} (canonical "
            f"{canonical!r}) -> {dictionary.get(canonical)!r}, catalog "
            f"says {row['example']!r}")
        checked += 1
    return checked


def placeholders(text):
    return sorted(re.findall(r"%(?:\d+\$)?[sd]", text))


def check_strings(roots):
    locales = {}
    for name, rel in (("en", "values"), ("bn", "values-bn"),
                      ("hi", "values-hi")):
        path = find(roots, f"app/src/main/res/{rel}/strings_setup_typemova.xml")
        root = ET.parse(path).getroot()
        locales[name] = {el.get("name"): "".join(el.itertext())
                         for el in root.findall("string")}
    en = locales["en"]
    assert en, "no EN setup strings"
    for name in ("bn", "hi"):
        assert set(locales[name]) == set(en), (
            f"{name} keys differ from en: "
            f"missing={sorted(set(en) - set(locales[name]))} "
            f"extra={sorted(set(locales[name]) - set(en))}")
        for key, value in en.items():
            assert placeholders(locales[name][key]) == placeholders(value), \
                f"{name}/{key} placeholders differ from en"
            assert locales[name][key].strip(), f"{name}/{key} empty"
    return {name: len(values) for name, values in locales.items()}


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--root", action="append", default=[],
                        help="repo/staging root, first hit wins; repeatable")
    args = parser.parse_args()
    roots = [pathlib.Path(r).expanduser() for r in args.root] or \
        [pathlib.Path(__file__).resolve().parent.parent]

    assertions = mirror_scenarios()
    catalog = parse_catalog(roots)
    subtypes = check_catalog_vs_method_xml(roots, catalog)
    examples = check_examples_vs_dictionaries(roots, catalog)
    strings = check_strings(roots)
    print(f"state-machine mirror scenarios: {assertions} assertions PASS")
    print(f"catalog packs: {len(catalog)} == method.xml phonetic subtypes: "
          f"{subtypes} (locale+layout match 13/13)")
    print(f"demo examples dictionary-proven: {examples}/13")
    print(f"setup strings: en={strings['en']} bn={strings['bn']} "
          f"hi={strings['hi']} (key + placeholder parity)")
    print("ALL CHECKS PASS")
    return 0


if __name__ == "__main__":
    sys.exit(main())
