# BUBU Admin Dashboard — status (admin-site/, served at /admin; legacy at /admin-legacy)

Branch redesign/bubu-premium. Evidence: `design/evidence/admin/` (screenshots `<A-id>_<state>_<lang>_<width>.png`, `e2e_report.txt`, `commission_lifecycle_report.txt`, `backend_suites.txt`, `E2E_*.png`, `LC_*.png`).
Tools: `design/tools/seed_demo_data.js`, `admin_shots.js`, `admin_e2e.js`, `admin_commission_lifecycle.js`.

## Honest summary
- Skin was rebuilt to the Stitch admin frames: flat navy `#101A3C` 240px sidebar with the 12 items (Material Symbols), glass top bar with title+subtitle on the left and search + EN/FR/AR pill on the right, white 24px cards, solid blue pills, Instrument Sans / Plus Jakarta Sans / Red Hat Mono (Cairo for Arabic), self-hosted, no CDN. Layer: `css/stitch.css` over `components.css`/`layout.css`.
- Screenshots were VIEWED next to the Stitch PNG for: A01/a01, A04/a04, A12/a12, A15/a15, A18/a18, A33/a33, A39/a39, A44-pricing/a44, A51/a51, A06/a54 (and Overview in AR + 390). The remaining screens were viewed against their "closest" frame only by structure; no per-pixel diff tool was run (Stitch PNGs contain broken avatar images and sample data, so pixel diff would be meaningless).
- Not pixel-identical, on purpose or by data: Stitch shows sample data (12,540 rides, 342 drivers); ours shows only real API data. Ours adds tabs/filters/pagers/states the Stitch frames do not draw.
- A61 (offline mesh monitor) and A62 (SOS) are DEFERRED (no backend). Not built.
- iOS/Android untouched; backend change limited to serving `/admin` (admin-site) and `/admin-legacy` (legacy file).

## Test evidence
- `admin_e2e.js` (real Chromium + real API): login UI via OTP, validation, 12 sidebar items, language/RTL, doc approve + reject(reason), ride cancel with reason, commission payment approve + reject, price change with diff confirmation + history + restore, negative-price validation, staff creation (support preset), staff login: hidden nav + forbidden page + 11 direct API calls all 403, suspend/reactivate staff, audit list, 1024/768/390 no horizontal scroll + mobile drawer, logout. Result: ALL PASS (see e2e_report.txt).
- `admin_commission_lifecycle.js`: accrual -> back-dated -> run settlement from UI -> overdue -> driver blocked (403 COMMISSION_OVERDUE) -> payment submitted -> REJECT (reason) in UI -> still blocked -> resubmit -> APPROVE in UI -> driver unblocked and online; driver notifications; then limited staff: commissions.view only (approve/reject hidden, 403 on approve/reject/run-settlement/waive/commission-rate), config.view only (pricing inputs disabled, PATCH /admin/config 403), no *.cancel (cancel buttons hidden, 403 on rides/parcels/goods cancel; rides.cancel does not grant parcels.cancel), commissions.review without manage (can pass the review gate, cannot run settlement). ALL PASS.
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
| A61, A62 | a61/a62 | DEFERRED | none | - | - | - | no backend |

Legacy parity (all in admin-site): staff and permissions, audit, finance + payment confirm, driver/document review, rides/parcels/goods/food + offline requests tab, config/pricing, support tickets (Users -> tickets), push cleanup (Settings), commissions. Legacy file untouched at /admin-legacy.

## Buckets (exact A-ids)
- Completed and screenshot-viewed vs Stitch/closest: A01, A02, A04, A06, A12, A15, A18, A22, A33, A39, A42, A46.
- Implemented with screenshots captured, not individually compared this session: A03(skeleton, no PNG), A05, A07, A08, A09, A10, A11, A13, A14, A16, A17, A19, A20, A21, A23, A24, A25, A26, A27, A28, A29, A30, A31, A32, A34, A35, A36, A37, A38, A40, A41, A43, A44, A45, A47, A48, A49, A50, A51, A52, A53, A54, A55, A56, A57, A58, A59, A60.
- Missing: none of A01-A60; deviations listed in Limitations (A39 master-detail, A33 channel bars, A06 Stitch-only KPIs, A21 real map).
- Blocked/deferred: A61, A62 (no backend).
- E2E tested (UI + API): A01, A02, A15, A22, A39, A41-A42/A44/A46 (price change), A48, A49, A56, A47, A32/A27 (403/hidden), A34/A35/A37/A38 (lifecycle), A53/A59 (list).
- Permission enforcement tested (hidden UI + real 403): finance, commissions (view/manage/review), pricing.edit, config, staff, audit, rides/parcels/goods cancel, drivers approve, stats.
- Motion: not done (later step).
