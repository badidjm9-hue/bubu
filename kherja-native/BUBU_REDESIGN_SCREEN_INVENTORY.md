# BUBU — Screen Inventory (Phase 1 audit) — 2026-12-02

Source of truth: the real repository `badidjm9-hue/bubu` → `kherja-native/` (Android Kotlin/Compose, iOS Swift/SwiftUI,
Node.js backend, web admin). Everything below comes from reading that code; items I could not confirm are marked *not verified*.

**Nothing in the new glassmorphism design has been implemented yet. Every row's "New glass design" status is NOT STARTED.**
"Existing" describes the current (older, flat/minimalist) implementation and is never counted as "done" for the new design.

Legend — Existing: `EXISTS` working screen in old design · `PARTIAL` merged into another screen / some states missing ·
`MISSING-UI` no screen found · `NO-BACKEND` the spec'd feature has no backend support (needs a business decision, not just UI).

## Totals
| App | Spec screens | EXISTS | PARTIAL | MISSING-UI | NO-BACKEND |
|---|---|---|---|---|---|
| Passenger | 65 | 25 | 35 | 4 | 1 |
| Driver | 76 | 16 | 42 | 8 | 10 |
| Admin | 60 | 14 | 24 | 5 | 17 |
| **Total** | **201** | 55 | 101 | 17 | 28 |

Plus 12 existing screens that are not in the spec (section 4) — they must be redesigned too and must not be lost.

## Critical findings (decisions needed before implementation)
1. **Commission/settlement model does not exist in the backend.** Spec D54–D61 and A35–A39 assume weekly commission
   obligations, Flexy/BaridiMob/Chargily commission payment, proof submission, and account restriction for unpaid
   commission. The backend only deducts a flat `commission_rate` (default 15%) per completed payment into a `transactions`
   ledger. There is nothing to "preserve" and nothing to connect these screens to. **13 screens depend on it (D54–D61, A35–A39).**
2. **Delivery pricing mismatch.** Spec: motorcycle food delivery 90 DZD/km, courier/parcel 60 DZD/km. Backend:
   `food_delivery_fee_dzd` = flat 150, `parcel_per_km_dzd` = 30 (+300 base), ride `per_km_car_dzd` = 40.
3. **Admin cancellation of rides/deliveries/parcels (A22, A27, A32) and by-id admin views (A20, A25, A29)** have no
   admin-scoped endpoints, and there is no `*.cancel` permission.
4. **No moto-specific documents** (D12, D13): one `REQUIRED_DOCS` list for car and motorcycle.
5. **Two admin UIs exist** (`admin-site/` 7 sections, `backend/admin/admin.html` 574-line console with staff/audit/finance).
   Need to know which is canonical.
6. **Driver bottom nav differs from the spec.** Spec: Home / My Trips / Earnings / Profile. Current Android: Dashboard /
   Requests / Active / Earnings / Profile. No driver ride/delivery/parcel history endpoints found.
7. **Passenger wallet (P55)** has no backend; the spec itself says not to invent payment methods.
8. **Build verification reality:** per the repo's own reports no native build has ever run on the agent VM. In this
   container Java + Gradle exist and dl.google.com / maven.google.com are reachable, but `ANDROID_HOME` is unset and there
   is no Swift/Xcode — so Android might be buildable (to be proven), iOS cannot be built or screenshotted here.
9. **Node version:** backend declares Node >= 24; this container has Node 22 (`node:sqlite` needs checking before running
   the 145-check smoke suite).
10. Already-existing capabilities worth noting: restaurant ordering exists (so food UI is in scope), parcel confirmation is
    PIN-only with a 5-attempt lock (no QR), fare bounds 50–300% server-side, `super_admin`-only pricing/staff/payment-confirm.

