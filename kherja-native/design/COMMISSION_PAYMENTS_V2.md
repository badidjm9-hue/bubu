# Commission payments V2 (manual Flexy / BaridiMob flow) — contract

Status: backend implemented 2026-12-07 (this file is the contract the Android, iOS and admin-site agents build from).
Scope: the MANUAL flow only. The driver pays OUTSIDE the app (Flexy top-up or BaridiMob transfer), uploads proof, staff verify.
Nothing is charged by BUBU. Chargily (online gateway) is untouched: `method=chargily` still goes through the old code path.
Everything below is additive: every existing endpoint and field keeps working.

## 1. What already existed (unchanged)
Weekly settlement per driver (week Mon 00:00 to Mon 00:00 Algiers, due = week end + `commission_grace_days`), overdue => driver blocked from going online / accepting
(computed, never a stored flag), `GET /drivers/commission*`, `POST /drivers/commission/settlements/:id/payments` (idempotent),
`/admin/commissions/*` (overview, payment-info, settlements, unpaid, payments, approve, reject, waive, run-settlement, rate-history).
Permissions: `commissions.view` (read), `commissions.review` (approve/reject/needs_info/note), `commissions.manage` (payment-info, waive, run jobs). Unchanged, never weakened.

## 2. What V2 adds
| Area | Addition |
|---|---|
| Instructions | per method number/RIP + holder + copyable string + per-settlement REFERENCE CODE to write in the transfer note |
| Submission | no overpay, partial payments, max pending per settlement, required receipt reference (unique per driver+method), proof file required, proof content-hash duplicate detection, rate limit, idempotency |
| Statuses | `pending` -> `approved` / `rejected` / `needs_info` (staff question, driver answers in the SAME payment), auto-expiry of stale `needs_info` |
| Staff | filterable queue with SLA/age, payment detail with thread + duplicate flags, internal notes, CSV export, consistency report |
| Notifications | submitted, approved, rejected(+reason), needs_info, reminder 2 days before, due-day reminder, overdue "what to do", unblocked |
| Receipt | payment receipt + settlement receipt for the driver |

### 2.1 Policy constants (server env, documented in `.env.example`; also returned in `policy`)
`COMMISSION_MAX_PENDING_PER_SETTLEMENT=3` (pending + needs_info payments per settlement), `COMMISSION_SUBMIT_PER_HOUR=10` (submissions per driver per hour),
`COMMISSION_NEEDS_INFO_EXPIRY_DAYS=5`, `COMMISSION_REMINDER_DAYS_BEFORE=2`, `COMMISSION_REVIEW_SLA_HOURS=24`.
`policy` object (in `GET /drivers/commission` and `GET /admin/commissions/overview`):
`{ max_pending_per_settlement, submit_per_hour, needs_info_expiry_days, reminder_days_before, review_sla_hours, reject_codes: [...], reference_pattern, timezone: "Africa/Algiers" }`.

### 2.2 Time
All stored/primary timestamps stay UTC ISO (`created_at`). For display, every timestamp that a screen shows has a sibling `<name>_local`
= the same instant in Algiers time (fixed UTC+1, no DST) formatted `YYYY-MM-DDTHH:mm:ss+01:00`. Apps should display the `_local` value, not convert.

### 2.3 Reference code (what the driver writes in the transfer note)
`reference_code` on every settlement: `BUBU-<8 hex of driver id, upper>-<YYYY>W<ww>` (ISO week of the settlement week), e.g. `BUBU-3F9A2C71-2026W49`.
Deterministic, not secret, not a payment id. It is NOT what the driver submits as `reference`: `reference` is the operator's own receipt/transaction number (section 3.2).

