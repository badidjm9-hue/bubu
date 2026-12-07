# App access (reviewer instructions)

Play reviewers must be able to get past login. Both apps sign in with phone number + one-time code (OTP). That is a problem on production:

## The conflict
- Reviewers cannot receive an SMS on a real number for a fresh account, and the SMS provider is **not configured yet** (`SMS_NOT_CONFIGURED`, READINESS_CHECKLIST sec. 1).
- The backend has 4 fictional tester accounts with a fixed OTP, but `TESTER_MODE` is **off by default** and, when on in `NODE_ENV=production`, the server refuses to start without an explicit `TESTER_OTP` and logs a loud warning; tester data is isolated from real users (`design/status/tester_accounts.md`). The guidance there is: do not enable it on a public production API; use a staging deployment.
- `DEMO_OTP=true` (anyone logs in with 1234) must never be on in production (CRITICAL TO CHECK per READINESS_CHECKLIST sec. 3).

## Options (owner picks one; none weakens production security)
**A. Staging-backed review build (recommended while the apps are beta).** Build the closed-test AAB against the staging API (HTTPS, separate DB, `TESTER_MODE=true`, `TESTER_OTP` set to a value only given to Play) and put the tester numbers in the Console's "App access" form. Production stays closed to testers. Risk: the track then points at staging; once reviewed, ship the production AAB with the production URL (new versionCode) and keep the review credentials only for the closed track. Never promote a staging-pointing build to Production.
**B. Dedicated reviewer account on production (needed before the public track).** Add a small, audited server feature (not present today, needs code and tests, **not built here**): a reviewer phone number and a static reviewer OTP, stored in server env (`REVIEWER_PHONE`, `REVIEWER_OTP`, Render secret, never in the repo), valid only for that one row flagged `is_tester=1`, rotated after each review, excluded from money/reports and isolated from real users exactly like the tester accounts (reuse the `is_tester` isolation rules and `TESTER_NO_PAYOUTS`). The code must also keep refusing every other phone. Until that exists, option A is the honest route.
**C. Real SMS.** Once the SMS gateway is live a reviewer would need a number you control and a way to read the code to them. The Console form has no live channel for that, so do not rely on it.

## What to type in the Console form (App access: "All or some functionality is restricted")
Provide, per app, step-by-step text. Template (fill `<...>`):
1. Install BUBU (passenger) / BUBU Driver. Choose a language on first launch.
2. Enter the phone number: see `design/status/tester_accounts.md` for the test numbers and the OTP (do not copy them into any public text; paste into the Console form only). Passenger uses the passenger numbers; Driver uses the driver numbers (the tester driver is pre-approved, offline at start, with a test car and approved documents).
3. Enter the 4-digit OTP, accept the privacy consent, finish the profile.
4. Passenger: Home > Where to? > pick a place > Request. Driver: Home > Go online. A passenger/driver pair of testers sees each other only (tester isolation).
5. To exercise the women-driver option use the female passenger and female driver numbers listed there.
6. Account deletion: Settings > Privacy & security > Delete account (the OTP is the same).
7. Features that cannot be reviewed without real infrastructure: SMS delivery, push, BUBU AI (needs a Gemini key on the server), payments (manual), maps (no key). Say so in "Instructions" so the reviewer is not surprised.

The tester numbers and OTP live ONLY in `design/status/tester_accounts.md` (fictional test data, but do not mirror them elsewhere). No credentials are written in this folder.
