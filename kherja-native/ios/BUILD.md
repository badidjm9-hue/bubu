# BUBU — iOS Build & TestFlight Workflow (Phase 8, 2026-11-29)

> **Read first: no iOS build has ever run.** There is no macOS/Xcode on the
> Linux dev VM (`which xcodebuild` → not found, exit 1; no `swiftc`
> either), so nothing in this document is a record of a build that
> succeeded. It is a **reproducible procedure** for the first real build on
> a Mac, written against the project as structurally verified on
> 2026-11-29 (see §0). Follow it in order; do not skip the checks marked
> **BLOCKED** — they need the user's accounts, a deployed backend, or a
> Mac, and no value for them is invented anywhere in this repo.
>
> Companion docs: `ios/RELEASE.md` (Phase 6 release checklist — its §3.3
> and §3.6 are superseded by the Phase 8 addendum at its top),
> `ios/README.md` (app overview), `.github/workflows/ios.yml` (the same
> unsigned-build + signed-archive steps as CI — files only, repo not on
> GitHub yet, not activated).

## 0. Starting state (verified 2026-11-29, Linux VM, no Xcode)

Run this first, on any machine (no Xcode needed) — it must pass before
any build is attempted:

```sh
cd ios
python3 scripts/verify-project.py .
# RESULT: ALL CHECKS PASS  (exit 0)
```

What it verified on 2026-11-29:

| Check | Result |
|---|---|
| File references resolve through real group paths | **69/69** on-disk refs (+ 1 built product `KHERJA.app`, expected absent). Phase 7 reported 68/68; the +1 is the new `KHERJA.entitlements` (Phase 8) |
| Swift files on disk == referenced == in Sources phase | **62/62/62** |
| Resources phase | `Assets.xcassets`, `LaunchScreen.storyboard`, `PrivacyInfo.xcprivacy`, `Localizable.xcstrings`, `bubu-splash-scare-final.mp4` |
| Bundle ID / deployment target / Swift / version | `dz.kherja.app`, iOS 17.0, Swift 5.0, marketing `1.0.0`, build `1` |
| Signing | `CODE_SIGN_STYLE = Automatic` (Debug + Release); **no `DEVELOPMENT_TEAM`** — must be set on the Mac |
| Push | `KHERJA/KHERJA.entitlements` (`aps-environment` = `development`), `CODE_SIGN_ENTITLEMENTS` set (both configs), Push `SystemCapabilities` on the target |
| Export | `ExportOptions.plist`: `method` = `app-store-connect`, `signingStyle` = `automatic` (matches the project — Phase 8 fix, was `manual`), `teamID` EMPTY placeholder, no manual-only keys |
| Plists | `Info.plist`, `PrivacyInfo.xcprivacy`, `ExportOptions.plist` all parse; `Localizable.xcstrings` = 370 keys × ar/en/fr, every key in all 3 locales (was 359 in Phase 7; +11 `withdrawal.*` keys added by a concurrent Phase 8 workstream during this task, all locales complete) |
| App icon | 17 slots, all PNG files present (incl. 1024×1024), dimensions verified |
| Branding untouched | `bubu-logo.png` md5 `36cb5329…`, `icon-1024.png` md5 `1e2c878e…`, splash video md5 `49658c3e…` (same as Phase 7) |
| Production API | `Info.plist` still points at `http://localhost:8080/api/v1` (**DEBUG value**). A Release build no longer uses it (Phase 8 fail-closed fix in `APIClient.baseURL`), but the production host `api.kherja.dz` is unregistered — **do not ship a Release build until §3 is done** |

## 1. Prerequisites (on the Mac)

- macOS with **Xcode 15+** (project: iOS 17.0, Swift 5.0). Check:
  `xcodebuild -version` → 15.x or later.
- Copy the whole `kherja-native` folder (or at least `ios/`) to the Mac.
- Apple Developer account ($99/yr) — **BLOCKED until the user provides
  it**. Needed for: running on a real device, Push, Archive/TestFlight.
  Not needed for the unsigned simulator build (§4).
- Backend deployed with a real HTTPS URL — **BLOCKED until §3**. Needed
  for any Release build.

## 2. First open in Xcode

1. Open `ios/KHERJA.xcodeproj` in Xcode 15+.
2. Xcode may offer to repair/upgrade project settings — accept only
   repairs that do **not** change the bundle ID, deployment target, or
   colours. If it proposes a new "Generate Info.plist" setting, **decline
   it**: the project intentionally uses the hand-written
   `KHERJA/Info.plist` (`GENERATE_INFOPLIST_FILE = NO`).
3. **Scheme — first-open task, do this once:** the repo has **no shared
   scheme** (no `xcshareddata/xcschemes/`). Xcode auto-creates a `KHERJA`
   scheme on first open. Share it so CI and other machines can use it:
   Product → Scheme → Manage Schemes → tick **Shared** for `KHERJA`,
   then commit `ios/KHERJA.xcodeproj/xcshareddata/xcschemes/KHERJA.xcscheme`.
   Until that file is committed, use `-target KHERJA` (not `-scheme`) in
   every `xcodebuild` command below and in CI.