### 2.4 Shape validation (admin-configured destination accounts) — shapes ONLY, no checksum is computed or claimed
- Flexy number: Algerian mobile `0[567]XXXXXXXX` (also accepted as `+213[567]XXXXXXXX` / `00213...`, stored as typed after trimming spaces).
- BaridiMob RIP: exactly 20 digits (spaces/dots/dashes stripped). The RIP checksum key is NOT verified.
Invalid => `400 VALIDATION_ERROR`, `details.reason = "bad_flexy_number" | "bad_rip"`.

## 3. Driver endpoints (auth required, driver profile)

### 3.1 `GET /drivers/commission/settlements/:id/payment-instructions`  (NEW)
Own settlement only (else 404). 200:
```json
{
  "settlement_id": "...", "reference_code": "BUBU-3F9A2C71-2026W49",
  "status": "due", "due_dzd": 1200, "paid_dzd": 400, "pending_reserved_dzd": 300, "payable_dzd": 500,
  "due_date": "2026-12-10T00:00:00.000Z", "due_date_local": "2026-12-10T01:00:00+01:00", "pay_by_local_date": "2026-12-09",
  "methods": [
    { "method": "flexy", "enabled": true, "holder": "BUBU SARL", "number": "0550123456", "copy_value": "0550123456",
      "copy_text": "Flexy 0550123456 - BUBU SARL - 500 DZD - note: BUBU-3F9A2C71-2026W49", "requires_proof": true },
    { "method": "baridimob", "enabled": true, "holder": "BUBU SARL", "rip": "00799999000123456789", "copy_value": "00799999000123456789",
      "copy_text": "BaridiMob RIP 00799999000123456789 - BUBU SARL - 500 DZD - note: BUBU-3F9A2C71-2026W49", "requires_proof": true }
  ],
  "steps": ["pay_outside_app", "write_reference_code_in_note", "upload_proof_and_receipt_number", "wait_for_review"]
}
```
`payable_dzd` = outstanding minus amounts reserved by pending/needs_info payments = the maximum `amount_dzd` accepted now. A method with nothing configured has `enabled:false` and no copy fields.
`GET /drivers/commission` keeps `payment_methods[]` (now with `copy_value`, no reference code since it is per settlement) and adds `policy`, `needs_info_count`.
Settlement objects (`/drivers/commission/settlements*`) gain `reference_code`, `payable_dzd`, `due_date_local`, `week_start_local`, `week_end_local`.

### 3.2 `POST /drivers/commission/settlements/:id/payments`  (existing, stricter)
`multipart/form-data`: fields `method` (`flexy`|`baridimob`), `amount_dzd`, `reference`, file part `proof` (jpeg/png/webp/pdf, max `STORAGE_MAX_FILE_BYTES`, magic-byte checked by the storage layer).
Header `Idempotency-Key: <uuid>` (strongly recommended: a retried upload then returns the SAME payment with `Idempotency-Replayed: true`).
Rules (all server-side):
1. amount > 0 and <= `payable_dzd`. Partial payment allowed: the settlement stays due/partially_paid/overdue with the remaining amount; the overdue block lifts only when fully APPROVED-paid.
2. `reference` required: 4-40 chars `[A-Za-z0-9 ._/-]`, starting with a letter or digit and containing at least 3 letters/digits (the Flexy/BaridiMob operation or receipt number). Unique per driver + method among pending/needs_info/approved payments (case/space/punctuation-insensitive).
   The same reference used by ANOTHER driver is accepted but flagged for staff (the driver is not told).
