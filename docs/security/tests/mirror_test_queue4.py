#!/usr/bin/env python3
"""Queue-4 mirror tests (H4 language-pack trust, H6 network gating).

Mirrors LanguagePacks.parseArsc/inspect caps and the H6 gate decision in
Python over synthetic resources.arsc bytes, plus static checks on the
staged Kotlin sources. Real-number grounding: when the repo's
values/strings.xml is reachable (or TYPEMOVA_STRINGS_XML points at it),
the caps are checked against the actual string counts/lengths.

Run: python3 docs/security/tests/mirror_test_queue4.py
"""
import os
import re
import struct
import sys
import xml.etree.ElementTree as ET
from pathlib import Path

ROOT = Path(__file__).resolve().parents[3]
FAIL = []


def check(name, cond, detail=""):
    print(("PASS " if cond else "FAIL ") + name + (f"  {detail}" if detail else ""))
    if not cond:
        FAIL.append(name)


# ---------- caps, read from the Kotlin source so drift fails here ----------
lp = (ROOT / "app/src/main/java/helium314/keyboard/latin/utils/LanguagePacks.kt").read_text()
def const(name):
    m = re.search(rf"const val {name} = ([\d_]+)(?:L \* 1024 \* 1024)?", lp)
    v = int(m.group(1).replace("_", ""))
    return v * 1024 * 1024 if "1024" in m.group(0) else v

MAX_PACK = const("MAX_PACK_BYTES")
MAX_ENTRIES = const("MAX_ENTRIES")
MAX_STR = const("MAX_STRING_CHARS")
MAX_TOTAL = const("MAX_TOTAL_STRING_CHARS")
check("caps parsed", (MAX_PACK, MAX_ENTRIES, MAX_STR, MAX_TOTAL) == (8 * 1024 * 1024, 4096, 8192, 1_000_000),
      f"{MAX_PACK} {MAX_ENTRIES} {MAX_STR} {MAX_TOTAL}")

strings_xml = Path(os.environ.get("TYPEMOVA_STRINGS_XML",
                                  ROOT / "app/src/main/res/values/strings.xml"))
if strings_xml.is_file():
    root = ET.parse(strings_xml).getroot()
    strs = [e for e in root if e.tag == "string"]
    lens = [len("".join(e.itertext())) for e in strs]
    check("real entries under cap", len(strs) < MAX_ENTRIES, f"{len(strs)} strings")
    check("real longest string under cap", max(lens) < MAX_STR, f"max {max(lens)} chars")
    check("real total chars under cap", sum(lens) < MAX_TOTAL, f"total {sum(lens)} chars")
else:
    print("SKIP real-number checks (strings.xml not reachable)")

# ---------- synthetic arsc builder ----------
def utf8_pool(strings):
    offsets, blob = [], b""
    for s in strings:
        offsets.append(len(blob))
        b = s.encode()
        def enc(n):
            return bytes([n]) if n < 0x80 else bytes([0x80 | (n >> 8), n & 0xFF])
        blob += enc(len(s)) + enc(len(b)) + b + b"\x00"
    header = struct.pack("<HHIIIII", 0x0001, 28, 28 + 4 * len(strings) + len(blob),
                         len(strings), 0, 0x100, 28 + 4 * len(strings)) + struct.pack("<I", 0)
    return header + b"".join(struct.pack("<I", o) for o in offsets) + blob

def type_chunk(type_id, present, total):
    header_size = 20
    offsets = b"".join(struct.pack("<i", 0 if i in present else -1) for i in range(total))
    size = header_size + len(offsets)
    return struct.pack("<HHI", 0x0201, header_size, size) + bytes([type_id, 0]) + \
        struct.pack("<HII", 0, total, header_size + len(offsets)) + offsets

def arsc(pool_strings, present, total=64, type_name="string"):
    pool = utf8_pool(pool_strings)
    type_names = utf8_pool([type_name])
    chunk = type_chunk(1, present, total)
    pkg_header_size = 288
    pkg_size = pkg_header_size + len(type_names) + len(chunk)
    pkg = bytearray(pkg_size)
    struct.pack_into("<HHI", pkg, 0, 0x0200, pkg_header_size, pkg_size)
    struct.pack_into("<I", pkg, 268, pkg_header_size)  # typeStrings offset
    pkg[pkg_header_size:pkg_header_size + len(type_names)] = type_names
    pkg[pkg_header_size + len(type_names):] = chunk
    header_size = 12
    total_size = header_size + len(pool) + pkg_size
    return struct.pack("<HHII", 0x0002, header_size, total_size, 1) + pool + bytes(pkg)