## 1. Passenger — P01…P65
| ID | Screen | App | Existing | Implementation found | New glass design | Navigation | Backend |
|---|---|---|---|---|---|---|---|
| P01 | Splash | Passenger | EXISTS | A: SplashIntroScreen · iOS: SplashIntroView | NOT STARTED | app start → onboarding/auth | — |
| P02 | Welcome animation | Passenger | PARTIAL | A: SplashIntroScreen(SplashVideo)+BubuMoments · iOS: SplashVideoPlayer (video splash; no car/characters impact scene) | NOT STARTED | P01 → P03 | — |
| P03 | Welcome introduction | Passenger | PARTIAL | A: OnboardingScreen · iOS: OnboardingView (no separate Get Started / Sign In pair) | NOT STARTED | P02 → P04 / P08 | — |
| P04 | Onboarding: Rides | Passenger | PARTIAL | A: OnboardingScreen (4 pages; per-page content not individually verified) · iOS: OnboardingView | NOT STARTED | swipe/Next | — |
| P05 | Onboarding: Delivery | Passenger | PARTIAL | same pager as P04 | NOT STARTED | swipe/Next | — |
| P06 | Onboarding: Parcels | Passenger | PARTIAL | same pager as P04 | NOT STARTED | swipe/Next → P07 | — |
| P07 | Language selection | Passenger | PARTIAL | Only inside Settings (SettingsScreen); not shown pre-login | NOT STARTED | onboarding → P08 | local setting (AR/FR/EN) |
| P08 | Login | Passenger | EXISTS | A: PhoneEntryScreen · iOS: AuthFlowView | NOT STARTED | P07 → P10 | POST /auth/phone/send-otp, /auth/login |
| P09 | Registration | Passenger | EXISTS | A: CreateAccountScreen (Step.CREATE_ACCOUNT) | NOT STARTED | P08 ↔ P09 → P10 | POST /auth/register |
| P10 | OTP verification | Passenger | EXISTS | A: OtpVerificationScreen/OtpBoxes | NOT STARTED | P08/P09 → P11 | POST /auth/phone/verify-otp |
| P11 | Profile creation | Passenger | EXISTS | A: ProfileSetupScreen | NOT STARTED | P10 → P12 | PATCH /users/me |
| P12 | Permissions | Passenger | PARTIAL | A: LocationAccessScreen (location only; no notification-permission screen found) | NOT STARTED | P11 → P13 | POST /notifications/devices (push token) |
| P13 | Home dashboard | Passenger | EXISTS | A: PassengerHomeScreen · iOS: PassengerHomeView (Business shortcut has no service) | NOT STARTED | start dest. PASSENGER_HOME | GET /users/me/addresses, /notifications |
| P14 | All services | Passenger | MISSING-UI | none (home quick actions only) | NOT STARTED | P13 → P14 | — |
| P15 | Ride service selection | Passenger | PARTIAL | A: CHOOSE_RIDE / MOTO_RIDE routes | NOT STARTED | P13 → BOOK_RIDE → P15 | POST /rides/estimate |
| P16 | Pickup location | Passenger | PARTIAL | A: BookRide (pickup+destination in one screen) | NOT STARTED | BOOK_RIDE | maps.js (haversine fallback; Maps key not set) |
| P17 | Destination selection | Passenger | PARTIAL | A: BookRide + SavedPlaces | NOT STARTED | BOOK_RIDE | GET /users/me/addresses |
| P18 | Route preview | Passenger | PARTIAL | A: BookRide route line (RouteLine) | NOT STARTED | BOOK_RIDE | POST /rides/estimate |
| P19 | Vehicle selection | Passenger | EXISTS | A: CHOOSE_RIDE(car)/MOTO_RIDE | NOT STARTED | BOOK_RIDE → P19 | POST /rides/estimate (vehicle_type car|motorcycle) |
| P20 | Fare proposal | Passenger | EXISTS | A: ProposedPriceSection · iOS: NegotiationView | NOT STARTED | P19 → P21 | POST /rides (proposed fare; bounds 50–300% of server estimate) |
| P21 | Searching for driver | Passenger | EXISTS | A: FindingDriverNegotiationScreen · iOS: FindingDriverView | NOT STARTED | FINDING_DRIVER | GET /rides/:id, /rides/:id/offers |
| P22 | Driver counteroffer | Passenger | EXISTS | A: DriverOffersList | NOT STARTED | FINDING_DRIVER | GET /rides/:id/offers · POST …/offers/:offerId/accept|decline |
| P23 | Counteroffer response | Passenger | PARTIAL | A: AgreedFareScreen | NOT STARTED | P22 → P24 | POST …/offers/:offerId/accept|decline |
| P24 | Driver found | Passenger | PARTIAL | A: AgreedFareScreen / ActiveTrip | NOT STARTED | P23 → P25 | GET /trips/:id |
| P25 | Driver approaching | Passenger | PARTIAL | A: ACTIVE_TRIP state | NOT STARTED | ACTIVE_TRIP | GET /trips/active (poll) |
| P26 | Driver arrived | Passenger | PARTIAL | A: ACTIVE_TRIP state | NOT STARTED | ACTIVE_TRIP | trip status 'arrived' |
| P27 | Active ride | Passenger | EXISTS | A: ACTIVE_TRIP · iOS: ActiveTripView | NOT STARTED | ACTIVE_TRIP | GET /trips/active |
| P28 | Ride completed | Passenger | PARTIAL | A: ACTIVE_TRIP completed state | NOT STARTED | ACTIVE_TRIP → P29 | trip 'completed' creates payment row |
| P29 | Ride rating | Passenger | EXISTS | A: rating UI in PassengerFlow | NOT STARTED | P28 → P30 | POST /ratings |
| P30 | Ride receipt | Passenger | PARTIAL | iOS: ReceiptView; Android receipt UI not verified | NOT STARTED | P28/P50 | GET /payments/:id/receipt |
| P31 | Cancel ride | Passenger | PARTIAL | A: cancel action in flow (reason picker not verified) | NOT STARTED | P25/P21 | POST /rides/:id/cancel |
| P32 | Delivery home | Passenger | PARTIAL | A: entry buttons to FOOD_RESTAURANTS / GOODS_DELIVERY | NOT STARTED | P13 → P32 | — |
| P33 | Food delivery | Passenger | EXISTS | A: FoodScreens (Restaurants, Menu, Cart, Checkout) · iOS: FoodViews. Restaurant ordering ALREADY EXISTS, so it is in scope | NOT STARTED | FOOD_RESTAURANTS→MENU→CART→CHECKOUT | GET /restaurants, /restaurants/:id/menu · POST /food-orders |
| P34 | Goods delivery | Passenger | EXISTS | A: GoodsDeliveryScreen · iOS: GoodsDeliveryView | NOT STARTED | GOODS_DELIVERY | POST /goods-deliveries (server prices; client fare ignored) |
| P35 | Delivery address | Passenger | PARTIAL | embedded in P33/P34 forms | NOT STARTED | P33/P34 | GET /users/me/addresses |
| P36 | Delivery fare | Passenger | PARTIAL | A: FoodPriceBreakdown; goods fare server-priced | NOT STARTED | P33/P34 | config food_delivery_fee_dzd (flat 150 DZD today) |
| P37 | Delivery request confirmation | Passenger | PARTIAL | A: FOOD_CHECKOUT | NOT STARTED | P33 → P37 | POST /food-orders |
| P38 | Delivery tracking | Passenger | MISSING-UI | no passenger tracking screen for food/goods found | NOT STARTED | P51/P52 | GET /food-orders/:id, /goods-deliveries/:id |
| P39 | Delivery completed | Passenger | MISSING-UI | none | NOT STARTED | P38 → P39 | …/confirm-delivery |
| P40 | Parcel home | Passenger | EXISTS | A: PARCEL tab · iOS: ParcelBookingView | NOT STARTED | bottom nav / P13 | — |
| P41 | Send parcel | Passenger | EXISTS | A: ParcelBookingScreen | NOT STARTED | PARCEL | POST /parcels/estimate, /parcels |
| P42 | Sender details | Passenger | PARTIAL | fields inside ParcelBookingScreen (no separate step) | NOT STARTED | PARCEL | POST /parcels |
| P43 | Recipient details | Passenger | PARTIAL | fields inside ParcelBookingScreen | NOT STARTED | PARCEL | POST /parcels (recipient_name/phone) |
| P44 | Parcel price | Passenger | PARTIAL | price shown inside booking | NOT STARTED | PARCEL | config parcel_base_dzd + parcel_per_km_dzd (300 + 30/km today) |
| P45 | Parcel confirmation | Passenger | PARTIAL | inside booking | NOT STARTED | PARCEL → P46 | POST /parcels |
| P46 | Parcel tracking | Passenger | EXISTS | A: ParcelTrackingScreen / ParcelCourierOnTheWayScreen | NOT STARTED | PARCEL_TRACKING | GET /parcels/:id/tracking |
| P47 | Parcel PIN | Passenger | PARTIAL | 4-digit PIN returned at creation; display screen not verified. PIN-ONLY, no QR | NOT STARTED | PARCEL_TRACKING | POST /parcels → pin · confirm-delivery (5-attempt lock) |
| P48 | Parcel completed | Passenger | PARTIAL | tracking 'delivered' stage | NOT STARTED | PARCEL_TRACKING | POST /parcels/:id/confirm-delivery |
| P49 | My trips | Passenger | EXISTS | A: MY_RIDES · iOS: MyRidesView | NOT STARTED | bottom nav | GET /rides |
| P50 | Trip details | Passenger | PARTIAL | no dedicated detail screen; receipt only | NOT STARTED | P49 → P50 | GET /rides/:id |
| P51 | My deliveries | Passenger | PARTIAL | A: ACTIVITY tab (mixed) | NOT STARTED | bottom nav | GET /goods-deliveries, /food-orders |
| P52 | Delivery details | Passenger | MISSING-UI | none | NOT STARTED | P51 → P52 | GET /goods-deliveries/:id, /food-orders/:id |
| P53 | My parcels | Passenger | PARTIAL | parcel list within PARCEL/ACTIVITY | NOT STARTED | PARCEL | GET /parcels |
| P54 | Parcel details | Passenger | PARTIAL | ParcelTrackingScreen | NOT STARTED | P53 → P54 | GET /parcels/:id |
| P55 | Wallet | Passenger | NO-BACKEND | none. No passenger wallet/balance in backend (ledger is driver-side). Spec: 'do not invent unsupported payment methods' | NOT STARTED | — | NONE |
| P56 | Payment details | Passenger | PARTIAL | A: PAYMENT_METHODS screen | NOT STARTED | PROFILE → PAYMENT_METHODS | GET /payments, /payments/:id (cash default; digital = manual confirm) |
| P57 | Notifications | Passenger | EXISTS | A: NotificationsScreen | NOT STARTED | NOTIFICATIONS | GET /notifications, POST …/:id/read |
| P58 | Profile | Passenger | EXISTS | A: PROFILE tab · iOS: SettingsView | NOT STARTED | bottom nav | GET /users/me |
| P59 | Edit profile | Passenger | PARTIAL | reuses ProfileSetup | NOT STARTED | P58 → P59 | PATCH /users/me |
| P60 | Saved locations | Passenger | EXISTS | A: SavedPlacesScreen · iOS: SavedPlacesView | NOT STARTED | SAVED_PLACES | GET/POST/PATCH/DELETE /users/me/addresses |
| P61 | Help & support | Passenger | EXISTS | A: SupportScreen · iOS: SupportViews (+ BUBU chat) | NOT STARTED | SUPPORT | POST/GET /support/tickets, reply, close |
| P62 | Settings | Passenger | EXISTS | A: SettingsScreen (flat button stack) | NOT STARTED | SETTINGS | — |
| P63 | Privacy & security | Passenger | PARTIAL | PRIVACY route is legal text; no security-options screen | NOT STARTED | SETTINGS | — |
| P64 | Delete account | Passenger | EXISTS | A: DeleteAccountDialog · iOS: DeleteAccountView | NOT STARTED | SETTINGS | DELETE /users/me, /auth/account |
| P65 | Terms & privacy policy | Passenger | EXISTS | A: LegalScreen (PRIVACY/TERMS) · iOS: LegalViews | NOT STARTED | PRIVACY/TERMS | GET /privacy, /terms |

