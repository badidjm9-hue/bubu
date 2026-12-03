# iOS (Passenger + Driver) re-based on the Google Stitch designs

Branch redesign/bubu-premium, project ios/KHERJA.xcodeproj. **Every visual item below is NOT VERIFIED (needs macOS).**
There is no Xcode/SwiftUI on this machine; nothing was compiled or rendered.

## What WAS verified (and what was not)
- `swiftc -parse` (SYNTAX ONLY: no type-check, no SwiftUI) PASS on all 83 Swift files.
- `ios/scripts/verify-project.py`: ALL CHECKS PASS (pbxproj balanced, every Swift file referenced and in Sources, fonts in Resources, plist ok).
- `design/tools/check_ios_assets.py` (updated for MS_* names through BubuSymbolAlias): PASS. Every icon/illustration name resolves to an imageset; every `L("key")` has en/ar/fr.
- Info.plist (plistlib) and Localizable.xcstrings (json) load. `UIAppFonts` = 16 TTFs (added Instrument Sans x4, Red Hat Mono x2).
- `xcodebuild`: **BLOCKED**. `xcodebuild: command not found` (Linux). No build was run; do not read this report as "it builds".
- NOT verified: type-checking, SwiftUI API availability, layout and pixel match vs Stitch, RTL rendering, Dynamic Type, Reduce Motion at runtime, font loading, MapKit builders, all network wiring against a live server.

## Buckets (exact IDs)
- **implemented-unverified:** P01, P02, P03, P04, P05, P06, P07, P08, P09, P10, P11, P12, P13, P14, P15, P16, P17, P18, P19, P20, P21, P22, P23, P24, P25, P26, P27, P28, P29, P30, P31, P32, P33, P34, P35, P36, P37, P38, P39, P40, P41, P42, P43, P44, P45, P46, P47, P48, P49, P50, P51, P52, P53, P54, P55, P56, P57, P58, P59, P60, P61, P62, P63, P64, P65, D01, D02, D03, D04, D05, D06, D07, D08, D09, D10, D11, D14, D15, D16, D17, D18, D19, D20, D21, D22, D23, D24, D25, D26, D27, D28, D29, D30, D31, D32, D33, D34, D35, D36, D37, D38, D39, D40, D42, D43, D44, D45, D46, D47, D48, D49, D50, D51, D52, D53, D54, D55, D56, D57, D58, D59, D60, D61, D62, D63, D64, D66, D67, D68, D69, D70, D71, D72, D73, D74, D76, X01, X02, X03, X04, X05, X06
- **missing:** D41, D65, D75
- **blocked:** D12, D13, DEFERRED

## Design system (ios/KHERJA/Design)
Re-skinned to Stitch metrics, twin of android ui/glass: solid blue/burgundy pill buttons (shadow 0 10 24 .30, no gradient); cards radius 24, white@90 %, 1 px white border, blue shadow `0 12 28 .12`; floating pill tab bar white@95 % with FILLED active symbol; 44 pt search pill + tune button; greeting header (pt24/pb16, bell dot, 44 avatar); BubuAiEntryCard / BubuServiceShortcut / BubuServiceCard / BubuHeroCard; driver header (navyDeep -> blueDeep -> BUBU blue, frosted earnings card); BubuBlueCard, BubuPanel, BubuChip, BubuMapSheet, BubuUploadZone, BubuAmountStepper.
Icons: `BubuIcon(name, filled:)` resolves legacy names through `BubuSymbolAlias` to `MS_<Pascal>` / `MS_<Pascal>Fill`, falls back to the old BubuIc_ asset, then a neutral dot.
Fonts: Instrument Sans (display) / Plus Jakarta Sans (body) / Red Hat Mono (mono) / Cairo (Arabic); PostScript names read from the TTF name tables.
Tab bars: Passenger Home - My Trips - Deliveries - Profile; Driver Home - My Trips - Earnings - Profile.
Deviation: token `letterSpacing` is NOT applied (SwiftUI `tracking` is Text-only; the modifier is generic).