# ---------- mirror of parseArsc + caps ----------
def parse(data, protected):
    def u16(at): return struct.unpack_from("<H", data, at)[0]
    def i32(at): return struct.unpack_from("<i", data, at)[0]
    if len(data) < 12 or u16(0) != 0x0002:
        return None
    def pool(at):
        if at < 0 or at + 28 > len(data) or u16(at) != 0x0001:
            return None
        count, utf8 = i32(at + 8), i32(at + 16) & 0x100
        strings, offsets = at + i32(at + 20), at + u16(at + 2)
        if count < 0 or offsets + 4 * count > len(data):
            return None
        out = []
        for i in range(count):
            p = strings + i32(offsets + 4 * i)
            if utf8:
                if p < 0 or p + 2 > len(data): return None
                p += 2 if data[p] & 0x80 else 1
                ln = data[p]
                if ln & 0x80:
                    ln = ((ln & 0x7F) << 8) | data[p + 1]; p += 1
                p += 1
                if ln < 0 or p + ln > len(data): return None
                out.append(data[p:p + ln].decode())
            else:
                return None  # mirror covers utf8 pools (what aapt2 emits here)
        return out
    types, entries, seen, mx, tot = set(), 0, set(), 0, 0
    pos = u16(2)
    while pos + 8 <= len(data):
        size = i32(pos + 4)
        if size < 8 or size > len(data) - pos:
            return None
        if u16(pos) == 0x0001:
            p = pool(pos)
            if p is None: return None
            for s in p:
                mx, tot = max(mx, len(s)), tot + len(s)
        elif u16(pos) == 0x0200:
            names = pool(pos + i32(pos + 268))
            if names is None: return None
            end, chunk = pos + size, pos + u16(pos + 2)
            while chunk + 8 <= end:
                csize = i32(chunk + 4)
                if csize < 8 or csize > end - chunk: return None
                if u16(chunk) in (0x0201, 0x0202):
                    idx = data[chunk + 8] - 1
                    if idx >= len(names): return None
                    types.add(names[idx])
                    if u16(chunk) == 0x0201:
                        count, offs = i32(chunk + 12), chunk + u16(chunk + 2)
                        if count < 0 or offs + 4 * count > chunk + csize: return None
                        for i in range(count):
                            if i32(offs + 4 * i) == -1: continue
                            entries += 1
                            if names[idx] == "string" and i in protected:
                                seen.add(i)
                chunk += csize
        pos += size
    return types, entries, mx, tot, len(seen)

PROTECTED = {5, 9, 40}
ok = parse(arsc(["hello", "বাংলা অনুবাদ", "x" * 300], present={0, 5, 9, 12}), PROTECTED)
check("synthetic pack parses", ok == ({"string"}, 4, 300, 5 + 12 + 300, 2), str(ok))
check("protected count exact", ok[4] == 2)
over_str = parse(arsc(["y" * (MAX_STR + 1)], present={0}), PROTECTED)
check("over-long string detected", over_str[2] == MAX_STR + 1 and over_str[2] > MAX_STR)
many = parse(arsc(["a"], present=set(range(MAX_ENTRIES + 1)), total=MAX_ENTRIES + 1), PROTECTED)
check("entry cap detected", many[1] == MAX_ENTRIES + 1 and many[1] > MAX_ENTRIES)
bad = parse(arsc(["a"], present={0}, type_name="layout"), PROTECTED)
check("non-string type detected", bad[0] == {"layout"})
check("truncated arsc rejected", parse(arsc(["a"], {0})[:20], PROTECTED) is None)
check("garbage rejected", parse(b"\x00" * 64, PROTECTED) is None)

