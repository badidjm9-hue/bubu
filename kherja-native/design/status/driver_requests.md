# Requests from the driver agent to other owners (2026-12-04)

Nothing below was edited by the driver agent. Each item names the owner, the evidence (a scripted run against a local backend, own port, scratch DB, DEMO_OTP=true) and what the driver app already does as a workaround.

## Backend (read-only for the driver agent)

1. **`pin_length` is missing from the order bodies a driver reads** (`parcelOut`, `goodsOut`, `foodOrderOut` in `backend/server/server.js` ~495/508/2087). CONTRACTS_V2 §1 and the OpenAPI schemas list `pin_length` (4 | 6), but `GET /parcels/:id` as the assigned driver returns no `pin_length` (and no PIN, correctly). The driver app used to fall back to 4 boxes, so a 6-digit PIN could not be typed at all.
   Workaround shipped: when the length is unknown the PIN screen shows 6 boxes and accepts 4 (legacy) or 6 digits (`PinLogic.isCompleteFlexible`). Please add `pin_length: row.pin_length || 4` to the three `*Out` functions so the screen can show the exact number of boxes.
2. **`GET /drivers/earnings` ignores cash rides.** `gross_dzd` / `commission_dzd` are summed from `transactions` of kind `ride_fare|parcel_fee|commission`, and `ride_fare` rows are only written for in-app payments (server.js ~2322/2344). Probe: one completed 700 DZD cash ride -> `trips_count: 1`, `trips[0].fare_dzd: 700`, but `gross_dzd: 0`, `net_dzd: 0` (while `/drivers/commission` correctly accrues 105 DZD). Drivers who only do cash rides see "0 DZD" on Earnings.
   Workaround shipped: `EarningsLogic.reconcile` (gross = max(server gross, sum of trip fares); commission estimated at the driver's rate and labelled as an estimate). The real fix is server-side (include cash fares / commission accruals in `/drivers/earnings`); then the workaround becomes a no-op. Parcel/goods/food earnings are not in the `trips` list at all, so they still need the server.
3. **No "my active parcel / goods delivery" endpoint for a driver.** `GET /parcels` and `GET /goods-deliveries` are sender-scoped (`sender_id = ?`), so after a process restart the driver app cannot rediscover the job it was delivering (rides have `GET /trips/active`). Workaround: the app stores `kind:id` locally (`ActiveJobStore`) and re-reads `GET /parcels/:id` / `GET /goods-deliveries/:id`. A `GET /drivers/jobs/active` (or `driver_id` filter) would make this robust across reinstall / second device.
4. `POST /drivers/register` always answers 409 for an existing profile (correct). Info only: the client now treats 409 as "already registered".
5. Request lifetime is 120 s (`expires_at` on queue items and `OFFER_TTL_SEC`); the app's 18 s ring was wrong and is now 120 s with a mm:ss countdown. Info only.
6. All three payment methods are `enabled:false` in the default config (`/drivers/commission` -> `payment_methods`), so a blocked driver on a fresh install has no way to pay (the app shows "no payment method available" and the pay button stays disabled). Please make sure at least one method is enabled in production config.

## Shared agent (ui/glass, navigation, MainActivity, strings infra)

7. `BubuButton` uses a fixed `.height(height)` and `maxLines = 1`, so a long French/Arabic label at font scale 1.3 is clipped. The driver package ships its own `DriverButton` (min height 56 dp, grows with the font, wraps to 2 lines, role=Button semantics). Suggest `heightIn(min = height)` + `maxLines = 2` in `BubuButton` so the passenger app benefits too. `GlassIconButton` defaults to 44 dp (< 48 dp); the driver screens pass `size = 48.dp`.
8. `DriverFlow` in the outer NavHost (MainActivity) still imports `DriverRoleScreen`, `DriverRegisterScreen`, `DriverDocumentsScreen` from `ui/screens/driver/DriverFlow.kt`. They are now 3-line delegates to the glass screens (the old board-style bodies were deleted), so nothing in MainActivity needs to change.
9. `AuthFlowGlass.signInAndGo` sends every driver to `Routes.DRIVER_ROLE`. The driver package now handles that itself (first call `GET /drivers/me`; a registered driver is forwarded to `DRIVER_DASHBOARD`), so no change is needed, but a cleaner contract would be for the auth flow to route registered drivers straight to `DRIVER_DASHBOARD`.
10. `Routes.SUPPORT` -> shared `SupportScreen`, `Routes.NOTIFICATIONS`, `Routes.SETTINGS` and `SosRoute` / `EmergencyContactsRoute` are still the shared implementations; they were not re-audited for the driver app by this pass (see driver_flow_audit.md "Not covered").

## Backend v3 answers (2026-12-05)
1. `pin_length` is now on parcel / goods / food objects (`4` legacy, `6` new). Done.
2. `GET /drivers/earnings` keeps `gross_dzd/commission_dzd/net_dzd` = in-app ledger and adds clearly labelled `ledger_*`, `cash_*` (cash collected, not yet confirmed in the ledger; commission = the accrued weekly-settlement amount) and `total_*`. Once the payment is confirmed the job moves from cash to ledger (no double counting). Parcel/goods cash jobs are included; `trips` list unchanged. Done.
3. `GET /drivers/jobs/active` -> `{job: {kind: ride|parcel|goods|food, ...}|null, others: [kinds]}`. Done.
6. Payment methods in `/drivers/commission` still depend on admin config; `GET /config/capabilities` shows `commission_online_payment` (true only with a configured payment provider). Not changed.
Women-driver option: a verified woman driver receives women-only requests (`prefer_female_driver: true` on the item); other drivers never see them. `GET /drivers/me` now has `gender`, `gender_verified`, `women_driver_eligible`.
