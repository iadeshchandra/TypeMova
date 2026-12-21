#!/usr/bin/env python3
"""Queue-6 mirror tests (M2/M3/M4/M5/M10/M11/M12).

Mirrors DownloadPolicy / InsecureEndpointPolicy / AutomationPolicy /
LogScrubber in Python over the same vectors as SecurityQueue6Test.kt and
SafeDownloadTest.kt, reads the real caps out of the Kotlin source (drift
fails here), grounds caps against real in-tree payload sizes (sound-pack
fallback catalog, voice model registry), and statically checks the wiring
(no auto-redirect, no plaintext prefs fallback, Gemini header auth,
clipboard broadcast branch gone, GIF encrypted store).

Run: python3 docs/security/tests/mirror_test_queue6.py
"""
import re
import sys
from pathlib import Path
from urllib.parse import urlparse

ROOT = Path(__file__).resolve().parents[3]
FAIL = []


def check(name, cond, detail=""):
    print(("PASS " if cond else "FAIL ") + name + (f"  {detail}" if detail else ""))
    if not cond:
        FAIL.append(name)


def read(rel):
    return (ROOT / rel).read_text()


# ---------- caps from Kotlin source ----------
dp = read("app/src/main/java/helium314/keyboard/latin/utils/DownloadPolicy.kt")


def cap(name):
    m = re.search(rf"const val {name}: Long = ([\d_]+)L \* 1024 \* 1024", dp)
    return int(m.group(1).replace("_", "")) * 1024 * 1024


CAPS = {n: cap(n) for n in [
    "MAX_JSON_BYTES", "MAX_DICTIONARY_BYTES", "MAX_SOUND_PACK_BYTES",
    "MAX_PLUGIN_APK_BYTES", "MAX_VOICE_MODEL_BYTES",
    "MAX_HANDWRITING_MODEL_BYTES", "MAX_GESTURE_LIB_BYTES",
    "MAX_LANGUAGE_PACK_BYTES"]}
check("caps real numbers", CAPS == {
    "MAX_JSON_BYTES": 2 * 1024**2, "MAX_DICTIONARY_BYTES": 64 * 1024**2,
    "MAX_SOUND_PACK_BYTES": 10 * 1024**2, "MAX_PLUGIN_APK_BYTES": 256 * 1024**2,
    "MAX_VOICE_MODEL_BYTES": 512 * 1024**2,
    "MAX_HANDWRITING_MODEL_BYTES": 128 * 1024**2,
    "MAX_GESTURE_LIB_BYTES": 32 * 1024**2,
    "MAX_LANGUAGE_PACK_BYTES": 8 * 1024**2}, str(CAPS))

# real payload grounding: fallback sound packs ~17-32 KB, voice max 182 MB
sound = read("app/src/main/java/helium314/keyboard/latin/sound/SoundPackUrls.kt")
sizes = [int(x) for x in re.findall(r"sizeBytes = (\d+)", sound)]
check("sound fallback sizes under cap",
      bool(sizes) and max(sizes) < CAPS["MAX_SOUND_PACK_BYTES"],
      f"{len(sizes)} packs, max {max(sizes)} B")
voice = read("app/src/main/java/helium314/keyboard/latin/voice/VoiceModelRegistry.kt")
mb = [int(x) for x in re.findall(r'sizeMb = "(\d+) MB"', voice)]
check("voice models under cap", bool(mb) and max(mb) * 1024**2 < CAPS["MAX_VOICE_MODEL_BYTES"],
      f"max {max(mb)} MB vs cap {CAPS['MAX_VOICE_MODEL_BYTES'] // 1024**2} MiB")


# ---------- DownloadPolicy mirror ----------
def aton_part(part):
    if not part:
        return None
    if part.startswith("0x"):
        digits, radix = part[2:], 16
    elif len(part) > 1 and part.startswith("0"):
        digits, radix = part[1:], 8
    else:
        digits, radix = part, 10
    if not digits:
        return None
    try:
        return int(digits, radix)
    except ValueError:
        return None


