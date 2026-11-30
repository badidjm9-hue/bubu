# BUBU — Muse Export Readiness

**Product:** BUBU (formerly KHERJA)
**Date:** 2026-11-29
**Purpose:** prove the complete BUBU project can be taken out of the Muse workspace and continued elsewhere, and give the exact steps to do it. This report covers backup verification, current structure, Phase 8 status, build capabilities/limitations, the export procedure, remaining external dependencies, and the steps to continue development outside Muse.

**Companion documents:** `BUBU_PHASE8_ENGINEERING_REPORT.md` (what Phase 8 changed + test/build results), `BUBU_PRODUCTION_READINESS_REPORT.md` (Phase 7, final decision NO-GO), `EXPORT.md` (the detailed export procedure + verification checklist), `FINAL_REPORT.md` (7-phase program, historical).

---

## 1. Backup location and verification

| Backup | Location | Size | SHA-256 | Entries | Status |
|---|---|---|---|---|---|
| Phase 8 **start** snapshot (by parent, 20:06) | `~/workspace/backups/bubu-phase8-backup-2026-11-29.tar.gz` | 101,513,811 bytes | `c9ec40cf691ae892f7540424732b46bb296f911a724c458da10d98aa66f77b7f` | 381 (299 files + 82 dirs) | Hash **MATCH** (verified by P7 with `sha256sum` + `gzip -t` OK) — but **STALE**: taken before Phase 8 finished, so it is missing 18 files (Postgres driver, Gradle wrapper, 3 CI workflows, iOS BUILD.md/entitlements/verify script, `google-services.json.example`, Phase 8 reports). Do NOT use it as the Phase 8 backup. |
| Phase 8 **export** archive (by P7, 21:40) | `~/workspace/backups/bubu-phase8-export-2026-11-29-2140.tar.gz` | 101,397,724 bytes | `c9c209ece04a2f11511e20fc974a4425d1f84dc658fecdfdd45baf475966a4a7` | 396 (311 files + 85 dirs) | **Verified current:** gzip OK, all spot-check files present, `local.properties` and `kherja.db.bak-*` correctly absent (0 hits), `gradlew` executable bit preserved, extracted splash video md5 matches the live tree. **Use this one.** |

Contents verified in both archives: `kherja-native/` (iOS, Android, backend, admin, migrations), `bubu/` (logos + splash videos), `kherja-summary/` (PDFs), including `kherja.db`, migration files, and both reports. The old backup is preserved (not overwritten) as the Phase 8 start snapshot.

**Backup rule going forward:** take a new timestamped backup in `~/workspace/backups/` after every major phase, and record its SHA-256 in the phase report. Never rely on a backup taken before the work it is meant to cover.

---

## 2. Current project structure

Measured 2026-11-29 (P7 inventory, coordinator-confirmed counts):

