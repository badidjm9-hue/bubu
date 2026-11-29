# KHERJA — Phase 2 Report: Complete Functions (2026-11-29)

Phase 1 report: [PHASE1_AUDIT_REPORT.md](sandbox://workspace/kherja-native/PHASE1_AUDIT_REPORT.md)

## Verification by the coordinator (independently re-run)
- Live server healthy on :8080 (pid 10893, single listener). All 4 new admin endpoints exist (401 without token, not 404). Goods confirm endpoint exists.
- **Full smoke suite re-run by the coordinator: PASSED 103 / 103 — SMOKE TEST: ALL PASS.**
- Verified in files: iOS `KeychainStore.swift` + `LaunchScreen.storyboard` exist; iOS DEBUG `123456` fallback gone; Android `MIGRATION_1_2` exists; debug+release network-security configs exist; Android demo OTP gone; `DEMO_OTP` defaults false; `withTransaction` used across server.js.
- Note: stale shell PIDs from worker restarts were found but only one server listens on 8080.

## Backend — done, verified live
- All 11 security blockers fixed: parcel PIN bypass closed, counter-offer impersonation closed, IDOR guards, ride-cancel restricted, parcel assign admin-only, DEMO_OTP defaults false (code never returned/logged), production startup fails without TOKEN_SECRET, malformed token → 401, atomic driver-accept, `withTransaction` on all multi-write flows, offer-accept creates the trip.
- Bugs G1–G22 fixed (finance filter, OTP purpose, logout, receipts, payment validation, ratings, review guard, sync queue, scoped idempotency, authenticated offline intake with dispatch/accept/expire).
- Goods lifecycle added (assign/status/PIN confirm/cancel); goods in payments/ledger; digital payments = manual admin confirm (no provider pretended); user ticket get/reply/close.
- New admin endpoints live: GET /admin/goods-deliveries, /admin/offline-requests, /admin/drivers/:id/documents, /admin/audit.
- Spec 75 → 91 paths / 106 ops, matching server exactly (0 diffs). 29 DB indexes added. Backup `server/kherja.db.bak-phase2` retained; live DB rows preserved through migrations.
- Caveats: PINs are per-PIN salted SHA-256, not bcrypt (zero-dep policy, documented); rate limits implemented but not directly exercised.

## iOS — done, structural verification only (no Xcode on this VM)
- All 12 blockers fixed: refresh-on-401 + retry; persistent SwiftData queue + auto-sync on launch/reconnect + batch sync; single idempotency keys; trip completion walks server steps; driver registration UI; editable places + GPS; phone normalisation; DEBUG fallback deleted; demo earnings deleted; LaunchScreen added; server history merged.
- Bugs fixed: home.hello, real earnings, profile setup, real trip-id ratings, 5 s offer polling, API logout, parcel PIN kept separately, Keychain tokens, server errors surfaced, RTL layout direction.
- Gaps closed: APNs plumbing, driver location posting, driver parcel flow, cash confirm, parcel payments, BUBU context ids, receipt + ratings views, real MapKit map, offline queues for goods/support/places, accessibility, zero force unwraps. Strings 296 → 353 keys, all locales complete.
- Limits: no Xcode build possible here; driver cash-confirm by ride id is best-effort; AppIcon still needs the original logo.

## Android — done, structural verification only (no Gradle on this VM)
- All 7 blockers fixed: debug-only cleartext config (release forbids), server parcel PIN (client generation deleted), profile setup via PATCH /users/me, single idempotency key, refresh Authenticator, typed FinanceSummary, demo OTP removed entirely.
- Bugs fixed: lowercase query enums, selected language on OTP, 6-digit OTP button, offer polling loop, serialized offline payloads, logout with refresh token, accept/decline only on success, payments before rating, sign-out via AuthService, BUBU context ids, location updates + permission request.
- Gaps closed: cash payment flow, server parcel list, live trip polling, ratings display, auto-sync on reconnect, FCM wiring (needs google-services.json), Maps Compose wiring (needs API key), goods detail + PIN confirm, approval gate, notifications on open, Room MIGRATION_1_2, EncryptedSharedPreferences, 2 new JVM unit tests (written, not run). Strings pruned to 286 keys × 3 locales.
- Limits: no Gradle build possible here; launcher icon blocked on original logo; SMS gateway number is null (documented, never invented); digital payments gated.

## Admin console + BUBU — done, verified live
- Console: drivers fixed, approve/reject + documents checklist, goods/offline/audit tabs, finance net = gross − commission, users suspend/reactivate + filters, config edit form, ticket detail + reply, 7-stage parcel timeline, token validated on load + auto-logout on 401. Flat original design kept.
- BUBU: negotiate_agreed reachable, explicit-ID misses return "none", handoff needs explicit human phrasing, payment/goods/privacy beat book, Arabizi detection, booking context, offline lookup by phone, 20/min rate limit, short ticket IDs.
- Verified live: full admin round-trips passed; BUBU ar/dz/fr/en chats passed. The 4 new admin endpoints were 404 during this worker's tests (backend landed them after) — re-verified present by the coordinator.

## Tests
- Backend smoke suite: 8 → **103 checks, 103/103 PASS** (incl. B1 bypass negatives, IDOR negatives, PIN flows, goods, payments, ratings, BUBU, deletion, sync replay, idempotency).
- iOS/Android: no builds possible on this VM; unit tests written for Android but not run (no JVM/Gradle here).

## Still blocked / not done
- Original KJ logo / app icon: no logo file exists anywhere; launcher icon + AppIcon remain blocked on the user supplying the original logo.
- No Xcode build, no Gradle build (need macOS / Android Studio).
- FCM (google-services.json), Google Maps API key, SMS gateway number, payment provider: all need real accounts/keys (Phase 5).
- PIN hashing is salted SHA-256, not bcrypt.
