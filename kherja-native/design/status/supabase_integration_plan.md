# Supabase integration plan for BUBU (safe procedure for the owner)

Date 2026-12-06. **Status: a plan. Nothing here was run against Supabase** (no outbound Postgres from the build sandbox; the owner forbade touching Supabase). What was verified is listed in section 12.
Decision unchanged: the Node API stays; Supabase is **only the Postgres database** (no Supabase Auth / Storage / Realtime / Edge Functions).

## 0. Hard rules
1. Create a **NEW Supabase project** for staging (`bubu-staging`). Do **not** point anything at `kherja-test`: it holds a legacy schema (28 tables with data, overlapping names such as `users`). The API boot would `ALTER TABLE ... ADD COLUMN` into foreign tables. The preflight script refuses (FAIL) when it finds tables but no BUBU marker.
2. `DATABASE_URL` lives **only** in the Render environment of the service that uses it. Not in GitHub, not in a file, not in chat.
3. Use a **separate** Supabase project for production later (never share staging and production data or passwords).
4. Staging first, production never before the checklist in `READINESS_CHECKLIST.md` is closed.

## 1. Create the project (dashboard, ~5 min)
1. supabase.com > New project > organisation > name `bubu-staging`.
2. **Region**: closest to Algeria and to the Render region of the API: `eu-central-1` (Frankfurt) is the usual pick; `eu-west-*` also fine. Put the Render service in the **same area** (Render Frankfurt). The API runs several sequential queries per request, so DB round-trip time multiplies: the preflight prints the median (aim < 40 ms; > 120 ms is a FAIL because every request becomes > 1 s). Region cannot be changed later.
3. **Database password**: use the generator, 32+ characters, **alphanumeric only** (avoids URL-escaping mistakes in `DATABASE_URL`; the driver does `decodeURIComponent`, so special characters must be percent-encoded). Store it in your password manager. Never paste it into chat or git.
4. Plan: Free is fine for a staging trial (projects pause after a week of inactivity; no backups). **Production must be Pro** (daily backups; PITR is a paid add-on) and should not be on a project that auto-pauses. Verify current limits on Supabase's pricing page.

## 2. Turn off what BUBU does not use
- Dashboard > Project Settings > **Data API** (or Integrations > Data API): disable it if the toggle exists, otherwise remove `public` from "Exposed schemas". If neither is available on your plan/UI, section 5 (RLS deny-all + revoked grants) is what protects the data; do not skip it.
- Never put the project's `anon` / `service_role` keys anywhere in BUBU (apps talk only to our API).
- Project Settings > Database > **SSL Configuration** > "Enforce SSL on incoming connections": ON.
- Dashboard > Advisors > Security: after section 5, expect no "RLS disabled" / "exposed table" findings.

## 3. Connection string, pooler mode, and what our adapter does
Dashboard > **Connect** > copy the **Session pooler** string:
`postgresql://postgres.<PROJECT_REF>:<PASSWORD>@aws-<N>-<region>.pooler.supabase.com:5432/postgres`
Append `?sslmode=verify-full` (section 4). The shared pooler is **IPv4** on every plan (Render egress is IPv4-safe). The **direct** host `db.<ref>.supabase.co:5432` is IPv6-only on most plans, so avoid it unless you bought the IPv4 add-on. Copy the pooler host from the dialog: the `aws-<N>` index cannot be derived.

| Mode | Port | Verdict for BUBU |
|---|---|---|
| Session pooler | 5432 | **Use this.** One client = one dedicated backend for the life of the connection. |
| Direct | 5432 (db.<ref>) | Works if IPv6 or the IPv4 add-on is available. Best for migrations / pg_dump from a trusted machine. |
| Transaction pooler | 6543 | **Avoid.** Details below. |

