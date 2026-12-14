# BUBU Android QA (free, automated)

Runs on **GitHub Actions, standard Ubuntu runners** (free: the repository is public) with the **Android Emulator** and the
open-source **Maestro** CLI. No device cloud, no Maestro Cloud, no secrets, nothing is deployed. If a step ever needs a paid
feature, stop and say so instead of working around it.

## What it does (`.github/workflows/android-qa.yml`)
1. **build** – builds the passenger + driver *debug* APKs twice: pointed at the local test backend (`http://10.0.2.2:8080`, used by the
   emulator) and pointed at staging (for installing on a real phone). Both are uploaded as artifacts.
2. **unit-tests** – runs the existing `testPassengerDebugUnitTest` and `testDriverDebugUnitTest` (this includes the Paparazzi screenshot
   checks of the Compose screens, which are already a visual-regression suite for individual screens).
3. **ui-tests** – boots an API 34 emulator (KVM accelerated), starts the **real BUBU backend** from this repo on the runner with an empty
   throw-away database, installs both apps, runs every Maestro flow, records screenshots, logcat and (for failures) video.
   It then writes a PASS/FAIL table, a list of failures to triage, and a visual-regression comparison.

Triggers: a push to any `qa/**` branch, or *Run workflow* with an optional list of flows.

## Test data (nothing invented)
* The backend is the repository's own code (`kherja-native/backend/server`), started by `qa/scripts/start_backend.sh`.
* Accounts: the four **fictional tester accounts** the repo already seeds (`seed-testers.js`, phones `+213555010001..04`), and new accounts
  created during the run. SMS delivery is not tested: `DEMO_OTP=true` makes the code `1234` (the server refuses this flag in production),
  testers use `TESTER_OTP`. The database lives in `qa/report/backend/` and is deleted with the runner.
* The driver side of negotiation / acceptance is played by `qa/scripts/driver_actor.js`, which calls the real API as the tester driver.
  It is checked locally by `qa/scripts/selftest_backend.sh` (no emulator needed).

## Flows (`qa/maestro/flows`)
| Flow | Checks |
|---|---|
| 01_launch_language | launch, splash, language chooser, intro pages, sign-in screen |
| 02_login_tester_home | login with a tester account, permission screens, passenger home |
| 03_register_new_user | registration with a new phone number, code, passenger home |
| 04_destination_selection | "Where to?", typed destination, ride choice |
| 05_ride_request_cancel | request, searching, cancel |
| 06_negotiation_counter_offer | driver counter-offer (via API), passenger accepts the new fare |
| 07_driver_accepts_request | driver accepts (via API), passenger sees the driver |
| 08_locale_smoke | the first-run path in **en / fr / ar** (Arabic = RTL) |
| 09_driver_app_launch | driver app launch, splash, language chooser |

Selectors are the app's **real string resources**, generated per language by `qa/scripts/gen_strings.py` from `qa/keys/keys.txt`.
A key missing in a language is reported as a failure of the generator. Add keys there, not hard-coded text in flows.

## Reading the result
Open the run → *Summary* (PASS/FAIL per flow) and download the artifacts: `bubu-qa-report` (summary.md, bugs.md, results.json, junit,
logs, logcat, videos of failures, screenshots per flow), `bubu-qa-screenshots` (flat PNGs for visual baselines),
`bubu-debug-apks-staging` (install on a phone) and `bubu-debug-apks-emulator`.
A flow is **PASS only when Maestro exited 0**; **FAIL** otherwise; **NOT RUN** if it left no status. `bugs.md` lists only what a failing
run actually printed: it can be an app bug, a wrong selector, or an environment problem, so look at the screenshot/video first.

## Known limits (be honest about them)
* The flows were written from the app's string resources and code **without a first emulator run**; expect the first runs to fail on
  selectors (for example the OTP boxes, the offer card). Fix the flow, not the result.
* No `testTag`s exist in the app, so selectors are visible text. A debug-only `testTagsAsResourceId` change would make them stable, but it
  touches app code and needs separate approval.
* RTL: the Arabic run proves the strings and screens are Arabic and gives screenshots; mirrored layout is judged visually / by baselines.
* Not covered: iOS, push notifications, real SMS, real maps/GPS beyond one mocked location (Algiers), the driver app's own UI flows.
* Quota: public repository = free. If it becomes private the free plan has 2,000 Linux minutes/month: check before enabling.

## Rules for this folder
Only test code lives here. Never change `main`, business logic, pricing, commissions, authentication or APIs from this branch.
