#!/usr/bin/env python3
"""Mark a feature in features.json.
Usage: scripts/mark.py F002 passing "linux-desktop" ["note"]
   or: scripts/mark.py "title words" partial "linux-desktop" ["note"]   (must match exactly one title)"""
import json, sys
fid, status = sys.argv[1], sys.argv[2]
verified = [v for v in sys.argv[3].split(",") if v] if len(sys.argv) > 3 else []
note = sys.argv[4] if len(sys.argv) > 4 else None
p = "features.json"
d = json.load(open(p))
matches = [f for f in d["features"] if f["id"] == fid] or [f for f in d["features"] if fid.lower() in f["title"].lower()]
if len(matches) > 1:
    sys.exit("ambiguous: " + "; ".join(f["id"] + " " + f["title"] for f in matches))
for f in matches:
    if True:
        f["status"] = status
        if verified: f["verified_on"] = verified
        if note: f["note"] = note
        break
else:
    sys.exit(f"unknown feature {fid}")
with open(p, "w") as fh:
    json.dump(d, fh, indent=2, ensure_ascii=False); fh.write("\n")
ok = [f for f in d["features"] if f["status"] == "passing"]
print(f"{matches[0]['id'] if matches else fid} ({matches[0]['title'][:50] if matches else '?'}) -> {status}. passing {len(ok)}/{len(d['features'])}")