4. Select the `KHERJA` target → **Signing & Capabilities**:
   - **Team:** set your Apple Developer team. Bundle ID must stay
     `dz.kherja.app`. (No Team ID is recorded anywhere in this repo —
     never invent one.)
   - **Push Notifications** capability must already be listed (added in
     Phase 8). If Xcode shows it with an error, Push is not enabled on
     the App ID: go to Certificates, Identifiers & Profiles → Identifiers
     → `dz.kherja.app` → enable **Push Notifications**, save, then in
     Xcode let it re-download the provisioning profile.
   - Signing should read **Automatically manage signing** (matches the
     project and `ExportOptions.plist`).

## 3. Production API URL — BLOCKED on the backend being deployed

1. Deploy the backend first (see `backend/PRODUCTION.md`).
2. In `KHERJA/Info.plist`, change `KHERJA_API_BASE_URL` from
   `http://localhost:8080/api/v1` to the real production URL, e.g.
   `https://<real-bubu-domain>/api/v1`. The host `api.kherja.dz` named in
   older docs is **unregistered** — do not ship a build pointing at it
   until it is a real, deployed host.
3. How the app picks the URL (`Services/APIClient.swift`, Phase 8):
   `baseURL` reads `KHERJA_API_BASE_URL` from the bundle; in a **Release**
   build a `localhost`/`127.0.0.1` value is ignored and the production
   placeholder is used instead (fail-closed — a Release build can never
   silently talk to the dev server). In a **Debug** build the plist value
   is used as-is, so simulators keep working against localhost.
4. `NSAppTransportSecurity.NSAllowsLocalNetworking` in `Info.plist`
   allows cleartext HTTP to localhost for development only. Production
   HTTPS needs no exception; leave the key as-is.
5. **Do not archive for TestFlight/App Store until this step is done
   and the backend answers at the production URL.** The CI signed-archive
   job enforces the same rule and fails while the plist still says
   `localhost`.

## 4. Unsigned simulator build (no account, no signing — the smoke test)

Proves the code compiles. From the `ios/` directory:

```sh
xcodebuild \
  -project KHERJA.xcodeproj \
  -target KHERJA \
  -configuration Debug \
  -sdk iphonesimulator \
  -destination 'generic/platform=iOS Simulator' \
  CODE_SIGNING_ALLOWED=NO \
  build
```

Expected: `** BUILD SUCCEEDED **`. If it fails, fix only what the
compiler reports (first-ever compile of hand-written project files —
expect small fixes, e.g. API dictionary-literal typing or the deprecated
`Map(coordinateRegion:)` initializer noted in `ios/README.md`). Do not
redesign anything. Then run on a simulator (⌘R) and smoke-test:
phone+OTP login (against the dev backend or the deployed backend),
book a ride, open BUBU chat, driver online toggle.

## 5. Real-device run + push check (needs Apple Developer account)

1. Select a real iPhone as the run destination (Team must be set, §2).
2. Run (⌘R). On first launch, enable notifications in Settings → the
   app asks for permission → `registerForRemoteNotifications()` runs.
3. Sign in, then confirm the APNs round-trip: the device token must
   reach `POST /notifications/devices` (check the server log / admin
   push-devices list). Delivery can only be verified on a real device,
   not in the simulator.
4. Give the backend team the APNs `.p8` key + Key ID + Team ID (created
   in Certificates, Identifiers & Profiles → Keys; the `.p8` downloads
   **once only**). The app itself holds no APNs secret.

## 6. Version / build number

Before **each** new upload, bump the build number: target → General →
**Build** (`CURRENT_PROJECT_VERSION`, currently `1`) — or
`MARKETING_VERSION` (`1.0.0`) for a new release version. App Store
Connect rejects a re-upload with the same version + build. Equivalent
command line:

```sh
xcrun agvtool new-version -all <next-build-number>   # e.g. 2
# or: xcrun agvtool new-marketing-version 1.0.1
```

## 7. Archive (Release, signed)

Select **Any iOS Device (arm64)** as the run destination, then either:

**In Xcode:** Product → Archive. When it finishes, the Organizer opens.

**Command line** (from `ios/`, Team ID filled in — replace
`<TEAM_ID>`; this is the only per-machine value):

```sh
xcodebuild \
  -project KHERJA.xcodeproj \
  -target KHERJA \
  -configuration Release \
  -sdk iphoneos \
  -destination 'generic/platform=iOS' \
  -archivePath ./KHERJA.xcarchive \
  DEVELOPMENT_TEAM=<TEAM_ID> \
  CODE_SIGN_STYLE=Automatic \
  archive
```

If archive signing fails with an `aps-environment` / provisioning-profile
error, the App ID does not have Push enabled — see §2 step 4.

## 8. Export + upload to TestFlight

