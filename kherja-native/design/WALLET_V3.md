# Wallet V3: prepaid driver balance (inDrive style) and fixed commission

Status: DECIDED BY THE OWNER. Backend IMPLEMENTED 2026-12-15 (`backend/server/wallet.js`, `test-wallet.js`, contract in `CONTRACTS_V2.md` section 8, admin page `admin-site` Wallet); apps not yet. This replaces the weekly settlement model described in `design/COMMISSION_PAYMENTS_V2.md` and `backend/server/commission.js`.

## Rules (owner decisions)

1. **Passengers pay the driver in cash**, as today. A passenger balance is not used to pay drivers, so BUBU holds no customer money for rides. (Owner choice, 2026-12-15.)
2. **Fixed commission: 31.25 DA per completed ride**, the same for car and motorcycle. It replaces the 15 % rate. It is deducted from the driver's prepaid balance **when the ride is completed**.
3. **Prepaid driver balance.** The driver tops up the balance. A driver whose balance is below 31.25 DA cannot go online and receives no requests until the top-up is approved.
4. **The commission amount is not written in the app.** The app shows the balance as money and as "rides left" (balance divided by 31.25, rounded down). Top-up packages show the price and the number of rides, for example "625 DA = 20 rides".
5. **Fare = distance × rate, negotiation kept.** Car 100.75 DA per km, motorcycle 85.75 DA per km. These rates are never sent to the passenger or the driver app; they only produce the starting price that both sides negotiate from.
6. **Passenger top-up** (account balance) is a later phase, see "Open questions".
7. **One app** instead of two: one sign-in, the account has the passenger role and, after onboarding, the driver role.
8. Delivery, food, parcels, offline mesh and women-driver stay switched off.

## What exists today (so the change is explicit)

| Topic | Today | After |
| --- | --- | --- |
| Commission | `commission_rate` 0.15 of the fare, accrued per completed job into `commission_accruals`; weekly `commission_settlements`; driver pays by Flexy or BaridiMob with proof; overdue settlement blocks the driver | flat 31.25 DA per ride, deducted from a prepaid `driver_wallet` at completion; block when balance < 31.25 |
| Fare | `base + per_km * km` with defaults 40 DA per km, minimums 250 and 150 | 100.75 and 85.75 DA per km (base fare and minimum fare: see open question) |
| Top-up | none (weekly payment of what is owed) | driver top-up by BaridiMob or Flexy with proof reviewed by staff (reuse the V2 review flow); online card later |
| Apps | two apps (`dz.bubu.passenger`, `dz.bubu.driver`) | one app |

## Backend work (in order)

1. Config: `commission_flat_dzd = 31.25`, `per_km_car_dzd = 100.75`, `per_km_motorcycle_dzd = 85.75` in `platform_config` (admin editable, audited). Check that no ride, offer or config endpoint returns the per-km rates to a passenger or a driver token.
2. Tables: `driver_wallet_ledger` (driver, signed amount, kind: topup | commission | refund | adjustment, ride id, idempotency key), and a balance derived from it. A unique key (kind = commission, ride id) makes the deduction idempotent.
3. Deduction hook at ride completion (where `accrueCommission` is called now for rides), inside the same transaction as the completion. A cancelled ride is never charged.
4. Block rule: `balance < commission_flat_dzd` means the driver cannot go online and is forced offline; computed on read, never a stored flag (same principle as today).
5. Top-up: staff-reviewed manual payments (BaridiMob RIP, Flexy) reusing `commission-payments.js` review states; packages from config. Chargily and Gifty are separate phases (see below).
6. Migration: existing unpaid settlements are shown to the owner before any switch; nothing is erased.
7. Tests: deduction exactly once, idempotent retry, balance exactly 31.25, 31.24, negative never allowed, cancel, concurrent completions, block and unblock after approval.

## App work

- Driver: wallet screen (balance, rides left, top-up with proof, history), blocked state with a clear message, no commission amount shown.
- Passenger: no change to what is paid; the home screen keeps the price shown only after a route is chosen.
- Merge: one app with a role switch; the backend already separates identities by app (`test-app-split-identity.js`), so the token and role rules need a design review first.

## Open questions

- **Base fare and minimum fare:** keep today's 250 and 150 DA, or price strictly by distance? A 3 km car ride is 302 DA by distance alone.
- **Refund** of the commission if the passenger disputes a completed ride.
- **Passenger balance:** what is it for if cash stays (discounts, a deposit, nothing yet)?
- **Online payment:** Chargily Pay is the aggregator already documented in `payments.js`. For Gifty no merchant API was found publicly; the owner needs to ask Gifty.
