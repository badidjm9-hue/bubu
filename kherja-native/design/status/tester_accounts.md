# BUBU tester accounts (pre-launch) — backend v3, 2026-12-05

Four FICTIONAL accounts so a tester can sign in and use the whole app. **Off by default.** Test credentials, safe to document.

## Credentials

| Role | Phone | Gender | Notes |
|---|---|---|---|
| Passenger | `+213555010001` | male | 2 saved addresses (Hydra, Grande Poste), emergency contact, 2 completed cash rides with the tester driver, ratings, welcome notification |
| Driver | `+213555010002` | male | approved, car (Dacia Logan TEST, plate `TEST-0001`), 5 documents approved, starts offline |
| Passenger F | `+213555010003` | female | can use the women-driver option; 1 completed women-only ride |
| Driver F | `+213555010004` | female | approved, car (Renault Symbol TEST, `TEST-0002`), gender **verified** by staff, so she receives women-only requests |

**OTP for these phones only: `2468`** (default). Set `TESTER_OTP=<4 digits>` to change it. In production `TESTER_OTP` is mandatory (no default).
There is no wallet in the product (the ledger is `transactions`), so "wallet" = ride history + payments only.

## How to enable

```
cd backend/server
node seed-testers.js            # idempotent seed (same DB selection as the server: KHERJA_DB, or DB_DRIVER=postgres + DATABASE_URL)
node seed-testers.js --list
node seed-testers.js --purge    # hard delete all tester users and the rows that reference them
TESTER_MODE=true node server.js # sign-in is enabled only while this env is exactly "true"
```
Or through the API as super_admin: `POST /admin/testers/seed` (409 `TESTER_MODE_OFF` unless the mode is on), `GET /admin/testers`, `POST /admin/testers/purge`.
`GET /admin/users?is_tester=true` lists them. `GET /config/capabilities` and `/health` report `tester_mode`.

## Safety rules (all enforced in code and tested in `test-tester.js`, 46 checks, SQLite and Postgres)

1. **Default OFF.** With `TESTER_MODE` unset/false the tester accounts cannot get an OTP, a token or a refresh (403 `TESTER_MODE_OFF`), even if `DEMO_OTP=true` (proven with both settings). Tokens issued while the mode was on stop working the moment it is switched off.
2. **Fixed OTP only for the 4 listed phones**, only when the user row exists with `is_tester=1` (seeded). Any other phone (or a tester phone that was never seeded) gets the normal path: with no SMS provider that is `503 SMS_NOT_CONFIGURED`. No SMS is sent to tester phones and the code is never echoed.
3. **Production**: `TESTER_MODE=true` + `NODE_ENV=production` refuses to start without an explicit `TESTER_OTP`, and always logs a loud WARNING. Do not enable it on a public production API; use a staging deployment.
4. **Flagged** `users.is_tester=1`; the seed refuses to flag an existing real account.
5. **Excluded from money and reports**: no commission accrual (`commission.js`), withdrawals `403 TESTER_NO_PAYOUTS`, digital payments `403 TESTER_NO_REAL_PAYMENTS` (cash only), and `/admin/stats`, `/admin/finance`, `/admin/finance/transactions` ignore tester rows (stats and finance are byte-identical before and after seeding).
6. **Isolated from real users**: a tester driver never sees or accepts a real customer's request and vice versa (`409 TESTER_ISOLATION`); `/drivers/nearby-count` counts testers and real drivers separately.
7. **Purge** removes testers and everything referencing them (FK-graph walk; works on SQLite and Postgres). Reviewer/grantor columns pointing at a tester are nulled, not cascaded. If a row cannot be deleted the user is anonymised and banned instead (reported as `anonymised`). Note: a real passenger's ride that a tester driver took would be deleted with the driver; isolation prevents that situation.

## Try the women-driver flow
Sign in as Passenger F (`+213555010003`, OTP 2468) and Driver F (`+213555010004`), driver goes online, passenger sends a ride with `prefer_female_driver=true`; the male tester driver never sees it.
