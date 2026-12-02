# BUBU Admin — wiring the dashboard to the real API

## The honest split (read this first)

There are **two** admin surfaces in this project, and they do **not** share
a database:

| Surface | Data | Where it lives |
|---|---|---|
| Hosted dashboard `kherja-admin` (artifact) | Its own hosted database, seeded with the same reference records (Samira, Karim B., 850 DA ride, 450 DA parcel) | Muse hosted runtime |
| This API server (`backend/server/`, SQLite `kherja.db`) | The live data used by the iOS + Android apps | Wherever you run `node server.js` |

The hosted artifact **cannot** read this local SQLite file directly — a
local `.db` file is not reachable from the hosted runtime. That is a
deployment fact, not a bug. What follows is how to make them one system
in production.

## Option A — minimal admin client served by this server (works now)

`admin.html` in this folder is a minimal admin console that talks to this
very server (same origin, so no CORS problem). The server serves it at:

```
GET http://localhost:8080/admin
```

It logs in with the seeded admin account and uses only the real API:

1. Start the server: `cd ../server && node server.js`
2. Open `http://localhost:8080/admin`
3. Phone `+213555000000` → send OTP → demo OTP `123456` (only when
   `DEMO_OTP=true`) → log in
4. Tabs: Overview KPIs, Users, Drivers, Rides, Parcels, Goods deliveries,
   Offline requests, Finance, Config, Support tickets, Audit trail, Staff
   (Super Admin only)

Everything it shows comes from the same `kherja.db` the apps use. Any
action it takes (approve/reject driver, reply to ticket, change config)
is an API call, so the apps see the result immediately.

### Roles & permissions (Phase 3)

After login the console stores the `role` + `permissions` from
`GET /users/me` and shows a badge in the header: **Super Admin**
(role `super_admin`), **Admin · legacy full access** (role `admin` with
the full effective permission list — the seeded admin until it is
promoted), or **Staff · admin** (a restricted staff account).

- **Tab visibility is permission-based.** Each tab needs its read
  (`.view`) permission — e.g. Drivers needs `drivers.view`, Audit needs
  `audit.view`, Config needs `config.view`. The **Staff tab is Super
  Admin only** (no permission grants it). A tab the account may not use
  is hidden; opening one directly shows a plain "requires a permission"
  message.
- **The server enforces everything; the UI only reflects it.** Hiding a
  tab or disabling a button is never the security boundary — a staff
  user calling a forbidden endpoint gets a `403`, and the console
  surfaces it as "requires Super Admin" instead of a bare error code.
  Verified live: a staff account with only `drivers.view` gets `403` on
  `/admin/staff`, `/admin/audit`, `/admin/config`, `/admin/users`,
  `/admin/finance`, `PATCH /admin/config` and
  `POST /admin/payments/:id/confirm`, and `200` on `/admin/drivers`.
- **Super-Admin-only powers** (server role guards, not permissions):
  staff management, pricing/commission config fields, manual digital
  payment confirmation, and user role changes. The console gates each
  of these on `role === 'super_admin'` exactly like the server.
- **Canonical permission list** (22, from the server — this supersedes
  the shorter list in the Phase 3 brief, which had no `.view` variants):
  `stats.view`, `users.view`, `users.manage`, `drivers.view`,
  `drivers.approve`, `rides.view`, `rides.manage`, `parcels.view`,
  `parcels.manage`, `goods.view`, `goods.manage`, `finance.view`,
  `finance.manage`, `config.view`, `config.edit`, `tickets.view`,
  `tickets.manage`, `staff.manage`, `audit.view`, `offline.view`,
  `offline.manage`, `payments.confirm`. A super_admin holds all of
  them; a legacy `admin` reports the full list but is still denied the
  role-guarded actions above; restricted staff hold exactly their
  granted rows.
- **Pricing/commission fields** (`base_fare_*`, `per_km_*`,
  `parcel_*`, `commission_rate`) are editable only for Super Admin —
  other admins see them disabled with a "Super Admin only" note, and
  the save handler never submits disabled fields. Non-pricing config
  (`service_cities`, `support_phone`) needs `config.edit`.
- **Role changes in Users** are Super Admin only (select per row;
  server accepts `rider`/`driver`/`admin`/`super_admin` and `409`s on
  demoting/suspending the last active super_admin). Suspend/reactivate
  buttons need `users.manage`; driver approve/reject need
  `drivers.approve`; ticket replies need `tickets.manage`.

### What each tab does (admin console, Phase 2)

- **Overview** — live KPIs from `GET /admin/stats`.
- **Users** — `GET /admin/users` with role (`rider`/`driver`/`admin`) and
  free-text (`q`, name or phone) filters; per-user **Suspend** /
  **Reactivate** buttons call `PATCH /admin/users/{userId}` with
  `{status: "suspended" | "active"}` (needs `users.manage`). A
  **role select** per row (Super Admin only) calls the same endpoint
  with `{role}` — see "Roles & permissions" above.
