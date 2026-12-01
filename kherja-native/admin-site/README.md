# BuBu Admin — standalone admin site

Separate admin dashboard website for BUBU (Ride • Order • Deliver), built to
the approved design board (laptop dashboard, bottom-right of the board):
dark-blue sidebar with the BuBu logo, nav **Dashboard / Users / Drivers /
Orders / Deliveries / Analytics / Settings**, KPI cards, Activity Overview
chart, Recent Activity feed.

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

Phone + OTP, like the apps. Local dev (server started with `DEMO_OTP=true`):
admin phone `+213555000000`, code `123456` (the demo code is shown on the
login screen when the server returns it). **“View demo data without signing
in”** opens the dashboard with the seeded board data (12,540 users, 3,320
orders, 6,210 deliveries, Samira / Karim B. / Ahmed B., the 850 DA Hay Hydra →
Grande Poste ride, the 450 DA parcel) — the same fallback is used
automatically whenever the API is unreachable, with a banner saying so.

## What each section does (all live, no dead nav)

| Section | Live source | Notes |
|---|---|---|
| Dashboard | `GET /admin/stats`, `GET /admin/finance`, `GET /admin/rides`, `/admin/parcels`, `/admin/food-orders`, `/admin/goods-deliveries` | KPI cards, 7-day Activity Overview chart (SVG), Recent Activity feed |
| Users | `GET /admin/users`, `PATCH /admin/users/:id` | Search, role filter (incl. `courier`), suspend/reactivate |
| Drivers | `GET /admin/drivers`, `GET /admin/drivers/:id/documents`, `POST /admin/drivers/:id/documents/:documentId/review`, `POST /admin/drivers/:id/approve`, `POST /admin/drivers/:id/reject` | **Manual review queue**: pending first, vehicle type (car/moto) badge, all 5 documents viewable with per-doc Approve/Reject, **Approve locked until ALL 5 documents are verified** (button disabled + reason shown), Reject needs a reason (shown to the driver), approval progress bar |
| Orders | `GET /admin/rides`, `GET /admin/food-orders` | Leaf Tabs: All / Rides / Food, status filter |
| Deliveries | `GET /admin/parcels`, `GET /admin/goods-deliveries`, `GET /admin/food-orders` | Leaf Tabs: All / Parcels / Goods / Food; click a row for the stage stepper (Step Track). PIN-only confirmation — no QR/barcode anywhere |
| Analytics | `GET /admin/finance` + order lists | Gross / commission / net / cash-vs-digital, orders-per-day bar chart |
| Settings | `GET /admin/config`, `PATCH /admin/config` | Pricing + commission + food delivery fee (super_admin only — a 403 explains it), service cities, support phone, API base URL |

## Files

| File | What it is |
|---|---|
| `index.html` | Shell: sidebar, top bar, all 7 sections, login |
| `styles.css` | Design system: official colours (#075BFF, #85003F, #FFFFFF, #F7F8FC), 300ms ease-out / 180ms enter motion tokens |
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
