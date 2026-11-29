# BUBU backend — Release Checklist (Phase 6, 2026-11-29)

The exact ordered steps to take this backend to production. Each step is
marked **done** (already true / completed in this phase) or
**needs-user-action** (requires an account, a decision, money, or a human
on a real host). Nothing here claims an external service works: every
provider is `NOT_CONFIGURED` by default until the accounts below exist.

Related docs: `backend/PRODUCTION.md` (provider research + deployment +
Postgres path), `backend/deploy/README.md` (deploy files + values to
supply), `backend/server/.env.example` (every env var, all values empty),
`backend/server/README.md` (env + provider interfaces).

Status key: ✅ done · ⬜ needs-user-action · 🔶 done-in-dev, must be
re-done/verified on the real production host.

## 0. Preconditions (this VM, dev)

- [x] ✅ Backend code complete through Phase 5 (112 ops / 96 paths,
      `verify-spec.py` 0 diffs — re-verified 2026-11-29, Phase 6).
- [x] ✅ Full test suites pass on copy DBs (Phase 6 run):
      `test-smoke.js` **145/145**, `test-security.js` **121/121**,
      `test-providers.js` **37/37** — all ALL PASS, zero failures.
- [x] ✅ Live dev server on `:8080` runs the current code (PID 1959,
      started 18:40:48, after the last code change 18:33:50);
      `/health` returns the providers block; `/admin` serves 200;
      seeded super_admin login works (`+213555000000`, DEMO_OTP=true,
      dev only).
- [x] ✅ Live DB backed up before the Phase 6 test run:
      `backend/server/kherja.db.bak-phase6` (2026-11-29 18:42).
- [x] ✅ Production runtime files created: `backend/deploy/`
      (`kherja.service`, `ecosystem.config.js`, `nginx/kherja.conf`,
      `deploy.sh`, `README.md`) — syntax-checked (`bash -n`,
      `node --check`, placeholder-substitution dry run, PM2 config loads).
- [x] ✅ `.env.example` verified complete against every `process.env.*`
      read in `server.js`/`db.js`/`sms.js`/`payments.js`/`push.js`/
      `maps.js` (33 vars + 2 reserved BUBU vars, all values empty).

## 1. Accounts, domain & hosting — needs-user-action

- [ ] ⬜ **Domain + DNS.** Register the API domain (e.g.
      `api.<your-domain>`) and, if the console gets its own origin,
      `admin.<your-domain>`. E-commerce rules (Law 18-05) require a
      `.com.dz` site hosted in Algeria — see `PRODUCTION.md` §1b.
- [ ] ⬜ **Hosting account.** Render (recommended: simplest predictable
      bill, managed Postgres + automatic HTTPS), Fly.io, Railway, or a
      VPS — comparison in `PRODUCTION.md` §1e. No host is chosen yet.
- [ ] ⬜ **Decide the process manager.** systemd (`deploy/kherja.service`)
      OR PM2 (`deploy/ecosystem.config.js`) — use one, not both.
- [ ] ⬜ **Decide SQLite vs Postgres for launch.** SQLite (`kherja.db`)
      is fine for a small launch; managed Postgres is the production
      target (`PRODUCTION.md` §2.4 — driver swap to `pg`, placeholder
      renumbering, data copy + row-count verification, staging test
      first). Do NOT attempt the migration as a drive-by change.

## 2. Secrets & environment — needs-user-action

- [ ] ⬜ **Create the production env file ON the host** from
      `backend/server/.env.example` (mode `0600`, owned by the service
      user). Never commit a filled `.env`; never copy one from a laptop
      over an insecure channel. `deploy.sh` refuses to run without it.
- [ ] ⬜ **Generate three different long random secrets** and put them in
      the env file (never reuse one for another purpose):
      `TOKEN_SECRET`, `SMS_GATEWAY_SECRET`, `PAYMENTS_WEBHOOK_SECRET`
      (each: `openssl rand -hex 32`).
- [ ] ⬜ **Set the production core vars:** `NODE_ENV=production`,
      `PORT` (e.g. `8080`), `KHERJA_DB` (path to the production DB file),
      `CORS_ORIGINS` (real origins only, e.g.
      `https://app.<your-domain>,https://admin.<your-domain>` — empty =
      same-origin only, safest).
- [ ] ⬜ **`DEMO_OTP` must be unset/false in production.** With it on,
      the fixed code `123456` is returned in the API response and anyone
      can log in as anyone. `deploy.sh` refuses to deploy with
      `DEMO_OTP=true`, and the server refuses to start in production
      without `TOKEN_SECRET`.
- [ ] ⬜ **Store the FCM service-account JSON and the APNs `.p8` file on
      the server only** (mode `0600`, outside the repo) when push is
      configured. The `.p8` is downloadable once — losing it means
      revoking and re-creating the key.

## 3. Deploy — needs-user-action (on the real host)

- [ ] ⬜ **Back up the database before deploying** (SQLite:
      `sqlite3 kherja.db ".backup /backup/kherja-YYYY-MM-DD.db"`; keep
      30 days, off the server). See step 8 for the restore test.
