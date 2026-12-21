#!/usr/bin/env python3
"""Queue-5 mirror tests (audit M6/M7/M8/M9).

Mirrors SmartClipPolicy.shouldStore (production capture gate incl.
embedded OTP + sensitive images), dismissedHash, and
nextSweepDelayMillis in Python, plus static checks that the staged
Kotlin actually wires them in: shouldStore called from the capture
path, dismissed clip stored hash-only, key fields masked, and
FLAG_SECURE / SecureFlagPolicy.SecureOn on key + passphrase windows.

Run: python3 docs/security/tests/mirror_test_queue5.py
"""
import hashlib
import re
import sys
import xml.etree.ElementTree as ET
from pathlib import Path

ROOT = Path(__file__).resolve().parents[3]
FAIL = []


def check(name, cond, detail=""):
    print(("PASS " if cond else "FAIL ") + name + (f"  {detail}" if detail else ""))
    if not cond:
        FAIL.append(name)


# ---------- mirror of ClipClassifier.extractOtp / classify(OTP part) ----------
OTP_STANDALONE = re.compile(r"^\d{4,8}$")
OTP_KEYWORDS = re.compile(r"\b(otp|code|verification|verify|pin|passcode|one[- ]?time|2fa|auth)\b", re.I)
OTP_CANDIDATE = re.compile(r"(?<!\d)\d{4,8}(?!\d)")
MAX_CLASSIFY_CHARS = 4096


def extract_otp(text):
    t = text.strip()[:MAX_CLASSIFY_CHARS]
    if OTP_STANDALONE.match(t):
        return t
    if not OTP_KEYWORDS.search(t):
        return None
    for m in OTP_CANDIDATE.finditer(t):
        window = t[max(0, m.start() - 40): m.end() + 20]
        if OTP_KEYWORDS.search(window):
            return m.group(0)
    return None


def is_otp(text):
    return extract_otp(text) is not None


# ---------- mirror of SmartClipPolicy.shouldStore ----------
def should_store(sensitive, text, incognito=False, from_password=False,
                 store_otp=False, has_image=False, skip_sensitive=True):
    if incognito or from_password:
        return False
    if not text.strip() and not has_image:
        return False
    if skip_sensitive and sensitive:
        return False
    if not has_image and not store_otp and is_otp(text):
        return False
    return True


def capture(sensitive=False, text="hello", incognito=False, has_image=False, skip_on=True):
    """ClipboardHistoryManager.captureAllowed mapping."""
    return should_store(sensitive, text, incognito=incognito,
                        store_otp=not skip_on, has_image=has_image,
                        skip_sensitive=skip_on)


# M7 embedded OTP
check("embedded OTP skipped", capture(text="Your OTP is 483920. Do not share.") is False)
check("embedded code skipped", capture(text="verification code: 9021") is False)
check("bare OTP skipped", capture(text="483920") is False)
check("order number kept", capture(text="Order 483920 shipped yesterday") is True)
check("price kept", capture(text="Price is 1299.50 taka") is True)
check("phone-length kept as non-OTP", capture(text="Call 01712345678 for the code") is True)
check("embedded OTP opt-in kept", capture(text="Your OTP is 483920", skip_on=False) is True)
# M7 image clips
check("sensitive image skipped", capture(sensitive=True, text="", has_image=True) is False)
check("plain image kept", capture(text="", has_image=True) is True)
check("sensitive image opt-in kept",
      capture(sensitive=True, text="", has_image=True, skip_on=False) is True)
# sensitive text / incognito / blank
check("sensitive text skipped", capture(sensitive=True, text="hunter2") is False)
check("sensitive text opt-in kept", capture(sensitive=True, text="hunter2", skip_on=False) is True)
check("incognito never", capture(incognito=True) is False)
check("incognito never even opt-in", capture(incognito=True, skip_on=False) is False)
check("blank never", capture(text="   ") is False)
check("strict defaults", should_store(True, "hello") is False
      and should_store(False, "Your OTP is 483920") is False
      and should_store(False, "hello") is True)

# ---------- mirror of dismissedHash / isDismissed (M8) ----------
def dismissed_hash(text):
    return hashlib.sha256(("typemova-dismissed-v1:" + text).encode()).hexdigest()


check("hash vector 483920",
      dismissed_hash("483920") == "1b8241d994434a19b8edbc92e265c6619adb2bf316dc21d145c54025cc5f6c8d")
check("hash vector hello",
      dismissed_hash("hello") == "8356ca6e7ee63bf2b932c1c947522f9f91256827d6526deeef812dccbe25bd31")
check("hash is 64 hex, no clip inside",
      len(dismissed_hash("483920")) == 64 and "483920" not in dismissed_hash("483920"))

# ---------- mirror of nextSweepDelayMillis (M9) ----------
OTP_EXPIRY = 300_000
SENSITIVE_EXPIRY = 300_000


def expires_at(typ, sensitive, ts, pinned, otp_ms=OTP_EXPIRY):
    if typ == "OTP":
        return ts + otp_ms
    if sensitive:
        return ts + SENSITIVE_EXPIRY
    return None


def next_delay(clips, now, otp_ms=OTP_EXPIRY):
    exps = [e for e in (expires_at(*c, otp_ms) for c in clips) if e is not None]
    if not exps:
        return None
    nxt = min(exps)
    return 0 if nxt <= now else nxt - now


