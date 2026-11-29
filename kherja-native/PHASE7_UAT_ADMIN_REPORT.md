# BUBU — Phase 7 Final Verification: Admin Dashboard + 15-Point UAT

Date: 2026-11-29. Agent: Phase 7 final-verification (admin + UAT).
Scope: `backend/server/` (API + `backend/admin/admin.html`), iOS/Android string files (static check only).
No source files were edited. No Xcode/Gradle build was run (none possible on this VM).

## Test setup (exact commands)

```bash
cp ~/workspace/kherja-native/backend/server/kherja.db /tmp/kherja-uat.db
# scratch server on :8099 from the COPY only; live kherja.db and :8080 untouched
cd ~/workspace/kherja-native/backend/server
PORT=8099 KHERJA_DB=/tmp/kherja-uat.db TOKEN_SECRET=test-uat-secret-123 DEMO_OTP=true \
  STORAGE_LOCAL_DIR=/tmp/uat-storage PAYMENTS_WEBHOOK_SECRET=test-webhook-secret-123 node server.js
# health: {"status":"ok","demo_otp":true, providers sms=log, payments=manual webhookConfigured=true,
#          push ios:log/android:log, maps=haversine, storage local configured}
```

Main driver: `/tmp/uat.mjs` (Node 24, zero deps, `fetch` + `sqlite3` CLI reads of the scratch DB),
follow-up: `/tmp/uat-follow.mjs`. Full raw output: `/tmp/uat-out.txt`.
Scratch server stopped at end of run (`curl :8099/health` → connection refused).
Live `kherja.db` untouched (mtime/size unchanged; md5 differs from scratch copy only because the
scratch copy was mutated by the tests). Note: no process was listening on :8080 in this VM at any
point during the run, so the "live DEV server" was never contacted.

Seed baseline (scratch copy): users 28, drivers 5, rides 38, parcels 6, goods 11, offline 20,
payments 21, transactions 35, audit_log 74. Config: car base 250 DA, per-km 40 DA, commission 0.15.

## Part 1 — Admin dashboard final verification

| # | Item | Verdict | Evidence (actual outputs) |
|---|---|---|---|
| P1-1 | All admin list endpoints | PASS | `GET /admin/stats|users|drivers|rides|parcels|goods-deliveries|offline-requests|finance|finance/transactions|support-tickets|staff|audit|config` all 200. Totals: users 28, drivers 5, rides 38, parcels 6, goods 11, offline 20, fin-tx 35, tickets 8, staff 3, audit 74. Stats: rides_today 38, revenue_today_dzd 7424, open tickets 4 |
| P1-2 | Admin console loads + BUBU logo | PASS | `GET /admin` 200, `<title>BUBU Admin`, `<img src="/admin/bubu-logo.png">`; `GET /admin/bubu-logo.png` 200 |
| P1-3 | super_admin complete control | PASS | Seeded `+213555000000` logs in, role `super_admin`; stats/staff/config all 200; staff create 201, pricing PATCH 200, payment confirm 200 |
| P1-4 | Staff limited permissions | PASS | Staff `+213555000111` created 201 with `[drivers.view, rides.view]`; login 200 with exactly those permissions. Allowed: drivers 200, rides 200. Forbidden 403: finance (`Requires permission finance.view`), users, audit, staff (`Requires super_admin`), PATCH /admin/config pricing (`Pricing, fees and commission changes require super_admin`), payment confirm, driver approve (`Requires permission drivers.approve`). Self-escalation `PATCH /admin/staff/:id/permissions` 403 |
| P1-5 | Last-super-admin guard | PASS | Demote sole super_admin → 409 `Cannot demote, suspend or ban the last super_admin`; suspend same → 409 |
| P1-6 | Suspended staff cannot log in | PASS | `PATCH /admin/staff/:id/suspend` 200 → `send-otp` 403 `ACCOUNT_SUSPENDED`, no token. Reactivate 200 → relogin 200 |
| P1-7 | Pricing changes take effect | PASS | Estimate Hay Hydra→Grande Poste (36.744,3.05 → 36.77,3.06): dist 3.03 km, fare 371.2 = 250+40×3.03. PATCH base 500/per-km 100 → estimate 803 = 500+100×3.03. Restored 250/40 → fare back to 371.2 |
| P1-8 | Commission changes take effect | PASS | PATCH commission 0.15→0.20, full cash ride 800 DA → ledger `ride_fare -800 (rider), ride_fare +640 (driver), commission -160`; restored to 0.15 |
| P1-9 | Financial reports reconcile | PASS | After first completed 800 DA cash ride: `GET /admin/finance` gross 8224 / commission 941.1 / net 7282.9 / cash 4724 / digital 3500 — exactly equal to scratch-DB sums (`SUM(paid payments)`, `SUM(-commission tx)`, cash/digital splits). Net = gross − commission to the DA. (The two `rec()` lines for this item were lost by a script-edit slip; the underlying values were logged and match exactly — see note below.) |
| P1-10 | Driver & passenger management | PASS | Drivers list 200 (total 6 after UAT driver); suspend driver-user 200 + reactivate 200; reject pending_documents driver 200 (`POST /admin/drivers/:id/reject` reason required); passengers list 200 (total 21 riders); suspend passenger Samira 200 → login blocked 403 → reactivate 200 |
| P1-11 | Audit logs | PASS | `GET /admin/audit` 200, total 98, admin_actions_total 76 (page_size=100). Filtered queries each return rows with actor_id + actor_role + action + target_type + target_id + created_at: `staff_created` total 5, `config_updated` 10, `payment_confirmed` 8, `driver_approved` 5, `document_approved` 25, `user_updated` 4, `offline_request_dispatched` 4, `payment_refunded_via_webhook` 1 (actor system). (First-page pagination initially hid `staff_created`; filtered query proves it is logged.) |
| P1-12 | Driver docs approval flow | PASS | See UAT2: 5 multipart PNG uploads → `under_review` → per-doc review 200×5 → approve 200 → `approved` |

