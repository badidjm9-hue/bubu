# Release checklist (Play Console), both apps

Sources: `android/app/build.gradle.kts`, `android/RELEASE.md` (**outdated**: it still says package `dz.kherja.app`, versionCode 1, version 1.0.0; the real values are `dz.bubu.passenger` / `dz.bubu.driver`, versionCode 2, 1.1.0-beta1), `design/status/FINAL_REPORT.md` sec. 3 and 5, `READINESS_CHECKLIST.md`.

## Blockers (nothing can go beyond a private test until these are done)
| # | Blocker | Detail |
|---|---|---|
| B1 | **Privacy policy URL** | The backend serves the policy at `https://<API_HOST>/privacy` (HTML, language by `Accept-Language`) and the JSON at `https://<API_HOST>/api/v1/privacy`. This works **only when the backend is deployed**; no deployment exists (READINESS_CHECKLIST sec. 1, 8). Needs a deployed host with a stable HTTPS domain (the checklist says default `onrender.com`, domain still BLOCKED-external). Play wants a URL on a stable domain that stays reachable; the policy text is DRAFT with `[TO CONFIRM]` items. |
| B2 | **Legal review of the privacy policy and terms** | Law 18-07 / ANPDP, operator identity, processors, cross-border transfer (Google Gemini, hosting), retention periods. |
| B3 | **Account-deletion web URL** | policy-checklist.md. |
| B4 | **Real API base URL** | The existing artifacts carry the dummy `https://api.bubu.invalid/api/v1`. They are NOT submittable. Rebuild. |
| B5 | **Reviewer access** | app-access.md (production disables TESTER_MODE). |
| B6 | **Backend actually deployed and safe** | Production `DEMO_OTP` unknown (critical), `TRUST_PROXY`, Supabase/Render not tested, SMS provider missing (no one can log in with a real number without it). See READINESS_CHECKLIST sec. 1-3. |
| B7 | **Device test** | No install/login test on any phone exists. Run `design/status/android_device_test_plan.md` before even an internal release. |
| B8 | **Foreground-service/mesh decision** | permissions-declarations.md sec. 2. |

## 1. Play App Signing
1. Play Console > Create app (twice: BUBU = `dz.bubu.passenger`, BUBU Driver = `dz.bubu.driver`). The package name can never change afterwards.
2. In each app: Setup > App signing: **enrol in Play App Signing** (default for new apps with an AAB). Upload the first AAB signed with the **existing upload keystore** of that app. Two upload keystores exist (one per app, PKCS12, outside git, per FINAL_REPORT sec. 5). Their location, passwords and the encrypted backup are in the **private package** that the owner holds. This repo contains no password and none must ever be written here.
3. After the first upload, Play re-signs with its own app key; the keystore you hold becomes the *upload* key. Keep the backup in two places; if lost, recovery needs a Play support upload-key reset.
4. Verify the upload certificate SHA-256 matches FINAL_REPORT sec. 3 (passenger `19a05a02...`, driver `6eca8abb...`, truncated there; full values come from `apksigner verify --print-certs`). Register the Play app-signing SHA-256 later if you add Firebase/Google Sign-In/Maps restrictions.

## 2. Versioning rules (from `build.gradle.kts`)
- Both flavors share `versionCode` and `versionName` in `defaultConfig`. **Every Play upload needs a strictly higher `versionCode`** (+1 each upload, per app). Current: 2 / `1.1.0-beta1`. The next upload is therefore at least 3 (Play rejects a repeat of 2 only if 2 was already uploaded to that app; a never-uploaded app can take 2, but taking the next number is safer if a rejected upload may have consumed it).
- `versionName` is user-visible: bump for each user-visible release (`1.1.0-beta2`, `1.1.0`, ...). Update "What's new" in the listing accordingly.
- Do not reuse a versionCode across tracks; one counter per app.

