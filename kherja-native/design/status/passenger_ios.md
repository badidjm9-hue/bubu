# Passenger iOS redesign status

All visual items: **NOT VERIFIED – needs macOS** (no Xcode/SwiftUI here). `swiftc -parse` (syntax only): all 75 Swift files PASS. VM/API wiring kept; stateless `*Content` views where listed.

| Screen | Name | Designed | Implemented (where) | Wired to existing VM | swiftc -parse | Visual check | Known risks |
|---|---|---|---|---|---|---|---|
| P01 | Splash | yes | SplashIntroView (logo phase: glass + PhotoSplashCity) — SplashIntroView.swift | yes | PASS | NOT VERIFIED – needs macOS | - |
| P02 | Welcome animation | yes | unchanged video splash (SplashVideoPlayer); NOT redesigned — SplashIntroView.swift | yes | PASS | NOT VERIFIED – needs macOS | not redesigned |
| P03 | Welcome intro | yes | OnboardingContent .welcome — OnboardingView.swift | yes | PASS | NOT VERIFIED – needs macOS | - |
| P04-P06 | Onboarding rides/delivery/parcels | yes | OnboardingContent .page(0..2) — OnboardingView.swift | yes | PASS | NOT VERIFIED – needs macOS | - |
| P07 | Language selection | yes | OnboardingContent .language (SettingsViewModel) — OnboardingView.swift | yes | PASS | NOT VERIFIED – needs macOS | - |
| P08 | Login | yes | PhoneEntryView — AuthFlowView.swift | yes | PASS | NOT VERIFIED – needs macOS | - |
| P09 | Registration | yes | CreateAccountView — AuthFlowView.swift | yes | PASS | NOT VERIFIED – needs macOS | - |
| P10 | OTP | yes | OTPVerificationView + OTPBoxes — AuthFlowView.swift | yes | PASS | NOT VERIFIED – needs macOS | - |
| P11 | Profile creation | yes | ProfileSetupView — AuthFlowView.swift | yes | PASS | NOT VERIFIED – needs macOS | - |
| P12 | Permissions | yes | OnboardingContent .permissions (location + notifications) — OnboardingView.swift | yes | PASS | NOT VERIFIED – needs macOS | - |
| P13 | Home | yes | PassengerHomeContent/PassengerHomeView — PassengerHomeView.swift | yes | PASS | NOT VERIFIED – needs macOS | navigationDestination(item:) iOS 17 |
| P14 | All services | yes | AllServicesView — PassengerHomeView.swift | yes | PASS | NOT VERIFIED – needs macOS | - |
| P15,P19 | Service/vehicle selection | yes | BookRideContent step .vehicle — BookRideView.swift | yes | PASS | NOT VERIFIED – needs macOS | - |
| P16,P17 | Pickup / destination | yes | BookRideContent step .route — BookRideView.swift | yes | PASS | NOT VERIFIED – needs macOS | - |
| P18 | Route preview | yes | RoutePreviewCard (MapKit markers + straight polyline; no routing API) — BookRideView.swift | yes | PASS | NOT VERIFIED – needs macOS | Map(initialPosition:), Marker.tint, MapPolyline (iOS 17) |
| P20 | Fare proposal | yes | BookRideContent step .fare — BookRideView.swift | yes | PASS | NOT VERIFIED – needs macOS | - |
| P21 | Searching | yes | FindingDriverContent .searching/.pendingSync/.syncFailed — FindingDriverView.swift | yes | PASS | NOT VERIFIED – needs macOS | - |
| P22,P23 | Counter-offer + response | yes | NegotiationContent/OfferRow — NegotiationView.swift | yes | PASS | NOT VERIFIED – needs macOS | - |
| P24 | Driver found | yes | DriverFoundContent/DriverCard — NegotiationView.swift | yes | PASS | NOT VERIFIED – needs macOS | - |
| P25-P27 | Approaching/arrived/active | yes | ActiveTripContent stages (trip polled via PassengerViewModel.refreshTrip) — ActiveTripView.swift | yes | PASS | NOT VERIFIED – needs macOS | polling via activeTrip(); progress bar is stage-based |
| P28 | Ride completed + cash | yes | ActiveTripContent .payment — ActiveTripView.swift | yes | PASS | NOT VERIFIED – needs macOS | - |
| P29 | Rating | yes | ActiveTripContent .rating — ActiveTripView.swift | yes | PASS | NOT VERIFIED – needs macOS | - |
| P30 | Receipt | yes | ReceiptContent — ReceiptView.swift | yes | PASS | NOT VERIFIED – needs macOS | - |
| P31 | Cancel ride | yes | bubuDialog in FindingDriver/ActiveTrip (no reason picker: repository has none) — FindingDriverView.swift | yes | PASS | NOT VERIFIED – needs macOS | no cancel reason |
| P32 | Delivery home | yes | DeliveryHomeView — GoodsDeliveryView.swift | yes | PASS | NOT VERIFIED – needs macOS | - |
| P33,X04-X07 | Food list/menu/cart/checkout | yes | RestaurantsView, RestaurantMenuView, FoodCartView, FoodOrderPlacedView — FoodViews.swift | yes | PASS | NOT VERIFIED – needs macOS | - |
| P34-P36 | Goods form/address/fare (server-priced) | yes | GoodsFormContent (fare no longer sent) — GoodsDeliveryView.swift | yes | PASS | NOT VERIFIED – needs macOS | - |
| P37 | Delivery confirmation (PIN) | yes | GoodsDeliveryPINView — GoodsDeliveryView.swift | yes | PASS | NOT VERIFIED – needs macOS | - |
| P38,P39 | Delivery tracking/completed (goods + food) | yes | DeliveryTrackingView, FoodOrderTrackingView — GoodsDeliveryView.swift / FoodViews.swift | yes | PASS | NOT VERIFIED – needs macOS | - |
| P40 | Parcel home | yes | ParcelHomeView — ParcelBookingView.swift | yes | PASS | NOT VERIFIED – needs macOS | - |
| P41-P45 | Parcel booking steps | yes | ParcelBookingContent — ParcelBookingView.swift | yes | PASS | NOT VERIFIED – needs macOS | - |
| P46-P48 | Parcel tracking/PIN/completed | yes | ParcelTrackingContent — ParcelBookingView.swift | yes | PASS | NOT VERIFIED – needs macOS | - |
| P49,P50 | My trips / details | yes | MyTripsContent, TripDetailsView — MyRidesView.swift | yes | PASS | NOT VERIFIED – needs macOS | - |
| P51,P53 | My deliveries / my parcels (segmented) | yes | MyDeliveriesContent — MyDeliveriesView.swift | yes | PASS | NOT VERIFIED – needs macOS | - |
| P52 | Delivery details | yes | DeliveryDetailsView — MyDeliveriesView.swift | yes | PASS | NOT VERIFIED – needs macOS | - |
| P54 | Parcel details | yes | ParcelDetailsView — MyDeliveriesView.swift | yes | PASS | NOT VERIFIED – needs macOS | - |
| P55 | Wallet (real /payments, no balance) | yes | WalletContent — AccountViews.swift | yes | PASS | NOT VERIFIED – needs macOS | - |
| P56 | Payment details/methods | yes | PaymentMethodsView + ReceiptView — AccountViews.swift | yes | PASS | NOT VERIFIED – needs macOS | - |
| P57 | Notifications | yes | NotificationsView — SupportViews.swift | yes | PASS | NOT VERIFIED – needs macOS | - |
| P58,P59 | Profile / edit profile | yes | ProfileContent, EditProfileView — AccountViews.swift | yes | PASS | NOT VERIFIED – needs macOS | - |
| P60 | Saved locations | yes | SavedPlacesView — SavedPlacesView.swift | yes | PASS | NOT VERIFIED – needs macOS | - |
| P61,X12 | Help & support, tickets + thread | yes | SupportView, SupportTicketThreadView — SupportViews.swift | yes | PASS | NOT VERIFIED – needs macOS | - |
| P62 | Settings | yes | SettingsView — SettingsView.swift | yes | PASS | NOT VERIFIED – needs macOS | - |
| P63 | Privacy & security | yes | PrivacySecurityView — AccountViews.swift | yes | PASS | NOT VERIFIED – needs macOS | - |
| P64 | Delete account | yes | DeleteAccountView — DeleteAccountView.swift | yes | PASS | NOT VERIFIED – needs macOS | - |
| P65 | Terms & privacy | yes | LegalDocumentView — LegalViews.swift | yes | PASS | NOT VERIFIED – needs macOS | - |
| X01 | BUBU chat | yes | BubuChatView (re-coloured only; bubbles still system-ish) — BubuChatView.swift | yes | PASS | NOT VERIFIED – needs macOS | partial reskin |
| X02 | Offline SMS request | yes | OfflineRequestView — OfflineRequestView.swift | yes | PASS | NOT VERIFIED – needs macOS | - |
| X03 | Sync queue | yes | PendingSyncListView — OfflineBanner.swift | yes | PASS | NOT VERIFIED – needs macOS | - |
| X09 | Safety (SOS/share) | yes | SafetyRow — SafetyViews.swift | yes | PASS | NOT VERIFIED – needs macOS | - |
| X10 | Offline banner | yes | OfflineBanner — OfflineBanner.swift | yes | PASS | NOT VERIFIED – needs macOS | - |

