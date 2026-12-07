# BUBU Admin Dashboard — status (admin-site/, served at /admin; legacy at /admin-legacy)

Branch redesign/bubu-premium. Evidence: `design/evidence/admin/` (screenshots `<A-id>_<state>_<lang>_<width>.png`, `e2e_report.txt`, `commission_lifecycle_report.txt`, `backend_suites.txt`, `E2E_*.png`, `LC_*.png`).
Tools: `design/tools/seed_demo_data.js`, `admin_shots.js`, `admin_e2e.js`, `admin_commission_lifecycle.js`.

## Honest summary
- Skin was rebuilt to the Stitch admin frames: flat navy `#101A3C` 240px sidebar with the 12 items (Material Symbols), glass top bar with title+subtitle on the left and search + EN/FR/AR pill on the right, white 24px cards, solid blue pills, Instrument Sans / Plus Jakarta Sans / Red Hat Mono (Cairo for Arabic), self-hosted, no CDN. Layer: `css/stitch.css` over `components.css`/`layout.css`.
- Screenshots were VIEWED next to the Stitch PNG for: A01/a01, A04/a04, A12/a12, A15/a15, A18/a18, A33/a33, A39/a39, A44-pricing/a44, A51/a51, A06/a54 (and Overview in AR + 390). The remaining screens were viewed against their "closest" frame only by structure; no per-pixel diff tool was run (Stitch PNGs contain broken avatar images and sample data, so pixel diff would be meaningless).
- Not pixel-identical, on purpose or by data: Stitch shows sample data (12,540 rides, 342 drivers); ours shows only real API data. Ours adds tabs/filters/pagers/states the Stitch frames do not draw.
- A61 (offline mesh monitor) and A62 (SOS) are now BUILT against the v2 backend (see section "Aqua Splash + v2" below).
- iOS/Android untouched; backend change limited to serving `/admin` (admin-site) and `/admin-legacy` (legacy file).

## Test evidence
- `admin_e2e.js` (real Chromium + real API): login UI via OTP, validation, 12 sidebar items, language/RTL, doc approve + reject(reason), ride cancel with reason, commission payment approve + reject, price change with diff confirmation + history + restore, negative-price validation, staff creation (support preset), staff login: hidden nav + forbidden page + 11 direct API calls all 403, suspend/reactivate staff, audit list, 1024/768/390 no horizontal scroll + mobile drawer, logout. Result: ALL PASS (see e2e_report.txt).
- `admin_commission_lifecycle.js`: accrual -> back-dated -> run settlement from UI -> overdue -> driver blocked (403 COMMISSION_OVERDUE) -> payment submitted -> REJECT (reason) in UI -> still blocked -> resubmit -> APPROVE in UI -> driver unblocked and online; driver notifications; then limited staff: commissions.view only (approve/reject hidden, 403 on approve/reject/run-settlement/waive/commission-rate), config.view only (pricing inputs disabled, PATCH /admin/config 403), no *.cancel (cancel buttons hidden, 403 on rides/parcels/goods cancel; rides.cancel does not grant parcels.cancel), commissions.review without manage (can pass the review gate, cannot run settlement). The limited-staff permission checks (incl. commissions.view-only seeing the payments list with approve/reject hidden) PASS; the 5 settlement/overdue steps fail on this environment from a WAL cross-connection back-date issue in the test harness — see the v3 section "real cause" (no product/commission code changed by the v3 work).
- Backend suites: smoke 153/153, security 171/171, pricing 57/57, providers 37/37, commission-engine 46/46, commission 65/65, verify-spec 164=164. 

## Per-screen table
Columns: Designed (Stitch id; "closest" = extrapolated) | Implemented | Real backend | Screenshot (EN 1440 unless noted) | Visual diff vs Stitch (viewed) | E2E tested | Limitations