- [ ] ⬜ **Run the test suites on copy DBs first** (never the live DB):
      `node test-providers.js`, `node test-security.js`, and
      `test-smoke.js` against a scratch server on a copy DB
      (`PORT=<scratch> KHERJA_DB=<copy.db> DEMO_OTP=true`,
      `KHERJA_BASE=http://localhost:<scratch>/api/v1 node test-smoke.js`).
- [ ] ⬜ **Deploy with `backend/deploy/deploy.sh`** (supply
      `KHERJA_HOME`, `KHERJA_USER`, `ENV_FILE`, `API_DOMAIN`,
      `ADMIN_IP_1`, `KHERJA_PORT`, `SOURCE_DIR`, `MANAGER` — see
      `backend/deploy/README.md`). It copies the code (never any `.env`,
      never the live DB), installs the systemd unit or PM2 app, installs
      the nginx config, restarts, and polls `/health` — failing loudly
      on any error.
- [ ] ⬜ **Verify after deploy:** `curl https://<API_DOMAIN>/health`
      → 200 `{"status":"ok", ...}` with the providers block;
      `demo_otp` must be `false`; `/admin` serves 200 (from an allowed
      IP only); seeded super_admin login works with a real OTP (see
      step 5).
- [ ] ⬜ **Confirm the service survives a reboot:** `sudo reboot`, then
      check `/health` again (systemd `enable` / `pm2 startup` must have
      been run — `deploy.sh` does this for the chosen manager).

## 4. TLS & reverse proxy — needs-user-action

- [ ] ⬜ **TLS certificate via Let's Encrypt:**
      `sudo certbot --nginx -d <API_DOMAIN>` (paths in
      `deploy/nginx/kherja.conf`). Verify auto-renewal works
      (`certbot renew --dry-run`).
- [ ] ⬜ **nginx installed and config verified:** `sudo nginx -t`
      (nginx is NOT installed on this dev VM, so the config could not be
      syntax-checked here — check it on the host), then
      `sudo systemctl reload nginx`.
- [ ] ⬜ **HTTPS-only:** the apps must point at `https://<API_DOMAIN>`,
      never `http://` (Android release builds forbid cleartext; iOS ATS
      does too). The HTTP vhost redirects to HTTPS; only the
      `/.well-known/acme-challenge/` path stays on HTTP.
- [ ] ⬜ **`/admin` restricted by IP allow-list** (real office/VPN IPs in
      `deploy/nginx/kherja.conf` — the `<ADMIN_IP_1>` placeholder must be
      replaced; never leave `/admin` open to the world). If there is no
      fixed office IP, use a VPN and allow only its egress IP.

## 5. SMS / OTP — needs-user-action

- [ ] ⬜ **SMS provider account + key.** Fastest: Twilio (Account SID +
      Auth Token + sender number). Cheaper at volume: a local operator /
      aggregator contract (Mobilis B-SMS / Djezzy / Ooredoo business SMS
      or eliteSMS / NOTIF+ / Africala — pricing unverified, confirm with
      the provider). See `PRODUCTION.md` §1a.
- [ ] ⬜ **Set the SMS env vars** (`SMS_PROVIDER=http`,
      `SMS_PROVIDER_KIND=generic|twilio|vonage`, `SMS_PROVIDER_URL`,
      `SMS_API_KEY`, `SMS_API_SECRET`, `SMS_SENDER_ID`) and verify:
      `send-otp` to a real Algerian number delivers a code, and
      `/health` reports `sms.configured: true`. Until then OTP stays on
      the `log` provider (dev only) and real users cannot log in.
- [ ] ⬜ **BUBU Offline inbound SMS — NOT built yet.** Needs a
      receiving number/short code + an inbound webhook parsing
      `KHERJA <pickup> > <dropoff> <fare> DA`. Outbound confirmations
      are wired; inbound submission today is via logged-in user or
      `SMS_GATEWAY_SECRET` to `POST /offline-requests`.
- [ ] ⬜ **Set `SMS_GATEWAY_SECRET`** (long random) if the SMS gateway
      submits offline requests; rotate it if it ever leaks.

## 6. Payments — needs-user-action

- [ ] ⬜ **Payment merchant account.** Fastest real route: Chargily Pay
      (or DzWallet) on SATIM — test-mode keys first. Direct SATIM via
      bank + CIBWEB needs registre de commerce + CNRC e-commerce code +
      business bank account + certification. See `PRODUCTION.md` §1b.
- [ ] ⬜ **Set the payments env vars** (`PAYMENTS_PROVIDER=http`,
      `PAYMENTS_PROVIDER_URL`, `PAYMENTS_API_KEY`,
      `PAYMENTS_WEBHOOK_SECRET`, `PAYMENTS_SUCCESS_URL`,
      `PAYMENTS_CANCEL_URL`) and register the webhook URL
      `https://<API_DOMAIN>/api/v1/payments/webhook` in the provider
      dashboard. Until then `PAYMENTS_PROVIDER=manual` (default):
      digital payments stay `pending` until a super_admin confirms them.
