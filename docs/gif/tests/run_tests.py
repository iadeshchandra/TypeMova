#!/usr/bin/env python3
"""Mirror tests for Phase 4 pure logic (parsing, cache, favourites).
Kotlin is uncompiled in this VM (no JDK); CI JUnit is the proof."""
import sys
passed = failed = 0
def check(name, cond):
    global passed, failed
    if cond: passed += 1
    else: failed += 1; print("FAIL", name)

# --- GIPHY parsing mirror ---
def parse_giphy(root, kind):
    items = []
    for d in root.get("data", []):
        if not isinstance(d, dict): continue
        images = d.get("images") or {}
        preview = images.get("fixed_width") or images.get("downsized")
        if not preview or not d.get("id") or not preview.get("url"): continue
        original = images.get("original") or preview
        items.append(dict(id=d["id"], kind=kind, preview=preview["url"],
                          media=original.get("url", preview["url"]),
                          width=int(preview.get("width", 200)), height=int(preview.get("height", 200))))
    pg = root.get("pagination") or {}
    nxt = None
    if pg:
        off, cnt, tot = pg.get("offset",0), pg.get("count",len(items)), pg.get("total_count",0)
        if off + cnt < tot: nxt = str(off + cnt)
    return items, nxt

def parse_klipy(root, kind):
    data = root.get("data") or root
    items = []
    for d in data.get("data", []):
        if not isinstance(d, dict) or d.get("id") is None: continue
        file = d.get("file") or {}
        renditions = [file[k] for k in ("md","hd","sm","xs") if isinstance(file.get(k), dict)]
        def pick(r):
            if not r: return None
            return (r.get("gif") or {}).get("url") or (r.get("webp") or {}).get("url") or r.get("url")
        urls = [pick(r) for r in renditions]
        preview = next((u for u in urls if u), d.get("preview_url"))
        if not preview: continue
        media = next((u for u in reversed(urls) if u), preview)
        items.append(dict(id=str(d["id"]), kind=kind, preview=preview, media=media))
    nxt = str(data.get("current_page",1)+1) if data.get("has_next") else None
    return items, nxt

items, nxt = parse_giphy({"data":[{"id":"abc","images":{"fixed_width":{"url":"https://m/fw.gif","width":"200","height":"150"},"original":{"url":"https://m/orig.gif"}}}],"pagination":{"offset":0,"count":1,"total_count":50}}, 0)
check("giphy count", len(items)==1); check("giphy preview", items[0]["preview"].endswith("fw.gif"))
check("giphy media", items[0]["media"].endswith("orig.gif")); check("giphy width", items[0]["width"]==200)
check("giphy next", nxt=="1")
_, nxt = parse_giphy({"data":[],"pagination":{"offset":49,"count":1,"total_count":50}},0)
check("giphy last page", nxt is None)
items, nxt = parse_klipy({"data":{"data":[{"id":42,"file":{"md":{"gif":{"url":"https://k/md.gif"}},"hd":{"gif":{"url":"https://k/hd.gif"}}}}],"current_page":1,"has_next":True}},1)
check("klipy id", items[0]["id"]=="42"); check("klipy preview md", items[0]["preview"].endswith("md.gif"))
check("klipy media hd", items[0]["media"].endswith("hd.gif")); check("klipy next", nxt=="2")
items,_ = parse_giphy({"data":[{"id":"x"},"junk",{"images":{}}]},0)
check("giphy malformed skipped", items==[])
items,_ = parse_klipy({"data":{"data":["junk"]}},0)
check("klipy malformed skipped", items==[])

# --- cache policy mirror ---
def evictions(entries, max_bytes, keep=None):
    total = sum(e[1] for e in entries)
    if total <= max_bytes: return []
    out=[]
    for key, b, _ in sorted(entries, key=lambda e:e[2]):
        if total <= max_bytes: break
        if key == keep: continue
        out.append(key); total -= b
    return out
check("cache evict oldest", evictions([("old",60,1),("mid",60,2),("new",60,3)],100,"new")==["old","mid"])
check("cache under cap", evictions([("a",60,1)],100)==[])

# --- favourites mirror ---
def toggle(cur, item, cap=100):
    return [x for x in cur if x!=item] if item in cur else ([item]+cur)[:cap]
f = toggle(toggle([],"a"),"b"); check("fav order", f==["b","a"])
check("fav remove", toggle(f,"a")==["b"])
f=[]
for i in range(120): f=toggle(f,f"id{i}")
check("fav cap", len(f)==100 and f[0]=="id119")

print(f"PASS {passed}  FAIL {failed}  TOTAL {passed+failed}")
sys.exit(1 if failed else 0)