## 2. Driver — D01…D76
| ID | Screen | App | Existing | Implementation found | New glass design | Navigation | Backend |
|---|---|---|---|---|---|---|---|
| D01 | Splash | Driver | EXISTS | shared SplashIntro | NOT STARTED | start | — |
| D02 | Driver welcome | Driver | PARTIAL | A: DriverRoleScreen · iOS: DriverRoleChoiceView (role choice driver|courier; no illustrated welcome) | NOT STARTED | DRIVER_ROLE | — |
| D03 | Driver registration | Driver | EXISTS | A: DriverRegisterScreen · iOS: DriverRegisterView | NOT STARTED | DRIVER_REGISTER | POST /drivers/register (vehicle make/model/year/color/plate, city, wilaya, role) |
| D04 | Phone verification | Driver | EXISTS | shared AuthFlow OTP | NOT STARTED | auth | POST /auth/phone/verify-otp |
| D05 | Personal information | Driver | PARTIAL | shared CreateAccount/ProfileSetup | NOT STARTED | auth | PATCH /users/me |
| D06 | Profile photo | Driver | PARTIAL | document type 'profile_photo' in DriverDocumentsScreen | NOT STARTED | DRIVER_DOCUMENTS | POST /drivers/documents |
| D07 | Driver license | Driver | PARTIAL | document 'driving_licence' | NOT STARTED | DRIVER_DOCUMENTS | POST /drivers/documents |
| D08 | Vehicle registration (carte grise) | Driver | PARTIAL | document 'vehicle_registration' | NOT STARTED | DRIVER_DOCUMENTS | POST /drivers/documents |
| D09 | Vehicle insurance | Driver | PARTIAL | document 'insurance' | NOT STARTED | DRIVER_DOCUMENTS | POST /drivers/documents |
| D10 | Vehicle information | Driver | PARTIAL | fields inside DriverRegisterScreen | NOT STARTED | DRIVER_REGISTER | POST /drivers/register |
| D11 | Motorcycle information | Driver | PARTIAL | same form, vehicle.type='motorcycle'; no moto-specific screen | NOT STARTED | DRIVER_REGISTER | POST /drivers/register |
| D12 | Motorcycle documents | Driver | NO-BACKEND | backend REQUIRED_DOCS is one list for car+moto (driving_licence, vehicle_registration, insurance, national_id, profile_photo); no moto-specific docs | NOT STARTED | — | NONE for moto-specific set |
| D13 | Motorcycle license | Driver | NO-BACKEND | no separate motorcycle-licence doc type | NOT STARTED | — | NONE |
| D14 | Document review | Driver | EXISTS | A: DriverDocumentsScreen · iOS: DriverDocumentsView | NOT STARTED | DRIVER_DOCUMENTS | GET /drivers/documents |
| D15 | Verification pending | Driver | PARTIAL | approval status inside dashboard/docs | NOT STARTED | DRIVER_DASHBOARD | GET /drivers/approval-status |
| D16 | Verification approved | Driver | PARTIAL | status inside dashboard | NOT STARTED | DRIVER_DASHBOARD | GET /drivers/approval-status |
| D17 | Verification rejected | Driver | PARTIAL | status shown; resubmit flow/reason display not verified | NOT STARTED | DRIVER_DOCUMENTS | POST /admin/drivers/:id/reject |
| D18 | Driver home dashboard | Driver | EXISTS | A: DriverDashboardScreen · iOS: DriverDashboardView | NOT STARTED | DRIVER_DASHBOARD | GET /drivers/me, /drivers/earnings |
| D19 | Online mode | Driver | PARTIAL | state inside dashboard | NOT STARTED | DRIVER_DASHBOARD | POST /drivers/online, /drivers/location |
| D20 | Offline mode | Driver | PARTIAL | state inside dashboard | NOT STARTED | DRIVER_DASHBOARD | POST /drivers/offline |
| D21 | Driver map | Driver | PARTIAL | map inside dashboard; no dedicated screen | NOT STARTED | DRIVER_DASHBOARD | POST /drivers/location |
| D22 | Incoming ride request | Driver | EXISTS | A: DriverRequestsScreen · iOS: DriverRequestsView | NOT STARTED | DRIVER_REQUESTS | GET /drivers/requests |
| D23 | Ride request details | Driver | PARTIAL | card in list; no detail screen | NOT STARTED | DRIVER_REQUESTS | GET /drivers/requests |
| D24 | Accept ride | Driver | PARTIAL | action in D22 | NOT STARTED | DRIVER_REQUESTS | POST /drivers/requests/:id/accept |
| D25 | Reject ride | Driver | PARTIAL | action in D22 | NOT STARTED | DRIVER_REQUESTS | POST /drivers/requests/:id/decline |
| D26 | Counteroffer | Driver | PARTIAL | DriverViewModel.counterOffer exists; dedicated UI not verified | NOT STARTED | DRIVER_REQUESTS | POST /rides/:id/counter-offer |
| D27 | Waiting for passenger response | Driver | MISSING-UI | none verified | NOT STARTED | D26 → | GET /rides/:id/offers |
| D28 | Counteroffer accepted | Driver | MISSING-UI | none verified | NOT STARTED | D27 → | offer status |
| D29 | Counteroffer rejected | Driver | MISSING-UI | none verified | NOT STARTED | D27 → | offer status |
| D30 | Navigate to pickup | Driver | PARTIAL | A: DriverActiveTripScreen (no turn-by-turn; maps = haversine until Maps key) | NOT STARTED | DRIVER_ACTIVE_TRIP | maps.js |
| D31 | Arrived at pickup | Driver | PARTIAL | trip action | NOT STARTED | DRIVER_ACTIVE_TRIP | POST /trips/:id/status 'arrived' |
| D32 | Start ride | Driver | PARTIAL | trip action | NOT STARTED | DRIVER_ACTIVE_TRIP | POST /trips/:id/status 'in_progress' |
| D33 | Active ride | Driver | EXISTS | A: DRIVER_ACTIVE_TRIP | NOT STARTED | DRIVER_ACTIVE_TRIP | GET /trips/active |
| D34 | Complete ride | Driver | PARTIAL | trip action | NOT STARTED | DRIVER_ACTIVE_TRIP | POST /trips/:id/status 'completed' |
| D35 | Ride completed | Driver | PARTIAL | completion state | NOT STARTED | → D36 | commission posted to ledger on completion |
| D36 | Ride summary | Driver | MISSING-UI | none | NOT STARTED | D35 → D36 | GET /trips/:id |
| D37 | Delivery requests | Driver | PARTIAL | A: CourierFoodOrdersScreen (food only in UI) | NOT STARTED | DRIVER_FOOD_DELIVERIES | GET /food-orders, /goods-deliveries |
| D38 | Food delivery request | Driver | EXISTS | A: CourierFoodOrdersScreen | NOT STARTED | DRIVER_FOOD_DELIVERIES | POST /food-orders/:id/accept |
| D39 | Goods delivery request | Driver | PARTIAL | goods driver UI not verified | NOT STARTED | — | POST /goods-deliveries/:id/assign |
| D40 | Accept delivery | Driver | PARTIAL | action | NOT STARTED | DRIVER_FOOD_DELIVERIES | …/accept | …/assign |
| D41 | Navigate to pickup (delivery) | Driver | PARTIAL | no dedicated nav screen | NOT STARTED | — | maps.js |
| D42 | Pickup confirmation | Driver | PARTIAL | status action | NOT STARTED | — | PATCH /food-orders/:id/status · POST /goods-deliveries/:id/status |
| D43 | Active delivery | Driver | PARTIAL | inside courier list | NOT STARTED | — | status endpoints |
| D44 | Delivery completed | Driver | PARTIAL | confirm action | NOT STARTED | — | …/confirm-delivery |
| D45 | Parcel requests | Driver | PARTIAL | courier role; list UI not verified | NOT STARTED | — | POST /parcels/:id/assign |
| D46 | Parcel details | Driver | PARTIAL | not verified | NOT STARTED | — | GET /parcels/:id |
| D47 | Accept parcel | Driver | PARTIAL | not verified | NOT STARTED | — | POST /parcels/:id/assign |
| D48 | Parcel pickup | Driver | PARTIAL | not verified | NOT STARTED | — | POST /parcels/:id/events (stage 'delivered' forbidden here) |
| D49 | Parcel PIN verification | Driver | PARTIAL | PIN entry UI not verified. PIN-ONLY, no QR | NOT STARTED | — | POST /parcels/:id/confirm-delivery (4 digits, 5-attempt lock) |
| D50 | Parcel completed | Driver | PARTIAL | not verified | NOT STARTED | — | parcel status delivered |
| D51 | Earnings dashboard | Driver | EXISTS | A: DriverEarningsScreen/EarningsBarChart · iOS: EarningsView | NOT STARTED | DRIVER_EARNINGS | GET /drivers/earnings (gross, commission, net per period) |
| D52 | Daily earnings | Driver | PARTIAL | period filter | NOT STARTED | DRIVER_EARNINGS | GET /drivers/earnings?period= |
| D53 | Weekly earnings | Driver | PARTIAL | period filter | NOT STARTED | DRIVER_EARNINGS | GET /drivers/earnings?period= |
| D54 | Commission dashboard | Driver | NO-BACKEND | BACKEND GAP: commission is a flat % (default 15%) deducted per transaction into a ledger; there is NO due/paid/outstanding/deadline model | NOT STARTED | — | NONE |
| D55 | Commission payment (Flexy / BaridiMob / Chargily) | Driver | NO-BACKEND | BACKEND GAP: payments.js handles passenger payments via Chargily with manual confirm; no commission-payment flow, no Flexy, no BaridiMob | NOT STARTED | — | NONE |
| D56 | Commission payment instructions | Driver | NO-BACKEND | BACKEND GAP | NOT STARTED | — | NONE |
| D57 | Submit payment proof | Driver | NO-BACKEND | BACKEND GAP | NOT STARTED | — | NONE |
| D58 | Payment pending | Driver | NO-BACKEND | BACKEND GAP | NOT STARTED | — | NONE |
| D59 | Payment confirmed | Driver | NO-BACKEND | BACKEND GAP | NOT STARTED | — | NONE |
| D60 | Unpaid commission warning | Driver | NO-BACKEND | BACKEND GAP: no weekly obligation, no account restriction for unpaid commission exists to 'preserve' | NOT STARTED | — | NONE |
| D61 | Settlement history | Driver | NO-BACKEND | BACKEND GAP | NOT STARTED | — | NONE |
| D62 | Financial transactions | Driver | PARTIAL | ledger table exists; only admin lists it, driver sees aggregates | NOT STARTED | DRIVER_EARNINGS | GET /admin/finance/transactions (admin only) — no driver endpoint |
| D63 | Wallet | Driver | PARTIAL | withdrawals: iOS WithdrawalView; Android partial in DriverFlow | NOT STARTED | DRIVER_EARNINGS | POST/GET /drivers/withdrawals |
| D64 | My profile | Driver | EXISTS | A: DriverProfileScreen | NOT STARTED | DRIVER_PROFILE | GET /drivers/me |
| D65 | Edit profile | Driver | PARTIAL | partial | NOT STARTED | DRIVER_PROFILE | PATCH /drivers/me |
| D66 | My documents | Driver | EXISTS | DriverDocumentsScreen | NOT STARTED | DRIVER_DOCUMENTS | GET /drivers/documents |
| D67 | Update documents | Driver | EXISTS | DriverDocumentsScreen | NOT STARTED | DRIVER_DOCUMENTS | POST /drivers/documents |
| D68 | My vehicle | Driver | PARTIAL | data in profile | NOT STARTED | DRIVER_PROFILE | GET /drivers/me |
| D69 | Ride history | Driver | MISSING-UI | spec nav 'My Trips' has no driver history screen; current driver tabs differ (Dashboard/Requests/Active/Earnings/Profile) | NOT STARTED | — | no driver trip-history endpoint found (GET /rides is rider-scoped) |
| D70 | Delivery history | Driver | MISSING-UI | none | NOT STARTED | — | no driver-scoped history endpoint found |
| D71 | Parcel history | Driver | MISSING-UI | none | NOT STARTED | — | no driver-scoped history endpoint found |
| D72 | Notifications | Driver | EXISTS | shared NotificationsScreen | NOT STARTED | NOTIFICATIONS | GET /notifications |
| D73 | Help & support | Driver | EXISTS | shared SupportScreen | NOT STARTED | SUPPORT | /support/tickets |
| D74 | Settings | Driver | EXISTS | shared SettingsScreen | NOT STARTED | SETTINGS | — |
| D75 | Account security | Driver | MISSING-UI | none | NOT STARTED | SETTINGS | — |
| D76 | Delete account | Driver | EXISTS | shared | NOT STARTED | SETTINGS | DELETE /users/me |