## Part 2 — 15-point end-to-end UAT

| # | Item | Verdict | Evidence (actual outputs) |
|---|---|---|---|
| 1 | Passenger registration + OTP auth | PASS | Fresh `+213555000222`: send-otp 200 `demo_otp: 123456`, verify-otp 200, user `UAT Rider` role rider, token issued. `POST /auth/register` without verified OTP → 400 (as designed) |
| 2 | Driver registration + docs + admin approval | PASS | Fresh driver `+213555000225`: register 201; 5 multipart 1×1 PNG uploads 201 each, `storage_key documents/<id>/<type>/<uuid>.png`, `download_url` present; presigned download `GET /documents/file/...` 200 (69 bytes, image/png). Status `under_review` after 5th upload; per-doc review 200×5; approve 200; final status `approved` |
| 3 | Ride request + negotiation | PASS | Ride create proposed 700 → 201 `offered`; Karim counter 800 → 201; offers list shows offer + counter_offer; rider accepts counter → 200 `accepted`, fare 800 |
| 4 | Ride acceptance | PASS | Accept 200, status `accepted`, `driver_id` set, trip created (`matched`) |
| 5 | Live tracking | PASS | `POST /drivers/location` 204; trip transitions `driver_en_route → arrived → in_progress → completed` all 200; trip `driver_latitude 36.75, driver_longitude 3.055` (field names are `driver_latitude/longitude` in `tripOut`) |
| 6 | Ride completion | PASS | Ride + trip `completed`; `final_fare_dzd 800` = accepted fare |
| 7 | Fare calculation | PASS | Estimate 371.2 = 250 + 40×3.03 km; min 321.2 / max 421.2. Out-of-bounds proposal 50 DA → 400 |
| 8 | Driver commission | PASS | 800 DA @ 15%: ledger `ride_fare -800` (rider), `ride_fare +680` (driver), `commission -120` (driver). @ 20%: +640 / −160 (P1-8) |
| 9 | Payment confirmation | PASS | Cash: `POST /payments/:id/confirm-cash` 200 → `paid`. Digital manual: staff 403, super_admin 200 → `paid`, ref `MANUAL-UAT-1`. Webhook: bad signature → 401; HMAC-signed `paid` → 200 `received:true`, payment `paid`; replay → `already_paid:true`. Caveat: `provider_reference` had to be set by a direct scratch-DB update, because `PAYMENTS_PROVIDER=manual` creates no checkout/reference — no real provider is configured (expected; see D3) |
| 10 | Cancellation + refunds | PASS | Passenger cancel → 200 `cancelled`. Unassigned-driver cancel → 403 `Not your ride` (correct). Webhook `refunded` after paid → payment `refunded`, ledger reversal rows (`refund +800`, `ride_fare −680`, `commission +120`), ledger net for that payment = 0.0 exactly |
| 11 | Notifications | PASS | Device register `POST /notifications/devices {token, platform: android}` 201, row in `push_devices`; ride-accept after registration → in-app notification `ride_matched` (total 11 incl. `trip_completed`) and server log `[push-log] push to android uat-test-tok…: Offer accepted — Fare agreed at 800 DA.`; `DELETE /notifications/devices` 200, devices 0. Dead-token deletion (APNs 410 / FCM UNREGISTERED) NOT testable with the `log` provider — no real FCM/APNs reachable; covered by `test-push.js` 43/43 per README |
| 12 | Admin intervention | PASS | Admin cancels a ride → 200 `cancelled`. Ticket create 201 → admin reply `POST /admin/support-tickets/:id/reply` 200 → ticket status `resolved` |
| 13 | Employee permission restrictions | PASS | Same checks as P1-4 (referenced, not repeated): allowed views only; 403 on finance/users/audit/staff/pricing/payment-confirm/driver-approve; self-escalation 403 |
| 14 | Offline behaviour | PASS* | Create `POST /offline-requests` → 201 `pending_sms`, `sms_text: "KHERJA Hay Hydra > Grande Poste 700 DA"`, `ride_id: null`. Dispatch 200. Karim accept → 200, status `matched`, `ride_id` set, trip created, `confirmation_sms_text` stored, server log `[sms-log] SMS to +213555123456: KHERJA: A driver accepted your offline request… Your ride is now booked.` A ride is NEVER booked before driver acceptance. *Caveat (D1): the 4 `sync_state` values exist as a DB CHECK enum + in both apps' strings (see below) and in `sync_records` (`pending → confirmed/failed` verified via `POST /sync/queue`: valid op → `confirmed`, invalid op → `failed` 400), but no API path writes `pending_sync`/`available_offline`/`sync_failed` onto a ride/parcel row — every ride created via API is `confirmed_online`. The offline accept sets the created ride to `confirmed_online`/`matched` |
| 15 | RTL + FR/EN localization | PASS* | `GET /privacy?lang=ar|fr|en` + `/terms?lang=ar` all 200, correct `lang`, BUBU-branded titles (`سياسة الخصوصية — BUBU`, `Politique de confidentialité — BUBU`). Static: iOS `Localizable.xcstrings` 359 keys, ALL with ar+fr+en localizations; Android `strings.xml` 298 keys in each of values/values-ar/values-fr. Sampled shared keys match exactly in all 3 locales (`home.book_ride`, `ride.cancel`, `bubu.chat.chip_offline`). All 4 sync states present in both apps in all 3 locales (iOS `sync.available_offline/confirmed/failed/pending`; Android `sync_available_offline/confirmed/failed/pending`, wired in `Common.kt`). *Caveat (D2): key-set parity between the apps is not 1:1 |