- **Drivers** — `GET /admin/drivers`; name/phone are read from the nested
  `user` object (`r.user.full_name`, `r.user.phone`). Per-driver
  **Approve** / **Reject** buttons call
  `POST /admin/drivers/{driverId}/approve` (server-locked until all 5
  documents are approved) / `.../reject` with a required `{reason}`.
  The **Documents** button calls `GET /admin/drivers/{driverId}/documents`
  and renders the 5-document checklist
  (`driving_licence`, `vehicle_registration`, `insurance`, `national_id`,
  `profile_photo`) — verified live 2026-11-29.
- **Rides** — `GET /admin/rides`.
- **Parcels** — `GET /admin/parcels`; each row has a **timeline** button
  calling `GET /parcels/{parcelId}/tracking`, rendered as the 7-stage
  timeline (`created` → `delivered`).
- **Goods deliveries** — `GET /admin/goods-deliveries` (all senders),
  verified live 2026-11-29. (If it ever 404s the console falls back to
  `GET /goods-deliveries`, sender-scoped, and shows a pending-backend
  notice.)
- **Offline requests** — `GET /admin/offline-requests`, rendered as
  phone / pickup / dropoff / proposed fare / status / `ride_id`,
  verified live 2026-11-29. (If it ever 404s the console shows a
  pending-backend notice plus a lookup box for a single request via
  `GET /offline-requests/{id}`.)
- **Finance** — `GET /admin/finance` shows gross, commission,
  `driver_payouts_dzd`, cash and digital; **net is computed in the
  console as gross − commission** (the endpoint returns no `net_dzd`).
  Below it, `GET /admin/finance/transactions` is rendered as a ledger
  table (user, kind, amount, description, date). **Manual digital
  payment confirmation** (Super Admin only): enter a payment id and an
  optional provider reference → `POST /admin/payments/{paymentId}/confirm`.
  Cash payments are confirmed via `confirm-cash`, not here. A `403`
  surfaces as "requires Super Admin".
- **Config** — `GET /admin/config` plus an edit form for car/motorcycle
  base + per-km fares, parcel base + per-km pricing, commission rate
  (0–0.5), service cities and support phone, saved with
  `PATCH /admin/config`. **Pricing/commission fields are Super Admin
  only** (disabled + "Super Admin only" note for other admins);
  cities/phone need `config.edit`.
- **Support tickets** — `GET /admin/support-tickets`; each row has a
  detail view with the full message thread, a reply box and a status
  selector, sent with `POST /admin/support-tickets/{ticketId}/reply`
  (`{message, new_status}`). Ticket ids are shown to the admin as the
  **short 8-character id** (e.g. `5c9f3cfb`); the full UUID is used only
  for API calls — the same rule BUBU follows in its replies.
- **Audit trail** — `GET /admin/audit` rendering `audit_log` rows
  (actor, role, action, target, time), with filters by **action**
  (free text, e.g. `driver_approved`), **actor_id** (UUID) and
  **target_type** (`user`, `driver_profile`, `document`, `payment`,
  `ride`, `parcel`, `config`, `support_ticket`) — all supported by the
  endpoint (verified live 2026-11-29).
- **Staff** (Super Admin only) — `GET /admin/staff` lists staff
  (`admin`-role users) with name / phone / role / permissions / status.
  The row shows the **stored** `explicit_permissions` (a legacy full
  admin shows "all permissions (legacy full admin)"). The add-staff
  form takes phone + full name (required, ≥ 2 chars) + permission
  checkboxes and calls `POST /admin/staff` (201). Each row has a
  permission editor (checkboxes → `PATCH /admin/staff/{id}/permissions`)
  and **Suspend** / **Reactivate** buttons
  (`PATCH /admin/staff/{id}/suspend|reactivate`). A `403` surfaces as
  "requires Super Admin". If the endpoints are not on the server yet
  the tab shows a pending-backend notice instead of the list.

### Session handling

A stored token is never trusted blindly: on load the console validates
it with `GET /users/me` plus a role check (`role === "admin"`), and
clears it and shows the login card on failure. Any `401` from any call
auto-logs-out the same way (token cleared, login card shown).

## Option B — point the hosted `kherja-admin` dashboard at this API (production)

Deploy this server somewhere reachable over HTTPS (VPS, Render, Fly.io,
any Node host) with `PORT`, `DEMO_OTP=false`, a real `TOKEN_SECRET`, and
a real SMS provider wired. Then, in the `kherja-admin` artifact, replace
its local data layer with fetch calls to the deployed API base URL:

```
https://<your-host>/api/v1
```

Endpoint mapping (admin role required — log in as the admin phone, then
use the Bearer token):