## Behaviour kept / wired
- Multi-driver negotiation (backend live): passenger gets one card per driver with Accept (only when last_actor == driver) / Counter / Reject, 2.5 s polling, `expected_version`, 409/410 shown as "offer closed"; accept builds the trip from the response ride. Driver: POST /rides/:id/driver-offers (no fare = agree as-is), counter / accept (agree) / reject, polling GET /driver-offers/mine, trip adopted when the thread becomes `accepted`. The old RideOffer flow stays as fallback. Files: Models/DriverOffer.swift, Services/APIClientNegotiation.swift, PassengerViewModel + DriverViewModel.
- Commission: GET /drivers/commission, /settlements(+/:id), multipart proof POST. A blocked driver (403 COMMISSION_OVERDUE or queue `commission_blocked`) sees the overdue banner + Pay CTA on requests, request detail, deliveries; offer/accept buttons are disabled meanwhile.
- Server pricing: food delivery fee from POST /food-orders/estimate (APIClientDriver.estimateFoodDelivery, FoodOrderViewModel.refreshEstimate, debounced), never client-computed.
- PIN-only confirmation for parcel / goods / food (no QR anywhere); cash ride payment confirmation; no passenger wallet backend -> honest explainer (P55).
- Driver queue: parcel/goods accept (`acceptQueuedDelivery`), food accept / picked-up (`acceptFood`, `markPickedUp`).
- Reduce Motion: BubuPressStyle, shimmer, search pulse, tab bar and dialogs gate on `BubuMotion.animationsEnabled`; no new animation was added. Motion work waits for visual review.
- No generic/stock imagery: only `BubuIll_Photo*` and the existing soft-3D assets; nothing invented for frames without art.