What our driver does (read from `pgwire.js` / `db.js`, then probed by the preflight):
- **One long-lived connection per API process** (worker thread, no pool). Session mode holds exactly one pooler slot per instance; check the plan's pooler/client limits before running several instances.
- Statements use the extended protocol with the **unnamed** statement (Parse+Bind+Execute+Sync pipelined in one round trip); there is **no named PREPARE**. So the classic transaction-mode failure ("prepared statement does not exist") does **not** hit this driver.
- On connect it runs `SET TIME ZONE 'UTC'` **once**. That is session state. In transaction mode the next transaction may land on another backend and the setting is gone. BUBU's own timestamps are ISO-8601 TEXT written by Node, so the practical effect is limited to `timestamptz` columns of the older base schema rendering in the pooler default (Supabase default is UTC, so low risk), but it is a silent-correctness risk we do not accept. Also `SAVEPOINT`/`BEGIN` pairs must stay on one backend (they do inside a transaction).
- The driver exposes no per-session `statement_timeout`; `rate_limits` are in the database, so several instances share them.
- **Handled, not changed**: the preflight proves the mode empirically (12 transactions: backend pid must be stable, TimeZone must stay UTC, parameterised unnamed statements must work, a named PREPARE across transactions is reported as informational). Port 6543 is a WARN on config and the pid/timezone checks FAIL on a real transaction pooler. No driver change was made (a startup `options=-c TimeZone=UTC` is not accepted by Supavisor and was not tested).

## 4. TLS: verify-full with the Supabase CA
`sslmode=require` encrypts but **does not verify** the server (this driver follows libpq: `rejectUnauthorized=false`), so a man-in-the-middle is possible. Production needs `verify-full` + the project CA.
1. Dashboard > Project Settings > Database > SSL Configuration > **Download certificate** (a `.crt`, e.g. `prod-ca-2021.crt`). It is public; no secret.
2. Render: service > Environment > **Secret Files** > filename `supabase-ca.crt`, paste the PEM. It appears at `/etc/secrets/supabase-ca.crt`.
3. Render env var `PGSSLROOTCERT=/etc/secrets/supabase-ca.crt`; `DATABASE_URL=...?sslmode=verify-full`.
4. From your laptop (preflight, below) set the same two variables with the local path of the downloaded file.
5. **Unverified**: whether the pooler's certificate carries a name that matches `aws-<N>-<region>.pooler.supabase.com` (verify-full) or only the chain verifies (verify-ca). If `verify-full` fails with a hostname/identity error, try `verify-ca` (chain check only, supported by the driver) and tell the developer; never fall back to `require` silently. Production refuses a remote host without `require|verify-ca|verify-full`.
Locally we exercised this against a PostgreSQL 16 with a **self-signed CA** (require = WARN unverified; verify-full with the CA = PASS; verify-full without the CA = FAIL). That proves the code path, not Supabase's chain.

## 5. Order of operations (from your laptop; needs Node 22.5+ / 24 and outbound TCP 5432)
Export the two variables in your shell for this session only (do not write them to a file):
```
export DATABASE_URL='postgresql://postgres.<ref>:<PASSWORD>@aws-<N>-<region>.pooler.supabase.com:5432/postgres?sslmode=verify-full'
export PGSSLROOTCERT=/path/to/prod-ca-2021.crt
node backend/scripts/supabase-preflight.js            # 1) read-only checks (TLS, version, pooler mode, latency, empty-DB guard, RLS, rolled-back write)
node backend/scripts/supabase-preflight.js --apply    # 2) creates the schema exactly like a server boot (postgres.sql + pgReconcile); refuses a non-BUBU database
```
3) Dashboard > SQL editor > paste `backend/scripts/supabase-rls-lockdown.sql` > Run. It is idempotent: RLS ON for every public table (no policies = deny-all for non-owners), revokes every grant of `anon`/`authenticated`, removes their default privileges, and installs an event trigger so tables created by future releases get RLS automatically. The last two SELECTs must return **0 rows**.
4) Re-run the preflight: `rls / RLS enabled on every public table` and `anon/authenticated ... grants` must be PASS, latency PASS, pooler checks PASS.
5) Only then create the Render staging service (`render_staging_plan.md`) and set `DATABASE_URL` there.
The API connects as `postgres` (pooler user `postgres.<ref>`), the owner of the tables it creates, so RLS does not apply to it (owners bypass RLS unless `FORCE` is set; the preflight also checks "connecting role owns RLS tables or has BYPASSRLS"). Releases that add tables: the event trigger covers them; if it could not be created (NOTICE printed), re-run the script after each release.

## 6. Least-privilege database role (optional, NOT TESTED, skip for staging)
The default `postgres` role is powerful. A dedicated `bubu_api` role (LOGIN, `GRANT CONNECT`, `GRANT USAGE, CREATE ON SCHEMA public`) that creates and therefore **owns** the tables would bypass RLS as owner and have no access to Supabase internals; the pooler user becomes `bubu_api.<ref>`. Open questions that need a real project: whether the `postgres` role may run the lockdown on tables owned by another role, and which Supabase default privileges apply. Do this only after staging works with `postgres`, and re-run preflight + smoke. Until then the controls are: RLS deny-all, revoked API-role grants, Data API off, TLS verify-full, password only in Render.