## Defects / gaps found

- **D1 — Server never produces non-default ride `sync_state` values (observation, not a crash).**
  Repro: `grep -n sync_state backend/server/server.js` — only `confirmed_online` is ever written
  (ride creation, parcel creation, offline-accept ride insert); the CHECK enum allows
  `available_offline/pending_sync/confirmed_online/sync_failed` and `openapi.yaml` documents all four.
  Effect: UAT14's "verify the 4 states" can only be verified at the client-string level
  (both apps, all 3 locales — verified) and via `sync_records` (`confirmed`/`failed` verified live),
  not as ride rows. The offline-SMS never-booked-before-acceptance rule itself is verified and holds.
- **D2 — iOS/Android string-key sets are not 1:1 (localization parity gap).**
  Repro: parse `ios/KHERJA/Localizable.xcstrings` (359 keys) vs `android/.../values/strings.xml`
  (298 keys): 171 iOS keys have no exact underscore twin in Android (e.g. `offline.confirmed_title`,
  `offline.not_booked_yet`, `offline.send_sms_request`, `offline.sms_sent`, `offline.view_ride`,
  `offline.dropoff/pickup/phone/proposed_fare`); Android has 110 keys with no iOS twin
  (e.g. `common_cancel`, `delete_account_*`). Partly naming divergence (Android covers the same
  concepts under different keys, e.g. `offline_confirmed`, `ride_waiting_sync_detail`), but no
  key-parity audit exists. Sampled shared keys are identical in ar/fr/en. Recommend a parity audit
  before launch; not a launch blocker for the API.
- **D3 — Real external providers still unconfigured (expected, pre-existing).**
  Webhook-paid test required simulating `provider_reference` with a direct scratch-DB update
  (manual provider creates no checkout). No real SMS gateway, Chargily/SATIM checkout, FCM/APNs
  credentials, live maps key, or S3 account exist in this environment, so real-provider delivery
  (SMS to a handset, real charge, real push to a device, live routing, real S3) remains unverified —
  consistent with `PRODUCTION.md` §5. `log`-provider paths were verified instead.

## Notes on this run's own corrections (transparency)

- The first full run's `P1-audit-log` FAIL was my verdict bug (checked only the first audit page);
  filtered follow-up queries prove every sensitive action is logged — verdict corrected to PASS.
- The first `UAT14` FAIL was my wrong expectation: the offline-accept terminal status is `matched`
  by design (`server.js` sets `matched` on both the offline request and the created ride/trip) —
  corrected to PASS* with the D1 caveat.
- Two `rec()` calls (UAT8, P1-finance-reconcile) were accidentally deleted by a script-edit slip;
  their underlying data is in `/tmp/uat-out.txt` lines 83–89 and reconciles exactly (see P1-9).
- One test bug of mine (sent `device_token` instead of `token` to `/notifications/devices`) was
  fixed in-script; the endpoint correctly requires `token`.
- Not re-tested: whether a suspended staff member's *existing* access token is rejected immediately
  (README claims `verifyAccessToken` rejects non-active accounts); only the login path was verified (403).
- `GET /admin/finance` returns `net_dzd` from the endpoint itself (README's admin doc is stale in
  saying the console computes it) — endpoint value matched gross − commission exactly.