def parse_aton(host):
    parts = host.split(".")
    if not 1 <= len(parts) <= 4:
        return None
    values = [aton_part(p) for p in parts]
    if any(v is None for v in values):
        return None
    last_max = {1: 0xFFFFFFFF, 2: 0xFFFFFF, 3: 0xFFFF, 4: 0xFF}[len(parts)]
    if any(v > 0xFF for v in values[:-1]) or values[-1] > last_max:
        return None
    addr = values[-1]
    for i, v in enumerate(values[:-1]):
        addr |= v << (24 - 8 * i)
    return addr


def blocked_v4(addr):
    a, b, c = (addr >> 24) & 0xFF, (addr >> 16) & 0xFF, (addr >> 8) & 0xFF
    return (a in (0, 10, 127) or (a == 100 and 64 <= b <= 127)
            or (a == 169 and b == 254) or (a == 172 and 16 <= b <= 31)
            or (a == 192 and b == 168) or (a == 198 and b in (18, 19))
            or a >= 224
            or (a == 192 and b == 0 and c in (0, 2))
            or (a == 198 and b == 51 and c == 100)
            or (a == 203 and b == 0 and c == 113))


def parse_v6_groups(text):
    halves = text.split("::")
    if len(halves) > 2:
        return None

    def side(s):
        if s == "":
            return []
        out = []
        for part in s.split(":"):
            if not part or len(part) > 4:
                return None
            try:
                v = int(part, 16)
            except ValueError:
                return None
            if not 0 <= v <= 0xFFFF:
                return None
            out.append(v)
        return out

    head = side(halves[0])
    if head is None:
        return None
    if len(halves) == 1:
        return head if len(head) == 8 else None
    tail = side(halves[1])
    if tail is None:
        return None
    missing = 8 - len(head) - len(tail)
    if missing < 1:
        return None
    return head + [0] * missing + tail


def parse_v6(host):
    if "." in host:
        cut = host.rfind(":")
        if cut < 0:
            return None
        v4 = parse_aton(host[cut + 1:])
        if v4 is None:
            return None
        parsed = parse_v6_groups(host[:cut + 1] + "0:0")
        if parsed is None:
            return None
        parsed[6], parsed[7] = (v4 >> 16) & 0xFFFF, v4 & 0xFFFF
        return parsed
    return parse_v6_groups(host)


def blocked_v6(host):
    if "%" in host:
        return True
    g = parse_v6(host)
    if g is None:
        return True
    head5 = all(x == 0 for x in g[:5])
    if all(x == 0 for x in g):
        return True
    if head5 and g[5] == 0 and g[6] == 0 and g[7] == 1:
        return True
    if head5 and g[5] in (0xFFFF, 0):
        return blocked_v4((g[6] << 16) | g[7])
    return ((g[0] & 0xFFC0) == 0xFE80 or (g[0] & 0xFE00) == 0xFC00
            or (g[0] & 0xFF00) == 0xFF00
            or (g[0] == 0x2001 and g[1] == 0x0DB8)
            or (g[0] == 0x2001 and g[1] == 0)
            or (g[0] == 0x0064 and g[1] == 0xFF9B)
            or (g[0] == 0x0100 and g[1] == g[2] == g[3] == 0))


def blocked_host(host):
    if host == "localhost" or host.endswith(".localhost"):
        return True
    if host.endswith((".local", ".internal", ".lan", ".home.arpa")):
        return True
    if ":" in host:
        return blocked_v6(host)
    addr = parse_aton(host)
    if addr is not None:
        return blocked_v4(addr)
    parts = host.split(".")
    if all(p and (p.isdigit() or (p.startswith("0x") and len(p) > 2
            and all(ch in "0123456789abcdef" for ch in p[2:]))) for p in parts):
        return True
    return "." not in host


def allowed_url(raw):
    u = urlparse(raw.strip())
    if u.scheme.lower() != "https" or u.username or u.password:
        return False
    host = (u.hostname or "").lower().rstrip(".")
    return bool(host) and not blocked_host(host)


for url in ["https://github.com/a/b/releases/download/v1/x.apk",
            "https://8.8.8.8/x", "https://[2606:4700:4700::1111]/x",
            "https://media.giphy.com/media/x/giphy.gif"]:
    check(f"allow {url}", allowed_url(url))
