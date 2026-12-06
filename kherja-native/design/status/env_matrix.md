# BUBU backend: environment variable matrix (2026-12-06)

Source: every `process.env.*` / `env.*` read in `backend/server/*.js` and `backend/scripts/*.js` (grep, not memory). Nothing here was set anywhere: this is a plan.
Legend: **Req** = required in staging/prod (S = staging, P = production). **Where** = Render env var (dashboard, secret), GitHub secret (CI only), or **never** (do not set at all). **Who** = always the user: the agent has no access to Render/Supabase.

## Secret-handling rule
1. A secret exists in exactly one place: the **Render environment** of the service that needs it (Render dashboard > service > Environment; "sync: false" in the Blueprint so it is prompted for, never stored in git).
2. **Never in GitHub**: not in the repo, not in `.env` files, not in PR text, not in issues, not in commit messages, not in screenshots/logs. `.env.example` has only empty values.
3. GitHub secrets only if a CI job needs them (none exists today; Bitrise holds the Android/iOS signing material separately). The API's runtime secrets (`DATABASE_URL`, `TOKEN_SECRET`, `PIN_ENC_KEY`, `GEMINI_API_KEY`, `SMS_API_KEY`, `PAYMENTS_*`, FCM/APNs keys) are NOT needed by CI.
4. The apps never hold a server key (BUBU AI key is server-side only).
5. `/health` and `/config/capabilities` print provider *names and configured yes/no*, never values (checked by `staging-smoke.js`).
6. If a secret ever lands in git/chat/log: rotate it first (Supabase: reset DB password; Render: new `TOKEN_SECRET` signs everyone out; `PIN_ENC_KEY` rotation makes stored owner PIN copies unreadable, 409 `PIN_NOT_RECOVERABLE`, verification unaffected).

