#!/usr/bin/env python3
"""Visual regression: compares qa/visual/current/*.png with the APPROVED qa/visual/baselines/*.png (same file name).

  match  : differing pixels <= threshold (default 1.5 %)
  CHANGED: more than that -> failure (a diff image is written to qa/visual/diff/)
  NEW    : no baseline yet -> not a failure; listed as a candidate to approve
Baselines are never created automatically: a person approves them (see qa/visual/README.md). Needs Pillow (pip install pillow)."""
import sys, pathlib, json, os
from PIL import Image, ImageChops

ROOT = pathlib.Path(__file__).resolve().parents[2]
BASE = ROOT / "qa/visual/baselines"; CUR = ROOT / "qa/visual/current"; DIFF = ROOT / "qa/visual/diff"
THRESH = float(os.environ.get("QA_VISUAL_THRESHOLD", "0.015"))
PIXEL_TOLERANCE = 12  # per-channel difference ignored (anti-aliasing / compression noise)

def diff_ratio(a, b):
    if a.size != b.size: return 1.0, None
    d = ImageChops.difference(a.convert("RGB"), b.convert("RGB")).convert("L")
    mask = d.point(lambda v: 255 if v > PIXEL_TOLERANCE else 0)
    changed = mask.histogram()[255]
    return changed / (a.size[0] * a.size[1]), mask

def main():
    DIFF.mkdir(parents=True, exist_ok=True); results = []
    cur = sorted(CUR.glob("*.png")) if CUR.exists() else []
    for img in cur:
        base = BASE / img.name
        if not base.exists():
            results.append({"name": img.name, "status": "NEW", "diff": None}); continue
        ratio, mask = diff_ratio(Image.open(base), Image.open(img))
        status = "match" if ratio <= THRESH else "CHANGED"
        if status == "CHANGED" and mask is not None: mask.save(DIFF / img.name)
        results.append({"name": img.name, "status": status, "diff": round(ratio, 4)})
    for base in sorted(BASE.glob("*.png")) if BASE.exists() else []:
        if not (CUR / base.name).exists(): results.append({"name": base.name, "status": "MISSING", "diff": None})
    counts = {k: sum(1 for r in results if r["status"] == k) for k in ("match", "CHANGED", "NEW", "MISSING")}
    lines = ["## Visual regression", "", f"match {counts['match']} · CHANGED {counts['CHANGED']} · NEW (no baseline yet) {counts['NEW']} · MISSING {counts['MISSING']}", ""]
    for r in results:
        if r["status"] != "match": lines.append(f"- {r['status']}: {r['name']}" + (f" ({r['diff']*100:.1f}% of pixels differ)" if r["diff"] is not None else ""))
    out = ROOT / "qa/report"; out.mkdir(parents=True, exist_ok=True)
    (out / "visual.md").write_text("\n".join(lines) + "\n", encoding="utf-8")
    (out / "visual.json").write_text(json.dumps({"threshold": THRESH, "counts": counts, "results": results}, indent=2), encoding="utf-8")
    print("\n".join(lines))
    return 1 if counts["CHANGED"] else 0

if __name__ == "__main__":
    sys.exit(main())
