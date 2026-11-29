# BUBU — Patch specs for the coordinator (Phase 7, workstream H)

Findings that need a `server.js` / `db.js` change. This workstream did
**not** edit `server.js` or `db.js` (per its brief). Line numbers refer to
`backend/server/server.js` at md5 `f7bee05bc40f95245426e571d0d95977`
(2026-11-29 19:43:55 UTC) — re-check them before applying, other Phase 7
workstreams are editing the same file concurrently.

## P-H1 — HIGH: production does not refuse `DEMO_OTP=true`

**Evidence (actually run, 2026-11-29):**

```bash
NODE_ENV=production DEMO_OTP=true TOKEN_SECRET=test-secret-for-p2-only \
  KHERJA_DB=/tmp/h-work/scratch-prod.db PORT=18092 node server.js
# -> server STARTS; GET /health returns "demo_otp":true
# -> POST /auth/phone/send-otp would then return demo_otp "123456"
```

`server.js:40` — `const DEMO_OTP = process.env.DEMO_OTP === 'true';` —
has no production guard. The only thing standing between a bad env file
and "anyone can log in as anyone" is `deploy.sh`'s pre-flight check
(`deploy/README.md`: "refuses to run if … `DEMO_OTP=true`"). A manual
start, a PM2 ecosystem file, or any host that does not run `deploy.sh`
bypasses that guard. The `TOKEN_SECRET` guard (lines 44–47) proves the
pattern already exists — extend it.

**Patch spec (server.js, right after the `TOKEN_SECRET` guard ~line 47):**

```js
if (DEMO_OTP && NODE_ENV === 'production') {
  console.error('[kherja] FATAL: DEMO_OTP=true and NODE_ENV=production — refusing to start. Demo OTP is local-dev only; production must use a real SMS provider and DEMO_OTP unset/false.');
  process.exit(1);
}
```

**Verify after applying:** the P2 command above must exit 1 with the
FATAL line and no listener; P1 (no `TOKEN_SECRET`) and P3
(`TOKEN_SECRET` set + `DEMO_OTP=false` → send-otp returns only
`{"expires_in_seconds":300}`) must still pass. Also add a
`test-security.js` check: production + `DEMO_OTP=true` refuses to boot.

## P-H2 — MEDIUM: 500 responses echo raw internal error messages

**Evidence (code audit + test output):**

- `sendError` (~line 2715): for a non-`ApiError` it returns
  `{ code: 'INTERNAL_ERROR', message: e.message, … }` — `e.message`
  verbatim. No stack trace is ever returned (good), but a raw SQLite /
  driver message (e.g. `SQLITE_CONSTRAINT: UNIQUE constraint failed:
  users.phone`, `attempt to write a readonly database`) would reach the
  client and disclose engine + table/column names.
- Raw rethrow sites that can reach `sendError`:
  - line 1913 (ratings): `catch (e) { if (…UNIQUE…) throw conflict(…);
    throw e; }` — any non-UNIQUE DB error is rethrown raw.
  - line 2627 (`POST /sync/queue`, `sync_records` insert):
    `if (!String(e.message).includes('UNIQUE')) throw e;` — a raw DB
    error here aborts the **whole batch** with a 500, contradicting the
    documented "a bad op fails alone, never the batch".
  - lines ~2645–2655 (sync replay catch): stores `e.message` verbatim
    into `sync_records.error_message` **and** returns it in the per-op
    `error` object — so a raw DB error during a replayed op is both
    persisted and returned to the client.
- A live 500 with a raw message was **not** reproduced: the read-only-DB
  probe was inconclusive because the process runs as root (root bypasses
  `chmod 444`). The finding rests on the code paths above, not on a
  reproduced leak. The fuzz tests (`test-security.js`, all passing)
  cover malformed input → 400s; they do not cover a failing DB.

**Patch spec:**

1. In `sendError`, for non-`ApiError` errors return a generic message
   and log the detail server-side:
   ```js
   const sendError = (e) => {
     const isApi = e instanceof ApiError;
     const status = isApi ? e.status : 500;
     const code = isApi ? e.code : 'INTERNAL_ERROR';
     console.error('[kherja]', requestId, status, code, e.message, e.stack || '');
     send(status, { code, message: isApi ? e.message : 'Internal error',
       details: isApi ? (e.details || null) : null, request_id: requestId });
   };
   ```
   (Logging `e.stack` also fixes the debugging gap: today only
   `e.message` is logged server-side.)
