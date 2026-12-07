# Google Play Console package (BUBU passenger + BUBU Driver)

Written only from what the code does (manifests, APK badging, `design/status/*`, `backend/`). Nothing here has been submitted, uploaded or tested on a phone. Version targeted: 1.1.0-beta1 (versionCode 2), minSdk 26, targetSdk 34.

| File | What it is |
|---|---|
| `store-listing/{passenger,driver}_{en,ar,fr}.md` | title, short, full description, What's new, category/tags rationale, contact placeholders (6 files) |
| `check_listing_limits.py` | verifies title <=30, short <=80, full <=4000, What's new <=500 for every listing file |
| `data-safety.md` | draft Data safety answers per app, with V / NEEDS-OWNER-CONFIRMATION marks |
| `permissions-declarations.md` | real permission list of both APKs, justification texts, Play declarations (foreground service) and demo-video steps |
| `content-rating.md` | IARC questionnaire answers |
| `target-audience.md` | 18+ rationale |
| `policy-checklist.md` | Play policy areas and status |
| `app-access.md` | reviewer login problem and options (no credentials here) |
| `release-checklist.md` | blockers, Play App Signing, versioning, AAB command, tracks, pre-launch, Firebase |
| `assets/` | icons, feature graphics, screenshots + `assets/README.md` (screenshots are renders with fictional data) |
| `tools/` | scripts that regenerate the assets |

## Owner to-do (in order)
1. Create the Play Console account (verify identity; check the current testing requirements for new personal accounts on Play's help page) and the two apps (`dz.bubu.passenger`, `dz.bubu.driver`).
2. Deploy the backend on a stable HTTPS domain; make sure production has `DEMO_OTP` off, `TESTER_MODE` off and an SMS provider. Then the privacy policy is live at `https://<API_HOST>/privacy`.
3. Legal review of the privacy policy/terms (fill every `[TO CONFIRM]`); publish an account-deletion web page.
4. Decide the reviewer-access option (`app-access.md`).
5. Provide `google-services.json` per app (if you want push) and the real API URL; rebuild both AABs; bump versionCode.
6. Decide the BLE mesh question and remove `READ_MEDIA_IMAGES` (`permissions-declarations.md`); if mesh stays, record the foreground-service demo on real phones.
7. Resolve every NEEDS-OWNER-CONFIRMATION line in `data-safety.md`, then fill the Data safety form.
8. Replace the screenshots with real-device captures; fill contact placeholders (`<SUPPORT_EMAIL>`, `<WEBSITE_URL>`, `<SUPPORT_PHONE>`, `<PRIVACY_POLICY_URL>`, `<ACCOUNT_DELETION_URL>`).
9. Run the device test plan, upload to Internal testing, check the Pre-launch report, then Closed testing, then Production (staged).
