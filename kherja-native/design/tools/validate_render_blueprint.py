#!/usr/bin/env python3
"""Validate the staging Render Blueprint(s) WITHOUT contacting Render. Exit 0 = all checks pass.
Usage: python3 design/tools/validate_render_blueprint.py   (run from anywhere; paths are resolved from this file)
Checks safety invariants + that referenced files/routes/env vars exist. It cannot prove Render accepts the file (no Render call is made)."""
import re, sys
from pathlib import Path
import yaml

ROOT = Path(__file__).resolve().parents[3]            # repo root (/home/user/bubu)
APP = ROOT / "kherja-native"
FILES = [ROOT / "render.yaml", ROOT / "render-staging.yaml"]
PROD_NAME = "bubu-api"
LEGACY_SUPABASE_REF = "uylcwhgnozmcianpbuzj"          # kherja-test: must never appear
VALID_REGIONS = {"oregon", "ohio", "virginia", "frankfurt", "singapore"}
VALID_TRIGGERS = {"commit", "checksPass", "off"}
SECRET_LIKE = re.compile(r"(postgres(ql)?://[^\s:@]+:[^\s@]{3,}@|eyJ[A-Za-z0-9_-]{20,}|AIza[0-9A-Za-z_-]{30,}|sk-[A-Za-z0-9]{20,})")
fails, warns, oks = [], [], []
def ok(m): oks.append(m)
def fail(m): fails.append(m)
def warn(m): warns.append(m)

docs = {}
for f in FILES:
    if not f.exists():
        fail(f"{f.name}: missing"); continue
    raw = f.read_text()
    try: docs[f.name] = yaml.safe_load(raw)
    except yaml.YAMLError as e: fail(f"{f.name}: YAML syntax error: {e}"); continue
    ok(f"{f.name}: valid YAML")
    if SECRET_LIKE.search(raw): fail(f"{f.name}: contains something that looks like a secret/connection string with a password")
    else: ok(f"{f.name}: no secret-looking values")
    if LEGACY_SUPABASE_REF in raw: fail(f"{f.name}: references the legacy Supabase project kherja-test")
    if re.search(r"bubu-api\.onrender\.com", raw): fail(f"{f.name}: references the production URL")

if len(docs) == 2:
    a, b = docs["render.yaml"], docs["render-staging.yaml"]
    (ok if a == b else fail)("render.yaml and render-staging.yaml define identical content")

for name, d in docs.items():
    if not isinstance(d, dict): fail(f"{name}: top level is not a mapping"); continue
    extra = set(d) - {"services", "previews", "envVarGroups"}
    if extra: fail(f"{name}: unexpected top-level keys {sorted(extra)} (databases/disks/etc. would create extra resources)")
    if "databases" in d: fail(f"{name}: defines a Render database (not wanted: DB is Supabase)")
    svcs = d.get("services") or []
    if len(svcs) != 1: fail(f"{name}: expected exactly 1 service, found {len(svcs)}"); continue
    s = svcs[0]
    pre = f"{name}/{s.get('name')}"
    (ok if s.get("name") == "bubu-api-staging" else fail)(f"{pre}: service name is bubu-api-staging")
    if s.get("name") == PROD_NAME: fail(f"{pre}: uses the PRODUCTION service name")
    (ok if s.get("type") == "web" and s.get("runtime") == "node" else fail)(f"{pre}: type web / runtime node")
    trig = s.get("autoDeployTrigger")
    if trig not in VALID_TRIGGERS: fail(f"{pre}: autoDeployTrigger {trig!r} invalid (must be one of {sorted(VALID_TRIGGERS)})")
    (ok if trig == "off" else fail)(f"{pre}: autoDeployTrigger == off (no automatic deploys)")
    if s.get("autoDeploy") is True: fail(f"{pre}: deprecated autoDeploy: true present")
    (ok if s.get("branch") == "redesign/bubu-premium" else fail)(f"{pre}: branch is redesign/bubu-premium, not main (got {s.get('branch')!r})")
    (ok if s.get("region") in VALID_REGIONS else fail)(f"{pre}: region {s.get('region')!r} is a valid Render region")
    (ok if s.get("plan") == "free" else warn)(f"{pre}: plan is {s.get('plan')!r} (free = no cost; anything else may bill)")
    if "disk" in s: fail(f"{pre}: defines a persistent disk (paid)")
    root = s.get("rootDir", "")
    rd = ROOT / root
    (ok if rd.is_dir() else fail)(f"{pre}: rootDir {root!r} exists")
    (ok if (rd / "package.json").exists() else fail)(f"{pre}: package.json in rootDir")
    start = s.get("startCommand", "")
    for m in re.findall(r"node\s+([\w./-]+\.js)", start):
        (ok if (rd / m).exists() else fail)(f"{pre}: start command file {m} exists in rootDir")
    if "server.js" not in start: fail(f"{pre}: start command does not run server.js")
    hc = s.get("healthCheckPath")
    srv = (rd / "server.js").read_text() if (rd / "server.js").exists() else ""
    (ok if hc and f"pathname === '{hc}'" in srv else fail)(f"{pre}: healthCheckPath {hc!r} is served by server.js")
    env = {e.get("key"): e for e in s.get("envVars", []) if "key" in e}
    def need(k, pred, msg):
        (ok if k in env and pred(env[k]) else fail)(f"{pre}: {msg}")
    need("NODE_ENV", lambda e: e.get("value") == "production", "NODE_ENV=production (fail-closed guards on)")
    need("DB_DRIVER", lambda e: e.get("value") == "postgres", "DB_DRIVER=postgres")
    need("DATABASE_URL", lambda e: e.get("sync") is False and "value" not in e, "DATABASE_URL is sync:false with no value in git")
    need("TESTER_OTP", lambda e: e.get("sync") is False and "value" not in e, "TESTER_OTP is sync:false with no value in git")
    need("TOKEN_SECRET", lambda e: e.get("generateValue") is True, "TOKEN_SECRET generated by Render")
    need("PIN_ENC_KEY", lambda e: e.get("generateValue") is True, "PIN_ENC_KEY generated by Render")
    need("NODE_VERSION", lambda e: re.fullmatch(r"\d+\.\d+\.\d+", str(e.get("value", ""))) is not None, "NODE_VERSION pinned to an exact version")
    need("TRUST_PROXY", lambda e: str(e.get("value")).lower() == "true", "TRUST_PROXY=true (behind Render's proxy; verify per the plan)")
    (ok if "DEMO_OTP" not in env else fail)(f"{pre}: DEMO_OTP is not defined")
    (ok if "AI_PROVIDER" not in env else fail)(f"{pre}: AI_PROVIDER (test double) is not set")
    for k, e in env.items():
        if "value" in e and SECRET_LIKE.search(str(e["value"])): fail(f"{pre}: env {k} has a secret-like literal value")
    matrix = (APP / "design/status/env_matrix.md").read_text() if (APP / "design/status/env_matrix.md").exists() else ""
    for k in env:
        if k not in matrix: warn(f"{pre}: env var {k} is not documented in design/status/env_matrix.md")
    manual = [k for k, e in env.items() if e.get("sync") is False]
    ok(f"{pre}: values you must type in Render: {manual}; plus Secret File supabase-ca.crt (not expressible in a Blueprint)")

for m in oks: print("PASS ", m)
for m in warns: print("WARN ", m)
for m in fails: print("FAIL ", m)
print(f"\n{len(oks)} passed, {len(warns)} warnings, {len(fails)} failed")
sys.exit(1 if fails else 0)