## Per-screen status
### Passenger P01-P65
| ID | Name | Stitch reference | Implemented (where) | Wired to VM | swiftc -parse | Visual | Notes | Bucket |
|---|---|---|---|---|---|---|---|---|
| P01 | Splash | extrapolated: closest = p13 | SplashIntroView (logo phase) | yes | PASS | NOT VERIFIED (needs macOS) | - | implemented-unverified |
| P02 | Welcome animation | none (legacy video splash, NOT re-based) | SplashVideoPlayer | yes | PASS | NOT VERIFIED (needs macOS) | legacy, not restyled | implemented-unverified |
| P03 | Welcome intro | extrapolated: closest = p05 | OnboardingContent .welcome | yes | PASS | NOT VERIFIED (needs macOS) | - | implemented-unverified |
| P04 | Onboarding rides | extrapolated: closest = p05 | OnboardingContent page 0 | yes | PASS | NOT VERIFIED (needs macOS) | - | implemented-unverified |
| P05 | Onboarding delivery | p05 | OnboardingContent page 1 | yes | PASS | NOT VERIFIED (needs macOS) | - | implemented-unverified |
| P06 | Onboarding parcels | p06 | OnboardingContent page 2 | yes | PASS | NOT VERIFIED (needs macOS) | - | implemented-unverified |
| P07 | Language | p07 | OnboardingContent .language | yes | PASS | NOT VERIFIED (needs macOS) | - | implemented-unverified |
| P08 | Login | p08 | PhoneEntryView | yes | PASS | NOT VERIFIED (needs macOS) | - | implemented-unverified |
| P09 | Registration | extrapolated: closest = p08 | CreateAccountView | yes | PASS | NOT VERIFIED (needs macOS) | - | implemented-unverified |
| P10 | OTP | p10 | OTPVerificationView/OTPBoxes | yes | PASS | NOT VERIFIED (needs macOS) | - | implemented-unverified |
| P11 | Profile creation | extrapolated: closest = p59 | ProfileSetupView | yes | PASS | NOT VERIFIED (needs macOS) | - | implemented-unverified |
| P12 | Permissions | extrapolated: closest = p07 | OnboardingContent .permissions | yes | PASS | NOT VERIFIED (needs macOS) | - | implemented-unverified |
| P13 | Home | p13 | PassengerHomeContent/PassengerHomeView (re-based on Stitch this pass) | yes | PASS | NOT VERIFIED (needs macOS) | AI card opens BUBU chat; delivery per-km price hidden until real rate wired | implemented-unverified |
| P14 | All services | extrapolated: closest = p52 | AllServicesView | yes | PASS | NOT VERIFIED (needs macOS) | - | implemented-unverified |
| P15 | Service selection | extrapolated: closest = p20 | BookRideContent .vehicle | yes | PASS | NOT VERIFIED (needs macOS) | - | implemented-unverified |
| P16 | Pickup | extrapolated: closest = p20 | BookRideContent .route | yes | PASS | NOT VERIFIED (needs macOS) | - | implemented-unverified |
| P17 | Destination | extrapolated: closest = p20 | BookRideContent .route | yes | PASS | NOT VERIFIED (needs macOS) | - | implemented-unverified |
| P18 | Route preview | p20 (map part) | RoutePreviewCard (MapKit, straight polyline) | yes | PASS | NOT VERIFIED (needs macOS) | - | implemented-unverified |
| P19 | Vehicle selection | p20 | BookRideContent .vehicle | yes | PASS | NOT VERIFIED (needs macOS) | - | implemented-unverified |
| P20 | Fare proposal | p20 | BookRideContent .fare (Stitch stepper this pass; step card, not the map+sheet layout) | yes | PASS | NOT VERIFIED (needs macOS) | layout deviation | implemented-unverified |
| P21 | Searching | extrapolated: closest = p20 | FindingDriverContent .searching | yes | PASS | NOT VERIFIED (needs macOS) | - | implemented-unverified |
| P22 | Driver offers (multi-driver) | extrapolated: closest = d26 | DriverThreadCard/DriverThreadsContent: one card per driver, Accept/Counter/Reject, 2.5 s poll | yes | PASS | NOT VERIFIED (needs macOS) | live endpoints /rides/:id/driver-offers, /driver-offers/:id/* | implemented-unverified |
| P23 | Counter-offer response | extrapolated: closest = d26 | DriverThreadCard counter stepper | yes | PASS | NOT VERIFIED (needs macOS) | - | implemented-unverified |
| P24 | Driver found | extrapolated: closest = p28 | DriverFoundContent | yes | PASS | NOT VERIFIED (needs macOS) | - | implemented-unverified |
| P25 | Driver approaching | extrapolated: closest = p13 | ActiveTripContent | yes | PASS | NOT VERIFIED (needs macOS) | - | implemented-unverified |
| P26 | Driver arrived | extrapolated: closest = p13 | ActiveTripContent | yes | PASS | NOT VERIFIED (needs macOS) | - | implemented-unverified |
| P27 | Trip in progress | extrapolated: closest = p13 | ActiveTripContent | yes | PASS | NOT VERIFIED (needs macOS) | - | implemented-unverified |
| P28 | Ride completed + cash | p28 | ActiveTripContent .payment | yes | PASS | NOT VERIFIED (needs macOS) | - | implemented-unverified |
| P29 | Rating | p29 | ActiveTripContent .rating | yes | PASS | NOT VERIFIED (needs macOS) | - | implemented-unverified |
| P30 | Receipt | p30 | ReceiptContent | yes | PASS | NOT VERIFIED (needs macOS) | - | implemented-unverified |
| P31 | Cancel ride | extrapolated: closest = p64 (dialog) | bubuDialog in FindingDriver/ActiveTrip | yes | PASS | NOT VERIFIED (needs macOS) | no cancel-reason picker (repository has no reason param) | implemented-unverified |
| P32 | Delivery home | p32 | DeliveryHomeView | yes | PASS | NOT VERIFIED (needs macOS) | - | implemented-unverified |
| P33 | Food list | extrapolated: closest = p32 | RestaurantsView | yes | PASS | NOT VERIFIED (needs macOS) | - | implemented-unverified |
| P34 | Goods form | extrapolated: closest = p32 | GoodsFormContent | yes | PASS | NOT VERIFIED (needs macOS) | - | implemented-unverified |
| P35 | Goods address | extrapolated: closest = p32 | GoodsFormContent | yes | PASS | NOT VERIFIED (needs macOS) | - | implemented-unverified |
| P36 | Goods fare (server priced) | extrapolated: closest = p20 | GoodsFormContent | yes | PASS | NOT VERIFIED (needs macOS) | - | implemented-unverified |
| P37 | Delivery PIN confirmation | extrapolated: closest = d49 | GoodsDeliveryPINView | yes | PASS | NOT VERIFIED (needs macOS) | - | implemented-unverified |
| P38 | Delivery tracking | extrapolated: closest = p28 | DeliveryTrackingView / FoodOrderTrackingView | yes | PASS | NOT VERIFIED (needs macOS) | - | implemented-unverified |
| P39 | Delivery completed | extrapolated: closest = p28 | DeliveryTrackingView | yes | PASS | NOT VERIFIED (needs macOS) | - | implemented-unverified |
| P40 | Parcel home | p40 | ParcelHomeView | yes | PASS | NOT VERIFIED (needs macOS) | - | implemented-unverified |
| P41 | Parcel: pickup | extrapolated: closest = p40 | ParcelBookingContent | yes | PASS | NOT VERIFIED (needs macOS) | - | implemented-unverified |
| P42 | Parcel: recipient | extrapolated: closest = p40 | ParcelBookingContent | yes | PASS | NOT VERIFIED (needs macOS) | - | implemented-unverified |
| P43 | Parcel: size | extrapolated: closest = p40 | ParcelBookingContent | yes | PASS | NOT VERIFIED (needs macOS) | - | implemented-unverified |
| P44 | Parcel: price (server) | extrapolated: closest = p40 | ParcelBookingContent | yes | PASS | NOT VERIFIED (needs macOS) | - | implemented-unverified |
| P45 | Parcel: confirm | extrapolated: closest = p40 | ParcelBookingContent | yes | PASS | NOT VERIFIED (needs macOS) | - | implemented-unverified |
| P46 | Parcel tracking | extrapolated: closest = p40 | ParcelTrackingContent | yes | PASS | NOT VERIFIED (needs macOS) | - | implemented-unverified |
| P47 | Parcel PIN | extrapolated: closest = d49 | ParcelTrackingContent | yes | PASS | NOT VERIFIED (needs macOS) | - | implemented-unverified |
| P48 | Parcel completed | extrapolated: closest = p28 | ParcelTrackingContent | yes | PASS | NOT VERIFIED (needs macOS) | - | implemented-unverified |
| P49 | My trips | p49 | MyTripsContent | yes | PASS | NOT VERIFIED (needs macOS) | - | implemented-unverified |
| P50 | Trip details | extrapolated: closest = p49 | TripDetailsView | yes | PASS | NOT VERIFIED (needs macOS) | - | implemented-unverified |
| P51 | My deliveries | extrapolated: closest = p49 | MyDeliveriesContent | yes | PASS | NOT VERIFIED (needs macOS) | - | implemented-unverified |
| P52 | Delivery details / services hub | p52 | DeliveryDetailsView + AllServicesView | yes | PASS | NOT VERIFIED (needs macOS) | - | implemented-unverified |
| P53 | My parcels | extrapolated: closest = p49 | MyDeliveriesContent segment | yes | PASS | NOT VERIFIED (needs macOS) | - | implemented-unverified |
| P54 | Parcel details | extrapolated: closest = p52 | ParcelDetailsView | yes | PASS | NOT VERIFIED (needs macOS) | - | implemented-unverified |
| P55 | Wallet | p55 | WalletContent: real /payments list; no balance/top-up (no passenger wallet backend), honest explainer | yes | PASS | NOT VERIFIED (needs macOS) | honest explainer, not the Stitch balance card | implemented-unverified |
| P56 | Payment methods / details | extrapolated: closest = p55 | PaymentMethodsView + ReceiptView | yes | PASS | NOT VERIFIED (needs macOS) | - | implemented-unverified |
| P57 | Notifications | extrapolated: closest = p62 | NotificationsView | yes | PASS | NOT VERIFIED (needs macOS) | - | implemented-unverified |
| P58 | Profile | p58 | ProfileContent | yes | PASS | NOT VERIFIED (needs macOS) | - | implemented-unverified |
| P59 | Edit profile / saved addresses | p59 | EditProfileView | yes | PASS | NOT VERIFIED (needs macOS) | - | implemented-unverified |
| P60 | Saved locations | p59 | SavedPlacesView | yes | PASS | NOT VERIFIED (needs macOS) | - | implemented-unverified |
| P61 | Help & support | p62 | SupportView | yes | PASS | NOT VERIFIED (needs macOS) | - | implemented-unverified |
| P62 | Settings | p62 | SettingsView | yes | PASS | NOT VERIFIED (needs macOS) | - | implemented-unverified |
| P63 | Privacy & security | extrapolated: closest = p62 | PrivacySecurityView | yes | PASS | NOT VERIFIED (needs macOS) | - | implemented-unverified |
| P64 | Delete account | p64 | DeleteAccountView | yes | PASS | NOT VERIFIED (needs macOS) | - | implemented-unverified |
| P65 | Terms & privacy | extrapolated: closest = p62 | LegalDocumentView | yes | PASS | NOT VERIFIED (needs macOS) | - | implemented-unverified |

### Driver D01-D76
| ID | Name | Stitch reference | Implemented (where) | Wired to VM | swiftc -parse | Visual | Notes | Bucket |
|---|---|---|---|---|---|---|---|---|
| D01 | Splash | extrapolated: closest = p13 | shared SplashIntroView | yes | PASS | NOT VERIFIED (needs macOS) | - | implemented-unverified |
| D02 | Driver welcome / role | extrapolated: closest = p05 | DriverRoleChoiceView (rebuilt) | yes | PASS | NOT VERIFIED (needs macOS) | - | implemented-unverified |
| D03 | Registration | extrapolated: closest = d65 | DriverRegisterView (rebuilt; invented demo defaults removed) | yes | PASS | NOT VERIFIED (needs macOS) | - | implemented-unverified |
| D04 | Phone verification | p10 | shared OTPVerificationView | yes | PASS | NOT VERIFIED (needs macOS) | - | implemented-unverified |
| D05 | Personal information | extrapolated: closest = p59 | shared ProfileSetupView | yes | PASS | NOT VERIFIED (needs macOS) | - | implemented-unverified |
| D06 | Profile photo | extrapolated: closest = d07 | DriverDocumentsView (BubuDocumentRow) | yes | PASS | NOT VERIFIED (needs macOS) | row layout, not the d07 dashed zone | implemented-unverified |
| D07 | Driver license | d07 | DriverDocumentsView | yes | PASS | NOT VERIFIED (needs macOS) | single file per type in backend; d07 front+back zones not reproduced | implemented-unverified |
| D08 | Vehicle registration | d08 | DriverDocumentsView | yes | PASS | NOT VERIFIED (needs macOS) | same as D07 | implemented-unverified |
| D09 | Vehicle insurance | d09 | DriverDocumentsView | yes | PASS | NOT VERIFIED (needs macOS) | same as D07 | implemented-unverified |
| D10 | Vehicle information | extrapolated: closest = d65 | DriverRegisterView (car) | yes | PASS | NOT VERIFIED (needs macOS) | - | implemented-unverified |
| D11 | Motorcycle information | extrapolated: closest = d65 | DriverRegisterView (motorcycle) | yes | PASS | NOT VERIFIED (needs macOS) | - | implemented-unverified |
| D12 | Motorcycle documents | - | - | n/a | n/a | n/a | backend REQUIRED_DOCS is one list for car+moto | blocked |
| D13 | Motorcycle license | - | - | n/a | n/a | n/a | no separate motorcycle licence doc type in backend | blocked |
| D14 | Document review | extrapolated: closest = d15 | DriverDocumentsView + approvalBanner | yes | PASS | NOT VERIFIED (needs macOS) | - | implemented-unverified |
| D15 | Verification pending | d15 | approval banner (dashboard + documents) | yes | PASS | NOT VERIFIED (needs macOS) | banner, not the full-screen d15 layout | implemented-unverified |
| D16 | Verification approved | extrapolated: closest = d15 | approval banner / verified badge | yes | PASS | NOT VERIFIED (needs macOS) | - | implemented-unverified |
| D17 | Verification rejected | extrapolated: closest = d15 | approval banner with admin reason + re-upload | yes | PASS | NOT VERIFIED (needs macOS) | - | implemented-unverified |
| D18 | Home dashboard | d18 | DriverDashboardContent/DriverDashboardView (rebuilt this pass) | yes | PASS | NOT VERIFIED (needs macOS) | - | implemented-unverified |
| D19 | Online mode | d18 | BubuGoOnlinePill | yes | PASS | NOT VERIFIED (needs macOS) | - | implemented-unverified |
| D20 | Offline mode | d18 | BubuGoOnlinePill | yes | PASS | NOT VERIFIED (needs macOS) | - | implemented-unverified |
| D21 | Driver map | extrapolated: closest = d18 map card | DriverMapView (MapKit user location) | yes | PASS | NOT VERIFIED (needs macOS) | - | implemented-unverified |
| D22 | Incoming ride request | d22 | DriverRideRequestView (map+sheet) + DriverRideCard | yes | PASS | NOT VERIFIED (needs macOS) | Offer = POST /rides/:id/driver-offers without fare (driver_accepted); passenger confirms | implemented-unverified |
| D23 | Ride request details | d22 | DriverRideRequestView | yes | PASS | NOT VERIFIED (needs macOS) | - | implemented-unverified |
| D24 | Accept ride (offer as-is) | d22 | vm.offer(ride, fare: nil) | yes | PASS | NOT VERIFIED (needs macOS) | - | implemented-unverified |
| D25 | Reject ride | d22 | vm.decline | yes | PASS | NOT VERIFIED (needs macOS) | - | implemented-unverified |
| D26 | Counteroffer | d26 | DriverCounterOfferView (stepper + thread-event history) | yes | PASS | NOT VERIFIED (needs macOS) | POST driver-offers / counter / accept / reject | implemented-unverified |
| D27 | Waiting for passenger | extrapolated: closest = d26 | DriverCounterOfferView waiting (poll 2.5 s) | yes | PASS | NOT VERIFIED (needs macOS) | - | implemented-unverified |
| D28 | Counteroffer accepted | extrapolated: closest = d26 | DriverCounterOfferView accepted, adopts trip | yes | PASS | NOT VERIFIED (needs macOS) | - | implemented-unverified |
| D29 | Counteroffer rejected | extrapolated: closest = d26 | DriverCounterOfferView rejected/expired/closed | yes | PASS | NOT VERIFIED (needs macOS) | - | implemented-unverified |
| D30 | Navigate to pickup | d30 | DriverActiveTripView (map+sheet, Apple Maps hand-off; no turn-by-turn) | yes | PASS | NOT VERIFIED (needs macOS) | - | implemented-unverified |
| D31 | Arrived at pickup | d30 | DriverActiveTripView step button | yes | PASS | NOT VERIFIED (needs macOS) | - | implemented-unverified |
| D32 | Start ride | d33 | DriverActiveTripView | yes | PASS | NOT VERIFIED (needs macOS) | - | implemented-unverified |
| D33 | Active ride | d33 | DriverActiveTripView | yes | PASS | NOT VERIFIED (needs macOS) | d33 SOS pill NOT drawn (SOS backend deferred); SafetyRow keeps tel:1548 + share | implemented-unverified |
| D34 | Complete ride | d33 | DriverActiveTripView confirm dialog | yes | PASS | NOT VERIFIED (needs macOS) | - | implemented-unverified |
| D35 | Ride completed | d35 | DriverActiveTripView.completed (cash confirmation) | yes | PASS | NOT VERIFIED (needs macOS) | - | implemented-unverified |
| D36 | Ride summary | extrapolated: closest = d35 | DriverActiveTripView.completed | yes | PASS | NOT VERIFIED (needs macOS) | - | implemented-unverified |
| D37 | Delivery requests | extrapolated: closest = d38 | DriverDeliveriesView | yes | PASS | NOT VERIFIED (needs macOS) | - | implemented-unverified |
| D38 | Food delivery request | d38 | CourierFoodOrderRow (card, not the full-screen map+sheet) | yes | PASS | NOT VERIFIED (needs macOS) | layout deviation | implemented-unverified |
| D39 | Goods delivery request | extrapolated: closest = d38 | DriverQueueDeliveryCard | yes | PASS | NOT VERIFIED (needs macOS) | - | implemented-unverified |
| D40 | Accept delivery | d38 | vm.acceptDelivery / foodVM.acceptFood (403 COMMISSION_OVERDUE handled) | yes | PASS | NOT VERIFIED (needs macOS) | - | implemented-unverified |
| D41 | Navigate to pickup (delivery) | - | - | n/a | n/a | n/a | no dedicated screen built | missing |
| D42 | Pickup confirmation | extrapolated: closest = d43 | CourierFoodOrderRow 'Picked up' / goods advance | yes | PASS | NOT VERIFIED (needs macOS) | - | implemented-unverified |
| D43 | Active delivery | d43 | DriverActiveDeliveryView / CourierFoodOrderRow | yes | PASS | NOT VERIFIED (needs macOS) | layout deviation (no map) | implemented-unverified |
| D44 | Delivery completed | extrapolated: closest = d35 | DriverActiveDeliveryView done | yes | PASS | NOT VERIFIED (needs macOS) | - | implemented-unverified |
| D45 | Parcel requests | extrapolated: closest = d46 | DriverQueueDeliveryCard / DriverParcelRow | yes | PASS | NOT VERIFIED (needs macOS) | - | implemented-unverified |
| D46 | Parcel details | d46 | DriverQueueDeliveryCard | yes | PASS | NOT VERIFIED (needs macOS) | card, not d46 map layout | implemented-unverified |
| D47 | Accept parcel | d46 | vm.acceptDelivery | yes | PASS | NOT VERIFIED (needs macOS) | - | implemented-unverified |
| D48 | Parcel pickup | extrapolated: closest = d43 | DriverActiveDeliveryView advance stage | yes | PASS | NOT VERIFIED (needs macOS) | - | implemented-unverified |
| D49 | Parcel PIN verification (PIN only, never QR) | d49 | DriverActiveDeliveryView.pinCard / BubuPinEntry | yes | PASS | NOT VERIFIED (needs macOS) | - | implemented-unverified |
| D50 | Parcel completed | extrapolated: closest = d35 | DriverActiveDeliveryView done | yes | PASS | NOT VERIFIED (needs macOS) | - | implemented-unverified |
| D51 | Earnings dashboard | d51 | DriverEarningsView | yes | PASS | NOT VERIFIED (needs macOS) | - | implemented-unverified |
| D52 | Daily earnings | d51 | DriverEarningsView segment 0 | yes | PASS | NOT VERIFIED (needs macOS) | - | implemented-unverified |
| D53 | Weekly earnings | d51 | DriverEarningsView segment 1 | yes | PASS | NOT VERIFIED (needs macOS) | - | implemented-unverified |
| D54 | Commission dashboard | d54 | DriverCommissionDashboardView (GET /drivers/commission) | yes | PASS | NOT VERIFIED (needs macOS) | - | implemented-unverified |
| D55 | Commission payment | d55 | DriverCommissionPayView (methods from server) | yes | PASS | NOT VERIFIED (needs macOS) | - | implemented-unverified |
| D56 | Payment instructions | d55 | instructions card (server account details) | yes | PASS | NOT VERIFIED (needs macOS) | - | implemented-unverified |
| D57 | Submit payment proof | d55 | multipart POST .../settlements/:id/payments (PhotosPicker) | yes | PASS | NOT VERIFIED (needs macOS) | - | implemented-unverified |
| D58 | Payment pending | extrapolated: closest = d54 | SuccessState + pending banner | yes | PASS | NOT VERIFIED (needs macOS) | - | implemented-unverified |
| D59 | Payment confirmed | extrapolated: closest = d54 | 'Verified' badge per payment (no dedicated screen) | yes | PASS | NOT VERIFIED (needs macOS) | - | implemented-unverified |
| D60 | Unpaid commission warning | d60 | DriverCommissionOverdueContent + DriverCommissionBlockedBanner | yes | PASS | NOT VERIFIED (needs macOS) | - | implemented-unverified |
| D61 | Settlement history | d61 | DriverSettlementHistoryView + DriverSettlementDetailView | yes | PASS | NOT VERIFIED (needs macOS) | - | implemented-unverified |
| D62 | Financial transactions | extrapolated: closest = d54 | DriverTripsView (commission per job) + settlement accruals | yes | PASS | NOT VERIFIED (needs macOS) | - | implemented-unverified |
| D63 | Wallet / withdrawal | extrapolated: closest = d51 | WithdrawalView | yes | PASS | NOT VERIFIED (needs macOS) | - | implemented-unverified |
| D64 | My profile | d63 | DriverProfileView | yes | PASS | NOT VERIFIED (needs macOS) | - | implemented-unverified |
| D65 | Edit profile | d65 | - | n/a | n/a | n/a | vehicle read-only (DriverVehicleView); no edit form built | missing |
| D66 | My documents | d07 | DriverDocumentsView via profile | yes | PASS | NOT VERIFIED (needs macOS) | - | implemented-unverified |
| D67 | Update documents | d07 | DriverDocumentsView | yes | PASS | NOT VERIFIED (needs macOS) | - | implemented-unverified |
| D68 | My vehicle / language | d68 (language) | DriverVehicleView; language in shared SettingsView | yes | PASS | NOT VERIFIED (needs macOS) | - | implemented-unverified |
| D69 | Ride history | extrapolated: closest = p49 | DriverTripsView (GET /drivers/history) | yes | PASS | NOT VERIFIED (needs macOS) | - | implemented-unverified |
| D70 | Delivery history | extrapolated: closest = p49 | DriverTripsView | yes | PASS | NOT VERIFIED (needs macOS) | - | implemented-unverified |
| D71 | Parcel history | extrapolated: closest = p49 | DriverTripsView | yes | PASS | NOT VERIFIED (needs macOS) | - | implemented-unverified |
| D72 | Notifications | extrapolated: closest = p62 | shared NotificationsView | yes | PASS | NOT VERIFIED (needs macOS) | - | implemented-unverified |
| D73 | Help & support | p62 | shared SupportView | yes | PASS | NOT VERIFIED (needs macOS) | - | implemented-unverified |
| D74 | Settings | p62 | shared SettingsView | yes | PASS | NOT VERIFIED (needs macOS) | - | implemented-unverified |
| D75 | Account security | - | - | n/a | n/a | n/a | no screen exists (inventory MISSING-UI) | missing |
| D76 | Delete account | p64 | shared DeleteAccountView | yes | PASS | NOT VERIFIED (needs macOS) | - | implemented-unverified |

### Extras / deferred
| ID | Name | Stitch reference | Implemented (where) | Wired to VM | swiftc -parse | Visual | Notes | Bucket |
|---|---|---|---|---|---|---|---|---|
| X01 | BUBU chat | extrapolated: closest = p13 (AI entry) | BubuChatView (re-based this pass) | yes | PASS | NOT VERIFIED (needs macOS) | - | implemented-unverified |
| X02 | Offline SMS request | extrapolated: closest = p62 | OfflineRequestView (components restyled) | yes | PASS | NOT VERIFIED (needs macOS) | - | implemented-unverified |
| X03 | Sync queue | extrapolated: closest = p62 | PendingSyncListView | yes | PASS | NOT VERIFIED (needs macOS) | - | implemented-unverified |
| X04 | Food list/menu/cart | extrapolated: closest = p32 | FoodViews; cart shows server quote POST /food-orders/estimate | yes | PASS | NOT VERIFIED (needs macOS) | - | implemented-unverified |
| X05 | Courier food | d38 | CourierFoodOrderRow | yes | PASS | NOT VERIFIED (needs macOS) | - | implemented-unverified |
| X06 | Withdrawal | extrapolated: closest = d51 | WithdrawalView | yes | PASS | NOT VERIFIED (needs macOS) | - | implemented-unverified |
| DEFERRED | BUBU AI ai01-04, mesh m01-m08, SOS m07/m08/a62 | deferred frames | - | n/a | n/a | n/a | no backend (per STITCH_WORKFLOW) | blocked |


## Riskiest SwiftUI / Swift API uses (most likely first-build errors)
1. `extension UINavigationController: UIGestureRecognizerDelegate` overriding `viewDidLoad` (BubuNav.swift); move to a subclass/representable if rejected.
2. `UnevenRoundedRectangle` (BubuNavyHeader, BubuMapSheet); `.presentationBackground` / `.presentationCornerRadius`.
3. MapKit iOS 17 builders: `Map(initialPosition:)`, `Marker(...).tint`, `MapPolyline(...).stroke`, `UserAnnotation`, `MapCameraPosition.userLocation(fallback:)`.
4. `navigationDestination(item:)` / `(isPresented:)` with enum/UUID items; two-argument `onChange(of:)` (iOS 17).
5. `BubuMapSheet` generic over three `@ViewBuilder` closures with a `let` inside a ViewBuilder; `BubuNavyHeader` background with `ignoresSafeArea`.
6. Tuple-typed `kpis: [(String, String)]` in the BubuEarningsCard memberwise init; `Task.sleep(for: .seconds(2.5))`.
7. `String(format:)` with `%@` + Swift String args and `%d` + Int in many localized strings (checked by eye only).
8. `PhotosPicker` + `loadTransferable(type: Data.self)` (commission proof); Charts `BarMark` (DriverEarningsView).
9. Dashboard header uses scroll `ignoresSafeArea(edges: .top)` + manual 44 pt top padding (status-bar overlap NOT verified).
10. `TextField(prompt:axis:)` and Text modifiers returning `some View` chained with `lineLimit`.

## Shared files touched (additive; timestamped backups in the session scratchpad)
project.pbxproj (new files registered through an additive helper; KHERJAApp reference re-created inside the KHERJA group), Localizable.xcstrings (+193 keys en/ar/fr, re-serialised indent=2), Info.plist (UIAppFonts +6), design/tools/check_ios_assets.py.
Removed: Views/Driver/EarningsView.swift (replaced by DriverEarningsView.swift). New: DriverCommissionViews, DriverProfileViews, DriverEarningsView, Models/DriverOffer, Services/APIClientNegotiation.

## Not done
- D12/D13 (no backend doc types), D41, D65 (edit form), D75 (no screen), BUBU AI / mesh / SOS (deferred, no backend).
- Passenger screens other than P13, the P20 stepper, chat and negotiation were NOT individually re-laid-out against their Stitch frames; they inherit the new components (cards, buttons, tab bar, fonts, icons). Frames p05-p08, p10, p28-p30, p32, p40, p49, p52, p55, p58, p59, p62, p64 need a side-by-side review on macOS.
- Driver documents use rows (not the d07-d09 two-zone dashed layout); driver parcel/food screens use cards (not the d38/d43/d46 map+sheet layout).
- Earlier passenger-pass risks (design/status/passenger_ios.md) remain unverified.
