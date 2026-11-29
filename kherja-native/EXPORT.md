# BUBU — Export & Portability Guide (Phase 8, workstream P7)

**Date:** 2026-11-29. **Scope:** verification + documentation only. No source
code was modified for this document.
**Project home (this workspace):** `~/workspace/kherja-native/`
**Companion trees:** `~/workspace/bubu/` (brand assets, splash videos),
`~/workspace/kherja-summary/` (one-page summaries).

> Read this together with `BUBU_PRODUCTION_READINESS_REPORT.md` (Phase 7,
> decision: **NO-GO for commercial launch**) and the Phase 8 reports
> (`PHASE8_WORKSTREAM_P1.md`, `PHASE8_P2_ANDROID_BUILD_REPORT.md`,
> `PHASE8_P4_CLIENT_REPORT.md`). Nothing in this guide claims a build,
> a live payment/SMS/push, or a deployment ran — none ever has on this VM.

---

## 1. What was verified for this export (2026-11-29)

### 1.1 The pre-existing Phase 8 backup — VERIFIED, but STALE

| Check | Result |
|---|---|
| File | `~/workspace/backups/bubu-phase8-backup-2026-11-29.tar.gz` (101,513,811 bytes, 97 MB) |
| SHA-256 (expected) | `c9ec40cf691ae892f7540424732b46bb296f911a724c458da10d98aa66f77b7f` |
| SHA-256 (measured, `sha256sum`) | `c9ec40cf691ae892f7540424732b46bb296f911a724c458da10d98aa66f77b7f` — **MATCH** |
| gzip integrity (`gzip -t`) | OK |
| Entries (`tar -tzf`) | **381 total = 299 files + 82 directories** |

Contents confirmed present in that backup: `kherja-native/` (237 files:
iOS, Android, backend, admin, migrations), `bubu/` (52 files: BU icon,
BUBU-driving-car logo, splash videos incl. `bubu-splash-scare-final.mp4`),
`kherja-summary/` (10 files), `kherja-native/backend/server/kherja.db`
(585,728 bytes), `backend/migrations/postgres.sql`,
`BUBU_PRODUCTION_READINESS_REPORT.md`, `FINAL_REPORT.md` and all
Phase 1–5 / Phase 7 reports.

**Missing from that backup — 18 files that exist in the live tree but
were created after the backup was taken (20:06), i.e. the backup is a
Phase 8 *start* snapshot, not a Phase 8 *final* snapshot:**

- Phase 8 Postgres driver: `backend/server/pgwire.js`,
  `backend/server/pg-worker.js`, `backend/server/pg-testutil.js`,
  `backend/server/test-pg-driver.js`
- Gradle wrapper: `android/gradlew`, `android/gradlew.bat`,
  `android/gradle/wrapper/gradle-wrapper.jar`
- GitHub Actions: `.github/workflows/backend.yml`,
  `.github/workflows/android.yml`, `.github/workflows/ios.yml`
- iOS: `ios/BUILD.md`, `ios/KHERJA/KHERJA.entitlements`,
  `ios/scripts/verify-project.py`
- Android: `android/app/google-services.json.example`
- Reports: `PHASE8_P2_ANDROID_BUILD_REPORT.md`,
  `PHASE8_P4_CLIENT_REPORT.md`, `PHASE8_WORKSTREAM_P1.md`
- Also: `android/local.properties` (machine-local; correctly excluded
  from any export — see §4).

**Do not use the 20:06 backup as the Phase 8 record.** Use the new
export archive in §6, which contains all of the above.

### 1.2 Live-project inventory (measured 2026-11-29)