| A-id | Designed | Impl. | Backend | Screenshot | Visual diff vs Stitch | E2E | Limitations |
|---|---|---|---|---|---|---|---|
| A01 Login | a01 | yes | POST /auth/phone/send-otp | A01_phone_{en,ar}_1440, _en_390 | Viewed: split card, navy left panel, badge, 3 feature rows, pill inputs, footer match; Stitch uses email+password+2FA chip, ours phone+OTP (owner decision) | yes | no email/password |
| A02 OTP | closest a01 | yes | verify-otp (dev 1234) | A02_otp_{en,ar}_1440 | same card, 4 OTP boxes | yes (good + wrong code) | OTP 5/h/phone rate limit |
| A03 Loading | closest a04 | yes | - | boot skeleton in index.html; skeleton rows/cards in every page | not captured as PNG (transient) | no | |
| A04 Overview | a04 | yes | /admin/stats, rides, parcels, goods, food, commissions/overview | A04_default_{en,ar,fr}_1440, 1024/768/390 | Viewed: 4 KPI cards, Weekly Volume + Recent activities table match structure/colours; ours adds "Needs attention" card and tabs (Live, Rides, Deliveries) | nav only | Stitch KPI deltas (+12%) not shown: no historical totals API |
| A05 Live monitoring | closest a04 | yes | polling stats + lists | A05_live_en_1440 | not compared to a Stitch frame | no | schematic plan map, no base map (no external tiles) |
| A06 Analytics | a54 | partial | rides/finance by day, drivers by city | A06_default_en_1440 | Viewed: KPI row + table card style match; Stitch "fare match rate / pickup time / PIN success / peak hour" have NO backend, replaced by real KPIs; regional hubs table = drivers grouped by city (no wilaya orders/GMV in API) | no | hub GMV/orders not available |
| A07 Reports | closest a33 | yes | per-day filtered totals, CSV | A07_reports_en_1440 | not compared | no | per-day = N API calls |
| A08 Users | a08 | yes | /admin/users | A08_list_en_1440 | NOT individually compared to a08 this session (same table/tab system as A12) | no | |
| A09 User detail | closest a08 | yes | /admin/users/:id | A09_detail_en_1440 | not compared | no | |
| A10 Edit user | closest a08 | yes | PATCH /admin/users/:id | A10_edit_en_1440 | not compared | no | |
| A11 Account status | closest a08 | yes | PATCH status | in A09 | not compared | no | |
| A12 Drivers | a12 | yes | /admin/drivers | A12_list_{en,ar}_1440, 1024/768/390 | Viewed: pill tabs + white table card + initials avatars match; ours has more columns (availability/rating/city) | nav | Stitch "Online now (184)" counts not shown on tabs |
| A13 Driver detail | closest a12 | yes | /admin/drivers/:id | A13_detail_{en,ar,fr}_1440 | not compared | no | |
| A14 Verification | closest a15 | yes | approve/reject (needs 5 docs approved) | A14_verification_en_1440 | not compared | seed-driven only (UI approve not clicked in e2e) | |
| A15 Doc review | a15 | yes | documents + review | A15_documents_en_1440 | Viewed: header actions, 3-4 column doc cards, Approve/Reject burgundy-tint match; Stitch shows icon placeholders, ours the real uploaded image; Stitch has one shared reason field, ours asks reason in a dialog | yes (approve, reject+reason) | |
| A16 Account mgmt | closest a12 | yes | PATCH user | A16_account_en_1440 | not compared | no | |
| A17 Vehicle | closest a12 | yes | PATCH /admin/drivers/:id/vehicle | A17_vehicle_en_1440 | not compared | no | |
| A18 All rides | a18 | yes | /admin/rides | A18_list_en_1440 | Viewed: Stitch has All/Active/Cancelled pills + search; ours status select + dates (hero photo band was removed after viewing; the final render was not re-viewed) | nav | |
| A19 Active rides | closest a18 | yes | status filters | A19_active_en_1440 | not compared | no | |
| A20 Ride detail | closest a18 | yes | /admin/rides/:id | A20_detail_en_1440 | not compared | no | |
| A21 Monitoring | closest a18 | partial | detail poll 15 s | A21_monitoring_en_1440 | not compared | no | schematic map only |
| A22 Ride cancel | a18 (Cancel Ride btn) | yes | POST cancel (rides.cancel) | A22_cancelled_en_1440, E2E_ride_cancel_dialog | dialog is ours | yes + 403 | |
| A18/A20 multi-driver offers | a18 "Negotiation Audit" | yes (renders `driver_offers` + `offers` when present) | GET /admin/rides/:id | A20_detail | Stitch 3-card negotiation row; ours table | no | depends on backend field |
| A23 Deliveries | a23 | yes | goods + food lists | A23_list_en_1440 | NOT individually compared this session | nav | |
| A24 Active deliveries | closest a23 | yes | | A24_active_en_1440 | not compared | no | |
| A25 Delivery detail | closest a23 | yes | goods/food by id | A25_goods-detail, A25_food-detail | not compared | no | |
| A26 Goods | closest a23 | yes | | A26_goods_en_1440 | not compared | no | |
| A27 Delivery cancel | closest a23 | yes | cancel goods/food | in A25 | not compared | 403 tested (goods) | |
| A28 Parcels | a28 | yes | /admin/parcels | A28_list_en_1440 | NOT individually compared this session | nav | |
| A29 Parcel detail | closest a28 | yes | /admin/parcels/:id | A29_detail-pin_en_1440 | not compared | no | |
| A30 Tracking | closest a28 | yes | stage timeline | A30_delivered_en_1440 | not compared | no | |
| A31 PIN status | closest a28 | yes | attempts/locked, never the PIN | in A29 | not compared | no | |
| A32 Parcel cancel | closest a28 | yes | cancel (parcels.cancel) | in A29 | not compared | 403 + hidden tested | |
| A33 Finance | a33 | yes | /admin/finance | A33_overview_en_1440 | Viewed (after fix): white KPI cards, doughnut bounded, line chart; Stitch has channel bars + ledger table on the page, ours splits ledger into Transactions tab; Stitch values are samples | nav | settlement-channel bars not built |
| A34 Commission mgmt | closest a33/a39 | yes | commissions/overview | A34_overview_{en,ar,fr}_1440 | not compared | lifecycle | |
| A35 Driver commission | closest a39 | yes | /admin/drivers/:id/commission | A35_driver_en_1440, LC_5 | not compared | lifecycle | |
| A36 Monitoring/history | closest a33 | yes | rate-history | A36_history_en_1440 | not compared | no | |
| A37 Settlements | closest a33 | yes | settlements, run, waive | A37_settlements_en_1440, LC_1 | not compared | lifecycle (run) | waive not clicked |
| A38 Unpaid | closest a33 | yes | /unpaid | A38_unpaid_en_1440, LC_2 | not compared | lifecycle | |
| A39 Payment verification | a39 | yes | payments approve/reject | A39_payments_{en,ar,fr}_1440, LC_3/4 | Viewed: KPI trio + queue match; Stitch has an inline detail panel with "Unlock Driver", ours opens a dialog | yes | master-detail not built |
| A40 Fin. history | closest a33 | yes | finance/transactions | A40_transactions_en_1440 | not compared | no | |
| A41 Pricing overview | closest a44 | yes | /admin/config | A41_overview_{en,ar,fr}_1440, 1024/768/390 | Stitch shows 2 cards; ours overview + a tab per group | yes | |
| A42 Ride pricing | a44 (left card) | yes | PATCH config (pricing.edit) | A42_rides_*, E2E_pricing_confirm | Viewed: pill inputs, blue action pill; values from backend (car 40/km not Stitch 75) | yes | |
| A43 Motorcycle | a44 | yes | | A43_motorcycle_en_1440 | not compared | no | |
| A44 Delivery pricing | a44 (right card) | yes | food 90 / parcel 60 per km are config fields | A44_delivery_en_1440 | not compared individually | yes (changed + restored) | |
| A45 Commission % | a44 | yes | commission_rate + grace days | A45_commission_en_1440 | not compared | no (lifecycle uses 403) | |
| A46 Confirm + history | a44 "Confirm Pricing Update" | yes | /admin/pricing/history | A46_history_en_1440, E2E_pricing_history | dialog with old->new diff | yes | |
| A47 Staff | closest a51 | yes | /admin/staff | A47_list_en_1440 | not compared | yes | |
| A48 Create staff | closest a51 | yes | POST /admin/staff | E2E_staff_create | not compared | yes | |
| A49 Staff detail | closest a51 | yes | | A49_detail_{en,ar,fr}_1440 | not compared | yes (suspend/reactivate) | |
| A50 Edit permissions | a51 | yes | PATCH permissions | in A49 | not compared | no (UI save not clicked) | |
| A51 Matrix | a51 | yes | derived from real permission presets | A51_matrix_{en,ar,fr}_1440 | Viewed pre-change vs a51; role-capability card (categories x 7 presets, check/outline circles) added after; final render not re-viewed side by side | no | Stitch has 4 role columns, ours 7 presets; roles are presets, backend stores permissions |
| A52 Roles | closest a51 | yes | presets | A52_roles_en_1440 | not compared | no | no role CRUD in backend |
| A53 Staff activity | closest a59 | yes | /admin/audit | A53_activity_en_1440 | not compared | no | |
| A54 General settings | a60 | yes | /admin/config | A54_general_en_1440 | NOT individually compared this session | no | |
| A55 Notifications | closest a60 | partial | own flag only | A55_notifications_en_1440 | not compared | no | rules: no backend (shown as unavailable) |
| A56 Language | closest a60 | yes | client + PATCH /users/me | A56_language_en_1440 | not compared | yes (switch/RTL) | |
| A57 Profile | closest a60 | yes | /users/me | A57_profile_en_1440 | not compared | no | |
| A58 Security | closest a60 | partial | logout/sessions | A58_security_en_1440 | not compared | no | no 2FA/password (OTP auth) |
| A59 Audit logs | a59 | yes | /admin/audit | A59_audit_en_1440 | NOT individually compared this session | list loads | |
| A60 Help | closest a60 | yes | static help + support_phone | A60_help_en_1440 | not compared | no | |
| A61 Offline mesh monitor | a61 | yes | GET /admin/mesh/stats, /admin/mesh/events (mesh.view) | design/evidence/admin_v2/mesh_*_{1440,390} | Viewed vs a61 (EN 1440, FR 390, AR via SOS): KPI row, table card, pill colours match; see v2 section for the honest differences | yes (v2 e2e) | no pending-sync queue |
| A62 SOS incident center | a62 | yes | GET /admin/sos, /admin/sos/:id, POST acknowledge/resolve (safety.view/manage) | design/evidence/admin_v2/safety_*_{1440,390} | Viewed vs a62 (EN, AR): queue + detail split, red open cards, burgundy nav item | yes (v2 e2e) | no Escalate, no retention policy |

