# Google Play policy checklist (draft reading, owner to verify against the current Play policy text)

I did not fetch Play's live policy pages; items marked "reading to confirm" are my interpretation. Re-read the current policy before submitting.

| Area | Status for BUBU / BUBU Driver | Action |
|---|---|---|
| **User Data / privacy policy URL** | Required for both apps (they handle personal and sensitive data: location, phone number, documents). A draft exists (`backend/legal/privacy.{en,ar,fr}.md`, version 2026-12-06-draft2) with `[TO CONFIRM]` placeholders (operator identity, hosting region, processors, retention, privacy email). The backend serves it at `GET /privacy` **only once deployed**; nothing is deployed | **BLOCKER B1**: deploy, get a stable public HTTPS URL, legal review, put the URL in the Console and inside the app (the app already shows the policy in Privacy & security) |
| Policy content must match Data safety | Form draft in `data-safety.md` | Reconcile every NEEDS-OWNER-CONFIRMATION line |
| Prominent disclosure + consent | Passenger voice (microphone) and AI consent are explicit screens; location uses the system prompt only (foreground) | Verify on device that the AI consent screen appears before any AI call (code-only today) |
| **Account deletion (in-app)** | Present in both apps (OTP re-check, `DELETE /users/me`); driver reaches it through Settings > Privacy & security | Verify on a device |
| **Account deletion (web URL)** | **Missing.** Play requires a link to a page where users can ask to delete their account and data without opening the app | **BLOCKER B2**: publish a page (can be a section of the privacy site) with the steps and a contact/form; the server has `POST /users/me/data-requests` (authenticated) but no public unauthenticated form. Say what is deleted vs retained (financial records anonymised) |
| Data export | API only | Optional for Play; mention support contact in the privacy page |
| **Location policy** | Foreground location only (no background permission). Collected only for the feature (pickup, SOS, driver availability) | Disclose in Data safety + policy; no background form needed (permissions-declarations.md) |
| **Foreground service types** | connectedDevice (mesh relay) | Declaration + video, or remove the service (permissions-declarations.md sec. 2-3) |
| **Photo/video permissions** | `READ_MEDIA_IMAGES` is declared but the code uses the system picker/camera intent | Remove the permission (cleaner than defending it) |
| **SMS / Call Log** | Not requested. SMS and dialer only via intents | Nothing to declare |
| **SOS / emergency features** | The app says in-app: "does not replace official emergency services (14 / 17 / 1548)". SMS to contacts is composed in the user's own SMS app; server SMS provider is not configured (`SMS_NOT_CONFIGURED`), so BUBU does not send SMS itself today. Listing says the same | Keep the disclaimer in the listing (done), do not call it "24/7 monitoring" (no staffed response process exists: READINESS_CHECKLIST sec. 8). Emergency-services-related apps have extra Play expectations: reading to confirm |
| **Payments policy** | Ride/delivery fares are paid to the driver in the real world; commission settlement is outside the app with a manual proof. Reading to confirm: Play Billing is required for digital goods/services unlocked in the app; payment for physical goods and real-world services is exempt, so Play Billing is **not required** here. No subscription, no digital content, no in-app currency | Confirm against the current Payments policy page before submission; if a digital wallet/top-up is ever added, re-evaluate |
| Financial services declaration | No loans, banking, crypto, wallets (the repo says there is no wallet; commission is a ledger) | Answer "none" |
| Real-money gambling / games | N/A | - |
| Ads | None (no ad SDK) | Declare "no ads" |
| News / health / COVID / government | N/A | - |
| Families / children | Not for children (target-audience.md) | - |
| User-generated content | No public UGC; ratings and support tickets are private. AI replies are generated content | Reading to confirm: AI-generated-content policy asks for in-app reporting/flagging of offensive AI output. The app has Support tickets but no per-message "report" button: **NEEDS-OWNER-CONFIRMATION** whether to add one |
| Impersonation / misleading claims | Store text, graphics and screenshots avoid unverified claims; screenshots are UI renders with fictional data (assets/README.md) | Replace with device screenshots before final submission |
| Target API level | targetSdk 34 | Check the current requirement (permissions-declarations.md) |
| Permissions & APIs: restricted | None of the SMS/call log/all-files/accessibility/VPN/background-location groups are used | - |
| Transport-specific | Ride-hailing may require a local operating licence/legal entity (Algeria): the policy draft lists company/licences as a legal task. Play does not check this itself but the developer account needs real contact and, for organisations, D-U-N-S | Business/legal owner |
| Developer account | New personal accounts may be subject to extra testing requirements before production access (release-checklist.md) | Verify on Play's help page |
| Content ratings / Data safety / App access / Ads / Target audience / News | All sections of "App content" must be completed | content-rating.md, data-safety.md, app-access.md, target-audience.md |