## 3. Admin — A01…A60
| ID | Screen | App | Existing | Implementation found | New glass design | Navigation | Backend |
|---|---|---|---|---|---|---|---|
| A01 | Admin login | Admin | EXISTS | admin-site/index.html + backend/admin/admin.html (TWO admin UIs exist) | NOT STARTED | entry | POST /auth/login (admin role) |
| A02 | Authentication verification | Admin | PARTIAL | token refresh only | NOT STARTED | — | POST /auth/refresh |
| A03 | Dashboard loading | Admin | MISSING-UI | no skeleton | NOT STARTED | — | — |
| A04 | Main overview | Admin | EXISTS | admin-site #section-dashboard | NOT STARTED | sidebar | GET /admin/stats (perm stats.view) |
| A05 | Live platform monitoring | Admin | PARTIAL | no live endpoint beyond stats | NOT STARTED | sidebar | GET /admin/stats |
| A06 | Analytics overview | Admin | PARTIAL | admin-site #section-analytics | NOT STARTED | sidebar | GET /admin/stats |
| A07 | Detailed reports | Admin | MISSING-UI | none | NOT STARTED | — | GET /admin/finance (date filters unverified) |
| A08 | Users list | Admin | EXISTS | #section-users | NOT STARTED | sidebar | GET /admin/users |
| A09 | User details | Admin | PARTIAL | not verified in UI | NOT STARTED | A08 → A09 | GET /admin/users/:id |
| A10 | Edit user | Admin | PARTIAL | not verified | NOT STARTED | A09 | PATCH /admin/users/:id (users.manage) |
| A11 | User account status | Admin | EXISTS | suspend/activate | NOT STARTED | A09 | PATCH /admin/users/:id |
| A12 | Drivers list | Admin | EXISTS | #section-drivers | NOT STARTED | sidebar | GET /admin/drivers |
| A13 | Driver details | Admin | PARTIAL | partial | NOT STARTED | A12 → A13 | GET /admin/drivers |
| A14 | Driver verification | Admin | PARTIAL | approve/reject buttons | NOT STARTED | A13 | POST /admin/drivers/:id/approve|reject (drivers.approve) |
| A15 | Document review | Admin | PARTIAL | document viewer not verified | NOT STARTED | A14 | GET /admin/drivers/:id/documents · POST …/documents/:docId/review |
| A16 | Driver account management | Admin | PARTIAL | via users patch | NOT STARTED | A13 | PATCH /admin/users/:id |
| A17 | Driver vehicle management | Admin | NO-BACKEND | no admin vehicle endpoint | NOT STARTED | — | NONE |
| A18 | All rides | Admin | EXISTS | #section-orders | NOT STARTED | sidebar | GET /admin/rides (rides.view) |
| A19 | Active rides | Admin | PARTIAL | filter only | NOT STARTED | A18 | GET /admin/rides |
| A20 | Ride details | Admin | NO-BACKEND | no admin ride-by-id endpoint | NOT STARTED | — | NONE (GET /rides/:id is owner-scoped) |
| A21 | Ride monitoring | Admin | NO-BACKEND | no route/positions for admin | NOT STARTED | — | NONE |
| A22 | Admin ride cancellation | Admin | NO-BACKEND | no admin-scoped cancel (cancel endpoints are owner/driver-scoped); no cancellation permission | NOT STARTED | — | NONE (needs rides.cancel permission + audit) |
| A23 | All deliveries | Admin | EXISTS | #section-deliveries | NOT STARTED | sidebar | GET /admin/goods-deliveries, /admin/food-orders |
| A24 | Active deliveries | Admin | PARTIAL | filter | NOT STARTED | A23 | same |
| A25 | Delivery details | Admin | NO-BACKEND | no admin by-id endpoint | NOT STARTED | — | NONE |
| A26 | Goods management | Admin | PARTIAL | goods tab | NOT STARTED | A23 | GET /admin/goods-deliveries |
| A27 | Admin delivery cancellation | Admin | NO-BACKEND | no admin-scoped cancel | NOT STARTED | — | NONE |
| A28 | All parcels | Admin | PARTIAL | backend/admin/admin.html; admin-site has no parcels section | NOT STARTED | sidebar | GET /admin/parcels (parcels.view) |
| A29 | Parcel details | Admin | NO-BACKEND | no admin by-id endpoint | NOT STARTED | — | NONE |
| A30 | Parcel tracking | Admin | NO-BACKEND | owner-scoped only | NOT STARTED | — | NONE for admin |
| A31 | PIN verification status | Admin | PARTIAL | delivery_pin_attempts exists in DB; not exposed | NOT STARTED | — | partial (data exists, not in admin response — unverified) |
| A32 | Admin parcel cancellation | Admin | NO-BACKEND | no admin-scoped cancel | NOT STARTED | — | NONE |
| A33 | Financial overview | Admin | EXISTS | admin.html finance | NOT STARTED | sidebar | GET /admin/finance (finance.view) |
| A34 | Commission management | Admin | PARTIAL | only commission_rate in config | NOT STARTED | A41 | PATCH /admin/config (super_admin) |
| A35 | Individual driver commission | Admin | NO-BACKEND | BACKEND GAP (no due/paid/outstanding per driver) | NOT STARTED | — | NONE |
| A36 | Commission monitoring | Admin | NO-BACKEND | BACKEND GAP | NOT STARTED | — | NONE |
| A37 | Weekly settlements | Admin | NO-BACKEND | BACKEND GAP | NOT STARTED | — | NONE |
| A38 | Unpaid commissions | Admin | NO-BACKEND | BACKEND GAP | NOT STARTED | — | NONE |
| A39 | Commission payment verification | Admin | NO-BACKEND | POST /admin/payments/:id/confirm exists for PASSENGER digital payments, not commissions | NOT STARTED | — | NONE for commissions |
| A40 | Financial history | Admin | EXISTS | transactions list | NOT STARTED | A33 | GET /admin/finance/transactions |
| A41 | Pricing overview | Admin | PARTIAL | config view | NOT STARTED | sidebar | GET /admin/config (config.view) |
| A42 | Ride pricing | Admin | PARTIAL | per_km_car_dzd / base_fare_car_dzd (default 40/km, 250 base) | NOT STARTED | A41 | PATCH /admin/config (super_admin ONLY) |
| A43 | Motorcycle pricing | Admin | PARTIAL | per_km_motorcycle_dzd / base_fare_motorcycle_dzd | NOT STARTED | A41 | PATCH /admin/config |
| A44 | Delivery pricing | Admin | NO-BACKEND | SPEC MISMATCH: spec says moto food 90 DZD/km + courier 60 DZD/km; backend has food_delivery_fee_dzd FLAT 150 and parcel_per_km_dzd 30 (no per-km food rate) | NOT STARTED | A41 | needs decision (see §Decisions) |
| A45 | Commission percentage | Admin | PARTIAL | commission_rate (0–0.5) | NOT STARTED | A41 | PATCH /admin/config |
| A46 | Pricing change confirmation & history | Admin | PARTIAL | audit log exists; no confirm dialog / old→new diff UI | NOT STARTED | A41 | GET /admin/audit |
| A47 | Staff management | Admin | EXISTS | admin.html staff UI | NOT STARTED | sidebar | GET /admin/staff (super_admin) |
| A48 | Create staff account | Admin | EXISTS | admin.html | NOT STARTED | A47 | POST /admin/staff |
| A49 | Staff details | Admin | PARTIAL | partial | NOT STARTED | A47 | GET /admin/staff |
| A50 | Edit staff permissions | Admin | EXISTS | admin.html | NOT STARTED | A49 | PATCH /admin/staff/:id/permissions · suspend · reactivate |
| A51 | Permission matrix | Admin | PARTIAL | permission list exists; spec's 16 categories must be mapped to the 22 real permissions | NOT STARTED | A50 | backend perms |
| A52 | Roles management | Admin | NO-BACKEND | only admin / super_admin roles; no role CRUD | NOT STARTED | — | NONE |
| A53 | Staff activity log | Admin | EXISTS | audit view | NOT STARTED | sidebar | GET /admin/audit (audit.view) |
| A54 | General settings | Admin | PARTIAL | config | NOT STARTED | #section-settings | GET/PATCH /admin/config |
| A55 | Notification settings | Admin | NO-BACKEND | none | NOT STARTED | — | NONE |
| A56 | Language settings | Admin | PARTIAL | admin-site data-i18n | NOT STARTED | topbar | client-side |
| A57 | Admin profile | Admin | MISSING-UI | none | NOT STARTED | — | GET /users/me |
| A58 | Security settings | Admin | MISSING-UI | none | NOT STARTED | — | NONE |
| A59 | Audit logs | Admin | EXISTS | audit view | NOT STARTED | sidebar | GET /admin/audit |
| A60 | Help & documentation | Admin | MISSING-UI | none | NOT STARTED | — | — |