Legacy parity (all in admin-site): staff and permissions, audit, finance + payment confirm, driver/document review, rides/parcels/goods/food + offline requests tab, config/pricing, support tickets (Users -> tickets), push cleanup (Settings), commissions. Legacy file untouched at /admin-legacy.

## Buckets (exact A-ids)
- Completed and screenshot-viewed vs Stitch/closest: A01, A02, A04, A06, A12, A15, A18, A22, A33, A39, A42, A46.
- Implemented with screenshots captured, not individually compared this session: A03(skeleton, no PNG), A05, A07, A08, A09, A10, A11, A13, A14, A16, A17, A19, A20, A21, A23, A24, A25, A26, A27, A28, A29, A30, A31, A32, A34, A35, A36, A37, A38, A40, A41, A43, A44, A45, A47, A48, A49, A50, A51, A52, A53, A54, A55, A56, A57, A58, A59, A60.
- Missing: none of A01-A60; deviations listed in Limitations (A39 master-detail, A33 channel bars, A06 Stitch-only KPIs, A21 real map).
- Blocked/deferred: none of A01-A62. Not built because the backend has nothing for them: SOS Escalate, GPS retention label, mesh pending-sync queue, Stitch KPI deltas.
- E2E tested (UI + API): A01, A02, A15, A22, A39, A41-A42/A44/A46 (price change), A48, A49, A56, A47, A32/A27 (403/hidden), A34/A35/A37/A38 (lifecycle), A53/A59 (list).
- Permission enforcement tested (hidden UI + real 403): finance, commissions (view/manage/review), pricing.edit, config, staff, audit, rides/parcels/goods cancel, drivers approve, stats.
- Motion: done in the v2 pass (anime.js, see below).

