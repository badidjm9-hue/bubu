#!/usr/bin/env python3
"""Check Play limits for every store-listing/*.md: title <=30, short <=80, full <=4000, what's new <=500 (Python len = code points; Play counts characters).
Exit 1 on any overflow or missing section. Usage: python3 check_listing_limits.py"""
import pathlib, re, sys
D = pathlib.Path(__file__).resolve().parent / "store-listing"
LIM = [("App title", 30), ("Short description", 80), ("Full description", 4000), ("What's new", 500)]
bad = 0
print(f"{'file':<20}" + "".join(f"{n.split()[0]+' '+(n.split()[1] if len(n.split())>1 else ''):<22}" for n, _ in LIM))
for f in sorted(D.glob("*.md")):
    t = f.read_text(encoding="utf-8"); row = f"{f.stem:<20}"
    for name, lim in LIM:
        m = re.search(r"^## " + re.escape(name) + r"[^\n]*\n```text\n(.*?)\n```", t, re.S | re.M)
        if not m: row += f"{'MISSING':<22}"; bad += 1; continue
        n = len(m.group(1)); ok = n <= lim; bad += not ok
        row += f"{n}/{lim} {'OK' if ok else 'OVER':<4}".ljust(22)
    print(row)
print("RESULT:", "FAIL" if bad else "all within limits"); sys.exit(1 if bad else 0)