3. Proof file required (production refuses `proof_url` links; outside production a `proof_url` is accepted and flagged `proof_url_unverified`). The SHA-256 of the file is stored: the same file already used by this driver (pending/needs_info/approved) is refused; the same file used by another driver is accepted but flagged.
4. At most `max_pending_per_settlement` payments in `pending` or `needs_info` per settlement.
5. Rate limit `submit_per_hour` per driver.
201 body = payment object (3.4) with `status:"pending"`.
Errors are the standard body `{ code, message, details, request_id }`; the specific cause is `details.reason`:
| HTTP | code | reason |
|---|---|---|
| 400 | VALIDATION_ERROR | `bad_method`, `bad_amount`, `amount_too_high`, `proof_required`, `reference_required`, `bad_reference` |
| 400 | VALIDATION_ERROR | storage layer message for wrong type/size/empty file; `UPLOAD_REQUIRED` for `proof_url` in production |
| 404 | NOT_FOUND | settlement is not yours (indistinguishable from non-existent) |
| 409 | CONFLICT | `already_settled`, `duplicate_reference`, `duplicate_proof`, `too_many_pending` |
| 429 | RATE_LIMITED | `details.retry_after_sec` |
| 503 | STORAGE_NOT_CONFIGURED | |
`amount_too_high` message states the remaining payable amount.

### 3.3 `GET /drivers/commission/payments` (existing) , `GET /drivers/commission/payments/:id` (NEW)
List: optional `status` (`pending|needs_info|approved|rejected`), `settlement_id`, paging. Detail adds the driver-visible thread:
```json
{ "...payment fields (3.4)...",
  "thread": [ { "id": "...", "kind": "submitted|info_requested|info_provided|approved|rejected|expired", "actor": "driver|staff|system",
                "message": "…", "created_at": "…", "created_at_local": "…" } ] }
```
Internal staff notes and flags are NEVER included. Another driver's payment id => 404.

### 3.4 Payment object (driver view)
```json
{ "id": "...", "settlement_id": "...", "settlement_reference_code": "BUBU-…", "method": "flexy", "amount_dzd": 300, "reference": "FX 889977",
  "status": "needs_info", "proof_url": null,
  "rejection_code": null, "rejection_reason": null,
  "info_question": "The receipt is cropped, send the full screenshot", "info_requested_at": "…", "info_requested_at_local": "…",
  "info_expires_at": "…", "info_expires_at_local": "…", "can_respond": true,
  "reviewer_role": null, "reviewed_at": null, "reviewed_at_local": null,
  "created_at": "…", "created_at_local": "…", "updated_at": "…" }
```
`status` is the derived API status. `reviewed_by` (staff user id) is no longer sent to drivers; `reviewer_role` is (`admin`|`super_admin`).
Existing clients that only know `pending|approved|rejected` must treat `needs_info` as "waiting for you" (it is NOT final and still reserves the amount).

### 3.5 `POST /drivers/commission/payments/:id/respond`  (NEW, idempotent)
Only while `status = needs_info` and it is the caller's payment. JSON `{ "message": "…" }` or multipart (`message`, optional `reference`, optional file `proof`). At least a `message` (1-500 chars) or a new `proof`.
A new proof is validated/hash-checked exactly like 3.2 (excluding this payment). Result: status back to `pending`, thread gets `info_provided`, SAME payment id (no duplicate payment). 200 = payment object.
Errors: 404 not yours; 409 CONFLICT `not_needs_info`; 409 `duplicate_proof` / `duplicate_reference`; 400 `message_required`.

### 3.6 Receipts  (NEW)
`GET /drivers/commission/payments/:id/receipt` — only for an `approved` payment of the caller (else 404 / 409 `receipt_not_available`).
```json
{ "receipt_no": "BUBU-R-1A2B3C4D", "payment_id": "...", "settlement_id": "...", "settlement_reference_code": "BUBU-…",
  "week_start_local": "2026-11-30T00:00:00+01:00", "week_end_local": "2026-12-07T00:00:00+01:00",
  "method": "flexy", "reference": "FX 889977", "amount_dzd": 300, "currency": "DZD",
  "submitted_at_local": "…", "reviewed_at_local": "…", "reviewer_role": "admin",
  "settlement_due_dzd": 1200, "settlement_paid_dzd": 700, "settlement_outstanding_dzd": 500, "settlement_status": "partially_paid" }
```
`GET /drivers/commission/settlements/:id/receipt` — own settlement with at least one approved payment: `{ receipt_no, settlement fields, reference_code, payments: [ {payment receipt rows} ], fully_paid }` (409 `receipt_not_available` otherwise).
No driver/staff name, phone or other personal data is in a receipt.