## 7. First super admin (production only; staging has no admin sign-in)
Production never seeds demo accounts. Admin sign-in needs a real SMS OTP (`SMS_PROVIDER=http`). After the first boot, SQL editor:
```
INSERT INTO users (id, phone, full_name, role, status, language, created_at, updated_at)
VALUES (gen_random_uuid()::text, '+213XXXXXXXXX', 'Operator', 'super_admin', 'active', 'fr', now()::text, now()::text);
```
(`users.created_at/updated_at` are `timestamptz` in the base schema; the statement was run on the scratch Postgres 16 and inserts cleanly. Re-check with the SQL editor's table view after the first boot.) Staging uses the 4 tester accounts instead (`TESTER_MODE`), so no admin account exists there; the admin console cannot be exercised on staging until SMS exists.

## 8. Where each value goes and rotation
- `DATABASE_URL`: Render env var, `sync: false`. Nowhere else.
- Rotate the DB password: Dashboard > Database > Reset database password > update `DATABASE_URL` in Render > the service restarts (old pooled sessions die) > run `staging-smoke.js`. Do it on any suspicion of leak, when a person with access leaves, and at least yearly. If it ever appeared in git/chat, treat it as leaked now.
- `TOKEN_SECRET` / `PIN_ENC_KEY` rotation effects: see `env_matrix.md`.

## 9. Backups and recovery
- Free project: no backups. Pro: daily backups (retention per plan); PITR is a paid add-on. **Not configured, not tested.**
- Independent copy: `pg_dump --format=custom` from a trusted machine using the direct or session-pooler URL, on a schedule, stored encrypted off-platform. `backend/scripts/backup.sh` is the SQLite one; there is no Postgres backup script yet (gap).
- A backup only counts after a **restore drill** into a scratch project; schedule it before launch.

## 10. Rollback plan
| Situation | Action |
|---|---|
| A deploy breaks the API | Render > service > Events > Rollback to the previous deploy (staging has autoDeploy off, so only on your command). Schema changes are additive only (CREATE TABLE/ADD COLUMN/CREATE INDEX IF NOT EXISTS), so older code keeps working on the newer schema. |
| Bad data from tests | Staging: `DB_DRIVER=postgres DATABASE_URL=... node backend/server/seed-testers.js --purge` removes tester users and everything referencing them. Real users do not exist on staging. |
| Want a clean slate | Delete the `bubu-staging` project and create another (do not `DROP SCHEMA public` on Supabase: it removes the platform's default grants). |
| RLS lockdown blocks something unexpected | The API is unaffected by design. If a tool used `anon`/`authenticated` (none should), grant narrowly. Emergency undo of automation: `DROP EVENT TRIGGER bubu_ensure_rls;` and `ALTER TABLE public.<t> DISABLE ROW LEVEL SECURITY;` per table. |
| Credentials leaked | Reset the DB password (section 8), rotate `TOKEN_SECRET` (signs everyone out), check Render logs, then smoke. |
| Supabase unavailable / project paused | API fails loudly at start (no SQLite fallback in production by design). Resume the project in the dashboard. |

## 11. Hand-off checklist (tick yourself)
[ ] new project, region near Render service  [ ] password in a password manager  [ ] Data API off / `public` not exposed  [ ] SSL enforced  [ ] CA downloaded  [ ] preflight clean  [ ] `--apply` ok  [ ] lockdown ran, two SELECTs empty  [ ] preflight RLS PASS  [ ] Render secret file + env vars set  [ ] smoke PASS  [ ] backups understood (staging none)

## 12. Evidence and gaps
- Verified here: preflight and RLS script on a local PostgreSQL 16.15 scratch cluster (empty DB, applied DB, foreign-schema DB, connection refused, TLS require / verify-full with and without a local self-signed CA, RLS lockdown run twice with stand-in `anon`/`authenticated` roles, event trigger enabling RLS on a new table, `anon` read denied). The API itself ran on that Postgres (smoke, 6 AI suites, pg-schema, security-v3: see `PRODUCTION_READINESS_REPORT.md`).
- **NOT verified (needs the real project)**: Supavisor behaviour (session/transaction), Supabase CA and hostname verification, real `anon`/`authenticated` roles and default privileges, Data API toggle location, Advisors output, latency from Render, connection limits, backup/PITR, restore drill, IPv6 direct host.