| Area | Files | Notes |
|---|---|---|
| `kherja-native/` total | **255** | 27 MB on disk |
| iOS (`ios/`) | 98 | **62 Swift** files; 16 PNG; 7 JSON; 3 MD; 2 plist; 1 `.xcstrings` (370 keys × ar/en/fr), 1 `.xcprivacy`, 1 storyboard, 1 `.entitlements`, 1 `verify-project.py`, 1 `project.pbxproj` (+ `.bak-phase7`), 1 splash mp4 |
| Android (`android/`) | 89 | **48 Kotlin (`.kt`)** + 3 `.kts`; 16 PNG; 10 XML; 3 `.properties`; 1 `.pro`; 1 wrapper jar; 1 `gradlew` (+ `.bat`); 1 `.gitignore`; 1 `google-services.json.example`; 1 splash mp4; 2 unit-test files |
| Backend (`backend/`) | 51 | **20 JS files in `backend/server/`** (incl. new `pgwire.js`, `pg-worker.js`, `pg-testutil.js`); `kherja.db` + 5 `.bak-phase*` snapshots; `openapi.yaml`; `admin/` (3 files); `deploy/` (6 files); `migrations/` (3 files); `scripts/` (3 files); 4 docs at `backend/` root |
| GitHub Actions (`.github/workflows/`) | 3 | `backend.yml`, `android.yml`, `ios.yml` — files only, **not activated** (no GitHub repo yet) |
| Root docs (`*.md`) | 14 | Phase 1–5 reports, `FINAL_REPORT.md`, `BUBU_PRODUCTION_READINESS_REPORT.md`, `PHASE7_UAT_ADMIN_REPORT.md`, `PHASE7_WORKSTREAM_H.md`, `IOS_API_RECONCILIATION.md`, 3 Phase 8 reports, this file |
| `bubu/` (brand assets) | 52 | 76 MB — logos, splash videos, generation JSONs, thumbnails |
| `kherja-summary/` | 10 | 1.2 MB — `BUBU-summary-2026-11-29.pdf`, `KHERJA-summary-2026-11-29.pdf`, `.src/` HTML + validation screenshots |
| **Grand total in export** | **311 files** | kherja-native 249 + bubu 52 + kherja-summary 10 (see §6) |

Verified present and referenced (not just present on disk):

- **iOS source + Xcode project:** `ios/KHERJA/` (62 Swift files),
  `ios/KHERJA.xcodeproj/project.pbxproj`, `ios/Assets.xcassets/`
  (AppIcon 17 slots, all present), `ios/BUILD.md`,
  `ios/scripts/verify-project.py` — run 2026-11-29: **ALL CHECKS PASS**
  (incl. 68/68 pbxproj references, 370 Localizable keys × 3 locales,
  splash video present, ExportOptions signingStyle automatic = project).
- **Android source + Gradle config:** `android/app/src/main/java/dz/kherja/app/`
  (48 `.kt`), `build.gradle.kts`, `settings.gradle.kts`,
  `gradle.properties`, `android/gradlew` (executable, `-rwxrwx---`),
  `android/gradle/wrapper/gradle-wrapper.jar` (43,453 bytes, Zip data;
  Gradle 8.7, distribution SHA-256 pinned in
  `gradle/wrapper/gradle-wrapper.properties`), `gradlew.bat`.
- **Backend source:** `backend/server/server.js`, `db.js`, `bubu.js`,
  `legal.js`, `maps.js`, `payments.js`, `push.js`, `sms.js`,
  `storage.js`, `pgwire.js`, `pg-worker.js`, `package.json`
  (zero npm dependencies, engines Node ≥ 24), `test-*.js` suites,
  `verify-spec.py`.
- **Admin dashboard:** `backend/admin/admin.html`,
  `backend/admin/bubu-logo.png`, `backend/admin/README.md`; logo served
  by `GET /admin/bubu-logo.png` (`server.js`).
- **DB schemas + migrations:** `backend/server/kherja.db` (SQLite, dev
  data) + `backend/migrations/postgres.sql` (31 tables),
  `backend/migrations/README.md`, `backend/migrations/PATCH_SPEC.md`,
  `backend/scripts/migrate-sqlite-to-pg.js` (+ `backup.sh`,
  `restore-verify.sh`).
- **Build + deployment docs:** `ios/BUILD.md`, `ios/RELEASE.md`,
  `android/README.md`, `android/RELEASE.md`, `backend/PRODUCTION.md`,
  `backend/RELEASE_CHECKLIST.md`, `backend/README.md`,
  `backend/deploy/` (`deploy.sh`, `kherja.service`,
  `ecosystem.config.js`, `nginx/kherja.conf`, `BACKUP_SCHEDULE.md`,
  `README.md`), `backend/MODELS.md`.
- **Config files:** `backend/server/.env.example` (all values empty —
  see §3), `android/app/google-services.json.example` (all values
  `REPLACE_ME_*`), `ios/ExportOptions.plist` (`teamID` empty on
  purpose), `ios/KHERJA/KHERJA.entitlements`
  (`aps-environment = development` only, no secrets),
  `android/gradle/wrapper/gradle-wrapper.properties`.