```
~/workspace/
├── backups/
│   ├── bubu-phase8-backup-2026-11-29.tar.gz      # Phase 8 start snapshot (STALE — see §1)
│   └── bubu-phase8-export-2026-11-29-2140.tar.gz # Phase 8 export archive (USE THIS)
├── bubu/                          # 52 files, 76 MB — branding + media assets
│   ├── media-generation-bubu-icon-bu-0-*.webp        # launcher icon source (BU letters)
│   ├── media-generation-bubu-logo-ride-0-*.webp      # in-app logo source (BUBU driving car)
│   ├── bubu-splash-scare-final.mp4                   # splash intro video (10 s, 720×1280)
│   └── ... (BUBU character sheets, previews, earlier videos)
├── kherja-summary/                # 10 files — summary PDFs + render sources
│   ├── BUBU-summary-2026-11-29.pdf
│   └── KHERJA-summary-2026-11-29.pdf   # pre-rebrand, historical
└── kherja-native/                 # 255 files, 27 MB — THE PROJECT
    ├── ios/                       # 98 files — 62 Swift, Xcode project
    │   ├── KHERJA/                # app source, Assets.xcassets, Info.plist,
    │   │                          # KHERJA.entitlements, splash video
    │   ├── KHERJA.xcodeproj/
    │   ├── BUILD.md  RELEASE.md  README.md
    │   └── scripts/verify-project.py
    ├── android/                   # 89 files — 48 Kotlin + 3 .kts, Gradle
    │   ├── gradlew  gradlew.bat  gradle/wrapper/gradle-wrapper.jar  # wrapper (Phase 8)
    │   ├── app/src/main/          # Compose source, res (incl. icons, bubu_logo)
    │   ├── app/google-services.json.example  # template only, no real file
    │   └── local.properties       # gitignored, sdk.dir=/home/hatch/Android/Sdk
    ├── backend/                   # 51 files
    │   ├── server/                # 20 JS — Node.js zero-dep API + 7 test suites
    │   │                          # db.js, pgwire.js, pg-worker.js, server.js, ...
    │   ├── admin/                 # admin console (admin.html + bubu-logo.png)
    │   ├── migrations/            # postgres.sql, sqlite migrations, README
    │   ├── scripts/               # migrate-sqlite-to-pg.js, restore-verify.sh, ...
    │   ├── deploy/                # systemd/PM2, nginx, ecosystem.config.js
    │   ├── openapi.yaml           # 115 routes / 98 paths
    │   └── PRODUCTION.md  BACKUP_SCHEDULE.md  ...
    ├── .github/workflows/         # backend.yml, android.yml, ios.yml (files only)
    ├── .gitignore                 # root ignore (Phase 8, coordinator)
    ├── EXPORT.md                  # export procedure (P7)
    ├── BUBU_PHASE8_ENGINEERING_REPORT.md       # this phase's engineering report
    ├── BUBU_MUSE_EXPORT_READINESS.md           # this file
    ├── BUBU_PRODUCTION_READINESS_REPORT.md     # Phase 7 (NO-GO)
    ├── FINAL_REPORT.md  PHASE1–5 reports  PHASE7_UAT_ADMIN_REPORT.md
    └── PHASE8_WORKSTREAM_P1.md  PHASE8_P2_ANDROID_BUILD_REPORT.md
        PHASE8_P4_CLIENT_REPORT.md
```

**Verified present + referenced (P7):** iOS source + Xcode project (verify script: ALL CHECKS PASS), Android source + Gradle config incl. wrapper jar (43,453 bytes, Gradle 8.7, SHA pinned), backend source, admin dashboard, `kherja.db` + Postgres migrations, all build/deploy docs, all config files. **Branding verified:** splash video md5 `49658c3e…` identical in `bubu/`, iOS, and Android; BUBU logo md5 `36cb5329…` referenced from both apps + admin; AppIcon 17/17 PNGs present. No branding modified in Phase 8.

**Exclusions (`.gitignore`):** only `android/.gitignore` existed before Phase 8 (correct exclusions: local.properties, build/, `.gradle/`, `*.jks`/`*.keystore`, `google-services.json`, IDE noise). The coordinator added a root `.gitignore` covering `.env`, keystores, `.p8`, `google-services.json`, `kherja.db` + `.bak-*`, `storage-data/`, build outputs, DerivedData, OS/editor noise — verified with real git semantics in a scratch repo (secrets/build outputs ignored; wrapper jar, icons, splash mp4, migrations, `.env.example`, workflows NOT ignored).

---

## 3. Phase 8 implementation status

Summary — full detail, test outputs, and file lists are in `BUBU_PHASE8_ENGINEERING_REPORT.md`.

| Priority | Status | Headline evidence |
|---|---|---|
| P1 — Postgres production driver | **DONE** | Zero-dep driver (`pgwire.js`); full backend suite passes on Postgres: driver 48/48, security 174/174, smoke 145/145 on a real PG-backed server; SQLite regression also green (171/171, 145/145). Fail-closed in production. |
| P2 — Android build infra | **PARTIAL** | JDK 17 + SDK 34 installed; wrapper committed; `./gradlew --version` → Gradle 8.7; `aapt2 compile` exit 0. **No Gradle task has run** (sandbox blocks Java loopback TCP to the daemon). No APK/AAB. |
| P3 — iOS build infra | **DONE statically** | 69/69 file refs resolve; signing/export mismatch fixed; Push entitlements wired; APIClient fail-closed; `BUILD.md` + verify script. **No Xcode build** (no macOS here). |
| P4 — Client completion | **DONE in files, uncompiled** | Push permission/token lifecycle, locale-aware DA/dates, RTL, a11y, version reporting, translation parity 0 missing keys both platforms, 2 error-honesty bugs fixed. |
| P5 — CI workflows | **DONE, files only** | 3 workflows, valid YAML; backend job re-run locally 554/554. Not activated (no GitHub repo). |
| P6 — Final security audit | **DONE** | 8 fixes (logout revocation, OTP scrypt, prod seed gate, offline IDOR, timing-safe compare, atomic ledger, upload caps, log hygiene); security suite 174/174 (PG) / 171/171 (SQLite). |
| P7 — Export & portability | **DONE** | This report + `EXPORT.md` + verified export archive (§1). |