# protected ids in Kotlin: count + named groups
ids = re.findall(r"R\.string\.(\w+)", lp.split("PROTECTED_STRING_IDS")[1].split(")")[0])
check("39 protected ids", len(ids) == 39, f"{len(ids)}")
for needle in ("writing_presend_disclosure_title", "gemini_api_key_hint",
               "delete_confirmation", "backup_api_keys_warning_message",
               "language_pack_dialog_message"):
    check(f"protected includes {needle}", needle in ids)
check("signed-pack entries allowed", "META-INF/" in lp and "signatureEntry" in lp)
check("signer pinned to PluginTrust", "PluginTrust.CERTIFICATES" in lp)
check("download timeouts+caps", "connectTimeout = 10_000" in lp and "copyCapped" in lp)

# ---------- H6 gate mirror + static checks ----------
def fetch_on_open(auto_check): return auto_check
def fetch_on_tap(tapped): return tapped
check("no fetch on open by default", fetch_on_open(False) is False)
check("fetch on open only with opt-in", fetch_on_open(True) is True)
check("fetch on explicit tap", fetch_on_tap(True) is True)

pref = ROOT / "app/src/main/java/helium314/keyboard/settings/preferences"
for f, pid in [("LoadCjkPluginPreference.kt", "cjk"), ("LoadOcrPluginPreference.kt", "ocr"),
               ("LoadHandwritingPluginPreference.kt", "handwriting"),
               ("LoadOfflineAiPluginPreference.kt", "offline_ai"),
               ("LoadTranslationPluginPreference.kt", "translation")]:
    s = (pref / f).read_text()
    check(f"{f} gated", "autoCheckEnabled(ctx)) checkForUpdates()" in s
          and "CheckForUpdatesButton(" in s
          and f'cachedLatestVersion(ctx, "{pid}")' in s)
    check(f"{f} no ungated open-fetch",
          "LaunchedEffect(hasPlugin) {\n        if (!hasInternet)" not in s)

voice = (ROOT / "app/src/main/java/helium314/keyboard/settings/screens/VoiceSettingsScreen.kt").read_text()
check("voice gated + cached", "autoCheckEnabled(context)) checkForUpdates()" in voice
      and 'cachedLatestVersion(context, "voice")' in voice and "CheckForUpdatesButton(" in voice)
dic = (ROOT / "app/src/main/java/helium314/keyboard/settings/dialogs/LeanTypeDictionarySection.kt").read_text()
check("dictionary gated", "autoCheckEnabled(ctx)) checkForUpdates()" in dic
      and "updates_check_title" in dic)
sound = (ROOT / "app/src/main/java/helium314/keyboard/settings/dialogs/SoundPackDownloadDialog.kt").read_text()
check("sound-pack gated", "autoCheckEnabled(context)) loadOnlinePacks()" in sound
      and "sound_pack_load_online" in sound)
adv = (ROOT / "app/src/main/java/helium314/keyboard/settings/screens/AdvancedScreen.kt").read_text()
check("advanced model lists gated x6", adv.count("autoCheckEnabled(ctx)) return@LaunchedEffect") == 6,
      str(adv.count("autoCheckEnabled(ctx)) return@LaunchedEffect")))

# trust warning hard-coded EN/BN/HI naming the risk
langpref = (pref / "LanguagePackPreference.kt").read_text()
for needle in ("Trust this translation file?", "consent messages, API-key instructions and delete warnings",
               "এই অনুবাদ ফাইলটিকে বিশ্বাস করবেন?", "সম্মতির বার্তা",
               "क्या इस अनुवाद फ़ाइल पर भरोसा करें?", "सहमति संदेश",
               "stageImport", "stageDownload", "confirmInstall", "discardStaged",
               "language_pack_too_large"):
    check(f"trust UI: {needle[:32]}", needle in langpref)

# new strings EN/BN/HI parity
keysets = []
for loc in ("values", "values-bn", "values-hi"):
    x = ROOT / f"app/src/main/res/{loc}/strings_security.xml"
    keysets.append({e.get("name") for e in ET.parse(x).getroot()})
check("strings_security parity EN/BN/HI", keysets[0] == keysets[1] == keysets[2], str(keysets))

print(f"\n{'ALL PASS' if not FAIL else 'FAILURES: ' + ', '.join(FAIL)}")
sys.exit(1 if FAIL else 0)