### 1.3 Branding — verified present, referenced, byte-identical

| Asset | Location(s) | Check |
|---|---|---|
| BU launcher icon ("BU", B royal blue #075BFF, U burgundy #85003F on white) | `bubu/media-generation-bubu-icon-bu-0-c39cf259-6502-4db1-bbe0-c3cd01d9ed4f.webp` (76 KB) | Present in backup + export; iOS AppIcon 17 PNGs all present (`icon-1024.png` md5 `1e2c878e…` per `ios/BUILD.md`) |
| BUBU-driving-car logo | `bubu/media-generation-bubu-logo-ride-0-83626f07-fe4b-499e-ad2d-68764d7c89a2.webp` (116 KB) | Present; bundled copy `ios/Assets.xcassets/BUBULogo.imageset/bubu-logo.png` md5 `36cb5329…`, `android/app/src/main/res/drawable/bubu_logo.png`, `backend/admin/bubu-logo.png` — referenced from `AuthFlowView.swift`, `SplashIntroView.swift`, `LaunchScreen.storyboard`, `AuthFlow.kt`, `SplashIntroScreen.kt`, `admin.html` + `/admin/bubu-logo.png` route |
| Splash video | `bubu/bubu-splash-scare-final.mp4` (4.0 MB) | md5 `49658c3e06a0e9e20de84ec0b4329230` — **identical** in `bubu/`, `ios/KHERJA/bubu-splash-scare-final.mp4` and `android/app/src/main/res/raw/bubu_splash_scare_final.mp4`; referenced from `SplashIntroView.swift` / `SplashVideoPlayer.swift` and `project.pbxproj`; re-verified after extracting from the new export archive (§6) |

No branding file was modified by this workstream. The original KJ logo
does not exist anywhere in the project (BUBU rebrand, 2026-11-29);
internal identifiers deliberately kept (`dz.kherja.app`,
`kherja://` deep links, offline SMS wire format `"KHERJA …"`) are
contracts, not branding mistakes — see the Phase 7 report §1.1.

---

## 2. How to produce a portable archive (the export procedure)

Run from `~/workspace` (the parent of the three trees). The commands
below are the exact ones used to build the archive in §6.

### 2.1 Recommended: gzipped tar (preserves Unix permissions, incl. `gradlew`)

```bash
cd ~/workspace
tar --exclude='kherja-native/android/local.properties' \
    --exclude='kherja-native/backend/server/kherja.db.bak-*' \
    -czf backups/bubu-phase8-export-2026-11-29-2140.tar.gz \
    kherja-native bubu kherja-summary
```

What the two `--exclude` patterns do (and why — see §4):

- `android/local.properties` — machine-local (`sdk.dir=/home/hatch/Android/Sdk`);
  useless and misleading on any other machine; Android Studio regenerates it.
- `backend/server/kherja.db.bak-*` — five dev SQLite snapshots
  (phase2/3/3-cleanup/4/6, ~2.3 MB); the live `kherja.db` is kept.

Everything else is included, including `kherja.db` itself, the
Gradle wrapper jar, icons, splash videos, migrations and all reports.
Result: ~97 MB (the bulk is `bubu/` videos, 76 MB).

### 2.2 Alternative: zip (for Windows recipients)

```bash
cd ~/workspace
zip -r backups/bubu-phase8-export-2026-11-29.zip \
    kherja-native bubu kherja-summary \
    -x 'kherja-native/android/local.properties' \
       'kherja-native/backend/server/kherja.db.bak-*'
# Then on the receiving machine, restore the executable bit:
chmod +x kherja-native/android/gradlew
```

Prefer tar.gz: zip does not reliably preserve the `gradlew`
executable bit, and the Android build fails without it
(`./gradlew: Permission denied` — fix with the `chmod` above).

### 2.3 If you only need the code (no brand-asset videos)

```bash
cd ~/workspace
tar --exclude='kherja-native/android/local.properties' \
    --exclude='kherja-native/backend/server/kherja.db.bak-*' \
    -czf backups/bubu-phase8-code-only-2026-11-29.tar.gz \
    kherja-native kherja-summary
# ~27 MB. Brand masters stay in bubu/; the apps still carry their own
# bundled copies (BUBULogo, bubu_logo.png, splash mp4), so the code
# tree alone still builds.
```

### 2.4 Pushing to GitHub instead (when the user is ready)

No GitHub repo exists yet and no remote is configured. When the user
creates one, from the extracted tree:

```bash
cd kherja-native
git init -b main
git add .
git commit -m "BUBU Phase 8 export"
git remote add origin https://github.com/<user>/<repo>.git
git push -u origin main
```

Before pushing to a **public** repo, add a root `.gitignore` (none
exists today — see §4): at minimum `.env`, `*.keystore`, `*.jks`,
`keystore.properties`, `app/google-services.json`,
`*.p8`, `local.properties`, `build/`, `.gradle/`, `kherja.db*`
(dev database). The Android `.gitignore` already covers its own side;
iOS/backend have no `.gitignore` at all. **Do not push a filled-in
`.env`, a real keystore, `google-services.json`, or a `.p8` key.**
GitHub Actions workflows (`.github/workflows/`) will only run after
the push; see the stale-header warning in §5.

---

## 3. Secrets check

- `backend/server/.env.example` — **clean.** Every value is empty;
  the file says so in its own header and was verified against every
  `process.env.*` read in the server. Grep for secret-like values
  (`sk-`, `AKIA`, `ghp_`, `-----BEGIN`, non-empty `*_SECRET=` /
  `*_KEY=` assignments) returns nothing. `android/app/google-services.json.example`
  is all `REPLACE_ME_*`. `ios/ExportOptions.plist` has an empty `teamID`.
- **No real secrets exist in the repo:** no `.env`, no `*.keystore` /
  `*.jks`, no `keystore.properties`, no real `google-services.json`,
  no `.p8`, no `.pem` anywhere under `kherja-native/`.
- **One thing to know before running anything outside localhost:**
  `backend/server/server.js` (and `test-security.js`) contain a
  **hard-coded insecure dev-default `TOKEN_SECRET`** (and
  `SMS_GATEWAY_SECRET`) used only when the environment variable is
  unset; the server itself prints
  `WARNING: TOKEN_SECRET is unset — using the INSECURE dev default`
  and refuses to start in production with a secret shorter than
  32 characters. The demo OTP `123456` is likewise dev-only
  (`DEMO_OTP=true`), and production + `DEMO_OTP=true` refuses to
  start. Never run the server outside `localhost` without setting a
  real `TOKEN_SECRET` (`openssl rand -hex 32`) and `DEMO_OTP` unset.
  Rotate the secret if a dev-default value ever leaks into a shared
  environment. The seeded admin (`+213555000000` / OTP `123456`) is
  demo-only and must be replaced in production.

---

## 4. Exclusions — what is left out, and whether that is correct

The **only** `.gitignore` in the whole project is
`android/.gitignore`. There is no root `.gitignore`, no iOS
`.gitignore`, no backend `.gitignore`, and no packaging list
(`MANIFEST`, `.dockerignore`). Everything below was checked by hand.

### 4.1 What `android/.gitignore` excludes — all correct for export

| Pattern | Correct? | Reason |
|---|---|---|
| `local.properties` | ✅ Yes — must be excluded | Machine-local SDK path (`sdk.dir=/home/hatch/Android/Sdk`). Regenerated by Android Studio on first open. It is present in the live tree but was excluded from the §6 archive. |
| `.gradle/`, `build/`, `app/build/` | ✅ Yes | Build outputs / caches; none exist in the live tree today (no build ever ran). Rebuilt by Gradle. |
| `.idea/`, `*.iml`, `*.hprof` | ✅ Yes | IDE noise. |
| `*.jks`, `*.keystore`, `keystore.properties` | ✅ Yes — must be excluded | Release signing secrets. None exist in the tree; create once with `keytool` (see `android/RELEASE.md`) and keep the keystore privately, outside any repo. |
| `app/google-services.json` | ✅ Yes — must be excluded | Firebase project identity; download from the user's own Firebase project. Only the `.example` template ships. |
| `.DS_Store`, `*.log` | ✅ Yes | Noise. |

**Verified NOT ignored (all present in the live tree and in the §6
archive):** `android/gradlew` + `gradlew.bat`,
`android/gradle/wrapper/gradle-wrapper.jar` + `gradle-wrapper.properties`
(the jar is a real Zip archive, 43,453 bytes), all `mipmap-*` launcher
icons, `res/drawable/bubu_logo.png`, `res/raw/bubu_splash_scare_final.mp4`,
`res/values*` (incl. `values-ar`, `values-fr`), unit tests.

### 4.2 What is NOT covered by any ignore file — gaps to fix before publishing

- **No root/iOS/backend `.gitignore`:** a future `git add .` at the
  repo root would pick up `backend/server/kherja.db` and the five
  `kherja.db.bak-*` snapshots, `ios/KHERJA.xcodeproj/project.pbxproj.bak-phase7`,
  and any future `.env`, `build/` or `DerivedData/` output. The dev
  database is intentionally *included* in this export (it is the only
  seeded data), but it should not be committed to a shared repo
  without a decision — it contains demo users and test pollution
  (Phase 7 report §8.8: production needs a fresh seed).
- **iOS:** `DerivedData/`, `*.xcuserdata/` are not ignored anywhere;
  none exist on this VM, but Xcode will create them.
- **Backend:** `node_modules/` is not ignored anywhere (the server has
  zero npm dependencies, so none exists — but the ignore should exist
  before anyone runs `npm install` for a future dependency).

### 4.3 What the export archive itself excludes (by the §2.1 command)

| Excluded | Why |
|---|---|
| `android/local.properties` | Machine-local SDK path; regenerated on the new machine. |
| `backend/server/kherja.db.bak-phase2/3/3-cleanup/4/6` | Dev snapshots only; the live `kherja.db` is included. Keep the old phase-8 backup (§1.1) if you ever need them. |

Nothing else is excluded. In particular the archive **does** contain:
the wrapper jar, all icons, the splash mp4 (all three copies),
migrations, `kherja.db`, `.env.example`, and every report.

---

## 5. How to verify an archive (do this on receipt, before trusting it)

```bash
# 1. Integrity + checksum (compare with the value recorded in §6)
gzip -t backups/bubu-phase8-export-2026-11-29-2140.tar.gz && echo "gzip OK"
sha256sum backups/bubu-phase8-export-2026-11-29-2140.tar.gz

# 2. Entry list (expect 396 entries = 311 files + 85 directories)
tar -tzf backups/bubu-phase8-export-2026-11-29-2140.tar.gz | tee /tmp/export-list.txt | wc -l
tar -tzf backups/bubu-phase8-export-2026-11-29-2140.tar.gz | grep -vc '/$'   # expect 311 files

# 3. Spot checks — every line must print PRESENT, both counts 0
for p in kherja-native/backend/server/kherja.db \
         kherja-native/backend/server/pgwire.js \
         kherja-native/android/gradlew \
         kherja-native/android/gradle/wrapper/gradle-wrapper.jar \
         kherja-native/.github/workflows/backend.yml \
         kherja-native/.github/workflows/android.yml \
         kherja-native/.github/workflows/ios.yml \
         kherja-native/ios/KHERJA/KHERJA.entitlements \
         kherja-native/ios/BUILD.md \
         kherja-native/backend/migrations/postgres.sql \
         kherja-native/BUBU_PRODUCTION_READINESS_REPORT.md \
         bubu/bubu-splash-scare-final.mp4 \
         bubu/media-generation-bubu-icon-bu-0-c39cf259-6502-4db1-bbe0-c3cd01d9ed4f.webp \
         bubu/media-generation-bubu-logo-ride-0-83626f07-fe4b-499e-ad2d-68764d7c89a2.webp; do
  grep -qx "$p" /tmp/export-list.txt && echo "PRESENT $p" || echo "MISSING $p"
done
grep -c 'local.properties' /tmp/export-list.txt        # expect 0
grep -c 'kherja.db.bak-' /tmp/export-list.txt           # expect 0

# 4. Extract-and-compare spot check (splash video must be byte-identical)
mkdir -p /tmp/export-check
tar -xzf backups/bubu-phase8-export-2026-11-29-2140.tar.gz -C /tmp/export-check \
  kherja-native/ios/KHERJA/bubu-splash-scare-final.mp4
md5sum /tmp/export-check/kherja-native/ios/KHERJA/bubu-splash-scare-final.mp4
# expect 49658c3e06a0e9e20de84ec0b4329230
ls -l /tmp/export-check/kherja-native/android/gradlew 2>/dev/null || \
  tar -xzf backups/bubu-phase8-export-2026-11-29-2140.tar.gz -C /tmp/export-check \
    kherja-native/android/gradlew && ls -l /tmp/export-check/kherja-native/android/gradlew
# expect -rwxrwx--- (executable bit preserved)

# 5. iOS static check (no Mac needed for this one — it runs on Linux)
python3 kherja-native/ios/scripts/verify-project.py   # expect: RESULT: ALL CHECKS PASS
```

---

## 6. The export archive produced by this workstream

| Field | Value |
|---|---|
| Path | `~/workspace/backups/bubu-phase8-export-2026-11-29-2140.tar.gz` |
| Size | 101,397,724 bytes (97 MB) |
| SHA-256 | `c9c209ece04a2f11511e20fc974a4425d1f84dc658fecdfdd45baf475966a4a7` |
| Entries | **396 = 311 files + 85 directories** |
| Created | 2026-11-29 20:34 UTC with the exact §2.1 command |
| Excludes | `android/local.properties`, `kherja.db.bak-*` (see §4.3) |
| Verification | `gzip -t` OK; all 23 spot-check files PRESENT; `local.properties` / `kherja.db.bak-` counts 0; `gradlew` executable bit preserved (`-rwxrwx---`); extracted splash video md5 `49658c3e06a0e9e20de84ec0b4329230` — byte-identical to the live tree |

The pre-existing backup `bubu-phase8-backup-2026-11-29.tar.gz`
(SHA-256 `c9ec40cf…`, §1.1) was **not overwritten** and is kept as the
Phase 8 start snapshot.

---

## 7. Continuing development outside Muse

Extract anywhere and work from the `kherja-native/` directory:

```bash
tar -xzf bubu-phase8-export-2026-11-29-2140.tar.gz
cd kherja-native
```

### 7.1 Where the reports live (read these first)

- `BUBU_PRODUCTION_READINESS_REPORT.md` — Phase 7, the authoritative
  status: NO-GO, all resolved/remaining blockers, §8 ordered
  user-action list.
- `FINAL_REPORT.md` + `PHASE1_AUDIT_REPORT.md` … `PHASE5_REPORT.md`,
  `PHASE7_UAT_ADMIN_REPORT.md`, `PHASE7_WORKSTREAM_H.md` — history;
  do not rewrite them.
- `PHASE8_WORKSTREAM_P1.md` — Postgres driver (new in Phase 8).
- `PHASE8_P2_ANDROID_BUILD_REPORT.md` — Android build infra
  (Gradle wrapper, AGP 8.5.2, Kotlin 2.0.21, Gradle 8.7, SDK 34).
- `PHASE8_P4_CLIENT_REPORT.md` — client completion changes.
- This file (`EXPORT.md`) — export + portability.
- `backend/PRODUCTION.md`, `backend/RELEASE_CHECKLIST.md`,
  `ios/BUILD.md`, `ios/RELEASE.md`, `android/RELEASE.md` — per-area
  launch checklists.

### 7.2 Prerequisites per platform

| Platform | Needed on the new machine |
|---|---|
| Backend | **Node.js ≥ 24** (engines field; zero npm dependencies — no `npm install`). Optional: PostgreSQL 16 for the Postgres path (`DB_DRIVER=postgres`, schema `backend/migrations/postgres.sql`, migration script `backend/scripts/migrate-sqlite-to-pg.js`). |
| iOS | **A Mac with Xcode 15+**, iOS 17.0 target, Swift 5.0. Apple Developer account ($99/yr) + Team ID for signing; the project signs automatically, `teamID` in `ios/ExportOptions.plist` is empty. |
| Android | **Android Studio + SDK 34 + JDK 17**. Gradle 8.7 downloads itself on first `./gradlew` run (wrapper jar is committed). Release keystore does not exist — create once with `keytool`, never commit it. |
| CI | A GitHub repo + Actions enabled. Workflows exist but have never run. |

### 7.3 First commands

```bash
# Backend (dev, from kherja-native/backend/server/)
cp .env.example .env        # then fill in real values — see §3 warning
DEMO_OTP=true node server.js
# -> http://localhost:8080/api/v1 ; /health should report service bubu-api
# Suites (scratch DBs/ports; all self-contained):
node test-smoke.js          # expect 145/145 (Phase 7; re-run after any change)
node test-security.js       # expect 147/147
node test-providers.js      # expect 37/37
node test-storage.js test-push.js test-pricing.js test-payments.js
python3 verify-spec.py      # expect 0 diffs (spec <-> server)
node test-pg-driver.js      # Phase 8 Postgres driver suite

# iOS (on a Mac, from kherja-native/ios/)
python3 scripts/verify-project.py   # static checks; expect ALL CHECKS PASS
# then open KHERJA.xcodeproj in Xcode, set the Team, set the production
# API URL (see BUILD.md), Product > Build. No test target exists yet.

# Android (from kherja-native/android/)
./gradlew testDebugUnitTest
./gradlew assembleDebug
# then ./gradlew bundleRelease with a real keystore + production URL
# + google-services.json + Maps key (see android/RELEASE.md).
```

### 7.4 What still needs the user's accounts, keys, or devices

Nothing below exists yet; each blocks its feature in production
(Phase 7 report §2.2 / §8, in order):

1. **First builds** — a Mac + Android Studio (no build has ever run).
2. **Domain + hosting** — a real BUBU domain (`api.kherja.dz` is an
   unregistered placeholder — do not ship it), hosting choice,
   TLS, real secrets (`TOKEN_SECRET` ≥ 32 chars, `DEMO_OTP=false`).
3. **SMS** — Twilio (fastest) or local operator/aggregator account +
   gateway number for OTP and BUBU Offline inbound SMS (inbound SMS
   is not built yet).
4. **Payments** — Chargily Pay (or DzWallet) merchant account, test
   mode first; webhook secret.
5. **Push** — Firebase project + service-account JSON +
   `google-services.json` (Android/FCM); Apple Developer + APNs `.p8`
   + Key ID + Team ID (iOS). iOS permission prompt / Android token
   lifecycle client follow-ups are in the P4 report.
6. **Maps** — Google Cloud key (Directions/Routes + billing) or
   Mapbox token; without one, fares use straight-line (haversine)
   distance only.
7. **Storage** — S3-compatible bucket + keys (dev uses local files).
8. **Accounts/data** — fresh production DB seed (dev `kherja.db` has
   test pollution); real super_admin account; production API URL set
   in both apps (both still point at `http://localhost:8080/api/v1`).
9. **Files to supply** — real `moto-engine.mp3` + `moto-horn.mp3`
   for the splash intro (hooks exist; video currently plays silent).
10. **Human checks** — native-speaker review of AR/FR strings,
    string-parity audit, device passes (RTL, large text, VoiceOver/
    TalkBack, offline flows), then the Postgres driver swap
    verification before switching production off SQLite.

---

## 8. Honest limitations of this export

- **No build has ever run.** Not on this VM (no Xcode/macOS, no
  JVM/Android SDK) and not anywhere else. The first `./gradlew` /
  Xcode build will surface real issues; that is expected, not a
  defect in the export.
- **No GitHub repo yet.** The workflows are files only. One workflow
  header is already stale: `.github/workflows/android.yml` still says
  "NO gradlew in repo" and invokes `gradle`, even though Phase 8 P2
  committed `gradlew` + the wrapper jar — the workflow itself notes
  "gradlew now exists — switch this workflow to ./gradlew". Fix that
  before enabling CI, or CI will ignore the wrapper.
- **No production deployment, no live external service.** SMS,
  payments, push, maps and S3 are all code-complete against
  `log`/stub providers; none has a real account or key.
- **Postgres driver is new (Phase 8 P1) and unproven in production:**
  the migration ran into clean DBs in Phase 7 and the driver has its
  own suite (`test-pg-driver.js`), but the app has never served
  traffic from Postgres.
- **The old backup is stale (§1.1).** Anyone holding only the 20:06
  backup is missing the entire Phase 8 completion (driver, wrapper,
  workflows, entitlements, BUILD.md, verify script, three reports).
  The §6 archive supersedes it for Phase 8.
- **No root `.gitignore` exists (§4.2).** Add one before any public
  push, or secrets and dev databases can leak in.
- **The dev server does not survive a VM restart** — restart with
  `cd backend/server && DEMO_OTP=true node server.js` (dev only).
- **BUBU chat is rule-based, not a hosted LLM** (`BUBU_LLM_*` keys
  are reserved, not wired). Inbound SMS for Offline is not built.