---

## 4. Build capabilities and limitations (this environment)

**What CAN be done here (verified in Phase 8):**
- Backend: full test suites on SQLite and on local PostgreSQL 16; server boots on both; spec sync check; security suite; migration + backup/restore cycles (pre-restart environment).
- iOS: structural verification (`ios/scripts/verify-project.py` — ALL CHECKS PASS); plist/entitlement/asset checks.
- Android: `./gradlew --version`; `aapt2 compile` of resources; SDK/JDK present.
- CI: workflow YAML validation; backend CI job run locally.

**What CANNOT be done here (honest limits):**
- **No Android Gradle task** — the sandbox denies outbound TCP from Java processes, so the Gradle daemon cannot be reached. Flip `other_tcp` Deny → Ask in Muse settings, or build on a normal machine / Android Studio.
- **No iOS/Xcode build** — no macOS, no Xcode, no Swift toolchain on this Linux VM.
- **No Postgres right now** — the runtime service restarted mid-verification and came back without PostgreSQL installed (no `psql`, no data directory). Reinstall PostgreSQL 16 before re-running any Postgres check.
- **No live external services** — SMS, payments, push, maps, S3 all stubbed/`log` by design; no production deployment exists.
- **No GitHub** — the repo lives only in this workspace; CI workflows are inert files until pushed.

---

## 5. Export procedure

Full procedure with exact commands, exclusions, and a 23-point verification checklist is in `EXPORT.md`. Summary:

1. **Use the verified archive** `~/workspace/backups/bubu-phase8-export-2026-11-29-2140.tar.gz` (SHA-256 `c9c209ece04a2f11511e20fc974a4425d1f84dc658fecdfdd45baf475966a4a7`), or rebuild it with the commands in `EXPORT.md` §2 (tar with the exclusion list: `local.properties`, `kherja.db.bak-*`, `node_modules`, build outputs, `.gradle/`, DerivedData, `.env`).
2. **Verify the archive** before trusting it: `sha256sum`, `gzip -t`, entry count (expect 396 entries / 311 files), spot-check the files listed in `EXPORT.md` §3 (wrapper jar, entitlements, `pgwire.js`, workflows, icons, splash video, migrations, `.env.example`), and confirm the splash video md5 (`49658c3e…`) matches after extraction.
3. **Unpack elsewhere** (`tar -xzf …`) — no Muse-specific tooling is required to use the project afterwards; it is plain files.
4. **Do NOT include in an export:** any `.env` with real values (none exists), keystores, `.p8` keys, `google-services.json` (none exists), `local.properties` (machine-specific SDK path), `kherja.db.bak-*` snapshots, or build outputs. The root `.gitignore` now encodes these exclusions.

---

## 6. Remaining external dependencies

Everything below needs the user's accounts, keys, devices, or money. Nothing here was activated, registered, or spent in Phase 8.

