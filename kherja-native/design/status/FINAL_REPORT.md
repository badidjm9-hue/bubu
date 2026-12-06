# BUBU — Final consolidated report (branch `redesign/bubu-premium`, local only)

Status: nothing pushed, nothing deployed, `main` untouched. Admin re-skin was still running when this
was written; see section 6. No claim of "production ready" is made anywhere in this report.

## 1. Classification

### Complete and tested (evidence = suites re-run by the coordinator on the merged tree)
| Feature | Evidence |
|---|---|
| Weekly commission engine + overdue block + proof review + unblock | commission-engine 46/46, commission 65/65 |
| Multi-driver negotiation, passenger-only confirmation | negotiation 33/33 |
| Pricing 90/60 DZD/km, server-side, admin-configurable | pricing 57/57, pricing-v2 42/42 |
| 6-digit delivery PIN (hash, expiry, attempts, single use, offline signed sync) — backend | pin 47/47 |
| SOS + emergency contacts — backend (SMS reports `not_configured`, never "sent") | sos 37/37 |
| Mesh sync endpoint (signature, replay, TTL, hops, consent) — backend | mesh 34/34 |
| Auth/permissions/security regression | security 171/171, smoke 153/153, providers 37/37 |
| Migration preserves old data (same fixture DB) | migration-preservation 164/164 |
| Mid-migration crash: no half-migrated server | migration-crash 274/274 (39/39 faults roll back and refuse to start) |
| Old accounts keep id/history/ledger across both app identities | app-split-identity 12/12 |
| API spec parity | verify-spec: 188 operations, 0 diffs |
| Android Passenger/Driver release APK+AAB build and signing | section 3 |

### Partially complete
- **Android apps** (both flavors): builds green, 199 unit tests per flavor, but 21 failures per flavor in
  `PassengerScreenshotTest` / `DriverScreenshotTest` (old screens; mocking and ActivityResultOwner errors).
  Not fixed. New SOS/PIN/contacts endpoints were exercised against the backend only for mesh (Android
  `MeshBackendE2ETest`, run by the mesh agent, skipped in my run).
- **Motion:** system built on `BubuMotionSpec`; screenshot key frames exist only where time can be pinned
  (Paparazzi cannot advance animations); price roll/fades/route draw covered by unit tests only.
- **Visual fidelity to Aqua:** agents compared screenshots with the Aqua PNGs for a subset (e.g. p01, p45,
  d49, m07, m08, mesh m01–m06). A full per-screen before/after set was NOT produced. Photo panels (`photo_*`)
  are temporary until the user re-exports the Aqua images.
- **iOS:** code written for two targets; only syntax parse (103 files) and Linux logic tests (146 pass) ran.
- **Admin:** see section 6.
- **BUBU AI:** UI-only with an honest "coming soon" state.

### Untested
- Any install/login/core flow on a real Android device or emulator (no KVM here).
- Any iOS build, simulator or device run (no Xcode).
- BLE mesh on physical devices (section 4).
- Postgres migration path (new tables added, never run on Postgres).
- Load behaviour beyond the single-node SQLite container test (`load_test.md`).
- Login after moving from old app to the new apps: server-side identity verified (app-split-identity);
  the app-side relogin was not run on a device. `RELEASE.md` states old users must sign in again.

### Blocked by an external dependency
- IPA / App Store: needs Xcode and Apple credentials.
- Push notifications in release builds: no `google-services.json` (beta built with `-Pbubu.allowMissingFirebase=true`).
- Real SMS for SOS: `SMS_PROVIDER` not configured.
- Final 3D/photo art and Algiers map: user must re-export the Aqua images.
- Deploy to Render: NOT approved by the user; deployed server still runs old code.
- Play Console foreground-service type declaration and Play App Signing enrollment.

## 2. Backend suites (re-run by coordinator on the merged tree)
smoke 153/153 · security 171/171 · pricing 57/57 · providers 37/37 · commission-engine 46/46 ·
commission 65/65 · negotiation 33/33 · pin 47/47 · sos 37/37 · mesh 34/34 · pricing-v2 42/42 ·
payments 24/24 · push 43/43 · storage 51/51 · app-split-identity 12/12 · migration-preservation 164/164 ·
migration-crash 274/274 · verify-spec 0 diffs. Server-based suites ran against fresh scratch DBs; migration
tests ran on copies of `fixtures/pre-redesign-2026-12-02.db`. Logs: scratchpad `final/`.

## 3. Release artifacts (built with the real upload keystores via external `keystore.properties`)
Build flags: `-Pkherja.api.base.url.release=https://api.bubu.invalid/api/v1` (**dummy URL; real API URL must be set**),
`-Pbubu.allowMissingFirebase=true`, `-PbubuKeystoreProps=<outside repo>`.

| Artifact | SHA-256 | Package / label | Signer cert SHA-256 |
|---|---|---|---|
| app-passenger-release.apk | 6ec34b59…c460d8f | dz.bubu.passenger / BUBU, 2 (1.1.0-beta1) | 19a05a02…2af2978c33 |
| app-driver-release.apk | 722ca695…a5db094 | dz.bubu.driver / BUBU Driver, 2 | 6eca8abb…ca6a769f6 |
| app-passenger-release.aab | db957f08…14148cad | — | — |
| app-driver-release.aab | 436b6bc4…f69f5694 | — | — |

