# BUBU — Production Deployment Guide (Phase 5)

How to take the backend from `node server.js` on a laptop to a real,
always-on production service. Nothing in this document invents a
credential: every key/account below is something the user (or the business)
must obtain from the provider. Until those accounts exist, the server runs
in its safe defaults — log SMS, manual payments, log push, haversine maps —
and **no external service is claimed to work**.

Related docs: `server/README.md` (env vars + provider interfaces),
`server/.env.example` (every variable, all values empty),
`server/sms.js`, `server/payments.js`, `server/push.js`, `server/maps.js`.

## 1. Provider options (researched 2026-11-29)

Prices below are what the providers' own pages / reputable comparisons
showed on that date; they change — re-check the linked page before
budgeting. Anything marked **unverified** could not be confirmed from an
official source and must be confirmed with the provider.

### 1a. SMS / OTP — to Algerian numbers (Djezzy / Mobilis / Ooredoo)

| Provider | What you need | Signup / docs | Pricing note |
|---|---|---|---|
| **Twilio** (international) | Twilio account, Account SID + Auth Token, a Twilio sender number | https://www.twilio.com/try-twilio — Algeria pricing: https://www.twilio.com/en-us/sms/pricing/dz | **Verified (Twilio's own page, Nov 2026):** Algeria outbound SMS ≈ $0.2575/message (third-party comparison, Jan 2025 rate). Per-segment, plus carrier fees. |
| **Vonage** (international) | Vonage account, API key + API secret, sender ID | https://www.vonage.com/ — Verify pricing: https://www.vonage.com/communications-apis/verify/pricing/ | **Verified (Vonage's own page):** Verify Conversion $0.06084 per successful verification + messaging rates; plain SMS from ≈ $0.0086/message globally (Algeria-specific SMS rate **unverified** — check the Vonage dashboard pricing by destination). |
| **Mobilis B-SMS** (local) | Business account with Mobilis (ATM); B-SMS is its bulk business-SMS web platform (custom sender name, scheduled sends) | Contact Mobilis business sales; no public self-serve API docs found (**unverified** — no official API URL could be confirmed) | **Unverified.** Local SMS is generally 5–8 DZD/message per third-party comparisons; confirm with Mobilis. |
| **Djezzy business SMS** (local) | Business contract with Djezzy (Optimum Telecom Algérie) | Contact Djezzy business sales; no public self-serve API docs found (**unverified**) | **Unverified.** Third-party comparisons quote 5–7 DZD/message domestic; confirm with Djezzy. |
| **Ooredoo Algérie business SMS** (local) | Business contract with Ooredoo (WTA) | Contact Ooredoo business sales; no public self-serve API docs found (**unverified**) | **Unverified.** Third-party comparisons quote 6–8 DZD/message domestic; confirm with Ooredoo. |
| **Local aggregators** (eliteSMS / NOTIF+ by ICOSNET / Africala / D7 Networks / SMS.to) | Aggregator account + API key; sender-name registration | eliteSMS / NOTIF+ / Africala / D7 / SMS.to websites (see §1a notes) | **Unverified** per provider — most publish no public price list; request a quote. Aggregators with a JSON HTTP API fit `SMS_PROVIDER_KIND=generic`; SMPP-only providers do **not** fit this interface. |

**Recommendation:** start with **Twilio** (fastest to a working OTP — one
account, no Algerian business contract) and switch to a **local operator /
aggregator** once volume justifies it, because local SMS (≈ 5–8 DZD) is an
order of magnitude cheaper than international SMS (≈ $0.26 ≈ 35 DZD at
typical rates). BUBU Offline also needs **inbound** SMS (passengers text
`KHERJA <pickup> > <dropoff> <fare> DA` to a BUBU number): that needs a
receiving number/short code from the chosen provider plus a small inbound
webhook — **not built yet** (today the gateway submits via
`X-SMS-Gateway-Secret` to `POST /offline-requests`; see §5).

**Wiring:** `SMS_PROVIDER=http`, `SMS_PROVIDER_KIND=generic|twilio|vonage`,
`SMS_PROVIDER_URL`, `SMS_API_KEY`, `SMS_API_SECRET`, `SMS_SENDER_ID`
(see `.env.example`). `SMS_GATEWAY_SECRET` (already exists) stays as the
shared secret for the SMS gateway's inbound submissions.

### 1b. Digital payments — CIB / EDAHABIA (SATIM)