## 3. Build the AAB (from `kherja-native/android`; keystore props file OUTSIDE the repo)
```
./gradlew bundlePassengerRelease bundleDriverRelease \
  -Pkherja.api.base.url.release=https://<REAL_API_HOST>/api/v1 \
  -PbubuKeystoreProps=<ABS_PATH_TO_PRIVATE>/keystore.properties \
  [-Pbubu.allowMissingFirebase=true]
```
- `<REAL_API_HOST>` must be HTTPS (cleartext is disabled in release). The release task fails fast if the URL is blank. Do **not** use the dummy `api.bubu.invalid`.
- `-Pbubu.allowMissingFirebase=true` builds without push (the beta way). For a build with push, place `app/google-services.json` (see 6) and drop the flag.
- Outputs under `android/app/build/outputs/bundle/{passengerRelease,driverRelease}/`. Record SHA-256 of each AAB. Never commit the AAB or keystore props.
- Check: `aapt2 dump badging`/`permissions` on an APK from the same build (re-confirm the permission lists after any removal of READ_MEDIA_IMAGES/mesh), and run the Android Studio "Lint" release check.

## 4. Tracks (order)
1. **Internal testing** (up to 100 testers, no review wait): upload AAB, add testers' Google accounts, install via the opt-in link, run the device test plan (B7).
2. **Closed testing**: for a new personal developer account Google may require a closed test with a minimum number of testers for a minimum number of days before you can apply for production access. **Do not rely on any number from this document: check Play's current help page ("Testing requirements for new personal developer accounts") and your Console's Production page.** Organisation accounts may not have this rule: verify.
3. **Production**: only after: B1-B8 done, all "App content" sections complete (data safety, content rating, target audience, app access, ads, news, government, financial, health), store listing + assets, staged rollout (start low, e.g. 10-20%).
4. Open testing is optional.

## 5. Pre-launch report
After each upload to a testing track, open Release > Testing > Pre-launch report. It runs the app on Google's test devices (crawler): it will hit the login screen and stop, because its robot has no OTP. Fix: provide the **App access** credentials (app-access.md; tester OTP on staging) in Console > App content > App access so the crawler can log in; review crashes, ANRs, accessibility and security warnings and the permissions list. The report is not a substitute for the device test plan.

## 6. Firebase / push
- `google-services.json` is required for FCM, per app (two Firebase Android apps: `dz.bubu.passenger`, `dz.bubu.driver`), placed at `android/app/google-services.json` (git-ignored). Without it the build only works with `-Pbubu.allowMissingFirebase=true` and **push does not work**; the store text therefore does not promise notifications.
- The backend also needs the FCM credentials (`test-push.js` passed only against a local fake): BLOCKED-external.
- Google Maps key: not set; the app shows a drawn map placeholder. Do not advertise live maps.

## 7. Store listing + assets to upload (this folder)
| Console field | File |
|---|---|
| App name / short / full description per language | `store-listing/<app>_<lang>.md` |
| App icon 512x512 | `assets/icon-512-passenger.png`, `assets/icon-512-driver.png` |
| Feature graphic 1024x500 | `assets/feature-graphics/<app>_<lang>_feature-graphic-1024x500.png` |
| Phone screenshots (2-8) | `assets/screenshots/<app>/<lang>/NN_*.png` (replace with device screenshots; assets/README.md) |
| Category, tags, contact, privacy URL | listing files + B1 |
| Data safety, permissions, content rating, target audience, app access | the matching `.md` files |

## 8. Final pre-submit checks
- [ ] `python3 design/play-store/check_listing_limits.py` passes.
- [ ] AAB built with the real HTTPS URL; `versionCode` greater than any earlier upload.
- [ ] Upload key = the enrolled keystore; Play App Signing on.
- [ ] Permissions list = `permissions-declarations.md` (READ_MEDIA_IMAGES removed or justified; mesh decided).
- [ ] Privacy policy live, reviewed, same text as the Data safety answers.
- [ ] Reviewer login works against the target backend.
- [ ] Screenshots are from a real device (or the owner accepts the renders for an internal track).
- [ ] A person signed off the 18+ target audience and the "no guarantee / beta" wording.