t = 1_000_000
otp = ("OTP", False, t, False)
text = ("TEXT", False, t, True)
check("no timer when nothing expires", next_delay([], t) is None and next_delay([text], t) is None)
check("full 5min delay", next_delay([otp, text], t) == 300_000)
check("1s left", next_delay([otp], t + 299_000) == 1_000)
check("expired -> 0", next_delay([otp], t + 300_000) == 0 and next_delay([otp], t + 999_999) == 0)
check("pinned OTP still timers", next_delay([("OTP", False, t, True)], t) == 300_000)
check("earliest wins", next_delay([("OTP", False, t + 120_000, False), otp], t) == 300_000)
check("1min config", next_delay([otp], t, 60_000) == 60_000)
check("sensitive pinned expires", next_delay([("TEXT", True, t, True)], t) == 300_000)

# ---------- static wiring checks on staged sources ----------
def read(rel):
    p = ROOT / rel
    return p.read_text() if p.is_file() else ""


mgr = read("app/src/main/java/helium314/keyboard/latin/ClipboardHistoryManager.kt")
check("shouldStore called in production capture path",
      "SmartClipPolicy.shouldStore(" in mgr)
check("capture gate used for text+image+screenshot",
      mgr.count("captureAllowed(") >= 4, f"{mgr.count('captureAllowed(')} sites")
check("no standalone-only OTP gate left in capture",
      "isSensitiveForHistory" not in mgr)
check("dismissed clip written hash-only",
      'putString(\n                    "last_dismissed_clipboard_hash"' in mgr
      and 'putString("last_dismissed_clipboard_text"' not in mgr)
check("legacy dismissed plaintext migrated/removed",
      mgr.count('remove("last_dismissed_clipboard_text")') >= 3)
check("screenshot harvest narrowed (no Pictures/DCIM)",
      'contains("Pictures"' not in mgr and 'contains("DCIM"' not in mgr)
check("expiry timer armed", "postDelayed(expirySweepRunnable" in mgr
      and "nextSweepDelayMillis" in mgr)

policy = read("app/src/main/java/app/typemova/keyboard/clipboard/SmartClipPolicy.kt")
check("policy has hash + timer core",
      "fun dismissedHash" in policy and "fun nextSweepDelayMillis" in policy
      and "typemova-dismissed-v1:" in policy)

dialog = read("app/src/main/java/helium314/keyboard/settings/dialogs/TextInputDialog.kt")
check("TextInputDialog secret mode masked+secure+unsaveable",
      "PasswordVisualTransformation()" in dialog
      and "SecureFlagPolicy.SecureOn" in dialog
      and "KeyboardType.Password" in dialog)
adv = read("app/src/main/java/helium314/keyboard/settings/screens/AdvancedScreen.kt")
check("core key dialogs isSecret x3", adv.count("isSecret = true") == 3,
      f"{adv.count('isSecret = true')}")
wiz = read("app/src/main/java/helium314/keyboard/settings/WelcomeWizard.kt")
check("wizard key fields isSecret x3", wiz.count("isSecret = true") == 3,
      f"{wiz.count('isSecret = true')}")
gif = read("app/src/main/java/helium314/keyboard/settings/screens/GifSettingsScreen.kt")
check("GIF key field masked+secure dialog",
      "PasswordVisualTransformation()" in gif and "SecureFlagPolicy.SecureOn" in gif)
backup = read("app/src/main/java/helium314/keyboard/settings/preferences/BackupRestorePreference.kt")
check("passphrase dialog secure + masked",
      "SecureFlagPolicy.SecureOn" in backup and "PasswordVisualTransformation()" in backup)
m = re.search(r"neverRestoredKeys = setOf\((.*?)\n\)", backup, re.S)
check("legacy dismissed text never in backup",
      m is not None and '"last_dismissed_clipboard_text"' in m.group(1))
plugin = read("plugin/app/src/main/java/app/typemova/keyboard/gif/KeySettingsActivity.kt")
check("plugin FLAG_SECURE + password input",
      "FLAG_SECURE" in plugin and "TYPE_TEXT_VARIATION_PASSWORD" in plugin)

# EN/BN/HI strings present and summary updated
for values in ["values", "values-bn", "values-hi"]:
    p = ROOT / f"app/src/main/res/{values}/strings.xml"
    if not p.is_file():
        check(f"{values} strings present", False, "missing")
        continue
    root = ET.parse(p).getroot()
    d = {e.get("name"): "".join(e.itertext()) for e in root if e.tag == "string"}
    check(f"{values} secret_show/hide",
          bool(d.get("secret_show")) and bool(d.get("secret_hide")),
          f"{d.get('secret_show')}/{d.get('secret_hide')}")
    check(f"{values} skip summary mentions 123456 example",
          "123456" in d.get("clipboard_skip_sensitive_summary", ""))

audit = read("docs/security/SECURITY-AUDIT-2026-12-21.md")
check("audit conflict markers fixed",
      "<<<<<<<" not in audit and ">>>>>>>" not in audit and "|||||||" not in audit)

print(f"\n{len(FAIL)} failure(s)" if FAIL else "\nALL PASS")
sys.exit(1 if FAIL else 0)