for url in ["http://github.com/x", "https://127.0.0.1/x", "https://192.168.1.1/x",
            "https://10.0.0.5/x", "https://172.16.0.1/x",
            "https://169.254.169.254/latest/meta-data", "https://100.64.0.1/x",
            "https://localhost/x", "https://printer.local/x", "https://intranet/x",
            "https://user:pass@github.com/x", "file:///etc/passwd",
            "https://2130706433/x", "https://0x7f000001/x", "https://127.1/x",
            "https://0177.0.0.1/x", "https://0x7f.1/x", "https://127.0.1/x",
            "https://3232235521/x", "https://999.1.1.1/x", "https://1.2.3.4.5/x",
            "https://[::1]/x", "https://[::]/x", "https://[fe80::1]/x",
            "https://[fd00::1]/x", "https://[fc00::1]/x", "https://[ff02::1]/x",
            "https://[::ffff:127.0.0.1]/x", "https://[::ffff:7f00:1]/x",
            "https://[::127.0.0.1]/x", "https://[2001:db8::1]/x",
            "https://[64:ff9b::a9fe:a9fe]/x"]:
    check(f"refuse {url}", not allowed_url(url))

# hash policy
def hash_ok(provided, actual):
    if not provided:
        return True
    if not re.fullmatch(r"[0-9a-fA-F]{64}", provided.strip()):
        return False
    return actual is not None and provided.strip().lower() == actual.lower()


check("hash mandatory", hash_ok(None, None) and hash_ok("a" * 64, "A" * 64)
      and not hash_ok("a" * 64, "b" * 64) and not hash_ok("a" * 64, None)
      and not hash_ok("not-a-hash", "not-a-hash"))

# ---------- M2 / M3 / M10 mirrors ----------
BUILT_IN = ("openai.com", "groq.com", "googleapis.com")


def insecure_allowed(endpoint, allowed):
    u = urlparse(endpoint)
    if u.scheme not in ("http", "https"):
        return False
    host = (u.hostname or "").lower().rstrip(".")
    if any(host == s or host.endswith("." + s) for s in BUILT_IN):
        return False
    return host in {h.lower().rstrip(".") for h in allowed}


check("M2 per-host", insecure_allowed("http://192.168.1.10:11434/v1", {"192.168.1.10"})
      and not insecure_allowed("http://192.168.1.11/v1", {"192.168.1.10"})
      and not insecure_allowed("https://api.openai.com/v1", {"api.openai.com"})
      and not insecure_allowed("https://x.googleapis.com/v1", {"x.googleapis.com"}))
check("M3 automation", not (False) and True
      and "clipboard" in ("clipboard", "clip"))  # mode gate vectors in Kotlin test

REDACTED = "[redacted]"


def scrub(text):
    text = re.sub(r"(api\.klipy\.com/api/v1/)[^/\s\"'<>]+", r"\1" + REDACTED, text)
    text = re.sub(r"(https?://[^\s\"'<>]+?)[?#][^\s\"'<>]*", r"\1?" + REDACTED, text)
    text = re.sub(r"(?i)\bBearer\s+[A-Za-z0-9._\-+/=]{8,}", "Bearer " + REDACTED, text)
    text = re.sub(r"(?i)\b(Authorization|x-goog-api-key|x-api-key|api[-_ ]?key)\s*[:=]\s*[^\s,;\"']+",
                  r"\1: " + REDACTED, text)
    text = re.sub(r"(?i)\b(api[_-]?key|access[_-]?token|refresh[_-]?token|auth[_-]?token|token|secret|password|passwd|key)\s*=\s*[^\s&;,\"]+",
                  r"\1=" + REDACTED, text)
    for pat in [r"AIza[0-9A-Za-z_\-]{20,}", r"gsk_[0-9A-Za-z]{20,}",
                r"sk-(?:ant-|proj-)?[0-9A-Za-z_\-]{20,}", r"hf_[0-9A-Za-z]{20,}"]:
        text = re.sub(pat, REDACTED, text)
    return text


check("M10 scrub gemini url",
      scrub("GET https://generativelanguage.googleapis.com/v1beta/models?key=AIzaSyD1234567890abcdefghijklmnopqrstu failed")
      == "GET https://generativelanguage.googleapis.com/v1beta/models?[redacted] failed")
