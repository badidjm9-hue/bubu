# Completing iOS through Bitrise (plan) — 2026-12-06

Nothing here has been run on Bitrise: no build was triggered, the Bitrise app configuration was NOT modified, nothing was pushed.

## What I found (read-only, via the Bitrise API)
- Your workspace has several apps for the repo `badidjm9-hue/bubu`; the iOS one used for this work is **bubu (iOS), slug `f4f1713c-0aef-45db-803c-a54cac283f38`**, stack `osx-xcode-27.2.x`, machine `g2.mac.large`. Its configuration is stored **on bitrise.io** (not in the repo) and has two workflows: `ios_simulator_build` and `archive_and_export_app`, both hard-coded to scheme/target **`KHERJA`**.
- **Every iOS build so far failed** (builds 1-6 on that app, 1-3 on app `351b7b1e…`, builds 4-7 on `3639025f…`). The one I opened (build 6, `ios_simulator_build`) died in 1 second: `xcodebuild -list` -> *"The project 'KHERJA' is not a valid property list"* — i.e. the old project file was damaged, so **no iOS source has ever been compiled by Xcode** in any of these builds.
- The v5 project file parses with two independent OpenStep/pbxproj parsers (mod-pbxproj, openstep-parser), has 0 stray `;,` settings and two native targets `BUBU` and `BUBU Driver`. That is NOT proof Xcode accepts it; `plutil -lint` + `xcodebuild -list` in the first Bitrise run are the real test.
- Because the targets were renamed, the existing Bitrise workflows (scheme `KHERJA`) would fail immediately on v5.

## What is prepared (in git, local commit)
- `kherja-native/bitrise-ios.yml`: workflows `ios_verify_project`, `ios_simulator_passenger`, `ios_simulator_driver`, `ios_simulator_all`, `archive_passenger`, `archive_driver`. No `trigger_map` (manual only). Validated with Bitrise's own validator against the app (0 errors, 0 warnings).
- `kherja-native/ios/scripts/bitrise_simulator_build.sh`: unsigned simulator build for one scheme; saves the full log, an errors-only digest (`errors-<scheme>.txt`) and the `.app` as build artifacts.

## What needs you
1. **Push the branch** (Bitrise clones from GitHub; until then it would build the old code `ca43c43`).
2. **Point the iOS Bitrise app at the new config** — either you set "bitrise.yml location" to `kherja-native/bitrise-ios.yml`, or tell me to apply it with the API (it overwrites that app's stored workflows; the old ones are shown above so they can be restored).
3. **Allow me to trigger the build** (`ios_simulator_all`). It uses Bitrise macOS minutes/credits on your plan.
4. Signed IPA (`archive_*`) additionally needs, in Bitrise: an Apple service connection / API key, a team, and App Store Connect records for `dz.bubu.passenger` and `dz.bubu.driver`. I cannot create these.

## Loop after the first build
Read `errors-BUBU.txt` / `errors-BUBU_Driver.txt` from the build artifacts (I can fetch them through the API), fix the Swift errors on Linux (syntax/logic checks only), push, re-run. The iOS agent expected type/actor-isolation errors in the new SwiftUI views on a first real compile.