| Option | What you need | Signup / docs | Pricing note |
|---|---|---|---|
| **SATIM direct (via your bank)** | Algerian business: registre de commerce + CNRC e-commerce code, business bank account, CIBWEB application, SATIM certification (test cards from SATIM's own pack) | https://cibweb.dz/ (GIE Monétique portal) | **Verified from bank-published fee schedules (Nov 2026, third-party guides):** 50,000 DA joining fee (excl. VAT), 10 DA per payment up to 5,000 DA then 0.7% capped at 300 DA, yearly fee 10,000–150,000 DA. Confirm with your bank — fees change. |
| **Chargily Pay** (aggregator on SATIM) | Chargily account (email signup, test mode first), public + secret API keys, webhook URL registered | https://pay.chargily.net/ — API docs via Chargily's developer docs / GitHub SDKs | **Verified (Chargily materials):** no setup fee, no monthly subscription; card-scheme fees are set by SATIM/acquiring bank (**unverified** exact %). Test mode is free. |
| **DzWallet** (aggregator on SATIM) | DzWallet merchant account, KYC, public + secret keys, registered domain | https://dzwallet.app/api-documentation | **Unverified** pricing. Webhook signature: `X-DzWallet-Signature: t=<unix>,v1=<hex>`, `v1 = HMAC-SHA256(secret, t + "." + raw body)` — the server's verifier supports this shape. |
| **SofizPay / Slick-Pay / PayPart / Guiddini** (other aggregators) | Merchant account + RC + bank account + API keys | Each provider's own site | **Unverified** — compare fees and onboarding time before choosing. |
| **BaridiMob (Algérie Poste)** | CCP / Compte Marchand at a post office | Algérie Poste / BaridiMob | **Not integrated** — transfers are manual (rider sends money, admin verifies). No API is wired; treat like manual-admin-confirm. |

**Rules that apply to every option:** Law 18-05 on e-commerce requires a
trade-register registration and a website hosted in Algeria with a
`.com.dz` domain. A payment is only `paid` when the **signed webhook**
(or a server-side status check) says so — a redirect to a success page is
never proof. Test cards come **only** from SATIM's / the aggregator's own
certification pack; no test card numbers are reproduced anywhere in this
repo.

**Wiring:** `PAYMENTS_PROVIDER=http`, `PAYMENTS_PROVIDER_URL` (the
aggregator's checkout endpoint), `PAYMENTS_API_KEY` (secret key),
`PAYMENTS_WEBHOOK_SECRET`, `PAYMENTS_SUCCESS_URL`,
`PAYMENTS_CANCEL_URL`. Webhook URL to register:
`https://<your-domain>/api/v1/payments/webhook`. Until then
`PAYMENTS_PROVIDER=manual` (default): digital payments stay `pending`
until a super_admin confirms them.

### 1c. Push notifications

| Provider | What you need | Signup / docs | Pricing note |
|---|---|---|---|
| **Firebase Cloud Messaging (FCM)** — Android (+ iOS if the app uses Firebase) | Firebase project + service-account JSON (Console > Project settings > Service accounts > Generate new private key) | https://console.firebase.google.com/ — docs: https://firebase.google.com/docs/cloud-messaging | **Verified:** FCM sending is no-cost on Firebase Spark/Blaze plans. The legacy server-key API was shut down in 2024 — only HTTP v1 (service account) works. |
| **Apple Push Notification service (APNs)** — iOS | Apple Developer account ($99/yr), App ID with Push capability, .p8 key (Key ID + Team ID + bundle ID) | https://developer.apple.com/documentation/usernotifications/establishing-a-token-based-connection-to-apns | **Verified:** APNs itself is free; the cost is the Apple Developer Program membership. The .p8 file is downloadable **once** — losing it means revoking and re-creating the key. |

**Wiring:** `PUSH_PROVIDER=fcm|apns`, `FCM_SERVICE_ACCOUNT_PATH`,
`FCM_PROJECT_ID`, `APNS_KEY_ID`, `APNS_TEAM_ID`, `APNS_BUNDLE_ID`,
`APNS_KEY_PATH`, `APNS_ENVIRONMENT`. One provider serves both platforms
in this server (FCM can deliver to iOS tokens too if the iOS app is built
with Firebase; otherwise use APNs for iOS — a per-platform split is future
work). Dead tokens (APNs 410 / FCM UNREGISTERED) are deleted from
`push_devices` automatically.

### 1d. Maps / routing

| Provider | What you need | Signup / docs | Pricing note |
|---|---|---|---|
| **Google Maps Platform** (Directions / Routes API) | Google Cloud project, API key, Directions API enabled, billing enabled | https://console.cloud.google.com/google/maps-apis | **Verified (Google pricing, 2026):** Compute Routes Essentials $5/1,000 requests after 10,000 free/month; subscriptions from $100/mo (Starter, 50k calls). |
| **Mapbox** (Directions API v5) | Mapbox account, access token | https://account.mapbox.com/ | **Verified (Mapbox pricing, 2026):** Directions free up to 100,000 requests/month, then $2/1,000. |
| **OpenStreetMap-based** (OSRM / Valhalla self-hosted, or Nominatim for geocoding) | Your own server (OSRM) or a hosted provider | https://project-osrm.org/ | **Verified:** OSRM software is free/open-source; you pay only for the server that runs it. Routing quality in Algeria is **unverified** — test routes in Algiers before relying on it. |

**Wiring:** `MAPS_PROVIDER=google|mapbox`, `MAPS_API_KEY`. **Important
limitation:** the server's request handlers are synchronous, so the fare
path always uses haversine today; a live provider only takes effect
through `maps.routeDistanceAsync()` in future async code. Setting
`MAPS_PROVIDER` alone does **not** change fares — this is deliberate
(fares must keep working when the provider is down). The clients already
use MapKit (iOS) / Maps Compose (Android) for display; the server-side
provider is for fare/ETA accuracy.

### 1e. Hosting + managed Postgres

| Option | What you need | Pricing note (verified from 2026 comparisons — re-check before committing) |
|---|---|---|
| **Render** | Git repo, Render account | Web service Starter $7/mo (512 MB, always-on) + managed Postgres from ~$6/mo (256 MB). Free tier exists but spins down after 15 min — not for production. |
| **Fly.io** | `flyctl`, Fly account | Shared-cpu machine from ~$2–4/mo + managed Postgres from $4/mo (Developer, pauses when idle) / $38/mo (Basic). Per-second billing; cheapest at small scale, spikiest. |
| **Railway** | Git repo, Railway account | Hobby $5/mo (incl. $5 credit) / Pro $20/mo (incl. $20 credit); compute metered ≈ $20/vCPU-mo + $10/GB-RAM-mo; Postgres metered on top. **Note (Oct 2026):** Railway disclosed a security incident exposing some customer env vars — rotate any secret ever stored there. |
| **VPS (Hetzner / similar)** | VPS account, your own setup | From ≈ €4/mo flat for 2 vCPU / 4 GB — cheapest at steady load, but you own OS patching, Postgres, backups and TLS yourself. |

**Recommendation:** **Render** (simplest predictable bill, managed
Postgres + automatic HTTPS) unless the team is comfortable running a VPS.
Any host works — the server is a single Node process with no build step.

## 2. Production deployment steps

### 2.1 Prepare

1. `git` the repo (or copy `backend/` to the host). Never copy a filled
   `.env` — set variables in the host's dashboard / secret store.
2. Node **24** (`node --version` must be ≥ 24 — the server uses
   `node:sqlite`, which needs Node 22.5+; the project pins 24).
3. Set the required env vars (see §3). At minimum: `NODE_ENV=production`,
   `TOKEN_SECRET` (long random, e.g. `openssl rand -hex 32`),
   `DEMO_OTP=false` (or unset — false is the default), `PORT`,
   `CORS_ORIGINS` (only if a browser client on another origin calls the
   API; the same-origin admin console needs no entry).
4. `DEMO_OTP` must be **unset/false** in production. With it on, the OTP
   is returned in the API response — anyone can log in as anyone.
5. `TOKEN_SECRET` must be set in production — the server **refuses to
   start** without it when `NODE_ENV=production`.

### 2.2 Run it so it survives restarts

The server is a single process; use a process manager. Either:

**PM2:**
```bash
npm install -g pm2
pm2 start server.js --name kherja-api -- --port 8080   # or set PORT in env
pm2 save
pm2 startup   # follow the printed command so PM2 restarts on boot
```

**systemd** (`/etc/systemd/system/kherja.service`):
```ini
[Unit]
Description=BUBU API
After=network.target

[Service]
Type=simple
User=kherja
WorkingDirectory=/opt/kherja/backend/server
EnvironmentFile=/opt/kherja/.env
ExecStart=/usr/bin/node server.js
Restart=always
RestartSec=5

[Install]
WantedBy=multi-user.target
```
```bash
sudo systemctl daemon-reload && sudo systemctl enable --now kherja
```

### 2.3 Reverse proxy + HTTPS

Put nginx (or Caddy, or the host's load balancer) in front; never expose
Node directly:

```nginx
server {
  listen 443 ssl;
  server_name api.kherja.dz;
  ssl_certificate /etc/letsencrypt/live/api.kherja.dz/fullchain.pem;
  ssl_certificate_key /etc/letsencrypt/live/api.kherja.dz/privkey.pem;
  location / {
    proxy_pass http://127.0.0.1:8080;
    proxy_set_header Host $host;
    proxy_set_header X-Forwarded-For $proxy_add_x_forwarded_for;
  }
}
```
Get the certificate with Let's Encrypt (`certbot --nginx -d api.kherja.dz`).
The admin console is served same-origin at `/admin` — no extra vhost
needed, but **restrict it**: put `/admin` behind the proxy's basic auth,
an IP allow-list, or a VPN (see §2.5). The API itself must be HTTPS-only:
the apps must point at `https://…`, never `http://…` (Android release
builds forbid cleartext; iOS App Transport Security does too).

### 2.4 SQLite → managed Postgres migration path

> **Phase 8 update (2026-11-29, workstream P1): IMPLEMENTED.** The
> server runs on Postgres in production (`DB_DRIVER=postgres`) and on
> SQLite in local dev, behind one synchronous API in `db.js` — no
> `server.js` query was rewritten. The driver is zero-dependency
> (pure-JS wire protocol in `backend/server/pgwire.js` + `pg-worker.js`,
> SCRAM-SHA-256 auth, no `pg` npm package — the zero-dep policy was
> NOT relaxed). `NODE_ENV=production` refuses to start on SQLite, and
> `DB_DRIVER=postgres` with Postgres unreachable fails loudly (no
> silent fallback). Full suites pass against Postgres; see
> `PHASE8_WORKSTREAM_P1.md` for commands and counts.

The server uses SQLite (`node:sqlite`, file `kherja.db`) for local
development. For production use managed Postgres:

| What changes | Detail |
|---|---|
| Driver | `node:sqlite` (`DatabaseSync`) → zero-dependency wire-protocol client (`backend/server/pgwire.js`, worker thread `pg-worker.js`) behind the same `db.js` exports. No `pg` npm package, no `db-pg.js` file. |
| Connection | One `DatabaseSync` file → one Postgres connection from `DATABASE_URL` (set by the host; never commit it), `?sslmode=require` for managed hosts that enforce TLS. |
| Queries | `db.prepare('…').run/get/all` is unchanged — the driver renumbers `?` → `$1, $2…` itself, and normalises results to SQLite semantics (`NUMERIC` → `Number`, `BOOLEAN` → `1`/`0`, `TIMESTAMPTZ` → ISO `Z` string, `rowid` → `ctid`, `LIKE` → `ILIKE`, `is_online = 1` → `= TRUE`, `BEGIN IMMEDIATE` → `BEGIN`). |
| Transactions | `withTransaction(db, fn)` is unchanged. On Postgres every statement inside a transaction is wrapped in a `SAVEPOINT`, so a caught error mid-transaction does not abort the rest of it (SQLite semantics). |
| Schema | Applied from `backend/migrations/postgres.sql` on every boot (all `IF NOT EXISTS` + `ADD COLUMN IF NOT EXISTS`) — safe on fresh AND existing databases. Differences handled by the driver: `PRAGMA foreign_keys` (Postgres enforces FKs by default), `datetime` handling (ISO strings → `TIMESTAMPTZ`, session timezone forced to UTC), `ON CONFLICT … DO NOTHING` (already Postgres syntax). |
| Migrations | Data moves with `backend/scripts/migrate-sqlite-to-pg.js migrate` (schema + COPY in FK order + per-table count verification). The SQLite `migrate()` steps stay SQLite-only; the Postgres equivalents live in `pgMigrate()` in `db.js`. |
| Seed data | `seed()` in production inserts `platform_config` ONLY — no demo users, rides or parcels (Phase 8 P6). Create the real super_admin account through the API afterwards; never ship demo users or the demo OTP into production. |
| What stays in SQLite | Local development keeps SQLite (zero setup, `node server.js` just works). `db.js` holds both drivers behind `openDb()`; `server.js` queries were not rewritten. |

**Do not attempt the migration as a drive-by change.** It is a
half-day-plus job (driver swap + placeholder renumbering + data copy +
verification) and must be tested on a staging copy first, with the
smoke + security suites re-run against Postgres before any cutover.
(Phase 8 did exactly that on this VM; repeat it on staging hardware
before cutover.)

### 2.5 Security checklist (production)

- [ ] `NODE_ENV=production`, `TOKEN_SECRET` set (random, ≥ 32 bytes),
      `DEMO_OTP` unset/false.
- [ ] HTTPS only; HSTS on the proxy (`add_header Strict-Transport-Security`).
- [ ] `/admin` restricted (VPN / IP allow-list / proxy basic auth) — the
      console is a super_admin tool, not a public page.
- [ ] `CORS_ORIGINS` lists only the real app/admin origins (default is
      same-origin only — safest).
- [ ] Secrets only in the host's secret store / `EnvironmentFile` with
      `0600` permissions; never in git, never in a chat, never in a
      screenshot.
- [ ] `SMS_GATEWAY_SECRET` set (long random) if the SMS gateway submits
      offline requests; rotate it if it ever leaks.
- [ ] `PAYMENTS_WEBHOOK_SECRET` set before registering the webhook URL.
- [ ] FCM service-account JSON / APNs `.p8` stored on the server only
      (`0600`, outside the repo), never committed.
- [ ] Super_admin account: change the seeded phone/name if the demo
      `+213555000000` account is still in use; give real staff restricted
      `admin` accounts with only the permissions they need (Phase 3).
- [ ] Rate limits are in the code (OTP 5/phone/hour, BUBU 20/user/min,
      offline 5/phone/hour) — if abuse appears, add proxy-level limiting
      too.

### 2.6 Backups

- **SQLite (current):** copy `kherja.db` nightly (`cp` while the server is
  running is safe enough for SQLite in WAL-off mode at this scale, but
  prefer `sqlite3 kherja.db ".backup /backup/kherja-YYYY-MM-DD.db"`), keep
  30 days, store off the server. Test a restore: copy the backup to a
  scratch path, start the server with `KHERJA_DB=<backup>`, check
  `/health` and a login.
- **Postgres (after migration):** use the host's managed backups (Render /
  Railway / Fly all offer automated backups + point-in-time recovery on
  paid plans) **and** a nightly `pg_dump`. Same restore test, monthly.
- **What must be backed up besides the DB:** the env file / secret store
  contents (encrypted, offline), the FCM service-account JSON, the APNs
  `.p8` (both downloadable once — if lost, they must be revoked and
  re-created).

### 2.7 Logs + health checks

- Logs go to stdout (`[kherja] …`, `[sms] …`, `[push] …`, `[payments] …`).
  The process manager should capture them (PM2 logs / `journalctl -u
  kherja`). Never log OTP codes, tokens, or secrets — the code already
  avoids this (the SMS log provider redacts sensitive text).
- Health check: `GET /health` → `{ status: "ok", …, providers: { sms,
  payments, push, maps } }` (names + `configured` flags, no secrets).
  Point the host's health check / uptime monitor at it. Alert on:
  non-200, `demo_otp: true`, or any provider flipping to
  `configured: false` after it was configured.
- Log rotation: `logrotate` for file logs, or the host's log retention.
- On-call runbook (minimum): restart the service (`systemctl restart
  kherja` / `pm2 restart kherja-api`); if the DB is corrupt, restore the
  last backup to a scratch path first and verify before replacing the
  live file.

## 3. Environment variables (production)

See `server/.env.example` for the full list with comments. The ones that
matter for launch:

| Variable | Production value |
|---|---|
| `NODE_ENV` | `production` |
| `PORT` | `8080` (or the host's port) |
| `TOKEN_SECRET` | long random secret (required — server refuses to start without it) |
| `DEMO_OTP` | `false` (or unset) |
| `CORS_ORIGINS` | real origins only, e.g. `https://app.kherja.dz,https://admin.kherja.dz` |
| `SMS_PROVIDER`, `SMS_PROVIDER_KIND`, `SMS_PROVIDER_URL`, `SMS_API_KEY`, `SMS_API_SECRET`, `SMS_SENDER_ID` | from §1a |
| `SMS_GATEWAY_SECRET` | long random shared secret for inbound SMS submissions |
| `PAYMENTS_PROVIDER`, `PAYMENTS_PROVIDER_URL`, `PAYMENTS_API_KEY`, `PAYMENTS_WEBHOOK_SECRET`, `PAYMENTS_SUCCESS_URL`, `PAYMENTS_CANCEL_URL` | from §1b |
| `PUSH_PROVIDER`, `FCM_SERVICE_ACCOUNT_PATH`, `FCM_PROJECT_ID`, `APNS_KEY_ID`, `APNS_TEAM_ID`, `APNS_BUNDLE_ID`, `APNS_KEY_PATH`, `APNS_ENVIRONMENT` | from §1c |
| `MAPS_PROVIDER`, `MAPS_API_KEY` | from §1d (optional at launch — haversine is the default) |
| `KHERJA_DB` | path to the SQLite file (local dev only; ignored when `DB_DRIVER=postgres`) |
| `DB_DRIVER`, `DATABASE_URL`, `PGDATABASE`, `PGHOST`, `PGPORT`, `PGUSER`, `PGPASSWORD` | **Phase 8.** `DB_DRIVER=postgres` + `DATABASE_URL` (or `PG*` parts) for production. `NODE_ENV=production` refuses to start on SQLite. |
| `OTP_PURGE_INTERVAL_MS` | default 600000 (10 min); leave alone |

## 4. Pre-launch checklist — accounts & keys the user must obtain

- [ ] **Domain + DNS:** `api.kherja.dz` (and `admin.kherja.dz` if the
      console gets its own origin), `.com.dz` for the e-commerce rules.
- [ ] **Hosting account:** Render / Fly.io / Railway / VPS (see §1e).
- [ ] **TLS certificate:** Let's Encrypt via the host or `certbot`.
- [ ] **SMS provider account + key:** Twilio (fastest) or a local
      operator/aggregator contract (§1a). Plus a **receiving number** for
      BUBU Offline inbound SMS (not built yet — see §5).
- [ ] **Payment merchant account:** bank + CIBWEB/SATIM **or** Chargily
      Pay (or another aggregator) (§1b). Requires RC + CNRC e-commerce
      code + business bank account. Test-mode keys first; live keys only
      after SATIM certification.
- [ ] **Firebase project + service-account JSON** (FCM) and/or **Apple
      Developer account + .p8 key** (APNs) (§1c).
- [ ] **Maps API key:** Google Cloud or Mapbox (§1d) — optional at
      launch.
- [ ] **Secrets generated:** `TOKEN_SECRET`, `SMS_GATEWAY_SECRET`,
      `PAYMENTS_WEBHOOK_SECRET` (three different random values).
- [ ] **Super_admin account:** real phone/name; demo seed users removed
      or never seeded in production.
- [ ] **Backups + restore test** done (§2.6); **health-check monitoring**
      on (§2.7).

## 5. What is still NOT done (needs the user's accounts / a follow-up phase)

- **No external service is live.** Every provider is `NOT_CONFIGURED` by
  default; the server runs on its safe defaults and nothing is claimed
  to work until the accounts in §4 exist.
- **Inbound SMS for BUBU Offline** (passengers texting the BUBU
  number) needs a receiving number/short code + an inbound webhook that
  parses `KHERJA <pickup> > <dropoff> <fare> DA` and calls
  `POST /offline-requests` with the gateway secret. The outbound side
  (confirmations) is wired through `sms.js`; the inbound side is not.
- **Live routing in fares:** `MAPS_PROVIDER=google|mapbox` is wired only
  through the async `routeDistanceAsync()`; the synchronous fare path
  still uses haversine (documented in `maps.js`). Switching fares to
  live routing needs the handlers (or at least estimate/create) to become
  async — a deliberate follow-up, not a silent change.
- **Per-platform push split:** one `PUSH_PROVIDER` serves both iOS and
  Android today. If iOS must use APNs while Android uses FCM, the
  provider choice needs to move per device platform.
- **Postgres migration** (§2.4) — implemented in Phase 8 (zero-dependency
  driver in `db.js`/`pgwire.js`/`pg-worker.js`; full suites pass against
  Postgres — see `PHASE8_WORKSTREAM_P1.md`). Still to do before cutover:
  repeat the suite run + migration on staging hardware with a managed
  Postgres, and create the real super_admin account there.
- **BUBU LLM:** `BUBU_LLM_API_KEY` / `BUBU_LLM_PROVIDER` are still
  reserved, not wired; BUBU stays rule-based until a hosted LLM is
  chosen and funded.
- **Document storage:** driver-document uploads are still recorded with
  `local://` placeholder URLs; object storage with signed URLs is still
  to be wired (out of Phase 5 scope).