## 4. Existing screens outside the spec
| ID | Screen | App | Existing | Implementation | New glass design | Navigation | Backend |
|---|---|---|---|---|---|---|---|
| X01 | BUBU chat assistant | Shared | EXISTS | A: BubuChatScreen · iOS: BubuChatView (rule-based, not LLM) | NOT STARTED | BUBU_CHAT | POST /bubu/chat, GET /bubu/chat/history |
| X02 | Offline (SMS) request | Passenger | EXISTS | A: OfflineRequestScreen/SmsConfirmationCard · iOS: OfflineRequestView | NOT STARTED | OFFLINE_REQUEST | POST /offline-requests (inbound SMS NOT built) |
| X03 | Sync queue list | Shared | EXISTS | A: SyncListScreen | NOT STARTED | SYNC_LIST | POST /sync/queue, GET /sync/records |
| X04 | Food restaurants list | Passenger | EXISTS | A: RestaurantsScreen | NOT STARTED | FOOD_RESTAURANTS | GET /restaurants |
| X05 | Restaurant menu | Passenger | EXISTS | A: RestaurantMenuScreen | NOT STARTED | FOOD_MENU | GET /restaurants/:id/menu |
| X06 | Food cart | Passenger | EXISTS | A: FoodCartScreen | NOT STARTED | FOOD_CART | — |
| X07 | Food checkout | Passenger | EXISTS | A: FoodCheckoutScreen | NOT STARTED | FOOD_CHECKOUT | POST /food-orders |
| X08 | Courier food orders | Driver | EXISTS | A: CourierFoodOrdersScreen | NOT STARTED | DRIVER_FOOD_DELIVERIES | /food-orders/:id/accept|status|confirm-delivery |
| X09 | Safety views | Shared | EXISTS | iOS: SafetyViews (no Android equivalent verified) | NOT STARTED | — | — |
| X10 | Offline banner | Shared | EXISTS | A/iOS: OfflineBanner | NOT STARTED | global | NetworkMonitor |
| X11 | Driver withdrawal | Driver | EXISTS | iOS: WithdrawalView | NOT STARTED | DRIVER_EARNINGS | POST/GET /drivers/withdrawals |
| X12 | Support tickets (list/thread) | Shared | EXISTS | SupportScreen/SupportViews | NOT STARTED | SUPPORT | /support/tickets/* |

## 5. State coverage (spec Part 7) — current reality
Loading / empty / error / offline states exist only in scattered form (OfflineBanner, NetworkMonitor, sync queue).
No screen has the full state matrix (default, loading, empty, error, success, disabled, offline, permission-denied,
validation, confirmation). That matrix is part of every row above and is not started.