2. In the sync replay catch, store/return the generic message for
   non-`ApiError` errors (same rule), and in the `sync_records` insert
   catch (line 2627) treat a non-UNIQUE DB error as a failed op (push a
   `failed` result and `continue`) instead of throwing out of the batch.
3. In the ratings catch (line 1913), convert any non-UNIQUE DB error to
   a generic 500 via the new `sendError` rule (no local change needed
   once (1) lands — the `throw e` then becomes safe by construction —
   but prefer an explicit `throw new ApiError(500, 'INTERNAL_ERROR',
   'Internal error')` so the intent is visible).

**Verify after applying:** re-run `test-security.js` + `test-smoke.js`
(145/145 and 144/144 baselines recorded 2026-11-29), plus a fault
injection test: point `KHERJA_DB` at a directory the server cannot write
to as a non-root user (or a corrupt DB file) and confirm a write returns
500 `{"code":"INTERNAL_ERROR","message":"Internal error"}` with no
`SQLITE_` text and no table names.

## P-H3 — LOW: no access logging (successful requests are invisible)

**Evidence:** `grep -c "200" smoke-server.log` → 1 line (a 403 line that
happens to contain "200" in a request id). `sendError` logs only errors
(`console.error('[kherja]', requestId, status, code, e.message)`).
There is no per-request log line, so traffic volume, latency, and
abuse forensics have no server-side source. (The nginx access log
covers this **if** the production host runs nginx — see
`backend/deploy/nginx/kherja.conf`.)

**Patch spec (either is acceptable — pick one and record it):**

- (a) Add one log line per request in the HTTP handler after `send()`:
  `console.log('[kherja]', requestId, req.method, pathname, status,
  Date.now() - startedMs + 'ms')` — never log bodies, headers,
  tokens, or OTP/PIN values; or
- (b) Document in `backend/PRODUCTION.md` §2.7 that the nginx access
  log is the request log of record and no in-app access log is wanted.

## P-H4 — LOW: `TOKEN_SECRET` is checked for presence only, not strength

**Evidence:** `server.js:44` — `if (!process.env.TOKEN_SECRET &&
NODE_ENV === 'production')` — a 1-character secret passes. A short
secret makes the HMAC access tokens forgeable.

**Patch spec:** in production, also refuse to start when
`TOKEN_SECRET` is shorter than 32 characters:

```js
if (NODE_ENV === 'production' && process.env.TOKEN_SECRET
    && process.env.TOKEN_SECRET.length < 32) {
  console.error('[kherja] FATAL: TOKEN_SECRET is too short (minimum 32 characters) in production — refusing to start. Generate with: openssl rand -hex 32');
  process.exit(1);
}
```

Keep the dev default unchanged (local dev must keep working with
`node server.js` and no env).

## P-H5 — INFO (no change): `/health` exposes `demo_otp` as a boolean

`GET /health` returns `demo_otp: true/false`. That is a boolean flag,
not the code — it is the intended ops signal (PRODUCTION.md §2.7 says
to alert on `demo_otp: true`). No change.

## Process note — transient breakage observed during this workstream

Between 19:42:51 and 19:43:36 UTC on 2026-11-29, `server.js` on disk
had `dispatch` converted to `async` (line 636) while its two call sites
(sync replay ~line 2618, HTTP handler ~line 2748) still called it
without `await`. Every `/api/v1` route returned
`500 {"code":"INTERNAL_ERROR","message":"Invalid status code: undefined"}`
(reproduced live; `test-security.js` aborted at login with the same
error). The notification workstream completed the fix minutes later
(both call sites now `await dispatch`, lines 2640 and 2782) and the
suites pass again (smoke 145/145, security 144/144, re-run
2026-11-29). **No patch needed** — but the coordinator's final
integration must re-run `test-smoke.js` + `test-security.js` after
merging all Phase 7 server.js changes, because a half-integrated edit
fails exactly this way and is invisible to `/health` (which does not go
through `dispatch`).

## Out of scope for this patch spec (separate workstreams)

- `db-pg.js` (Postgres driver swap) — the migration proves the **data**
  moves; the app does not run on Postgres yet (see `README.md`).
- Inbound SMS webhook, live routing in fares, per-platform push split,
  BUBU LLM — see `PRODUCTION.md` §5.
