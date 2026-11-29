# KHERJA — Phase 3 Report: Admin Roles & Permissions (backend) (2026-11-29)

Phase 1 report: [PHASE1_AUDIT_REPORT.md](sandbox://workspace/kherja-native/PHASE1_AUDIT_REPORT.md)
Phase 2 report: [PHASE2_REPORT.md](sandbox://workspace/kherja-native/PHASE2_REPORT.md)

Scope was backend only (`backend/server/`, `backend/openapi.yaml`,
`backend/server/README.md`). `backend/admin/`, `ios/`, `android/` were not
touched. No QR/scan code added anywhere. No Xcode/Gradle builds (none
possible on this VM).

## What was implemented

### 1. Role model (`db.js`, `server.js`)
- `users.role` now `rider | driver | admin | super_admin` (CHECK
  constraint migrated by rebuilding the `users` table, rows preserved).
- New `staff_permissions` table (`user_id`, `permission`, `granted_by`,
  `created_at`, UNIQUE(user_id, permission)) + index.
- `+213555000000` migrated `admin` → `super_admin` on first start after
  Phase 3 (migration runs only when that account exists and is currently
  `admin`; fresh DBs seed it as `super_admin` directly).
- Backwards compatibility: `admin` with **no** `staff_permissions` rows
  is a legacy full admin (all prior powers except super-admin-only
  powers); `admin` **with** rows is restricted staff (only the listed
  permissions). `super_admin` bypasses all permission checks.
- 22 permissions in `PERMISSIONS` (`server.js`) and `StaffPermission`
  (`openapi.yaml`): `stats.view`, `users.view`, `users.manage`,
  `drivers.view`, `drivers.approve`, `rides.view`, `rides.manage`,
  `parcels.view`, `parcels.manage`, `goods.view`, `goods.manage`,
  `finance.view`, `finance.manage`, `config.view`, `config.edit`,
  `tickets.view`, `tickets.manage`, `staff.manage`, `audit.view`,
  `offline.view`, `offline.manage`, `payments.confirm`.

### 2. Super-admin-only powers (server-side, 403 otherwise)
Pricing/commission/fees, staff management, changing any user's role,
demoting/promoting admins, confirming digital payments, deleting data.
Last-super-admin guard: demoting/suspending/banning the last active
`super_admin` returns 409 (tested). No admin delete-data endpoint
exists, so the delete power is reserved, not wired to any route.

### 3. Staff accounts
- `POST /admin/staff` (super_admin only, 201): phone + full name +
  permission list; staff log in with phone+OTP like everyone else (no
  password system invented). A rider/driver phone is promoted to staff;
  an existing admin/super_admin phone is 409; unknown permission is 400.
- `GET /admin/staff` (super_admin only): staff + permissions.
- `PATCH /admin/staff/:id/permissions` (super_admin only): replaces the
  set transactionally; targeting a super_admin is 403.
- `PATCH /admin/staff/:id/suspend|reactivate` (super_admin only):
  suspended staff tokens are rejected 401 until reactivated.
- Staff can never escalate: role changes and staff suspension via
  `PATCH /admin/users/:id` also require super_admin, and all staff
  endpoints require super_admin — including for the caller's own record.

### 4. Permission enforcement on every admin route
Dispatch now understands `admin` (any admin role), `super_admin`, and
`perm:<permission>` route auth. `isAdmin()`/ownership helpers now treat
`super_admin` as admin (parcel/goods events, ticket reads, offline
intake, ride-offer reads). Config edit is split: pricing/commission
fields require super_admin (a request mixing pricing fields is refused
whole, 403, even for staff with `config.edit`); non-pricing fields
require `config.edit`. Full matrix is in `backend/server/README.md`
and in the per-operation summaries in `openapi.yaml`.

### 5. Audit trail
`audit()` now writes every admin/staff action to **both** `audit_log`
and `admin_actions` (the latter was never written before Phase 3).
Missing audit calls were added (support-ticket admin reply, goods
assign, offline dispatch/expire). `GET /admin/audit` returns both logs
(`data` + `admin_actions` + `admin_actions_total`), filterable by
`action`, `admin_user_id` (alias `actor_id`), `target_type`, paginated.

### 6. Spec
`openapi.yaml`: 91 → **95 paths, 106 → 111 operations**; new role enum
values, `StaffPermission` / `StaffUser` / `AdminAction` schemas, 4 new
staff paths, permission notes on every admin operation, 403 responses
on **all** admin operations. `backend/server/verify-spec.py` (new)
compares server `route()` calls vs spec ops: **0 diffs**. Two
pre-existing spec bugs fixed along the way: `DriverDocument` $refs
pointed at a non-existent schema (now `Document`), and the user/admin
ticket-reply operations shared the operationId `replyToSupportTicket`
(admin one renamed `adminReplyToSupportTicket`).

## Verification (all run, none claimed without running)

- **Full smoke suite on a COPY DB** (`/tmp/kherja-p3-test2.db`, from the
  pristine pre-Phase-3 backup, server on :8082): **PASSED 140 / 140 —
  SMOKE TEST: ALL PASS** (103 pre-existing + 37 new Phase 3 checks).
  Re-run twice on two fresh copies with the same result.
- New checks cover: super_admin promotion, staff creation (201/409/400),
  staff login via OTP, allowed action (stats/drivers) vs 403 on others
  (finance, audit, pricing, driver approve, payment confirm), pricing
  unchanged after a staff 403, `config.edit` staff editing non-pricing
  config but still 403 on pricing, self-escalation via
  `PATCH /admin/users` and via staff permissions (403), staff/rider
  staff-creation (403), last-super-admin demote/suspend (409),
  permission grant then finance access, staff suspend (token → 401) /
  reactivate (token works again), and both audit logs recording
  `staff_created`, `payment_confirmed`, `config_updated` (filtered).
- Copy-DB evidence: `admin_actions` went 0 → 17 rows, `audit_log`
  31 rows, `staff_permissions` 4 rows after the suite.
- **Live DB**: backed up first (`kherja.db.bak-phase3`); never tested
  against. Live server restarted afterwards to load the final code
  (old pid 10893 stopped, new server on :8080, `DEMO_OTP=true` as
  before). Live migration confirmed: `+213555000000` is `super_admin`,
  row counts identical to the backup (users 19, rides 18, parcels 3,
  payments 7, transactions 14, driver_profiles 2). Live curls:
  super_admin login → role `super_admin`, `GET /admin/stats` 200,
  `GET /admin/staff` 200 with `data: []`.

## Files changed
- `backend/server/db.js` — role CHECK, `staff_permissions` table +
  index, users-rebuild + seed-promotion migrations, seed role.
- `backend/server/server.js` — permission helpers, dual audit,
  route-auth kinds, permission mapping on all admin routes + parcel /
  goods assign + offline dispatch/expire, config pricing split,
  `PATCH /admin/users` super-admin guards, 5 staff endpoints,
  `GET /admin/audit` dual-log response, `permissions` in `userOut`.
- `backend/server/test-smoke.js` — 37 new Phase 3 checks.
- `backend/server/verify-spec.py` — new spec↔server verifier.
- `backend/openapi.yaml` — 95 paths / 111 ops, staff endpoints,
  permission model, 403s everywhere on admin ops.
- `backend/server/README.md` — Phase 3 roles/permissions section,
  permission→route matrix, audit notes.
- `backend/server/kherja.db.bak-phase3` — pre-Phase-3 live DB backup.

## Not done / caveats
- **Legacy full-admin path not exercised via API**: the only full admin
  in the live DB is now super_admin, so "admin with no permission rows
  keeps all powers" is enforced in code (`effectivePermissions`) but
  was not directly testable through the API without hand-editing the DB.
  Staff-with-rows behaviour (the restricted path) is fully tested.
- **Admin console UI untouched** (parallel worker owns it): the console
  still logs in as the super_admin account and will see the new
  `permissions` field on users; staff-specific UI (staff management
  screens, permission-gated buttons) is console work, not backend.
- **Reserved permissions with no staff-usable route**: `rides.manage`,
  `finance.manage`, `payments.confirm`, `staff.manage` (the last two
  are super_admin-only by design). `GET /admin/staff` lists only
  `role='admin'` staff, not super_admins.
- No Xcode/Gradle builds. No real SMS/payment/maps services added.

## Coordinator addendum — Admin console staff UI (parallel workstream)

Console (`backend/admin/admin.html`, 339 → 538 lines; README updated):
- Role badge in header (Super Admin / Admin legacy / Staff); 12 permission-filtered tabs; Staff tab super-admin only; hidden tabs + `load()` guard (hiding is never the security boundary).
- Staff list/add (22 permission checkboxes)/permission editor/suspend-reactivate; pricing fields read-only + "Super Admin only" for non-super-admins; payment-confirm box super-admin only; role-change select super-admin only.
- Audit tab renders live `GET /admin/audit` rows with action/actor/target filters.
- Live staff CRUD verified (create 201 → permissions → suspend → reactivate); server-enforcement matrix verified as a limited staff account (`drivers.view` only): 403 on staff/audit/config/users/finance/pricing/payment-confirm, 200 on drivers. Headless DOM harness **27/27 PASS**. `GET /admin` → 200.
- **Bonus fix:** pre-existing `table()` destructuring bug (`[k,f]` made `f` the label string) broke every non-empty table — fixed to `[k,,f]`; all tabs now render.
- No pending-backend items: every Phase 3 endpoint landed live.

## Coordinator verification & cleanup
- Live server healthy; `GET /admin/staff` exists (401 without token); `table()` fix present in file.
- **Test staff account removed by the coordinator** (`Test Staff +213555000099`, left suspended by the console worker): user + permission + OTP/refresh rows deleted from the live DB; audit rows kept (audit_log 17, admin_actions 5). Backup `backend/server/kherja.db.bak-phase3-cleanup` retained.

## New gap found in Phase 3 (carried to Phase 4)
- **Suspended staff can still complete OTP login** — verify-otp returns a live access token for a suspended account (token is permission-limited, but suspension should block login). Fix queued in Phase 4.