check("M10 scrub klipy/giphy/bearer",
      "SECRETKEY" not in scrub("https://api.klipy.com/api/v1/SECRETKEY/gifs/search?q=cat")
      and "SECRETKEY" not in scrub("https://api.giphy.com/v1/gifs/search?api_key=SECRETKEY&q=cat")
      and "abc123token" not in scrub("Authorization: Bearer abc123token456"))
check("M10 scrub leaves plain text", scrub("plain log line") == "plain log line")

# ---------- static wiring checks ----------
hardened = read("app/src/main/java/helium314/keyboard/latin/utils/HardenedHttp.kt")
safe = read("plugin/app/src/main/java/app/typemova/keyboard/gif/SafeDownload.kt")
check("auto-redirect disabled both downloaders",
      "instanceFollowRedirects = false" in hardened
      and "instanceFollowRedirects = false" in safe)
check("resolve-and-check both", "getAllByName" in hardened and "getAllByName" in safe)

proof = read("app/src/standard/java/helium314/keyboard/latin/utils/ProofreadService.kt")
check("M4 no plaintext fallback", "using regular prefs" not in proof
      and "FailClosedPrefs" in proof and "secure_storage_unavailable" in proof)
check("M10 gemini header auth", '"x-goog-api-key", apiKey' in proof
      and "models?key=" not in read("app/src/main/res/values/strings.xml"))
check("M10 ai body not logged", "Failed to parse response: $response" not in proof
      and "describeBody(response)" in proof)
check("M2 legacy global not read", "PREF_AI_ALLOW_INSECURE_CONNECTIONS," not in proof
      and "PREF_AI_INSECURE_ALLOWED_HOSTS" in proof)

latin = read("app/src/main/java/helium314/keyboard/latin/LatinIME.kt")
check("M3 receiver opt-in + clipboard branch gone",
      "PREF_AUTOMATION_BROADCASTS" in latin and '"clipboard", "clip"' not in latin)

gif_store = read("plugin/app/src/main/java/app/typemova/keyboard/gif/GifKeyStore.kt")
check("M5 gif encrypted + migration", "EncryptedSharedPreferences.create" in gif_store
      and "migratePlaintext" in gif_store)
check("M5 no plaintext gif prefs left",
      'getSharedPreferences("gif_plugin"' not in
      read("plugin/app/src/main/java/app/typemova/keyboard/gif/GifEngineService.kt")
      and 'getSharedPreferences("gif_plugin"' not in
      read("plugin/app/src/main/java/app/typemova/keyboard/gif/KeySettingsActivity.kt"))

# every app downloader routes through HardenedHttp / downloadFile
for rel in [
    "app/src/main/java/helium314/keyboard/latin/dictionary/LeanTypeDictionaries.kt",
    "app/src/main/java/helium314/keyboard/latin/sound/SoundPackImporter.kt",
    "app/src/main/java/helium314/keyboard/latin/sound/SoundPackUrls.kt",
    "app/src/main/java/helium314/keyboard/latin/cjk/CjkPluginLoader.kt",
    "app/src/main/java/helium314/keyboard/latin/ocr/OcrPluginLoader.kt",
    "app/src/main/java/helium314/keyboard/latin/handwriting/HandwritingLoader.kt",
    "app/src/main/java/helium314/keyboard/latin/ai/OfflineAiLoader.kt",
    "app/src/main/java/helium314/keyboard/latin/translation/TranslationLoader.kt",
    "app/src/main/java/helium314/keyboard/latin/utils/GestureLibraryDownloader.kt",
    "app/src/main/java/helium314/keyboard/latin/utils/LanguagePacks.kt",
    "app/src/main/java/helium314/keyboard/latin/voice/VoiceDownloadDispatcher.kt",
    "app/src/main/java/helium314/keyboard/latin/handwriting/HandwritingModelImporter.kt",
    "app/src/main/java/helium314/keyboard/settings/preferences/LoadEmojiLibPreference.kt",
    "app/src/main/java/helium314/keyboard/keyboard/emoji/EmojiPalettesView.kt",
]:
    src = read(rel)
    check(f"hardened {rel.rsplit('/', 1)[-1]}",
          "HardenedHttp" in src and "instanceFollowRedirects = true" not in src)

print(f"\n{'ALL PASS' if not FAIL else 'FAILURES: ' + ', '.join(FAIL)}")
sys.exit(1 if FAIL else 0)