1. Fill in the **one** placeholder in `ios/ExportOptions.plist`:
   `teamID` = your Apple Developer Team ID. (Signing is `automatic`,
   matching the project — do **not** add `provisioningProfiles` or
   `signingCertificate`; those were the old manual template, removed in
   Phase 8.) Do not commit the filled-in file to a public repo — fill it
   in locally, or fill the values in the Organizer UI instead.
2. **In Xcode:** Organizer → Distribute App → App Store Connect →
   Upload (or Export, selecting the filled-in `ExportOptions.plist`).
3. **Command line** (from `ios/`):

```sh
xcodebuild -exportArchive \
  -archivePath KHERJA.xcarchive \
  -exportPath ./export \
  -exportOptionsPlist ExportOptions.plist
# The .ipa lands in ./export/. Upload it, e.g.:
xcrun altool --upload-app -f ./export/*.ipa -t ios \
  -u <app-store-connect-apple-id> -p <app-specific-password>
# (or use `xcrun notarytool` / Transporter; altool needs an app-specific
#  password, never the account password.)
```

4. In App Store Connect, the build appears under the BUBU app → add it
   to **TestFlight → Internal Testing** and invite internal testers.
   Internal testing needs no Beta App Review; external testing does.
5. Before any external TestFlight group or App Store submission, run the
   pre-submission checks in `ios/RELEASE.md` §5 (version, icon, usage
   strings, privacy manifest, no demo OTP in the release path,
   production API URL, push, colours, no QR/scan, privacy/terms/delete
   account, store metadata).

## 9. CI (GitHub Actions — prepared files, NOT activated)

- Workflow: `.github/workflows/ios.yml` (repo is **not on GitHub yet**,
  so nothing runs — the file says so in its header).
- Job `ios` (always runs): Xcode 15+ check → structural verification
  (`python3 ios/scripts/verify-project.py ios`) → **unsigned simulator
  build** (`CODE_SIGNING_ALLOWED=NO`, `-target KHERJA`, Debug). No
  signing, no account, no secrets. This is the job that proves the code
  compiles on every push.
- Job `archive-signed` (optional, **skipped unless all signing secrets
  exist**): installs the distribution certificate + provisioning profile
  into a temporary keychain (deleted afterwards), archives Release with
  `DEVELOPMENT_TEAM` + automatic signing, exports a signed `.ipa` with a
  **generated** export-options plist (never the committed template), and
  uploads the `.ipa` as an artifact. It **fails closed** while
  `Info.plist` still points at `localhost` or `APPLE_API_BASE_URL` is not
  `https://…`. Secrets: `APPLE_TEAM_ID`, `APPLE_CERTIFICATE_BASE64`,
  `APPLE_CERTIFICATE_PASSWORD`, `APPLE_PROVISIONING_PROFILE_BASE64`,
  `APPLE_API_BASE_URL`, `APPLE_KEYCHAIN_PASSWORD`.
- The two jobs are deliberately separate: an unsigned build must never be
  mistaken for a distributable archive, and a signed archive must never
  run without real credentials and a real production URL.

## 10. Troubleshooting (first-build failures, in the order to check)

| Symptom | Cause / fix |
|---|---|
| `No signing certificate / No team` on a device/archive build | Team not set (§2 step 4). Simulator unsigned build (§4) does not need it |
| `No profile for 'dz.kherja.app' was found` / `aps-environment` mismatch | Push not enabled on the App ID (§2 step 4). Enable it, re-download the profile, clean build folder (⇧⌘K) and retry |
| `Scheme KHERJA not found` (CI / command line) | No shared scheme committed yet (§2 step 3). Use `-target KHERJA`, or share the scheme in Xcode and commit it |
| `BUILD FAILED` with Swift errors | First-ever compile — fix only what the compiler reports; do not redesign. Re-run `python3 scripts/verify-project.py .` first to rule out a missing file |
| Xcode offers to "Generate Info.plist" / repair the project | Decline the Info.plist change (§2 step 2). Accept only repairs that keep bundle ID / deployment target / colours |
| App talks to localhost on a Release/TestFlight build | `KHERJA_API_BASE_URL` in `Info.plist` was never changed (§3). Phase 8 code falls back to the production placeholder instead, so this now surfaces as "backend unreachable" rather than silent localhost — set the real URL and re-archive |
| App Store Connect rejects the upload (same version + build) | Bump the build number (§6) |
| Privacy manifest rejection | `PrivacyInfo.xcprivacy` must still match the code. If a change added a data type or a required-reason API, update the manifest in the same change (`ios/RELEASE.md` §4) |

## 11. What this document does NOT claim

- That the app builds (no build has run anywhere yet — first run is §4).
- That push delivery, TestFlight, or App Store review works (needs the
  account, the `.p8` key, the App ID setting, and a real device — §5).
- That the production backend exists (it does not yet — §3 is BLOCKED).
- That the unsigned simulator build is shippable (it is not — §9).
