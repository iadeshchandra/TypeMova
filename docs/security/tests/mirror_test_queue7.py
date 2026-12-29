#!/usr/bin/env python3
"""Queue-7 mirror tests (release signing hygiene, Offline permission
gate, trust-list cleanup proposal).

Exercises tools/check_offline_permissions.py on synthetic aapt2 dumps in
the real output format, and statically checks the three Gradle signing
blocks for parity, the proposed workflows for fail-if-secret-missing +
the Offline gate, and the trust doc/audit for the no-removal-yet
position. Real-number grounding: minSdk and permission counts are read
from the actual repo files, so drift fails here.

Run: python3 docs/security/tests/mirror_test_queue7.py
"""
import importlib.util
import re
import subprocess
import sys
import tempfile
from pathlib import Path

ROOT = Path(__file__).resolve().parents[3]
FAIL = []


def check(name, cond, detail=""):
    print(("PASS " if cond else "FAIL ") + name + (f"  {detail}" if detail else ""))
    if not cond:
        FAIL.append(name)


def read(rel):
    p = ROOT / rel
    return p.read_text() if p.is_file() else ""


# ---------- permission gate logic (synthetic aapt2 dumps, real format) ----------
spec = importlib.util.spec_from_file_location(
    "check_offline_permissions", ROOT / "tools/check_offline_permissions.py")
gate = importlib.util.module_from_spec(spec)
spec.loader.exec_module(gate)

CLEAN = """package: app.typemova.keyboard.offline
uses-permission: name='android.permission.VIBRATE'
uses-permission: name='android.permission.RECORD_AUDIO'
uses-permission-sdk-23: name='android.permission.READ_EXTERNAL_STORAGE' maxSdkVersion='32'
"""
DIRTY = CLEAN + "uses-permission: name='android.permission.INTERNET'\n"
DIRTY_NETSTATE = CLEAN + \
    "uses-permission: name='android.permission.ACCESS_NETWORK_STATE'\n"
STANDARD = CLEAN.replace(".offline", "") + \
    "uses-permission: name='android.permission.INTERNET'\n"

ok, probs = gate.check_dump(CLEAN)
check("clean offline dump passes", ok and probs == [], str(probs))
pkg, perms = gate.parse_dump(CLEAN)
check("parse package+perms", pkg == "app.typemova.keyboard.offline"
      and len(perms) == 3, f"{pkg} {perms}")
ok, probs = gate.check_dump(DIRTY)
check("INTERNET fails", not ok and any("INTERNET" in p for p in probs), str(probs))
ok, probs = gate.check_dump(DIRTY_NETSTATE)
check("ACCESS_NETWORK_STATE fails", not ok
      and any("ACCESS_NETWORK_STATE" in p for p in probs), str(probs))
ok, probs = gate.check_dump(
    CLEAN + "uses-permission-sdk-23: "
            "name='android.permission.INTERNET'\n")
check("sdk-23 INTERNET fails", not ok
      and any("INTERNET" in p for p in probs), str(probs))
ok, probs = gate.check_dump(
    CLEAN + "uses-permission-sdk-23: "
            "name='android.permission.ACCESS_NETWORK_STATE'\n")
check("sdk-23 ACCESS_NETWORK_STATE fails", not ok
      and any("ACCESS_NETWORK_STATE" in p for p in probs), str(probs))
ok, probs = gate.check_dump(STANDARD)
check("standard APK refused (wrong package + INTERNET)", not ok
      and len(probs) == 2, str(probs))
ok, probs = gate.check_dump("garbage\n")
check("unparseable dump fails closed", not ok, str(probs))
ok, probs = gate.check_dump(CLEAN.replace(".offline", ".offline.debug"))
check("offline.debug package accepted", ok, str(probs))
ok, probs = gate.check_dump(
    CLEAN + "uses-permission: name='android.permission.CAMERA'\n",
    forbidden=gate.DEFAULT_FORBIDDEN + ("android.permission.CAMERA",))
check("extra --forbid honoured", not ok, str(probs))

# CLI exit codes via --dump-file (0 clean / 1 forbidden / 2 invalid)
with tempfile.TemporaryDirectory() as td:
    for name, text, want in [("clean", CLEAN, 0), ("dirty", DIRTY, 1),
                             ("wrong", STANDARD.replace(
                                 "uses-permission: name='android.permission.INTERNET'\n",
                                 ""), 2)]:
        f = Path(td) / f"{name}.txt"
        f.write_text(text)
        rc = subprocess.run(
            [sys.executable, str(ROOT / "tools/check_offline_permissions.py"),
             "--dump-file", str(f)], capture_output=True, text=True).returncode
        check(f"CLI exit {name}={want}", rc == want, f"got {rc}")
    rc = subprocess.run(
        [sys.executable, str(ROOT / "tools/check_offline_permissions.py"),
         str(Path(td) / "nope.apk")], capture_output=True, text=True).returncode
    check("CLI missing APK fails closed (2)", rc == 2, f"got {rc}")

