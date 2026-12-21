#!/usr/bin/env python3
"""Offline-flavour permission gate (security audit 2026-12-21, M1 / queue 7).

The Offline flavour's promise is "Android itself prevents it going
online": app/src/offline/AndroidManifest.xml strips INTERNET and
ACCESS_NETWORK_STATE with tools:node="remove". That is a source-level
guarantee only -- a library manifest merged later, or a flavour wiring
mistake, could silently void it. This gate checks the BUILT APK instead:
it runs `aapt2 dump permissions` and fails if a forbidden permission is
present in the merged manifest.

Usage:
    python3 tools/check_offline_permissions.py <offline.apk> [...]
    python3 tools/check_offline_permissions.py --dump-file dump.txt
    python3 tools/check_offline_permissions.py --aapt2 /path/to/aapt2 <apk>

Exit codes: 0 = clean, 1 = forbidden permission found,
2 = could not check (missing aapt2/APK, unparseable dump, wrong package).
Failing closed on 2 is deliberate: a gate that cannot run must not pass.
"""
import argparse
import os
import re
import shutil
import subprocess
import sys
from pathlib import Path

# Exactly the two permissions the offline manifest strips. INTERNET is
# the load-bearing one; ACCESS_NETWORK_STATE goes with it (it leaks
# connectivity state and has no offline use).
DEFAULT_FORBIDDEN = (
    "android.permission.INTERNET",
    "android.permission.ACCESS_NETWORK_STATE",
)

_PACKAGE_RE = re.compile(r"^package:\s*(\S+)\s*$", re.M)
# aapt2 lines: uses-permission: name='android.permission.INTERNET'
#              uses-permission-sdk-23: name='...' maxSdkVersion='32'
_PERMISSION_RE = re.compile(
    r"^uses-permission(?:-sdk-\d+)?:\s*name='([^']+)'", re.M)


def parse_dump(text):
    """Return (package_or_None, [permission, ...]) from aapt2 output."""
    m = _PACKAGE_RE.search(text)
    return (m.group(1) if m else None), _PERMISSION_RE.findall(text)


def check_dump(text, forbidden=DEFAULT_FORBIDDEN, require_offline=True):
    """Return (ok, problems). Pure function -- mirrored by the tests."""
    package, permissions = parse_dump(text)
    problems = []
    if package is None:
        problems.append("no 'package:' line in aapt2 dump (unparseable?)")
    elif require_offline and ".offline" not in package:
        # Guards against gating the wrong APK (e.g. the standard flavour
        # or a plugin) and reporting a meaningless pass/fail. Offline
        # applicationId is app.typemova.keyboard.offline (+ .debug).
        problems.append(
            f"package {package!r} is not an Offline-flavour package "
            "(no '.offline'); refusing to gate the wrong APK "
            "(pass --allow-any-package to override)")
    for perm in permissions:
        if perm in forbidden:
            problems.append(f"forbidden permission present: {perm}")
    return (not problems), problems


def find_aapt2(explicit=None):
    if explicit:
        return explicit if Path(explicit).is_file() else None
    env = os.environ.get("AAPT2")
    if env and Path(env).is_file():
        return env
    on_path = shutil.which("aapt2")
    if on_path:
        return on_path
    for var in ("ANDROID_HOME", "ANDROID_SDK_ROOT"):
        sdk = os.environ.get(var)
        if not sdk:
            continue
        build_tools = Path(sdk) / "build-tools"
        if build_tools.is_dir():
            versions = sorted(
                (d for d in build_tools.iterdir() if (d / "aapt2").is_file()),
                key=lambda d: d.name)
            if versions:
                return str(versions[-1] / "aapt2")
    return None


def dump_permissions(aapt2, apk):
    proc = subprocess.run([aapt2, "dump", "permissions", str(apk)],
                          capture_output=True, text=True, timeout=120)
    if proc.returncode != 0:
        raise RuntimeError(
            f"aapt2 failed on {apk} (exit {proc.returncode}): "
            f"{proc.stderr.strip()[:400]}")
    return proc.stdout


def main(argv=None):
    ap = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    ap.add_argument("apks", nargs="*", help="Offline APK(s) to check")
    ap.add_argument("--aapt2", help="path to aapt2 (default: $AAPT2, PATH, "
                                    "then $ANDROID_HOME/build-tools/*)")
    ap.add_argument("--dump-file", action="append", default=[],
                    help="check saved `aapt2 dump permissions` output "
                         "instead of an APK (repeatable; for tests)")
    ap.add_argument("--forbid", action="append", default=[],
                    help="extra forbidden permission (repeatable)")
    ap.add_argument("--allow-any-package", action="store_true",
                    help="do not require '.offline' in the package name")
    args = ap.parse_args(argv)

    if not args.apks and not args.dump_file:
        ap.error("give at least one APK or --dump-file")
    forbidden = DEFAULT_FORBIDDEN + tuple(args.forbid)
    require_offline = not args.allow_any_package
    worst = 0

    def report(label, text):
        nonlocal worst
        ok, problems = check_dump(text, forbidden, require_offline)
        package, permissions = parse_dump(text)
        if ok:
            print(f"OK   {label}: package={package} "
                  f"permissions={len(permissions)} forbidden=none")
        else:
            # A forbidden permission is a gate failure (1); anything else
            # (wrong/unparseable APK) means the check itself is invalid (2).
            code = 1 if any(p.startswith("forbidden") for p in problems) else 2
            worst = max(worst, code)
            for p in problems:
                print(f"FAIL {label}: {p}", file=sys.stderr)

    for dump in args.dump_file:
        try:
            report(dump, Path(dump).read_text(encoding="utf-8"))
        except OSError as e:
            print(f"FAIL {dump}: cannot read: {e}", file=sys.stderr)
            worst = max(worst, 2)

    if args.apks:
        aapt2 = find_aapt2(args.aapt2)
        if not aapt2:
            print("FAIL: aapt2 not found (set --aapt2, $AAPT2 or "
                  "$ANDROID_HOME); refusing to pass unchecked",
                  file=sys.stderr)
            return 2
        for apk in args.apks:
            if not Path(apk).is_file():
                print(f"FAIL {apk}: no such file", file=sys.stderr)
                worst = max(worst, 2)
                continue
            try:
                report(apk, dump_permissions(aapt2, apk))
            except (RuntimeError, subprocess.TimeoutExpired) as e:
                print(f"FAIL {apk}: {e}", file=sys.stderr)
                worst = max(worst, 2)
    return worst


if __name__ == "__main__":
    sys.exit(main())