| Dashboard screen | API |
|---|---|
| Overview KPIs | `GET /admin/stats` |
| Users list / suspend / reactivate | `GET /admin/users`, `PATCH /admin/users/{userId}` |
| Drivers + document approval | `GET /admin/drivers`, `POST /admin/drivers/{driverId}/approve` (locked until all 5 documents verified), `POST /admin/drivers/{driverId}/reject` (requires `{reason}`), `GET /admin/drivers/{driverId}/documents` (verified live 2026-11-29) |
| Rides | `GET /admin/rides` |
| Parcels (7 stages, PIN) | `GET /admin/parcels`, `GET /parcels/{parcelId}/tracking` |
| Goods deliveries (food / parcel / clothes / documents) | `GET /admin/goods-deliveries` (verified live 2026-11-29) |
| Offline requests | `GET /admin/offline-requests` (verified live 2026-11-29) |
| Finance + ledger | `GET /admin/finance` (net = gross − commission, computed by the client), `GET /admin/finance/transactions` |
| Config (pricing, commission) | `GET /admin/config`, `PATCH /admin/config` |
| Support tickets + reply | `GET /admin/support-tickets`, `POST /admin/support-tickets/{ticketId}/reply` (`{message, new_status}`) |
| Audit trail | `GET /admin/audit` (verified live 2026-11-29) |
| Staff (Super Admin only) | `GET /admin/staff`, `POST /admin/staff` (`{phone, full_name, permissions}`), `PATCH /admin/staff/{id}/permissions`, `PATCH /admin/staff/{id}/suspend`, `PATCH /admin/staff/{id}/reactivate` (all verified live 2026-11-29) |

Auth for the dashboard: `POST /auth/phone/send-otp` with the admin phone,
then `POST /auth/phone/verify-otp` → `access_token` (15 min) + `refresh_token`
(30 days). Admin endpoints return **403** for non-admin roles — the
artifact must surface that instead of silently showing empty data.

## Migrating the hosted dashboard's seed data

The hosted dashboard's seed records are the same reference records
(Samira, Karim B. / Dacia Logan, 850 DA Hydra → Grande Poste, 450 DA
parcel). After pointing it at the API, **do not re-seed**: the API
server already seeds those records into `kherja.db` on first run. Any
rows created only in the hosted dashboard's own DB (e.g. test tickets
or config edits made while it was standalone) must be re-entered
through the API, or exported and imported via the API endpoints above.

## BUBU handoff tickets (what the admin sees)

BUBU (`backend/server/bubu.js`, rule-based, no LLM) opens a real support
ticket only on explicit human/escalation phrasing ("talk to a human",
"open a ticket", …) — never on the bare word "support", and never when
the message is really a tracking or price question. The ticket's
`reference_id` carries the ride/parcel id the user named, if any, and
the ticket + first message are written in one transaction. BUBU's reply
shows the **short 8-character ticket id**; the full UUID is in
`data.ticket_id` (and `data.ticket_short_id`) for API calls — display
the short id to users, use the full id for API calls. BUBU also returns
`data.admin_notification` on a handoff; the server must deliver that to
the admins (the `notify()` helper lives in `server.js`, outside
`bubu.js`). BUBU enforces its own per-user rate limit (20 messages/min)
inside `answerBubu`.

## Security notes

- Never expose the admin client on a public URL without HTTPS + the
  admin login. The `/admin` page served by this dev server is for local
  use; in production, serve it behind your auth / VPN.
- `DEMO_OTP=true` must never be set in production — the API would return
  OTP codes in responses.
- `TOKEN_SECRET` must be set from the environment in production (the dev
  default is only for local development).
- Parcel delivery confirmation is PIN-only. There is no QR/barcode scan
  anywhere in the API, the apps, or this admin client.

## Content-Security-Policy of `/admin` (security note, 2026-12-01)

`GET /admin` is served with:

```
default-src 'self'; script-src 'nonce-<per response>'; script-src-attr 'unsafe-inline';
style-src 'self' 'unsafe-inline'; img-src 'self' data:; object-src 'none';
base-uri 'self'; frame-ancestors 'none'
```

* The earlier policy (`script-src 'self'`) blocked the console's inline `<script>`
  and every `onclick`, so the page rendered blank in a real browser. The inline
  script now carries a per-response nonce (`crypto.randomBytes(16)`), so any
  injected `<script>` element stays blocked.
* **Temporary compromise:** `script-src-attr 'unsafe-inline'` still lets inline
  event-handler *attributes* run. Risk: if an attacker ever gets unescaped HTML
  into the page (stored XSS through a user/driver name, ticket text, address…),
  an `onerror=`/`onclick=` attribute would execute with the admin token in
  `localStorage`. Mitigations in place: every dynamic value goes through `esc()`;
  the page is same-origin only, not framable, no `eval`, no external scripts.
* **Removal plan (assessed, not yet done):** the console has 28 inline handler
  sites calling 22 distinct top-level functions, all with string/number literal
  arguments (plus one `onchange` that reads `this.value`). Migration is
  mechanical: render `data-act="fn" data-args='["id","x"]'` (JSON, attribute-
  escaped) instead of `onclick="fn('id','x')"`, register ONE delegated
  `click`/`change` listener on `document` that looks `fn` up in an explicit
  allow-list object (not `window[...]`), and then drop `script-src-attr`
  (`script-src-attr 'none'`). Estimated effort ≈ 1–2 h; verify with the same
  Chromium click-through used for the tabs. Also move the inline `<script>` to a
  static `/admin/admin.js` so `script-src 'self'` works without a nonce.