# real-number grounding: offline manifest strips exactly the gate defaults
offline_manifest = read("app/src/offline/AndroidManifest.xml")
if offline_manifest:
    stripped = re.findall(
        r'uses-permission android:name="([^"]+)" tools:node="remove"',
        offline_manifest)
    stripped_sdk23 = re.findall(
        r'uses-permission-sdk-23 android:name="([^"]+)" '
        r'tools:node="remove"',
        offline_manifest)
    check("gate defaults == offline manifest removals",
          tuple(stripped) == gate.DEFAULT_FORBIDDEN, str(stripped))
    # Merger matches removals by element name: the sdk-23 form needs its
    # own removal lines or a library using that form survives the strip.
    check("gate defaults == offline manifest sdk-23 removals",
          tuple(stripped_sdk23) == gate.DEFAULT_FORBIDDEN,
          str(stripped_sdk23))
else:
    print("SKIP offline manifest check (not reachable from staged tree)")

# ---------- signing parity across app / plugin / ai-plugin ----------
gradles = {rel: read(rel) for rel in (
    "app/build.gradle.kts", "plugin/app/build.gradle.kts",
    "ai-plugin/app/build.gradle.kts")}
for rel, text in gradles.items():
    check(f"{rel} present", bool(text))
    for needle in ("TYPEMOVA_KEYSTORE_FILE", "TYPEMOVA_KEYSTORE_PASSWORD",
                   "TYPEMOVA_KEY_ALIAS", "TYPEMOVA_KEY_PASSWORD",
                   "hasReleaseSigning", "Partial release signing config",
                   "enableV1Signing = true", "enableV2Signing = true",
                   "enableV3Signing = true", "enableV4Signing = false",
                   'signingConfig = signingConfigs.getByName("release")'):
        check(f"{rel} has {needle[:38]}", needle in text)
    # No RELEASE credential literal: release passwords/alias only ever
    # come from vars (asserted below). The one allowed literal pair is
    # the pinned PUBLIC debug key (committed debug.keystore, password
    # "android", alias androiddebugkey) that signs test APKs only; it
    # is not a secret and must never sign a release. Run #14 of the
    # offline gate failed here when the easy-test debug signing landed
    # without narrowing this check (offline-gate fix 2026-12-30).
    literals = re.findall(
        r'(storePassword|keyPassword)\s*=\s*"([^"]*)"', text)
    check(f"{rel} no hard-coded release password",
          len(literals) == 2
          and all(value == "android" for _name, value in literals),
          str(literals))
    check(f"{rel} pinned public debug key only",
          ('storeFile = rootProject.file("debug.keystore")' in text
           or 'storeFile = rootProject.file("../debug.keystore")' in text)
          and 'keyAlias = "androiddebugkey"' in text)
    check(f"{rel} release passwords from vars",
          "storePassword = releaseStorePassword" in text
          and "keyPassword = releaseKeyPassword" in text
          and "keyAlias = releaseKeyAlias" in text)
    m = re.search(r"minSdk = (\d+)", text)
    check(f"{rel} minSdk 23 (V1 justification holds)",
          m is not None and m.group(1) == "23", m.group(0) if m else "none")

# the credential-resolution block must be byte-identical in all three
def block(text):
    a = text.index("// Release signing (security queue 7)")
    b = text.index("\nandroid {", a)
    return text[a:b]
blocks = [block(t) for t in gradles.values()]
check("signing block identical x3", blocks[0] == blocks[1] == blocks[2],
      f"lens {[len(b) for b in blocks]}")

# ---------- proposed workflows ----------
release_wf = read("docs/release/build-release-apk.yml.proposed")
check("release workflow proposed present", bool(release_wf))
for secret in ("RELEASE_KEYSTORE", "RELEASE_KEY_ALIAS",
               "RELEASE_KEY_PASSWORD", "RELEASE_STORE_PASSWORD"):
    check(f"release wf fails if {secret} missing",
          secret in release_wf and "Refusing to build an unsigned release"
          in release_wf)
check("release wf no silent-skip condition",
      "if: ${{ env.RELEASE_KEYSTORE" not in release_wf)
check("release wf apksigner verify", "apksigner\" verify" in release_wf)
check("release wf offline gate",
      "check_offline_permissions.py" in release_wf)

gate_wf = read("docs/release/offline-permission-gate.yml.proposed")
check("offline gate workflow proposed present", bool(gate_wf))
check("gate wf builds offline + dumps + gates",
      "assembleOfflineDebug" in gate_wf
      and "aapt2\" dump permissions" in gate_wf
      and "check_offline_permissions.py" in gate_wf)
check("gate wf needs no secrets", "secrets." not in gate_wf)

# ---------- trust doc + audit ----------
trust = read("docs/security/TRUST-LIST-CLEANUP.md")
check("trust doc present", bool(trust))
for needle in ("ac7360ae", "ca2d7663", "01cfc721", "963156a0",
               "6479a4c6", "c537f494", "No certificate is removed",
               "additive", "minSdk"):
    check(f"trust doc covers {needle}", needle.lower() in trust.lower())
audit = read("docs/security/SECURITY-AUDIT-2026-12-21.md")
check("audit present, no conflict markers",
      bool(audit) and "<<<<<<<" not in audit and "|||||||" not in audit
      and "\n=======\n" not in audit)
check("audit queue 7 staged noted", "QUEUE 7 STAGED" in audit)

print(f"\n{'ALL PASS' if not FAIL else 'FAILURES: ' + ', '.join(FAIL)}")
sys.exit(1 if FAIL else 0)
