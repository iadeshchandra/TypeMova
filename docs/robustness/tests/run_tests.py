#!/usr/bin/env python3
"""Batch E robustness mirror.

No JDK in this environment, so this is a source-contract mirror, honestly
labelled: it asserts the guard constants and call-site bounds exist in the
staged Kotlin (so a future edit cannot silently drop them), and simulates
the two bounded algorithms whose behaviour changed (entity overlap cap,
expiry saturation) in Python. The executable behaviour proof is the JUnit
suite (RobustnessGuardTest / RobustnessParsingTest) in CI.
"""
import pathlib
import re
import sys

ROOT = pathlib.Path(__file__).resolve().parents[3]
passed = failed = 0


def check(name, cond):
    global passed, failed
    if cond:
        passed += 1
    else:
        failed += 1
        print("FAIL", name)


def src(rel):
    return (ROOT / rel).read_text()


# --- guard constants present in staged sources ---
contracts = [
    ("app/src/main/java/app/typemova/keyboard/phonetic/PhoneticInputManager.kt",
     ["MAX_ROMAN_CHARS = 96", "memoRoman", "getOrNull"]),
    ("app/src/main/java/app/typemova/keyboard/phonetic/PhoneticEngine.kt",
     ["MAX_BUFFER_CHARS = 128", "consonantValues", 'signs["ng"]']),
    ("app/src/main/java/app/typemova/keyboard/clipboard/ClipClassifier.kt",
     ["MAX_CLASSIFY_CHARS = 4096", "MAX_ENTITY_SCAN_CHARS = 16384", "MAX_ENTITIES = 64"]),
    ("app/src/main/java/app/typemova/keyboard/clipboard/SnippetSearch.kt",
     ["MAX_BODY_SCAN_CHARS = 4096"]),
    ("app/src/main/java/app/typemova/keyboard/clipboard/SmartClipPolicy.kt",
     ["saturatingAdd"]),
    ("app/src/main/java/app/typemova/keyboard/writing/RuleBasedFixer.kt",
     ["MAX_CHARS = 20_000"]),
    ("app/src/main/java/app/typemova/keyboard/writing/WritingResponseParser.kt",
     ["MAX_RAW_CHARS = 200_000", '"too-large"']),
    ("app/src/main/java/app/typemova/keyboard/writing/WritingDiff.kt",
     ["MAX_SUMMARY_CHARS = 512"]),
    ("app/src/main/java/app/typemova/keyboard/writing/WritingPrivacyGuard.kt",
     ["MAX_SCAN_CHARS = 8192"]),
    ("plugin/app/src/main/java/app/typemova/keyboard/gif/SafeDownload.kt",
     ["MAX_MEDIA_BYTES", "MAX_THUMB_BYTES", 'url.protocol != "https"']),
    ("plugin/app/src/main/java/app/typemova/keyboard/gif/GifEngineService.kt",
     ["callerAllowed", "SIGNATURE_MATCH", "SafeDownload.downloadToFile"]),
    ("plugin/app/src/main/java/app/typemova/keyboard/gif/ThumbProvider.kt",
     ["callingPackage", "SafeDownload.isAllowedUrl"]),
    ("plugin/app/src/main/java/app/typemova/keyboard/gif/ProviderParsing.kt",
     ["MAX_ITEMS = 100", "saneUrl", "saneDim"]),
    ("app/src/main/java/helium314/keyboard/latin/suggestions/SuggestionStripView.kt",
     ["LAYOUT_DIRECTION_RTL", "isRtlLanguage -> LAYOUT_DIRECTION_RTL"]),
    ("app/src/main/java/helium314/keyboard/keyboard/clipboard/ClipboardAdapter.kt",
     ["clipAccessibilityLabel", "clipboard_a11y_otp_clip", "getOrNull(position)"]),
    ("app/src/main/java/helium314/keyboard/keyboard/clipboard/ClipboardHistoryView.kt",
     ["configureChip", "48 * density", "setChipSelected"]),
    ("app/src/main/java/app/typemova/keyboard/writing/WritingPreviewStripView.kt",
     ["dp(48)", "MAX_PREVIEW_CHARS = 4000", "ACCESSIBILITY_LIVE_REGION_POLITE"]),
]
for rel, needles in contracts:
    text = src(rel)
    for needle in needles:
        check(f"{rel} contains {needle!r}", needle in text)

# No unbounded readBytes left in the plugin download paths.
for rel in ["plugin/app/src/main/java/app/typemova/keyboard/gif/GifEngineService.kt",
            "plugin/app/src/main/java/app/typemova/keyboard/gif/ThumbProvider.kt",
            "plugin/app/src/main/java/app/typemova/keyboard/gif/ProviderClients.kt"]:
    check(f"{rel} has no readBytes/readText", "readBytes()" not in src(rel)
          and "readText()" not in src(rel))

# --- algorithm simulation: linear entity overlap with cap ---
def kept_entities(found, cap=64):
    kept = []
    for start, end in sorted(found):
        if not kept or start >= kept[-1][1]:
            kept.append((start, end))
            if len(kept) >= cap:
                break
    return kept

found = [(i * 10, i * 10 + 5) for i in range(500)] + [(3, 100)]
kept = kept_entities(found)
check("entity cap", len(kept) == 64)
check("entity non-overlap", all(kept[i][0] >= kept[i - 1][1] for i in range(1, len(kept))))

# --- algorithm simulation: saturating expiry add ---
LONG_MAX = 2**63 - 1
def saturating_add(a, b):
    if b > 0 and a > LONG_MAX - b:
        return LONG_MAX
    return a + b

check("expiry saturates", saturating_add(LONG_MAX - 10, 300_000) == LONG_MAX)
check("expiry normal", saturating_add(1_000, 300_000) == 301_000)

# --- URL allowlist simulation (mirrors SafeDownload.isAllowedUrl) ---
def allowed(raw):
    m = re.match(r"^(https?)://([^/]+)", raw)
    if not m or m.group(1) != "https":
        return False
    host = m.group(2).lower()
    if host in ("localhost", "::1") or host.endswith(".local"):
        return False
    parts = host.split(".")
    if len(parts) == 4 and all(p.isdigit() and 0 <= int(p) <= 255 for p in parts):
        a, b = int(parts[0]), int(parts[1])
        if a in (0, 10, 127) or (a == 172 and 16 <= b <= 31) \
                or (a == 192 and b == 168) or (a == 169 and b == 254):
            return False
    return True

for url, want in [
    ("https://media.giphy.com/x.gif", True),
    ("http://media.giphy.com/x.gif", False),
    ("file:///etc/passwd", False),
    ("https://127.0.0.1/x", False),
    ("https://192.168.1.1/x", False),
    ("https://172.31.0.1/x", False),
    ("https://172.32.0.1/x", True),
    ("https://localhost/x", False),
]:
    check(f"url {url}", allowed(url) == want)

print(f"PASS {passed}  FAIL {failed}  TOTAL {passed + failed}")
sys.exit(1 if failed else 0)
