# BuBu Admin — standalone admin site

Separate admin dashboard website for BUBU (Ride • Order • Deliver), built to
the approved design board (laptop dashboard, bottom-right of the board):
dark-blue sidebar with the BuBu logo, nav **Dashboard / Users / Drivers /
Rides / Deliveries / Parcels / Finance / Commissions / Pricing / Staff /
Analytics / Audit Logs / Offline Mesh / SOS Incidents / Settings**, KPI
cards, Activity Overview chart, Recent Activity feed. The 17 Stitch admin
screens (A01–A62) are implemented here; the older console
`backend/admin/admin.html` keeps the same data and actions (its Rides tab
gained the negotiation-audit button, its Parcels tab a PIN-status column).

This site is **standalone**: it is not bundled into the Android/iOS apps and
it does not replace `backend/admin/admin.html` (that file is untouched).

## Run it

```sh
# 1. Start the API with this site's origin allow-listed (CORS), demo OTP on:
cd ~/workspace/kherja-native/backend/server
CORS_ORIGINS=http://localhost:8000 DEMO_OTP=true PORT=8080 node server.js

# 2. Serve this folder (any static server) on port 8000:
cd ~/workspace/kherja-native/admin-site
python3 -m http.server 8000

# 3. Open http://localhost:8000
```

Without `CORS_ORIGINS=http://localhost:8000` the browser blocks the API
calls (the API answers preflight without `Access-Control-Allow-Origin` —
verified). The API base URL can also be changed on the login screen or in
Settings (default `http://localhost:8080/api/v1`; production
`https://bubu-api.onrender.com/api/v1` — add that site's origin to
`CORS_ORIGINS` there too).

## Sign in

Phone + OTP (4-digit code), like the apps. Local dev (server started with `DEMO_OTP=true`):
admin phone `+213555000000`, demo code shown on the login screen when the server returns it
(`1234` on the current server). **“View demo data without signing
in”** opens the dashboard with the seeded board data (12,540 users, 3,320
orders, 6,210 deliveries, Samira / Ahmed B., the 320 DZD Hay Hydra →
Grande Poste ride, the 450 DA parcel) — the same fallback is used
automatically whenever the API is unreachable, with a banner saying so.

## What each section does (all live, no dead nav)

| Section | Live source | Notes |
|---|---|---|
| Dashboard | `GET /admin/stats`, `GET /admin/finance`, `GET /admin/rides`, `/admin/parcels`, `/admin/food-orders`, `/admin/goods-deliveries` | A04: Total Rides / Total Deliveries / Active Drivers / Commission Earned, 7-day Activity Overview chart (SVG), Recent Activity feed + See all → Rides |
| Users | `GET /admin/users`, `GET /admin/users/:id`, `PATCH /admin/users/:id` | A08: Search, role filter (incl. `courier`), View detail, suspend/reactivate, Export CSV (loaded rows) |
| Drivers | `GET /admin/drivers`, `GET /admin/drivers/:id/documents`, `POST /admin/drivers/:id/documents/:documentId/review`, `POST /admin/drivers/:id/approve`, `POST /admin/drivers/:id/reject` | A12 + A15 **Manual review queue**: All / Online now / Doc review tabs, pending first, vehicle type (car/moto) badge, all 5 documents viewable with per-doc Approve/Reject, **Approve locked until ALL 5 documents are verified** (button disabled + reason shown), Reject needs a reason (shown to the driver), approval progress bar |
| Rides | `GET /admin/rides`, `GET /rides/:id/offers`, `POST /rides/:id/cancel` | A18: All / Active / Cancelled tabs, status filter, Details = negotiation audit (initial offer vs final agreed fare + all driver offers), Cancel Ride with a real reason |
| Deliveries | `GET /admin/food-orders`, `GET /admin/goods-deliveries`, `POST /food-orders/:id/cancel`, `POST /goods-deliveries/:id/cancel` | A23: All / Food / Goods tabs; click a row for the stage stepper (Step Track). PIN-only confirmation — no QR/barcode anywhere. Parcels moved to their own section |
| Parcels | `GET /admin/parcels`, `GET /parcels/:id/tracking`, `POST /parcels/:id/cancel` | A28: Awaiting PIN / PIN Verified tabs (PIN Verified = delivered, i.e. PIN-confirmed); Audit opens the 7-stage tracker + real tracking events |
| Finance | `GET /admin/finance`, `GET /admin/finance/transactions` | A33: Gross / commission (15%) / driver payouts / net + date-filtered real ledger + Export CSV |
| Commissions | `GET /admin/finance`, `GET /admin/finance/transactions`, `POST /admin/payments/:id/confirm` | A39: real computed commission figures + manual confirm-by-ID (super_admin, digital only, after off-system verification) + commission ledger rows. There is **no receipt queue** on the server, so none is shown |
| Pricing | `GET /admin/config`, `PATCH /admin/config` | A44: live server config (base + per-km car/moto, parcel base/per-km, food fee 150, commission 15%) + read-only passenger-app reference fares (Economy 320 / Comfort 470 / Moto 250 — set in the apps, not editable here) |
| Staff | `GET /admin/staff`, `POST /admin/staff`, `PATCH /admin/staff/:id/permissions`, `PATCH …/suspend`, `PATCH …/reactivate` | A51: super_admin only; the 22 real permissions grouped by area; create / edit / suspend / reactivate |
| Analytics | `GET /admin/finance` + order lists, `GET /admin/config`, `GET /admin/drivers` | A54: Gross / commission / net / cash-vs-digital, orders-per-day bar chart, Regional Hubs (service cities × real driver counts). Per-city order volume/GMV is not stored by the backend and is not shown |
| Audit Logs | `GET /admin/audit` | A59: real audit_log + admin_actions, filter by action / actor / target type, Export CSV. The backend stores no IP addresses, so none are shown |
| Offline Mesh | `GET /admin/offline-requests`, `POST /offline-requests/:id/dispatch`, `POST /offline-requests/:id/expire` | A61: real SMS offline requests by status (pending_sms / dispatched / matched / expired, 30-min TTL). There is **no BLE mesh backend** — no hops, relays or signal telemetry exist or are shown |
| SOS Incidents | `GET /admin/config` (support phone only) | A62: **no SOS backend exists** — honest empty state + Call support (real support phone from config). No incidents are invented |
| Settings | `GET /admin/config` | A60: platform settings table (support phone, enabled wilayas, food fee, commission, PIN-only policy, last updated) + link to Audit Logs + API base URL |