## A. Core / safety guards (server.js, db.js)
| Variable | Purpose | Req | Secret? | Default | Where | Who |
|---|---|---|---|---|---|---|
| `NODE_ENV` | `production` turns on the fail-closed guards (below). Staging should also use `production` so the guards are exercised | S,P | no | `development` | Render env var | user |
| `PORT` | listen port | no (Render injects `PORT`) | no | 8080 | Render sets it | n/a |
| `TOKEN_SECRET` | HMAC key for access tokens. Production refuses to boot if unset or < 32 chars | S,P | **yes** | dev default (insecure, warns) | Render env var (Blueprint `generateValue: true` is fine for staging) | user |
| `PIN_ENC_KEY` | encrypts the owner-viewable copy of delivery PINs. Production refuses to boot if unset, < 32 chars, or equal to `TOKEN_SECRET` | S,P | **yes** | falls back to TOKEN_SECRET only outside production | Render env var (different value from TOKEN_SECRET) | user |
| `DEMO_OTP` | `true` = fixed OTP `1234` returned in the send-otp response: **anyone can sign in as anyone (including super_admin +213555000000)**. Server refuses `DEMO_OTP=true` + `NODE_ENV=production`, but only if `NODE_ENV` is also set | must be **unset / false** in S,P | n/a | false | **never set it**. CHECK the existing production service: its env has a `DEMO_OTP` key whose value is unknown | user |
| `TESTER_MODE` | `true` enables the 4 fictional tester logins (fixed OTP). Staging only | S only | no | off | Render env var on the staging service ONLY; **never** on public production | user |
| `TESTER_OTP` | the tester OTP. 4 digits. **Mandatory** when `TESTER_MODE=true` + `NODE_ENV=production` (no default) | S (if tester) | yes (treat as one) | 2468 outside production | Render env var (`sync:false`) | user |
| `TRUST_PROXY` | `true` = client IP is the LAST `X-Forwarded-For` hop. Without it every client shares the proxy's IP and the per-IP OTP limits (15/h, 30 verifies/10 min) become **global**; with it on a proxy that does not append the client IP the header is spoofable. Render: set `true` and verify (NOT-TESTED, see readiness checklist) | S,P (behind Render/nginx) | no | false | Render env var | user |
| `NODE_VERSION` | Render-only: pins the Node runtime. Staging pins `24.22.1` (Render's documented default for new Node services; `package.json` engines is `>=24`, unbounded). The start command was rehearsed on this exact version | S,P | no | Render default | in `render.yaml` (value is not secret) | already set |
| `CORS_ORIGINS` | comma list of allowed cross-origin origins; empty = same-origin only (the `/admin` console needs none; native apps need none) | no | no | empty | Render env var | user |
| `SMS_GATEWAY_SECRET` | shared secret for the SMS gateway to POST `/offline-requests`. Unset = intake disabled | only if offline SMS intake is used | **yes** | unset | Render env var | user |
| `RETENTION_DAYS` | purge age for mesh_events / delivery_pin_events / offline confirmations; also AI 90-day cut | no | no | 90 | Render env var | user |
| `OTP_PURGE_INTERVAL_MS` | expired-OTP purge period | no | no | 600000 | leave unset | n/a |
| `SEED_DEMO_FOOD` | production skips demo restaurants unless `true` | no (staging copy only) | no | unset | leave unset | n/a |

## B. Database (db.js, pgwire.js)
| Variable | Purpose | Req | Secret? | Default | Where | Who |
|---|---|---|---|---|---|---|
| `DB_DRIVER` | `postgres` (alias `pg`) or `sqlite`. `NODE_ENV=production` **requires** `postgres` (SQLite never serves production) | S,P = `postgres` | no | sqlite | Render env var | user |
| `DATABASE_URL` | full connection URL incl. password (use the Supavisor **session** pooler string, port 5432, `?sslmode=verify-full`). See `supabase_integration_plan.md` | S,P | **YES** | none | Render env var ONLY (`sync:false`). Never GitHub, never a file | user |
| `PGSSLROOTCERT` | path to the Supabase CA file for `verify-full`/`verify-ca` | S,P | no (CA is public) | none | Render env var = `/etc/secrets/supabase-ca.crt` + Render **Secret File** with the same name | user |
| `PGSSLMODE` | sslmode when not given in the URL | no | no | `prefer` (= NO TLS in this driver) | put `?sslmode=verify-full` in the URL instead | user |
| `PGHOST` `PGPORT` `PGDATABASE` `PGUSER` `PGPASSWORD` | libpq-style alternative to `DATABASE_URL` (`DATABASE_URL` wins). `USER` is read as the fallback user name | no | `PGPASSWORD` yes | 127.0.0.1 / 5432 | do not use on Render; use `DATABASE_URL` | n/a |
| `KHERJA_DB` | SQLite file path (dev only; ignored on Postgres) | no | no | `server/kherja.db` | never in S/P | n/a |
| `SQLITE_SYNCHRONOUS` | `NORMAL` (default) / `FULL` / `EXTRA` fsync policy, SQLite only | no | no | NORMAL | leave unset | n/a |

## C. SMS / OTP (sms.js, server.js)
| Variable | Purpose | Req | Secret? | Default | Where | Who |
|---|---|---|---|---|---|---|
| `SMS_PROVIDER` | `log` (nothing sent; send-otp then answers 503 `SMS_NOT_CONFIGURED` outside demo/tester) or `http` | **P: `http`** (without it nobody except testers can sign in); S optional | no | log | Render env var | user |
| `SMS_PROVIDER_KIND` | `generic` / `twilio` / `vonage` | with http | no | generic | Render env var | user |
| `SMS_PROVIDER_URL` | provider endpoint (generic; optional override otherwise) | with generic | no | provider default | Render env var | user |
| `SMS_API_KEY` / `SMS_API_SECRET` | provider credentials (Twilio SID/token, Vonage key/secret, generic bearer) | with http | **yes** | none | Render env var (`sync:false`) | user |
| `SMS_SENDER_ID` | sender name/number | with http | no | none | Render env var | user |
| `OTP_PHONE_HOURLY_LIMIT` `OTP_IP_HOURLY_LIMIT` `OTP_IP_PHONE_10MIN_LIMIT` `OTP_VERIFY_PHONE_10MIN_LIMIT` `OTP_VERIFY_IP_10MIN_LIMIT` | durable OTP rate-limit knobs (defaults 5 / 15 / 3 / 10 / 30). `DEMO_OTP=true` multiplies defaults by 1000 | no | no | strict | leave unset | n/a |

## D. BUBU AI (gemini.js, ai.js, sched.js)
| Variable | Purpose | Req | Secret? | Default | Where | Who |
|---|---|---|---|---|---|---|
| `GEMINI_API_KEY` | server-side Gemini key. Unset => AI endpoints answer 503 `AI_NOT_CONFIGURED`, capability `bubu_ai=false` (apps hide/disable the feature honestly) | only if AI is wanted | **YES** | none | Render env var (`sync:false`); apps never see it | user |
| `GEMINI_MODEL` | model id | no | no | code default (`gemini.js`) | Render env var (verify the id is available to your key) | user |
| `AI_PROVIDER` | `double` = deterministic test double. **Ignored when `NODE_ENV=production`** (code guard) | **never** in S/P | no | unset | never | n/a |
| `AI_DOUBLE_SCRIPT` `AI_DOUBLE_LOG` | test double script/log files | tests only | no | unset | never | n/a |
| `AI_TEST_CLOCK` | allows the clock override on `/admin/scheduling/tick` | tests only: **never in S/P** | no | unset | never | n/a |
| `AI_DAILY_CALL_CAP` `AI_MSG_PER_MIN` | per-user model-call cap (100/day) and message rate (10/min): cost + abuse control | no | no | 100 / 10 | Render env var if you want to change | user |
| `AI_RETENTION_DAYS` | AI conversation retention | no | no | 30 | Render env var | user |
| `AI_NIGHT_DISPATCH_HOUR` `AI_URGENT_HOURS` `AI_PROPOSALS_PER_RIDE` `AI_PROACTIVE_DAILY_CAP` `AI_MIN_LEAD_MIN` | scheduling behaviour (night dispatch hour Algiers, urgent window, proposals/ride, proactive notifications/day, min lead minutes) | no | no | 20 / 6 / 5 / 12 / 30 (`.env.example` says 20h; code default is 20) | leave unset | n/a |

## E. Push (push.js)
| Variable | Purpose | Req | Secret? | Default | Where | Who |
|---|---|---|---|---|---|---|
| `PUSH_PROVIDER` (`PUSH_PROVIDER_ANDROID`, `PUSH_PROVIDER_IOS`) | `log` (console only) / `fcm` / `apns` | for real push | no | log | Render env var | user |
| `FCM_SERVICE_ACCOUNT_PATH` | path to the Firebase service-account JSON | with fcm | **YES (file)** | none | Render **Secret File** (e.g. `/etc/secrets/fcm.json`); never in git | user |
| `FCM_PROJECT_ID` | optional if in the JSON | no | no | from JSON | Render env var | user |
| `FCM_SERVER_KEY` | legacy key: **not supported** (Google shut the API down) | never | yes | | never | n/a |
| `APNS_KEY_ID` `APNS_TEAM_ID` `APNS_BUNDLE_ID` `APNS_ENVIRONMENT` | APNs token auth identifiers | with apns | ids no | none | Render env var | user |
| `APNS_KEY_PATH` | path to the `.p8` key | with apns | **YES (file)** | none | Render Secret File | user |
| `PUSH_RETRY_MAX_ATTEMPTS` `PUSH_RETRY_BASE_DELAY_MS` | retry tuning | no | no | 3 / 200 | leave unset | n/a |
| `FCM_API_BASE_URL` `FCM_OAUTH_URL` `APNS_BASE_URL` | test-only endpoint overrides | never in S/P | no | | never | n/a |

## F. Payments / maps / storage
| Variable | Purpose | Req | Secret? | Default | Where | Who |
|---|---|---|---|---|---|---|
| `PAYMENTS_PROVIDER` | `manual` (no real charge) or `http` | no (launch with cash/manual) | no | manual | Render env var | user |
| `PAYMENTS_PROVIDER_URL` `PAYMENTS_SUCCESS_URL` `PAYMENTS_CANCEL_URL` | aggregator endpoint and return URLs | with http | no | | Render env var | user |
| `PAYMENTS_API_KEY` | aggregator secret key | with http | **yes** | | Render env var (`sync:false`) | user |
| `PAYMENTS_WEBHOOK_SECRET` | HMAC secret for `/payments/webhook`; endpoint refuses everything while empty | with http | **yes** | | Render env var (`sync:false`) | user |
| `MAPS_PROVIDER` | `haversine` (default, no key) / `google` / `mapbox`. Today fares always use haversine (sync handlers) | no | no | haversine | Render env var | user |
| `MAPS_API_KEY` | key for google/mapbox | with those | **yes** | | Render env var | user |
| `MAPS_PROVIDER_URL` | test-only override | never | no | | never | n/a |
| `STORAGE_PROVIDER` | `local` (files on the instance disk: **lost on every redeploy/restart on Render free**) or `s3` | **P: `s3`** (driver documents must survive) | no | local | Render env var | user |
| `STORAGE_ENDPOINT` `STORAGE_BUCKET` `STORAGE_REGION` | S3-compatible target | with s3 | no | | Render env var | user |
| `STORAGE_ACCESS_KEY` `STORAGE_SECRET_KEY` | S3 credentials | with s3 | **yes** | | Render env var (`sync:false`) | user |
| `STORAGE_LOCAL_DIR` `STORAGE_LOCAL_SIGNING_SECRET` | local provider dir / URL signing secret (set a long random secret if `local` is used at all) | local only | signing secret yes | | Render env var | user |
| `STORAGE_PUBLIC_BASE_URL` `STORAGE_MAX_FILE_BYTES` | optional public base (leave unset for documents) / 10 MiB cap | no | no | | leave unset | n/a |

## G. Test / tooling only (never set on staging or production)
`KHERJA_BASE` (suite base URL), `BUBU_TEST_PG_URL`, `BUBU_TEST_PG_CA`, `BUBU_TEST_VERBOSE`, `FAULT_AT` (migration-crash harness), `DBJS`, `LT_JSON LT_SERVER LT_PORT LT_DB LT_NODE_ARGS LT_CONCS LT_READ_SEC LT_WRITE_SEC LT_WRITE_CONC LT_PARCEL_SEC` (loadtest.js), `AI_PROVIDER=double`, `AI_TEST_CLOCK`. Smoke script: `SMOKE_BASE`, `SMOKE_TESTER_OTP`, `SMOKE_DB` (local scratch DB only, for the commission-block check).
Not read by the server although listed in `.env.example`: `BUBU_LLM_API_KEY`, `BUBU_LLM_PROVIDER` (reserved, no effect).

## H. What the user must add themselves
Staging (`bubu-api-staging`): `DATABASE_URL` (from the NEW `bubu-staging` Supabase project, session pooler, verify-full), the CA as Render Secret File `supabase-ca.crt`, `TESTER_OTP` (4 digits you choose). `TOKEN_SECRET` and `PIN_ENC_KEY` are generated by Render in the Blueprint (`generateValue: true`), or paste two different `openssl rand -hex 32` values. Optional: `GEMINI_API_KEY`.
Production (when you decide to launch; separate task): `DB_DRIVER=postgres`, `DATABASE_URL` (separate Supabase project from staging), `TOKEN_SECRET`, `PIN_ENC_KEY`, `NODE_ENV=production`, `TRUST_PROXY=true`, `SMS_PROVIDER=http` + provider keys, `STORAGE_PROVIDER=s3` + keys, `PGSSLROOTCERT`; `DEMO_OTP` and `TESTER_MODE` absent. Then `GEMINI_API_KEY`, FCM secret file, payment keys as each feature goes live.
Check today (existing `bubu-api` service, keys only `DEMO_OTP`, `NODE_ENV`, `TOKEN_SECRET`): open the `DEMO_OTP` value in the Render dashboard; if it is `true` and the old code still honours it with a non-production `NODE_ENV`, anyone can sign in as anyone. Set it to `false` or delete the key now (a settings change redeploys that service on the old code, which is the intended safe direction).