- [ ] ⬜ **Test a real payment end-to-end in test mode first** (provider's
      own test cards only — no test card numbers are reproduced anywhere
      in this repo), including a bad-signature webhook → 401 and a replay
      → `already_paid: true`. A redirect to a success page is NEVER proof
      of payment — only the signed webhook (or a status check) is.
- [ ] ⬜ **Live keys only after SATIM certification.** Do not flip
      test-mode keys to live without it.

## 7. Push & maps — needs-user-action

- [ ] ⬜ **Push: Firebase project + service-account JSON** (FCM, Android)
      and/or **Apple Developer account + `.p8` key** (APNs, iOS) — see
      `PRODUCTION.md` §1c. Set `PUSH_PROVIDER` + the `FCM_*` / `APNS_*`
      vars; verify a real device receives a notification and that a dead
      token is deleted from `push_devices` (APNs 410 / FCM UNREGISTERED).
      Until then push stays on the `log` provider (dev only).
- [ ] ⬜ **Maps API key (optional at launch):** Google Cloud or Mapbox —
      see `PRODUCTION.md` §1d. Note: the synchronous fare path always
      uses haversine today; a live provider only takes effect through
      `maps.routeDistanceAsync()` in future async code. Setting
      `MAPS_PROVIDER` alone does NOT change fares.
- [ ] ⬜ **Decide the per-platform push split (future work):** one
      `PUSH_PROVIDER` serves both platforms today. If iOS must use APNs
      while Android uses FCM, the choice needs to move per device
      platform.

## 8. Database backup & restore — needs-user-action

- [ ] ⬜ **Nightly backup job on the host** (SQLite `.backup`, 30 days,
      off the server; after a Postgres migration: managed backups +
      nightly `pg_dump`).
- [ ] ⬜ **Restore test (do it before launch, then monthly):** copy a
      backup to a scratch path, start the server with
      `KHERJA_DB=<backup>`, check `/health` and a login. A backup that
      has never been restored is not a backup.
- [ ] ⬜ **Back up besides the DB:** the env file / secret store contents
      (encrypted, offline), the FCM service-account JSON, the APNs `.p8`.

## 9. Admin account — needs-user-action

- [ ] ⬜ **Production super_admin account:** change the seeded phone
      (`+213555000000`) and name (`KHERJA Admin`) to the real operator's,
      or create a fresh super_admin and delete the seed account. Never
      ship demo users (Samira, Karim B.), demo rides or the demo OTP
      into production — seed ONLY the super_admin account on a fresh
      production DB.
- [ ] ⬜ **Staff accounts:** give real staff restricted `admin` accounts
      with only the permissions they need (Phase 3: 22 limited
      permissions; the last active super_admin can never be demoted,
      suspended or banned — the server returns 409).
- [ ] 🔶 **Verify on the production host** (done in dev, Phase 6):
      `/admin` serves 200, super_admin login works, `/admin/stats`
      returns 200 as super_admin.

## 10. Monitoring & runbook — needs-user-action

- [ ] ⬜ **Health-check monitoring:** point the host's health check /
      uptime monitor at `GET /health`. Alert on: non-200,
      `demo_otp: true`, or any provider flipping to `configured: false`
      after it was configured.
- [ ] ⬜ **Logs:** process manager captures stdout (`journalctl -u
      kherja` / `pm2 logs kherja-api`); set up rotation / the host's log
      retention. Never log OTP codes, tokens or secrets (the code
      already avoids this; the SMS log provider redacts sensitive text).
- [ ] ⬜ **On-call runbook (minimum):** restart the service
      (`systemctl restart kherja` / `pm2 restart kherja-api`); if the DB
      is corrupt, restore the last backup to a scratch path first and
      verify before replacing the live file.
- [ ] ⬜ **Rate-limit review:** OTP 5/phone/hour, BUBU 20/user/min,
      offline 5/phone/hour are enforced in code, plus the nginx
      `/api/v1/auth/` zone. If abuse appears, tighten the proxy limits.

## 11. Known gaps — NOT done (follow-up phases / user decisions)

- [ ] ⬜ **No external service is live.** SMS, payments, push and maps
      all run on safe defaults until the accounts above exist. Nothing
      in this repo claims an external service works.
- [ ] ⬜ **Inbound SMS for BUBU Offline** (see step 5).
- [ ] ⬜ **Live routing in fares** (see step 7).
- [ ] ⬜ **Per-platform push split** (see step 7).
- [ ] ⬜ **Postgres migration** (`PRODUCTION.md` §2.4) — designed, not
      implemented.
- [ ] ⬜ **BUBU LLM:** `BUBU_LLM_API_KEY` / `BUBU_LLM_PROVIDER` are
      reserved, not wired; BUBU stays rule-based until a hosted LLM is
      chosen and funded.
- [ ] ⬜ **Document storage:** driver-document uploads are still recorded
      with `local://` placeholder URLs; object storage with signed URLs
      is still to be wired.
- [ ] ⬜ **No Xcode/Gradle build on this VM; no real SMS gateway, digital
      payments, maps or push verified live** (placeholders only). The
      server does not survive a VM restart here — on the production host
      systemd/PM2 handles that (step 3).