## 4. Staff endpoints (admin site)

### 4.1 `GET /admin/commissions/payments` (existing, extended) — `commissions.view`
Query: `status` (`pending|needs_info|approved|rejected`), `method`, `driver_id`, `settlement_id`, `age_bucket` (`fresh` <24h | `aging` 24-72h | `stale` >72h, by `created_at`), `driver_overdue=true`, `flagged=true`, `from`/`to` (Algiers dates), `order=oldest|newest` (default newest; queues should use `oldest`), paging.
Row = payment object (staff view: adds `reviewed_by`, `driver` brief, `proof_download_url` fresh presigned) plus:
`age_hours`, `age_bucket`, `sla_due_at`, `sla_breached` (pending/needs_info older than the SLA), `flags` (`duplicate_reference_other_driver`, `duplicate_proof_other_driver`, `proof_url_unverified`), `driver_overdue` (bool, driver currently blocked), `settlement: { reference_code, week_start_local, due_dzd, paid_dzd, outstanding_dzd, status }`.
Response also has `summary: { pending, needs_info, flagged, stale, oldest_pending_age_hours, sla_hours }` (global, ignores the filters except none).

### 4.2 `GET /admin/commissions/payments/:id` (NEW) — `commissions.view`
Payment (staff view) + full `thread` INCLUDING internal notes (`visibility:"staff"`) + `duplicates: [ { payment_id, driver, method, status, created_at, kind: "reference"|"proof" } ]` (same reference/proof used by other drivers).

### 4.3 Review actions — `commissions.review` (all idempotent, audited)
- `POST /admin/commissions/payments/:id/approve` `{ "note"?: "…" }` (unchanged behaviour; allowed from `pending` and `needs_info`).
- `POST /admin/commissions/payments/:id/reject` `{ "reason_code": "proof_unreadable|amount_mismatch|reference_not_found|wrong_recipient|duplicate_proof|suspected_fraud|other", "reason": "free text" }` — at least one of `reason_code`/`reason` is required (legacy `{reason}` alone still works and stores code `other`). Allowed from `pending` and `needs_info`.
- `POST /admin/commissions/payments/:id/request-info` `{ "question": "…" }` (3-500 chars) — `pending` -> `needs_info`; the driver is notified; 409 `already_needs_info` / `already_reviewed`.
- `POST /admin/commissions/payments/:id/notes` `{ "note": "…" }` (1-1000 chars) — internal, never shown to the driver; appended to the thread with `visibility:"staff"`.
Approve/reject responses keep `{ payment, settlement, driver_unblocked }`. `driver_unblocked` is true only when the approval made the driver's last overdue settlement fully paid.
Errors: 400 `reason_required`, `bad_reason_code`, `question_required`, `note_required`; 409 `already_reviewed`; 403 for staff without `commissions.review`.

### 4.4 `GET /admin/commissions/payments.csv` — `commissions.view`
Query: `from`, `to` (Algiers dates `YYYY-MM-DD`, inclusive, on payment `created_at`; range <= 366 days; default = current Algiers week) or `week` (a settlement week start date), plus `status`, `method`. `Content-Type: text/csv; charset=utf-8`, UTF-8 BOM, max 20 000 rows.
Columns: `payment_id, settlement_id, reference_code, driver_id, driver_name, week_start_local, method, amount_dzd, reference, status, rejection_code, created_at_local, reviewed_at_local, reviewer_role, flags`.
Formula-injection safe: any text cell starting with `=`, `+`, `-`, `@`, tab or CR is prefixed with `'`; fields with `,` `"` or newlines are quoted. The export is audited (`commission_export`). No phone numbers.

