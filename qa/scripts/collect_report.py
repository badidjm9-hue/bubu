#!/usr/bin/env python3
"""Turns qa/report/{status,junit,logs} into summary.md (PASS/FAIL per flow/screen), bugs.md (failures to triage) and results.json.

Nothing is invented: a flow is PASS only when Maestro exited 0 for it, FAIL when it exited non-zero, and NOT RUN when it left no
status file. The bug list contains only what the failing run actually printed."""
import json, pathlib, sys, glob, xml.etree.ElementTree as ET, os

ROOT = pathlib.Path(__file__).resolve().parents[2]
REPORT = pathlib.Path(os.environ.get("QA_OUT", ROOT / "qa/report"))
FLOWS = {  # flow -> (screens/features it covers)
    "01_launch_language": "App launch, splash, language chooser, intro pages, sign-in screen",
    "02_login_tester_home": "Login (tester account), permission screens, passenger home",
    "03_register_new_user": "Registration (new account), code verification, passenger home",
    "04_destination_selection": "Destination selection, ride choice screen",
    "05_ride_request_cancel": "Ride request, searching, cancellation",
    "06_negotiation_counter_offer": "Fare negotiation (driver counter-offer, passenger accepts)",
    "07_driver_accepts_request": "Driver acceptance (driver actor via API) -> passenger sees the driver",
    "08_locale_smoke": "Language / RTL smoke: intro, sign-in and home in the selected language",
    "09_driver_app_launch": "Driver app launch, splash, language chooser",
}

def junit_failure(path):
    try:
        root = ET.parse(path).getroot()
    except Exception as e:  # noqa: BLE001
        return f"(junit not readable: {e})"
    msgs = []
    for tc in root.iter("testcase"):
        for tag in ("failure", "error"):
            for el in tc.findall(tag):
                msgs.append((el.get("message") or el.text or "").strip()[:600])
    return " | ".join(m for m in msgs if m) or ""

def last_lines(path, n=18):
    try:
        return "\n".join(pathlib.Path(path).read_text(errors="replace").splitlines()[-n:])
    except Exception:  # noqa: BLE001
        return ""

def main():
    status_dir = REPORT / "status"; rows = []
    tags = sorted({p.name[:-5] for p in status_dir.glob("*.exit")}) if status_dir.exists() else []
    seen_flows = set()
    for tag in tags:
        flow, locale = tag.rsplit("_", 1)
        seen_flows.add(flow)
        code = int((status_dir / f"{tag}.exit").read_text().strip() or 1)
        shots = sorted(p.name for p in (REPORT / "shots" / tag).rglob("*.png")) if (REPORT / "shots" / tag).exists() else []
        rows.append({"flow": flow, "locale": locale, "result": "PASS" if code == 0 else "FAIL", "exit": code,
                     "covers": FLOWS.get(flow, ""), "screenshots": shots,
                     "error": "" if code == 0 else junit_failure(REPORT / "junit" / f"{tag}.xml"),
                     "log_tail": "" if code == 0 else last_lines(REPORT / "logs" / f"{tag}.maestro.log")})
    for flow in FLOWS:
        if flow not in seen_flows:
            rows.append({"flow": flow, "locale": "-", "result": "NOT RUN", "exit": None, "covers": FLOWS[flow], "screenshots": [], "error": "", "log_tail": ""})
    counts = {k: sum(1 for r in rows if r["result"] == k) for k in ("PASS", "FAIL", "NOT RUN")}
    md = ["## Android QA results", "", f"**PASS {counts['PASS']} · FAIL {counts['FAIL']} · NOT RUN {counts['NOT RUN']}**", "",
          "| Flow | Language | What it checks | Result | Screenshots |", "|---|---|---|---|---|"]
    for r in rows:
        icon = {"PASS": "✅ PASS", "FAIL": "❌ FAIL", "NOT RUN": "⚪ NOT RUN"}[r["result"]]
        md.append(f"| {r['flow']} | {r['locale']} | {r['covers']} | {icon} | {len(r['screenshots'])} |")
    (REPORT / "summary.md").write_text("\n".join(md) + "\n", encoding="utf-8")
    bugs = ["# Failures to triage", "", "Each entry is a flow that failed in this run. It may be an app bug, a wrong selector in the flow, or an environment problem: look at the screenshot/video before filing it as a bug.", ""]
    failed = [r for r in rows if r["result"] == "FAIL"]
    if not failed: bugs.append("_No failed flows in this run._")
    for r in failed:
        bugs += [f"## {r['flow']} ({r['locale']})", f"- Covers: {r['covers']}", f"- Maestro exit code: {r['exit']}",
                 f"- Error: {r['error'] or '(none in junit)'}", f"- Video: `video/{r['flow']}_{r['locale']}.mp4` (if recorded)", "", "```", r["log_tail"], "```", ""]
    (REPORT / "bugs.md").write_text("\n".join(bugs) + "\n", encoding="utf-8")
    (REPORT / "results.json").write_text(json.dumps({"counts": counts, "flows": rows}, indent=2, ensure_ascii=False), encoding="utf-8")
    print((REPORT / "summary.md").read_text())
    return 1 if counts["FAIL"] else 0

if __name__ == "__main__":
    sys.exit(main())
