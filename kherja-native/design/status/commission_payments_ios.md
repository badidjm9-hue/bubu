# Commission payments V2 (driver, iOS): status

Contract: `design/COMMISSION_PAYMENTS_V2.md` + `backend/openapi.yaml`. Scope: driver app, manual Flexy / BaridiMob + proof.
Everything below was checked ONLY with `swiftc -parse`, `ios/LinuxTests/run.sh` (493 pass, was 345), `verify-project.py`, `check_ios_assets.py`.
**NOT VERIFIED: no Xcode compile of any new or edited SwiftUI / UIKit / APIClient code, no simulator, no device, no live backend.**

## What changed

Pure Swift (compiled and tested on Linux, `ios/LinuxTests/CommissionTests.swift`, 148 new checks):
- `Models/CommissionPaymentV2.swift`: lenient JSON models (instructions, payment incl. `needs_info` fields, thread, receipt, policy), `CommissionStatus` (unknown status = neutral "in progress", never final), `bubuNumber/bubuString` helpers moved here from DriverCommission.swift. `CommissionPayment` moved here and extended.
- `Services/CommissionPaymentLogic.swift`: amount validation (whole DZD, Arabic digits accepted, overpay refused with "at most X"), reference rule (4-40 `[A-Za-z0-9 ._/-]`, 3 alnum), proof check (magic-byte sniff jpeg/png/webp/pdf, 10 MiB), error mapping of the section 3.2 table (`details.reason`) to message keys, idempotency (`CommissionAttempt`: same key on retry after transport/5xx/429, new key after edit/definitive refusal/success), multipart builder, status timeline, Algiers `_local` display (shown as written, not converted), review age + SLA, notification types -> deep link + icon, rejection code labels.
- `Services/CommissionDraftStore.swift`: offline DRAFT (fields in UserDefaults, proof file in Application Support). Never queued, never reported as sent, no idempotency key stored.
- `Services/DeepLink.swift`: new `driverCommission(paymentId:settlementId:pay:)` (`bubudriver://commission?payment=&settlement=&pay=1`, ids sanitised, driver scheme only).

App code (NOT compiled by Xcode):
- `Views/Driver/DriverCommissionPaymentViews.swift` (new): pay flow in 2 steps (instructions with holder / number / RIP + copy buttons, prominent per-settlement reference code, 4-step how-it-works; then amount pre-filled with `payable_dzd`, required receipt number, proof via PhotosPicker / camera / Files incl. PDF, HEIC converted to JPEG), payment detail (timeline, age while under review, NEEDS_INFO as ACTION REQUIRED with the staff question and reply form -> `POST .../respond`, rejected + reason + "pay again", approved + receipt button, thread), receipt screen.
- `ViewModels/CommissionPaymentViewModel.swift` (new): wires the pure logic to the API. Offline submit = local draft + "Saved on this phone, NOT sent" state; success is shown only after a 201.
- `Views/Driver/DriverCommissionViews.swift`: old pay view removed (replaced), ACTION REQUIRED card on dashboard and on the blocked screen, blocked/overdue screen has the 3 steps, partial payments in settlement history ("Paid X of Y") and detail (+ reference code copy, payment rows open the status screen), `CommissionRoute` now has `.pay(String?)` and `.payment(String)`, reload after a pushed screen closes.
- `Services/APIClient.swift`: `submitCommissionPayment` now uses the pure multipart builder via new `sendMultipart`; added `respondToCommissionPayment`; 429 reads `details.retry_after_sec` too. `APIClientDriver.swift`: `payment-instructions`, payment detail, receipt.
- `Models/DriverCommission.swift`: settlement gains `reference_code`, `payable_dzd`, `_local` fields; summary gains `policy`, `needs_info_count`.
- Notifications: all `commission_*` types get an icon and open the payment / pay screen (driver app only; passenger ignores). `DriverDashboardView` opens it in a sheet. A notification never pays or approves.
- `Localizable.xcstrings`: 125 new keys + `driver.commission.reference` reworded (the receipt number is now required), en/ar/fr. A Linux test checks every dynamically built key exists in all 3 languages.
- `Info.plist` / `Info-Driver.plist`: added `NSCameraUsageDescription` (was missing although `CameraPicker` already existed: it would have crashed on camera use).
- `project.pbxproj`: 5 new files added to BOTH targets (repo convention); `verify-project.py` passes.

## NOT VERIFIED / known gaps
- No Xcode compile of: the new views, the view model, the APIClient edits, DriverDashboardView / SupportViews / PassengerHomeView edits. Expect a possible second layer of compile errors (argument order was re-checked by hand against the declarations of BubuButton, BubuTextField, BubuNoticeBanner, BubuChip, GlassListRow, TimelineStep, EmptyState, ErrorState).
- No simulator / device: layout, RTL rendering, Dynamic Type, VoiceOver order, PhotosPicker / camera / Files import, HEIC to JPEG conversion, clipboard, sheet from deep link, Reduce Motion (no custom animation was added) were never seen.
- No live backend: JSON decoding was tested against the contract examples only; multipart field names (`method`, `amount_dzd`, `reference`, `proof`, `message`) follow the contract text.
- Parity with the Android build was not compared (not visible from here); only the contract was followed.
- Settlement receipt (`GET .../settlements/:id/receipt`) is not built (payment receipt only).
- The idempotency key lives in the view model of the pay screen: leaving the screen and coming back starts a new attempt (a restored draft is a new attempt).
- Policy numbers on screen (e.g. review SLA 24 h) use the contract defaults in the age notice; `policy` is decoded but not yet fed into that check.
- Camera permission string is English only (InfoPlist.xcstrings not extended).
- Push tap routing (outside the in-app notifications list) is untouched: `PushNotifications.swift` has no deep-link handling today.