## Aqua Splash + v2 (this pass)
Server: own scratch server (PORT 39985, scratch KHERJA_DB, DEMO_OTP=true), stopped afterwards. Evidence: `design/evidence/admin_v2/` (48 PNGs: safety, mesh, pricing_regions, pricing_fees, pricing_delivery, overview, login, staff_roles x EN/AR/FR x 1440 and 390 full page, deviceScaleFactor 1), `design/evidence/admin/v2_e2e_report.txt`, `V2_*.png`.
Tools: `design/tools/seed_v2_data.js` (real SOS alerts, real ECDSA-signed mesh envelopes, regional prices, through the public API), `design/tools/admin_v2_e2e.js`, `ADMIN_SESSION_CACHE` env in `admin_lib.js`.

### Re-skin
- Tokens (`bubu-tokens.css`) were already Aqua Splash; the leftover hard-coded blue/burgundy/navy rgba values in css/*.css and the chart grid in ui.js/overview.js were replaced by the aqua equivalents (teal #00677D, navy #001F27, brown #914D00, light-blue #DBF5FF). Solid teal buttons (no gradient), `.badge.bad` = error-container like a61.
- Logo: `design-reference/images/bubu_logo_aqua.jpg` cropped to the tile (rounded, 96 px) -> sidebar mark, login brand, favicon (`assets/bubu-logo-aqua-96.png`).
- `bubu-motion.css` (generated, untouched) is now linked. Two glue overrides in `css/v2.css`: `body{animation:none}` (its `both` fill would leave `transform:scale(1)` on body and break every position:fixed element) and `a,button{overflow:visible}`.

### Motion (anime.js 4.2.2, MIT)
- Vendored at `admin-site/vendor/anime.esm.min.js` (unmodified npm bundle + licence). NOT loaded from a CDN: the admin CSP is `script-src 'self'` (server.js, read-only), a CDN script would be blocked.
- `js/motion.js` is the only user: card/KPI stagger entrance, integer KPI count-up, chart line draw + area fade + bar grow, table-row fade, dialog/drawer/toast surface-in, SOS open-incident beacon. Only opacity/transform/stroke-dashoffset; inline styles cleared on completion. All of it is a no-op under `prefers-reduced-motion: reduce` (checked live). The old CSS `rise`/`fade` dialog animations are disabled so there is no double animation.

### New sections (all gated by permission; backend 403 is the authority)
- SOS Incidents (`#/safety`, nav badge = open count): queue with status tabs, detail with GPS (copy), person + call, emergency contacts, channel results verbatim (SMS shows "not configured" while the provider is `log`, never "sent"), timeline from the alert, audit trail (needs audit.view, client-filtered from GET /admin/audit?target_type=sos_alert, last 100), Acknowledge / Resolve with optional note (hidden-disabled without safety.manage, explanation shown), 20 s poll while open.
- Offline Mesh (`#/mesh`): KPIs and relay facts from /admin/mesh/stats, envelope log with result / type / exact request-id filters, honest empty/error/forbidden states. Read-only.
- Pricing v2 (`#/pricing`): minimum fares (ride + motorcycle tabs), new Fees & policy tab (service fee, delivery PIN TTL and max attempts with the backend's integer ranges), goods-category table (category -> rate used), Regions tab (GET/PUT/DELETE /admin/pricing/regions, add/edit/remove with confirm diff vs national price, blank = back to national), history renders `region:<wilaya>:<field>` and non-DZD units. Everything disabled/hidden without pricing.edit.
- Permissions UI: `safety.view`, `safety.manage`, `mesh.view` in the matrix (18 areas now), dependency safety.manage -> safety.view, new "Safety officer" preset (+ role capabilities table). i18n: 177 new keys in EN/FR/AR.

### Verified (fresh scratch DB, seed_demo_data + seed_v2_data)
- `admin_e2e.js` (existing, nav expectation updated to 14 items): ALL PASS (19 steps).
- `admin_commission_lifecycle.js`: ALL PASS.
- `admin_v2_e2e.js`: ALL PASS (23 steps): nav + badge, queue == API, GPS/contacts/channels honesty, no-GPS incident, acknowledge -> resolve through the UI (API status, note, audit entry, second resolve 409), status tabs == API totals, safety.view-only (buttons absent, POST 403, mesh 403), safety.manage staff acknowledges, mesh KPIs/table/filters == API, empty state, mesh.view-only and no-mesh staff, injected 500 and 403 shown honestly with retry, min-fare edit with diff + history + restore, PIN policy validation (no request sent), categories table, region add/edit/clear/remove through the UI with history and a real estimate that uses the regional price, config.view-only staff (inputs/add/save disabled, PATCH/PUT/DELETE 403), staff matrix has the new permissions, motion (markers present, nothing left hidden; reduced-motion: no anime marker, no running animation), no console errors on every new tab, no horizontal scroll at 390/768/1024, AR(RTL)/FR have no raw keys.
- Screenshots viewed next to the reference PNGs: a01 (login EN), a04 (overview EN), a61 (mesh EN, FR 390), a62 (SOS EN, AR RTL), pricing regions AR, pricing delivery EN. Fixed after viewing: "null" text in the SOS queue, parcel illustration in the empty detail pane, floating badge above the mesh KPIs, banner touching hints, bidi in region chips.
- NOT re-run this pass: backend suites (backend is read-only/finished), iOS/Android.

### Honest differences from the references
- Login is phone + OTP (owner decision), not email + password + 2FA (a01).
- a04 chart: ours keeps axes/labels and real data; the reference is a hero line without axes. KPI deltas (+12%) are not shown (no history API).
- a61: no "Pending Sync Queue" (it lives on phones), no Ed25519 labels (backend verifies ECDSA P-256 and stores no payload); a62: no Escalate, no "30-day retention", subtitle says only actions are audit-logged because opening an incident is not logged by the backend. Reference avatars/sample rows are not reproduced (initials, real rows).
- Screens with no reference: Fees & policy, Regions, goods-category table, region dialog, SOS acknowledge/resolve dialogs, mesh filters (extrapolated from a44/a39/a61 tokens). The Staff roles tab got a Safety officer card (no reference).

### Not done
- A viewed-side-by-side comparison for A08-A11, A13, A14, A16, A17, A19-A21, A23-A32, A34-A38, A40, A43, A45, A47-A50, A52-A58, A60 is still outstanding (unchanged from before; only their colours were re-tokenised).
- SOS: no live push/sound alert, no map (no tiles), no assignment to a staff member (backend has none). Mesh: no live refresh. Pricing: no per-wilaya list picker beyond the service_cities suggestions.
- 390 px screenshots exist for all new pages but only the mesh FR page was viewed at 390.

## v3 admin (women-driver / gender, testers, privacy + capabilities) — this pass
Server: own scratch server (PORT 39987, scratch KHERJA_DB `v3d.db`, DEMO_OTP=true, TESTER_MODE=true), stopped afterwards. Evidence: `design/evidence/admin/` V3_*.png (22 PNGs: women card blocked/verified, ride women-only, testers, data-requests, capabilities x EN/AR/FR x 1440/390, deviceScaleFactor 1), `v3_e2e_report.txt`. Tool: `design/tools/admin_v3_e2e.js`. No backend, iOS or Android change. No new UI permission was needed — every v3 feature reuses an existing backend permission (so the permissions matrix is unchanged).

### New / changed UI (all gated; the backend 403/409 is the authority)
- **Women-driver / gender** (`js/pages/drivers.js`): driver detail overview has a "Women-driver option" card showing gender, the staff `gender_verified` state, and `women_driver_eligible` (Receiving / Not receiving). With `drivers.manage`: a gender select (PATCH `/admin/drivers/:id/gender` with a diff-confirm + a note that a gender change drops verification) and Verify / Remove-verification (`{verified}`). Verify is disabled with a hint until gender=female and national_id+profile_photo are approved; the backend still enforces 409 `DOCUMENTS_NOT_APPROVED`. Without `drivers.manage` the card is read-only with a "requires drivers.manage" banner. The drivers list shows a "Woman driver" chip when a row carries `women_driver_eligible` (note: `GET /admin/drivers` serialises `driverOut`, which omits gender, so the chip only lights up on the detail's `driverSelfOut` today — honest gap, forward-compatible if the list ever adds it).
- **Women-only ride flag** (`js/pages/rides.js`): ride detail shows a "Women-only" badge in the header when `ride.prefer_female_driver` is true.
- **Tester accounts** (`js/pages/users.js`): a "Testers" tab (shown only when `GET /config/capabilities` reports `tester_mode` and the caller has `users.view`), labelled "TEST DATA", tester-mode ON/OFF badge, lists `GET /admin/testers`; super_admin gets Seed (`/admin/testers/seed`, 409 when mode off) and Purge (`/admin/testers/purge`, shows {purged, anonymised}). Honest empty state and a mode-off note.
- **Privacy / data requests** (`js/pages/users.js`): a "Data requests" tab (shown with `users.manage`) listing `GET /admin/data-requests` (kind/status/note), Complete action (`/admin/data-requests/:id/complete`; deletion anonymises).
- **Capabilities + privacy** (`js/pages/settings.js`): the General tab has a read-only "Live features" card rendering every `GET /config/capabilities` flag (Live/Off/value) plus the privacy-policy version/status and links to `/privacy` + `/terms` (opened in the current language). The Help tab has a legal footer with the same privacy/terms links (reachable without config.view). Caps are loaded once at boot (`js/state.js` `loadCaps`/`feature`, wired in `main.js`).
- i18n: 67 new keys added to EN/FR/AR (now 1199 each, parity kept).

### Verified (fresh scratch DB; `admin_v3_e2e.js`, 18 steps, ALL PASS — viewed next to the PNGs)
Women-driver: card + gender shown; verify blocked before docs (UI disabled + real 409); verify through the UI flips `women_driver_eligible`; gender→male drops verification (reflected); unverify flow; permission split (drivers.view read-only + PATCH 403, drivers.manage can verify). Women-only ride badge present on a `prefer_female_driver` ride, absent on a normal one. Testers: list == API, TEST DATA tag, mode badge; super_admin purge→empty-state→re-seed; users.view-only staff has no seed/purge controls and both POSTs are 403. Data requests: a deletion request appears and is completed through the UI (audit `data_request_completed`); staff without users.manage has no tab and GET is 403. Capabilities card matches the API, privacy version + `/privacy` link resolve to real HTML, Help footer link present. No console errors and no horizontal scroll on the new views at 1440 and 390; AR(RTL)/FR render with no raw i18n keys (checked and screenshotted at 1440 + 390). Existing suites re-run on their own fresh DBs: `admin_e2e.js` ALL PASS, `admin_v2_e2e.js` ALL PASS.

### `admin_commission_lifecycle.js` — real cause of the failures (NOT a product bug, NOT the v3 UI work)
Two separate TEST issues, neither in product code (no commission code changed here):
- **"limited staff: commissions.view only" timeout — a test-data fragility, now fixed.** It was NOT a UI regression: view-only staff (commissions.view) do see the payments list. Verified directly on a fresh DB with a `['commissions.view','stats.view']` staff user: `GET /admin/commissions/payments` → 200, the payments table renders all rows, the dialog shows **no** approve/reject buttons, no run-settlement button, no console errors. The step timed out only because the payments tab defaults to `status=pending` and it ran at a moment with zero *pending* rows (honest empty state → no `table.tbl tbody tr`). Fixed by making the step select the "all statuses" filter (`[data-testid=payment-status]` → '') before waiting for a row, so it no longer depends on how many payments are pending. This step now PASSES.
- **The 5 settlement/overdue failures — a WAL cross-connection test-infra issue.** The test back-dates the accrual with a *second* `DatabaseSync` connection (`UPDATE commission_accruals SET created_at = now-21d WHERE driver_id = ?`), but the server runs the DB in **WAL mode** (`PRAGMA journal_mode=wal`); on this environment that separate connection's write is not reflected in the server's view, so the accrual stays in the current week. After the UI run-settlement, `GET /admin/drivers/:id/commission` reports `blocked:false, overdue_dzd:0` (accrual still "this week", 59.82 DZD), and the next 4 steps cascade (driver still goes online 200≠403 COMMISSION_OVERDUE; `POST /drivers/commission/settlements/:id/payments` → 404; reject/resubmit rows not found). The coordinator's 12→21-day change (a date artifact fix) makes steps 1-7 pass on their environment; on this one the WAL write-visibility is the blocker. For the coordinator to resolve in the test harness (e.g. back-date through the server's own connection/API, or open the raw connection in the same journal mode and checkpoint). The product settlement/overdue path itself is unchanged and covered by the backend commission suites.

## Commission payment review v2 (staff side) — this pass
Contract: `design/COMMISSION_PAYMENTS_V2.md` section 4. Code: `admin-site/js/pages/commission_review.js` (new), wired from `commissions.js`; CSS appended to `css/v2.css`; 115 i18n keys in en/fr/ar (parity 1314 = 1314 = 1314). No backend changes.
- Queue (Commissions > Payment verification): filters status (incl. needs_info), method, age bucket, driver blocked, flagged duplicates, from/to/week; sort oldest/newest (default oldest); KPI strip from the server `summary` (pending, needs info, flagged, >72 h, oldest age + SLA hours); per-row age badge (ok / aging / past SLA), flag badges, blocked-driver badge.
- Detail dialog (`GET /admin/commissions/payments/:id`): proof viewer (same-origin signed storage URL only; image with zoom, PDF/other = link; external `proof_url` is never loaded, shown as unverified link with `rel=noopener`), driver + settlement + expected BUBU code vs the receipt number the driver wrote, amount vs remaining (over / full / partial), staff-only flags and duplicate list (other drivers, click-through), thread incl. internal notes, add note. Actions need `commissions.review` and are removed (not just disabled) otherwise: Approve, Reject (reason CODE select + free text, both required), Request info (question, only while pending).
- Reference check is honest: per contract the driver enters the operator receipt number and writes the BUBU code in the transfer note, so a plain difference is shown as an info line ("check the proof shows <code>"); only a BUBU-looking value that is not the code is highlighted as a mismatch.
- CSV export button (commissions.view) honours status, method, from/to or week; with none the server exports the current Algiers week (hint shown); server errors (e.g. >366 days) surface as a toast.
- Consistency tab: 7 check rows each OK / N mismatch, summary banner, mismatch rows (expected vs actual, detail, link to the settlement/driver). Read-only.
- "Run reminders" button: `commissions.manage` (the backend gate; same as Run settlement), confirm dialog, toast with expired / reminders_sent.
- States: skeleton, empty ("nothing matches these filters"), error with retry, forbidden (403) in the list, dialog and consistency.
- Tests: new `design/tools/admin_commission_v2_e2e.js` (13 steps: partial payment + idempotent replay + overpay refused, filters/sort, needs_info round trip with the driver replying through the API, internal note hidden from the driver, reject with code, approve half = still blocked, approve rest = unblocked/online + notification, CSV download in the UI (BOM, status/week filters, >366 d refused), consistency UI vs API, view-only / review / manage splits in UI and real 403s, no console errors and no horizontal scroll at 390/768/1440 in EN/AR/FR). `admin_commission_lifecycle.js` and `admin_e2e.js` updated for the new reject dialog (code select).
- Results, each on a FRESH seeded DB (own server on port 8197, DEMO_OTP=true, seed_demo_data + seed_v2_data; v3 also TESTER_MODE=true TESTER_OTP=2468 + seed-testers): admin_e2e 16/16 (one earlier run had a single flaky "title in header" race at login, unrelated; rerun 16/16), admin_commission_lifecycle 11/11, admin_v2_e2e 23/23, admin_v3_e2e 16/16, admin_commission_v2_e2e 13/13. Reports: `design/evidence/admin/commission_v2_report.txt`, `CV2_*.png` (viewed EN/AR/FR at 1440 and 390).
- Not done / limits: "driver overdue" and "flagged" filters are checkboxes (true or off); no bulk actions; proof PDFs open in a new tab (admin CSP has object-src none, no inline PDF); the e2e proof is a tiny synthetic PNG so the viewer was seen with a placeholder image only; settlement/driver id in consistency rows is shown short (the report carries no driver name).
