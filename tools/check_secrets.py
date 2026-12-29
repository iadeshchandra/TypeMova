#!/usr/bin/env python3
"""Scan tracked files for credential patterns. Values are never printed.
Exit 1 on a hit outside the allowlist (pref-key names, test fixtures)."""
import re, subprocess, sys
PATS = {
 "AWS key id": r"AKIA[0-9A-Z]{16}",
 "Google API key": r"AIza[0-9A-Za-z_-]{35}",
 "GitHub token": r"gh[pousr]_[A-Za-z0-9]{36,}",
 "OpenAI-style key": r"sk-[A-Za-z0-9]{20,}",
 "Groq key": r"gsk_[A-Za-z0-9]{20,}",
 "private key block": r"-----BEGIN (RSA |EC |OPENSSH )?PRIVATE KEY-----",
 "firebase service account": r'"type"\s*:\s*"service_account"',
}
ALLOW = ("tests/", "test/", "Test.kt", "check_secrets.py")
files = subprocess.check_output(["git", "ls-files"], text=True).splitlines()
bad = 0
for f in files:
    if any(a in f for a in ALLOW):
        continue
    try:
        s = open(f, errors="ignore").read()
    except OSError:
        continue
    for name, p in PATS.items():
        for m in re.finditer(p, s):
            print(f"{name}: {f}:{s[:m.start()].count(chr(10))+1}")
            bad += 1
keystores = [f for f in files if f.endswith((".jks", ".p12", ".pem", ".key"))]
keystores += [f for f in files if f.endswith(".keystore") and f != "debug.keystore"]
for f in keystores:
    print(f"keystore tracked (only public debug.keystore allowed): {f}")
    bad += 1
print("FAIL" if bad else "OK: no credential patterns in tracked files")
sys.exit(1 if bad else 0)