## Not done / deviations

- P02 video splash unchanged; X01 chat only recoloured (bubbles/chips partly old style); Driver screens untouched (they still use kherjaPrimaryButton).
- P31 cancel reason picker absent (RideRepository.cancel has no reason param). No `/food-orders/estimate` in openapi/APIClient: food shows the server delivery fee + labelled total; goods fare no longer sent (server prices).
- Food orders have no passenger list endpoint, so My Deliveries lists goods deliveries only.

## Shared files touched

- `ios/KHERJA.xcodeproj/project.pbxproj`: added Design/{BubuTheme,BubuGlass,BubuNav,BubuStates}.swift, Utilities/BubuTokens.swift (was unregistered), Passenger/{MyDeliveriesView,AccountViews}.swift, Resources/Fonts group + 10 TTFs in Resources phase. Backup of prior file: scratchpad pbxproj.before. verify-project.py: all PASS.
- `ios/KHERJA/Localizable.xcstrings`: +151 keys (en/ar/fr), file re-serialised with indent=2; check_ios_assets.py PASS.
- `ios/KHERJA/Info.plist`: added `UIAppFonts` (10 TTFs).
- `design/tools/gen_tokens.py`: iOS enum `BubuMotion` renamed `BubuMotionTokens` (it clashed with Utilities/BubuMotion.swift); BubuTokens.swift regenerated; Kotlin/CSS outputs verified identical.
- Other edited non-passenger files: KHERJAApp.swift (.bubuTheme(), companion bottom padding), PassengerViewModel (liveTrip/refreshTrip), GoodsDeliveryViewModel (no client fare), Shared views reskinned (Settings, SavedPlaces, DeleteAccount, Legal, Support, Receipt, Safety, OfflineBanner, BubuChat, Companion, Splash).

## Most likely first-build compile risks

1. `extension UINavigationController: UIGestureRecognizerDelegate` with `override viewDidLoad` (BubuNav.swift).
2. `UnevenRoundedRectangle`, `.presentationBackground/CornerRadius` (iOS 16.4+/17 OK).
3. `TextField("", text:, prompt:, axis:)` + `.textInputAutocapitalization` ternary; `Text + Text` with bubuText.
4. Map content builders (Marker.tint, MapPolyline) and `navigationDestination(item:)` with enum/UUID/String items.
5. Driver views still reference removed/renamed things? Checked by grep only: OfflineBanner, SyncStateBadge, LiveMapView, RatingsListView, DriverRatingsView kept.