`apksigner verify` passed for both APKs and the signer certificates match the upload keystores' fingerprints.
Install and login on a device: NOT TESTED. Output dir: `android/app/build/outputs/` (git-ignored).

## 4. BLE mesh — three separate sections
**Simulated (passing):** signing/tamper rejection, dedupe, expiry, 5-hop limit, rate limit, chunking with loss/dup/corruption,
4-phone chain simulation, backend wire/crypto compatibility (`MeshBackendE2ETest` against a real local server, run by the
mesh agent; not re-run by me), iOS Linux logic tests (146).
**OS restrictions (documented, not overcome):** Android 10/11 background scan, Doze and OEM battery killers, scan quota
(5 per 30 s), foreground-service declaration; iOS cannot advertise service data and a backgrounded iPhone hides its
service UUID from Android; Bluetooth link encryption is off (would force pairing); v1 is signed, not encrypted.
**Real devices: NONE RUN.** 20-step Android and 12-step iOS plans are in `mesh_android.md` and `ios_v2.md`.
BLE is NOT production-ready.
Open contract gap: booking confirmation needs an `offer_id` an offline passenger cannot know, so confirmation stays online.

## 5. Signing keys
Two PKCS12 upload keystores were generated, outside Git, with passwords and recovery instructions, and an
AES-encrypted backup zip whose password is stored separately. Never committed. Enroll both apps in Play App Signing.

## 6. Admin
Re-skinned to Aqua Splash (anime.js 4.2.2 vendored locally because the admin CSP is `script-src 'self'`; motion disabled under
reduced-motion). New sections: SOS incidents, offline mesh monitor, pricing v2 (min fares, fees/policy, regional overrides, history).
Reported by the admin agent (own scratch server; coordinator has not re-run): `admin_e2e.js` 19 steps pass,
`admin_commission_lifecycle.js` pass, new `admin_v2_e2e.js` 23 steps pass (permission splits, 500/403 states, regional price in a real estimate).
48 screenshots in `design/evidence/admin_v2/` (EN/AR/FR, 1440 and 390).
Gaps: SOS Escalate, GPS retention label, mesh pending-sync queue and KPI deltas not built (no backend support). About 45 older screens
(A08–A60) were only re-colored, not compared side by side. No reference exists for Fees & policy, Regions and the SOS dialogs.
Only the mesh FR page was viewed at 390. Details: `design/status/admin.md`.

## 7. Security findings still open
Per-process in-memory rate limits (OTP sends can be spread across numbers from one IP); old negotiation endpoint lets any driver
decline any passenger offer (left unchanged on request); PIN encryption key falls back to `TOKEN_SECRET` unless `PIN_ENC_KEY` is set;
`synchronous=NORMAL` can lose the last commits on power loss. Details: `security_backend.md`.

## 8. Decisions/actions needed from the user
1. Rotate the Stitch API key that was pasted into the chat.
2. Re-export the Aqua images (3D art, Algiers map, avatars).
3. Provide the real API base URL and `google-services.json` for release builds.
4. Approve or decline: push of this branch, deploy to Render, any merge. None done.
5. Decide whether offline mesh bookings should count (needs backend change) and whether to enable BLE link encryption.
6. Decide whether to restore the passenger-side PIN form (removed: server only lets the assigned courier confirm).

---
## UPDATE v5 (2026-12-06) — added since the sections above

Classification (evidence = suites re-run by the coordinator on the merged tree unless noted):

**Complete and tested (JVM/Node level)**: backend suites (28 + 6 new AI suites: conversation 37, booking 39, routine 34, night 36, notifications 29, security 34), migration preservation 164, migration crash 386, verify-spec 243 ops 0 diffs; admin e2e (4 suites) incl. commission lifecycle 11 steps; Android unit tests 394/flavor; release APK+AAB signed with upload keys for both apps.

**Partially complete**: BUBU AI end to end (backend + Android + iOS code complete, but real Gemini never called; server-side registry/confirm step is the safety boundary, not the prompt); women-driver option (server enforced and tested; app UI only unit/render-tested); offline (outboxes + signed PIN confirmations tested on JVM, not on devices); privacy policy (DRAFT, legal review needed); Postgres/Supabase (schema + tests on a local Postgres 16; NEVER run on real Supabase); iOS (parse + Linux logic only, 345 checks).

**Untested**: anything on a real device or emulator (install, login, mic/STT/TTS, GPS, animations feel, TalkBack), push delivery, BLE mesh (physical), real SMS/payment/maps providers, travel-time accuracy (straight-line 25 km/h estimate), darija understanding by the real model.

**Blocked by external dependency**: GEMINI_API_KEY (server env), Firebase google-services.json + an in-app push handler (proactive notifications cannot reach phones yet), Supabase project + DATABASE_URL, Xcode/Apple account for IPA, legal review, deploy approval (NOT given; Render still runs old code so new features are hidden/404 there).

Decisions recorded: Aqua Splash identity replaces the old blue/burgundy even where the AI master prompt cites #075BFF/#85003F; speech runs on-device; every AI booking needs an explicit confirm step; AI cannot set prices.
Artifacts: android/app/build/outputs (git-ignored), delivered files BUBU-{Passenger,Driver}-v5.{apk,aab}, SHA256SUMS in the delivery folder.