## Files

| File | What it is |
|---|---|
| `index.html` | Shell: sidebar, top bar, all 15 sections, login |
| `styles.css` | Design system: official colours (#075BFF, #85003F, #FFFFFF, #F7F8FC), 300ms ease-out / 180ms enter motion tokens; Stitch-admin appendix at the end (scrollable nav, permission grid, login features) |
| `moments.css` | UI Moments styles (see attribution below) |
| `moments.js` | UI Moments helpers (toast, burst, domino, plane, bell, stars, steps, tide) |
| `app.js` | API client, demo fallback, i18n (AR/FR/EN), all section logic |
| `assets/bubu-logo.webp` | Approved v1 BU logo (white BU on royal blue) |
| `README.md` | This file |

## UI Moments used (web reuse)

Micro-interactions inspired by [UI Moments](https://guanmo-ai.github.io/ui-moments/)
(repo `github.com/guanmo-ai/ui-moments`, MIT, © guanmo-ai) — see the header
of `moments.css` / `moments.js` for the full honest note: the gallery source
could not be fetched verbatim in this environment (GitHub API returned 403;
jsDelivr has no indexed version for the repo), so each moment below is an
**original implementation of the named moment**, with the same timing
(300ms ease-out / 180ms enters) and BUBU colours — not copied gallery code.

| Moment | Where in this site |
|---|---|
| Ink Switch | Header Live/Demo data toggle |
| Domino Row | Approve / Reject buttons in Drivers review |
| Like Burst | Success burst when a driver is approved |
| Pebble Rating | Driver star ratings in Users/Drivers tables |
| Step Track | Parcel (7 stages) / food stage stepper in Deliveries |
| Leaf Tabs | Orders + Deliveries tab filters |
| Bell Toggle | Header notifications bell (pending-approval badge) |
| Paper Plane Send | Driver-reject submit button (plane flies on send) |
| Stroke Checklist | Document checklist in driver review (checks draw themselves) |
| Tide Progress | Approval progress bar (x/5 docs) |
| Toast | Action toasts |
| Drawer | Mobile sidebar drawer |

Android/iOS do **not** use this code: they port the same moments natively
(Compose/SwiftUI). Only this web admin site runs them as-is.

## Not verified here

- Visual check in a real browser (no browser in this environment): layout
  was verified by serving the files (all 200) and syntax-checking the JS,
  not by screenshot. Open http://localhost:8000 and look.
- No live Render deploy of this site; it is a static folder.