| Dependency | Needed for | Status |
|---|---|---|
| Mac + Xcode 15+ | First iOS build, Archive, TestFlight | Not available here |
| Android Studio / normal machine (or `other_tcp` flip) | First Gradle build, APK/AAB | Blocked by sandbox on this VM |
| Apple Developer account ($99/yr) | Signing, Push capability, TestFlight | Not obtained |
| Domain + hosting + TLS | Production backend + production API URL | Not obtained |
| Managed PostgreSQL 16 | Production database (`DATABASE_URL`, `sslmode=require`) | Not provisioned |
| SMS provider + sender number | Real OTP (incl. inbound SMS for Offline — not yet built) | Not obtained |
| Chargily Pay / SATIM account | Real payments + webhooks | Not obtained |
| Firebase project | `google-services.json`, FCM service-account JSON | Not created |
| APNs `.p8` + Key ID + Team ID | iOS push | Not obtained |
| Google Maps / Mapbox API key | Live routing fares | Not obtained |
| S3-compatible bucket + credentials | Document storage in production | Not provisioned |
| `moto-engine.mp3` + `moto-horn.mp3` | Splash intro sound (hooks exist) | Files missing |
| GitHub account + repo | CI activation, version control | Deferred by user decision |
| Native-speaker reviewer | AR/FR string review | Not done |
| Real devices | Device acceptance testing (RTL, a11y, push round-trip) | Not tested |

---

## 7. Exact steps to continue development outside Muse

### Prerequisites (per platform)
- **Backend:** Node.js ≥ 24 (zero npm dependencies — no `npm install` needed). Optional: PostgreSQL 16 for the Postgres driver (`DB_DRIVER=postgres` + `DATABASE_URL`); otherwise SQLite dev works out of the box.
- **Android:** JDK 17, Android SDK 34 (cmdline-tools + platform + build-tools 34.0.0), Android Studio recommended. First run: `./gradlew testDebugUnitTest`, then `./gradlew assembleDebug` from `android/`.
- **iOS:** macOS + Xcode 15+, Apple Developer account for signing/push. First run: `python3 ios/scripts/verify-project.py .`, then follow `ios/BUILD.md` §4 (unsigned simulator build).

### First commands after unpacking
```sh
# 1. Backend smoke (SQLite dev, scratch DB — never the committed kherja.db):
cd kherja-native/backend/server
cp kherja.db /tmp/dev.db
DEMO_OTP=true PORT=8080 KHERJA_DB=/tmp/dev.db node server.js
# in another shell:
KHERJA_BASE=http://localhost:8080/api/v1 node test-smoke.js   # expect 145/145
# 2. Backend on Postgres (after provisioning):
#    DB_DRIVER=postgres DATABASE_URL=postgresql://<user>:<pass>@<host>:5432/<db> \
#      DEMO_OTP=false NODE_ENV=production node server.js   # refuses to start without a 32+ char TOKEN_SECRET
# 3. iOS: open ios/KHERJA.xcodeproj in Xcode (see ios/BUILD.md).
# 4. Android: open android/ in Android Studio (see android/README.md).
# 5. Admin console: http://localhost:8080/admin (dev login +213555000000 / OTP 123456 with DEMO_OTP=true).
```

### Where the important records live
- Phase 8 engineering + test evidence: `BUBU_PHASE8_ENGINEERING_REPORT.md`
- Phase 7 production readiness + NO-GO decision: `BUBU_PRODUCTION_READINESS_REPORT.md`
- 15-point UAT + admin verification: `PHASE7_UAT_ADMIN_REPORT.md`
- Export procedure: `EXPORT.md` (this report is the summary; EXPORT.md is the checklist)
- iOS build workflow: `ios/BUILD.md`; Android build: `android/README.md`; backend production: `backend/PRODUCTION.md`; backups: `backend/deploy/BACKUP_SCHEDULE.md`

### What still needs the user (condensed from §6)
First builds → Apple Developer account → domain/hosting + managed Postgres → SMS → payments → push (Firebase + APNs) → maps key → S3 bucket → real super_admin + fresh production seed → splash sound files → human checks (native-speaker review, device passes) → GitHub push + CI secrets. Full ordered list: `BUBU_PHASE8_ENGINEERING_REPORT.md` §10.

### Known limitations to carry forward (do not re-discover them)
- No native build has ever run; first builds will surface small issues.
- Dev `kherja.db` contains test pollution — never ship it as production data; production seeding creates zero demo accounts by design (P6 fix), so create the super_admin deliberately.
- The Postgres driver is single-connection, no pool; TLS (`sslmode=require`) is implemented but untested against a managed endpoint.
- The session refresh-failure behaviour differs between clients (Android signs out, iOS keeps stale tokens) — needs a product decision before unifying.
- The `:8080` dev server does not survive a VM restart; restart it with the command in §7.