### 4.5 `GET /admin/commissions/consistency` — `commissions.view`, read-only
Query `week` (optional settlement week start date), `driver_id` (optional). Checks per settlement: `due_mismatch` (settlement.due_dzd vs sum of accrued ledger rows), `paid_mismatch` (settlement.paid_dzd vs sum of APPROVED payments), `overpaid` (approved > due), `status_mismatch` (marked paid with money outstanding, or covered but not paid), `reserved_exceeds_outstanding` (pending reservations > what is left), `approved_on_waived`, `unrolled_accrual` (accrual older than the current week still without a settlement).
200: `{ generated_at, generated_at_local, checked_settlements, ok, mismatches: [ { settlement_id, driver_id, kind, expected, actual, detail } ] }`.

### 4.6 `POST /admin/commissions/run-reminders` — `commissions.manage`
Forces the weekly roll-up, then runs needs_info expiry and reminders once (the scheduler runs expiry + reminders every minute through the existing tick; the roll-up keeps its hourly / request-driven cadence). Returns `{ rolled, expired, reminders_sent }`.

### 4.7 Payment-info (existing) — shape validation added (2.4). `GET` is `commissions.view`, `PATCH` is `commissions.manage`, unchanged.

## 5. Notifications (existing `notifications` list; push as before)
Sent through the proactive-notification service (dedupe, localized ar/fr/en, priority, quiet hours). `data` always has `settlement_id`, `payment_id` (when applicable) and `proactive:true`.
| type | when | priority |
|---|---|---|
| `commission_payment_submitted` | receipt of submission | high |
| `commission_payment_approved` | staff approved (amount) | high |
| `commission_unblocked` | the approval/waiver cleared the last overdue balance | high |
| `commission_payment_rejected` | rejected, body carries the reason (code label + text); also for expiry (`data.reason_code = info_timeout`) | high |
| `commission_payment_needs_info` | staff question (`data.question`) | high |
| `commission_reminder_due_soon` | `reminder_days_before` days before the due instant (once per settlement) | normal |
| `commission_reminder_due_today` | last payable day (once per settlement) | normal |
| `commission_overdue` | settlement overdue + driver blocked: amount, what to do in 3 steps; repeated every 3 days while overdue | normal |
`normal` is deferred out of the driver's quiet hours (default 22:00-07:00 Algiers) and respects the driver's "proactive notifications off" setting; `high` is immediate.
"Due" is the settlement `due_date` instant (week end + grace). The last payable day is `pay_by_local_date`.

## 6. Data model (additive, db.js-generated, SQLite + Postgres)
`commission_payments` + columns: `reference_norm`, `proof_hash`, `proof_mime`, `proof_size`, `flags` (JSON array text), `review_state` (NULL | `needs_info`), `info_requested_at`, `info_question`, `rejection_code`.
The old `status` CHECK (`pending|approved|rejected`) is NOT widened (that would need a table rebuild): `needs_info` is stored as `status='pending' AND review_state='needs_info'`; the API derives `status`.
New table `commission_payment_events` (thread: submitted, info_requested, info_provided, approved, rejected, expired, note). New indexes on `(method, reference_norm)` and `proof_hash`.
Existing rows keep working (new columns NULL; legacy references are matched case-insensitively on `reference`).

## 7. Android / iOS / admin checklist
- Payment screen: call `payment-instructions` once per settlement; show `copy_text` / `copy_value` with a copy button and the `reference_code` prominently ("write this in the transfer note"); cap the amount field at `payable_dzd`; let partial amounts through.
- Submit as multipart with an `Idempotency-Key` generated once per attempt and re-sent on retry; map the reasons in 3.2 to messages.
- Treat `status=needs_info` as an action-required state: show `info_question`, `info_expires_at_local`, and the respond form (3.5).
- Receipt screen from `/receipt` after `approved`.
- Admin: queue = `payments?status=pending&order=oldest` (+ filters), detail = `payments/:id`, actions 4.3, export 4.4, consistency 4.5.
