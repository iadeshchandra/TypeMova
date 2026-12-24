#!/usr/bin/env bash
# TypeMova Writing — build the Chrome Web Store zip.
# Validates first (manifest, JS syntax, pack JSON, referenced files),
# then zips ONLY what ships: no tests/, tools/, STORE-LISTING.md, dist/.
# Usage: extension/tools/build-zip.sh [output-dir]   (default: extension/dist)
set -euo pipefail

EXT_DIR="$(cd "$(dirname "$0")/.." && pwd)"
OUT_DIR="${1:-$EXT_DIR/dist}"
cd "$EXT_DIR"

fail() { echo "build-zip: $*" >&2; exit 1; }
command -v python3 >/dev/null || fail "python3 required"
command -v node >/dev/null || fail "node required"
command -v zip >/dev/null || fail "zip required"

# 1) Manifest: valid JSON, MV3, version present, description within the
#    132-char store limit, every referenced file exists on disk.
VERSION="$(python3 - <<'PY'
import json, os, sys
m = json.load(open("manifest.json", encoding="utf-8"))
errs = []
if m.get("manifest_version") != 3: errs.append("manifest_version != 3")
if not m.get("version"): errs.append("missing version")
if len(m.get("description", "")) > 132: errs.append("description > 132 chars")
refs = set()
refs.update((m.get("icons") or {}).values())
refs.update(((m.get("action") or {}).get("default_icon") or {}).values())
for key in ("default_popup",):
    v = (m.get("action") or {}).get(key)
    if v: refs.add(v)
if (m.get("background") or {}).get("service_worker"):
    refs.add(m["background"]["service_worker"])
if m.get("options_page"): refs.add(m["options_page"])
if (m.get("side_panel") or {}).get("default_path"):
    refs.add(m["side_panel"]["default_path"])
for war in m.get("web_accessible_resources") or []:
    for r in war.get("resources") or []:
        if "*" not in r: refs.add(r)
for r in sorted(refs):
    if not os.path.isfile(r): errs.append(f"manifest references missing file: {r}")
# All 13 phonetic packs must ship (lazy-loaded, one per language).
packs = ["bangla","hindi","assamese","nepali","marathi","urdu","punjabi",
         "gujarati","tamil","telugu","malayalam","kannada","odia"]
for p in packs:
    if not os.path.isfile(f"packs/{p}.json"): errs.append(f"missing pack: packs/{p}.json")
if errs:
    print("\n".join(errs), file=sys.stderr); sys.exit(1)
print(m["version"])
PY
)" || fail "manifest validation failed (see above)"

# 2) JS syntax for everything that ships.
for f in src/*.js pages/*.js; do
  [ -e "$f" ] || continue
  node --check "$f" || fail "syntax error: $f"
done

# 3) Pack JSON parses and carries the E1 subset shape.
python3 - <<'PY' || fail "pack validation failed (see above)"
import glob, json, sys
for path in sorted(glob.glob("packs/*.json")):
    d = json.load(open(path, encoding="utf-8"))
    for key in ("id", "name", "locale", "dictionary", "aliases", "englishGuard"):
        if key not in d:
            print(f"{path}: missing {key}", file=sys.stderr); sys.exit(1)
    if not d["dictionary"]:
        print(f"{path}: empty dictionary", file=sys.stderr); sys.exit(1)
PY

# 4) No remote code / eval in shipped JS (store remote-code ban).
if grep -rnE '\beval\s*\(|new Function\s*\(' src/ pages/ --include='*.js' >/dev/null; then
  fail "eval/new Function found in shipped JS"
fi

mkdir -p "$OUT_DIR"
ZIP="$OUT_DIR/typemova-writing-$VERSION.zip"
rm -f "$ZIP"
# Ship: manifest, icons, packs, pages, src, README. Exclude dev/store files.
zip -r -X -q "$ZIP" manifest.json icons packs pages src README.md \
  -x '*/.DS_Store' '*.map'
echo "built $ZIP"
ls -l "$ZIP"
if command -v sha256sum >/dev/null; then sha256sum "$ZIP"; fi
unzip -l "$ZIP" | tail -n +4 | head -n -2
