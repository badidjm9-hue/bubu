# BUBU Android — UI Redesign Plan (audit → implementation order)

**Status:** PLAN ONLY. No code was rewritten. This file is the work order for the
redesign pass. Every change below is visual only: same screens, same navigation
routes, same ViewModels, same API calls, same strings, same flows. Nothing is
deleted, no feature is added, no QR/barcode scan anywhere.

**Why this plan exists:** build #7 (branch `fix/android-kotlin-56`) works
functionally on Appetize.io, but the user reports the design is a disaster and
nothing like the approved design. The audit confirmed all six reported defects
in code AND in the user's 25 s screen recording (frames extracted to
`/tmp/bubu-audit-frames/` — ephemeral, re-extract from the recording if needed).

**Target design (do NOT invent a new direction):** the APPROVED original
KHERJA/BUBU prototype design (`app-interfaces`, 29 screens) as mirrored by the
iOS app (`ios/KHERJA/`). Official colours Royal Blue `#075BFF`, Burgundy
`#85003F`, White `#FFFFFF`, Light Gray `#F7F8FC`. Premium minimalist,
Apple-HIG style: white cards on a light-grey page, 12 dp corners, soft
shadows, clear type hierarchy, one primary action per screen. BUBU mascot is
the light sky-blue fluffy hooded blob (fur `#8EC5EE`, face/hands `#8FAFFF`,
dot eyes, tiny smile, blush) — assets already in `res/drawable/` (`bubu.png`,
`bubu_logo.png`, `bubu_light_blue.png`).

**Reference files (read before implementing):**
- iOS visual language: `ios/KHERJA/Utilities/Theme.swift`
  (`kherjaPrimaryButton` = prominent, royal blue, large) and
  `ios/KHERJA/Views/Passenger/PassengerHomeView.swift` (map on top 240 pt,
  greeting `.title2` bold, saved places as bordered buttons with a map-pin
  icon, ONE primary "Book ride" button full width, Goods + Offline as two
  bordered secondary buttons side by side).
- iOS driver home / settings / profile views in `ios/KHERJA/Views/` mirror
  the same card + list-row language for the driver side.

---

## 0. Defects verified (code location → visible symptom)

| # | Defect | Root cause (file:line area) | Seen in recording |
|---|--------|-----------------------------|-------------------|
| 1 | Placeholder map (grey box, drawn line, "Placeholder map — replaced by Google Maps once an API key is added") | `ui/shared/Common.kt` `KherjaMap`/`MapPlaceholder`; `AndroidManifest.xml` has the Maps API key commented out, no key exists | Home + Active Trip |
| 2 | All buttons identical blue pills, no hierarchy | `ui/shared/Common.kt` `KherjaButton` is the ONLY button style (royal blue, M3 default stadium shape); `ui/shared/SettingsScreens.kt` uses raw M3 `Button` (also royal blue) x8 | Every screen |
| 3 | Text overlaps/ghosts during transitions ("My Rides" over "Send a parcel", "Profile" over "Hello, Samira") | No `enterTransition`/`exitTransition` on either `NavHost` (`MainActivity.kt`, `PassengerFlow.kt`, `DriverFlow.kt`) → navigation-compose 2.8 default fade+scale draws BOTH screens at once; screen roots have NO background modifier, so the outgoing screen shows through the incoming one | Tab switches |
| 4 | Bottom nav: "Profile" label overlaps the BUBU icon; nav has no icons and no selected state | `PassengerFlow.kt` / `DriverFlow.kt`: `NavigationBarItem(selected = false, …, icon = {})` — selected is hardcoded false, icon lambda is EMPTY; `MainActivity.kt` puts the BUBU `floatingActionButton` on the OUTER Scaffold, so it floats over the INNER Scaffold's bottom bar | Always (bottom right) |
| 5 | Settings = tall stack of identical blue buttons | `ui/shared/SettingsScreens.kt` `SettingsScreen`: 8 raw full-width `Button`s in a row (Sync, Support, Saved places, Payment methods, Privacy, Terms, Delete account, Sign out) | Settings |
| 6 | Flat white screens: no cards, shadows, illustrations, spacing rhythm | `ui/theme/Theme.kt`: `background = White`, `surface = White`, NO custom `Typography`, NO custom `Shapes`; `PlaceCard`/`FareCard`/`DriverCard` in `Common.kt` are flat `LightGray`/`White` boxes with no border/elevation; every screen uses `padding(16.dp)` + ad-hoc `Spacer(8/12/16.dp)` | Every screen |

Also confirmed in frames: Profile screen is "Samira / phone / ★ 5.0" + 4
identical pills and a huge empty white area; the "1 item(s) pending sync"
banner is fine as-is. Auth screens are the least broken (BUBU image + logo
present) and need polish only.

---

## 1. Design-system foundation — do FIRST, everything else builds on it

### 1.1 `ui/theme/Theme.kt` — CHANGE
- `LightColors.background` = `LightGray` (`#F7F8FC`), NOT white. The prototype
  page background is light grey; white is reserved for cards. Keep dark scheme
  as-is (dark mode is out of scope for this pass; do not redesign it).
- Add a `Typography` object: display/headline scale matching the prototype —
  screen title 24 sp bold (`headlineSmall` is currently used inconsistently),
  section title 17 sp semibold, body 15 sp, caption 12 sp secondary grey
  (`#6B7280`, already `onSurfaceVariant`). Do NOT change font family (system
  font, Apple-HIG minimalism).
- Add a `Shapes` object: card = `RoundedCornerShape(12.dp)`, primary button =
  `RoundedCornerShape(14.dp)` (NOT the M3 stadium pill), text field =
  `RoundedCornerShape(12.dp)`, bottom sheet/dialog = 16 dp top corners.
- Wire `MaterialTheme(colorScheme, typography, shapes)` in `KherjaTheme`.

### 1.2 NEW file `ui/theme/KherjaDesign.kt` — CREATE (single source of truth)
All new shared visual components live here; screens must stop hand-rolling
boxes/buttons. Keep every existing behaviour (click handlers, enabled logic,
semantics/content-descriptions) — only the visuals change.
- `KherjaCard(modifier, onClick?)`: white surface, 12 dp corners, 1 dp
  `Color(0xFFE5E7EB)` border, elevation 2 dp (`shadow` + `surface`), 16 dp
  inner padding. This is THE card for every list row, fare, driver, place,
  parcel, request, earning and ticket row.
- Button hierarchy (all min 48 dp high, 14 dp corners, semibold label):
  - `KherjaPrimaryButton` — royal blue fill, white text. Exactly ONE per
    screen (the main action). Replaces `KherjaButton` default usage.
  - `KherjaSecondaryButton` — white fill, 1.5 dp royal-blue border, royal-blue
    text. For the second action on a screen (Goods / Offline on Home, View
    trip, Retry).
  - `KherjaTextButton` / `KherjaDestructiveTextButton` — no fill, royal-blue
    (or burgundy) text. For tertiary actions (Cancel, Decline, Mark read).
  - Destructive stays burgundy fill ONLY for genuinely destructive confirms
    (Sign out, Delete account, Cancel ride) — keep the existing
    `isDestructive` semantics, change the shape/typography only.
- `KherjaListRow(icon?, title, subtitle?, trailing?, onClick)`: white card
  row, 56 dp min height, leading icon in a 40 dp light-grey rounded square,
  chevron trailing. Replaces every "stack of blue buttons that navigates".
- `KherjaSectionHeader(text)`: 17 sp semibold + 12 dp top / 8 dp bottom
  spacing. Replaces bare `SectionTitle` + ad-hoc title Texts.
- `KherjaAvatar(name, size)`: 56 dp circle, light-blue `#8EC5EE` tinted
  background with initials in royal blue (no invented photo). Used on
  Profile / DriverCard / rider rows.
- Spacing tokens: screen padding 16 dp, section gap 20 dp, card gap 12 dp,
  inner gap 8 dp. Replace the ad-hoc `Spacer(8/12/16.dp)` scatter with these.
- `KherjaChip` (selected = royal-blue tint background + royal-blue text;
  unselected = light-grey background + dark text) to replace raw `FilterChip`
  usage for vehicle / category / size pickers (same selection logic).

### 1.3 `app/build.gradle.kts` — CHANGE (1 line)
- Add `implementation("androidx.compose.material:material-icons-extended")`
  (same BOM as the other Compose deps). No `Icons.*` usage exists today and
  no icon dependency is declared — the bottom nav needs real icons (below).
  No other dependency change.

### 1.4 `res/values/themes.xml` — CHANGE
- `android:statusBarColor` = `@color/light_gray` (was white) so the status
  bar matches the new light-grey page background. `windowLightStatusBar`
  stays true.

---

## 2. Root-cause fixes (P0 — must land before any screen polish)

### 2.1 Transition ghosting — `MainActivity.kt`, `PassengerFlow.kt`, `DriverFlow.kt`
- Add EXPLICIT transitions to all three `NavHost`s (outer in
  `MainActivity.kt`, inner in both flows):
  - Tabs (bottom-nav destinations): NO animation (`EnterTransition.None` /
    `ExitTransition.None`) — tab switches must be instant, like iOS
    `TabView`. This alone kills the "My Rides over Home" ghost.
  - Push screens (Book ride, Finding driver, Active trip, Parcel tracking,
    Goods, Offline, Settings, BUBU chat, driver register/documents):
    `slideInHorizontally { it } + fadeIn` on enter,
    `slideOutHorizontally { -it } + fadeOut` on exit, 250 ms, and
    `popEnterTransition`/`popExitTransition` mirrored. Keep the existing
    `popUpTo`/`launchSingleTop` logic untouched.
- Give EVERY screen root a solid background: add
  `.background(MaterialTheme.colorScheme.background)` to the root
  `LazyColumn`/`Column` of every screen (or a shared `ScreenScaffold`
  wrapper in `KherjaDesign.kt`). This is the belt-and-braces fix: even during
  any remaining crossfade, the outgoing screen cannot show through.
- Respect reduced motion: when `SettingsViewModel.animationsAllowed` is
  false, use `EnterTransition.None`/`ExitTransition.None` everywhere
  (same rule BUBU already follows).

### 2.2 Bottom navigation — `PassengerFlow.kt`, `DriverFlow.kt`
- Replace `NavigationBarItem(selected = false, icon = {})` with a REAL
  selected state: track the current destination
  (`innerNav.currentBackStackEntryAsState()`), `selected = currentRoute ==
  route`. Selected item: royal-blue icon + label; unselected: grey
  (`#6B7280`). Keep the 5 tabs and the existing `popUpTo`/`launchSingleTop`
  navigation logic.
- Icons (Material icons-extended, filled when selected / outlined when not):
  - Passenger: Home, My Rides (`DirectionsCar`), Parcel (`Inventory` /
    `LocalShipping`), Activity (`History`), Profile (`Person`).
  - Driver: Dashboard (`Dashboard`), Requests (`Inbox` / `Assignment`),
    Active Trip (`Navigation`), Earnings (`AccountBalanceWallet`),
    Profile (`Person`).
- `NavigationBar` container: white background, 1 dp top border
  (`#E5E7EB`), label 11 sp. Do NOT change tab order or labels/strings.

### 2.3 BUBU companion overlaps the bottom nav — `MainActivity.kt`, `ui/shared/BubuCompanion.kt`
- Root cause: BUBU is the `floatingActionButton` of the OUTER Scaffold while
  the bottom bar lives on the INNER Scaffold — the FAB floats over the
  "Profile" tab. Fix: move `BubuCompanion` OUT of the outer Scaffold and
  into each flow's Scaffold as its `floatingActionButton` with
  `contentPadding` that clears the bar, OR keep it outer but add
  `Modifier.padding(bottom = 88.dp)` (nav-bar height + margin) so it floats
  ABOVE the bar, bottom-end, never covering a tab label. Preferred: move it
  into the flow Scaffolds (same visibility rule: only when authenticated and
  `bubuEnabled`).
- `BubuCompanion.kt`: keep the 64 dp bubble, bob animation and × dismiss.
  Add a 2 dp white ring + soft shadow so it reads as a floating button, not
  a stray image. Tip bubble: white card with border (not flat `LightGray`).

---

## 3. Map — `ui/shared/Common.kt` (`KherjaMap`, `MapPlaceholder`), `AndroidManifest.xml`

Defect 1 has two parts; the plan covers both, in order:
1. **Immediate (code, no user action): redesign the placeholder so it stops
   looking broken.** Replace the current `#DCE9F7` box + thin line with a
   styled illustrated map: light-grey `#EEF1F6` base, a faint street grid
   (thin white/grey lines), a few block shapes, the Hay Hydra → Grande
   Poste route drawn in royal blue with a burgundy destination pin and a
   royal-blue pickup pin (keep the existing Canvas approach, richer
   drawing), plus a small white caption chip "Algiers — 36.7538, 3.0588".
   Keep the honest note string (`map_placeholder_note`) but render it as a
   small grey caption UNDER the map, not as a confession inside it. Keep
   `hasGoogleMapsApiKey` / `KherjaMap` logic untouched: the live map still
   wins automatically when a key exists.
2. **Real map (needs the USER, not code):** a Google Maps API key. The
   manifest already has the commented-out `com.google.android.geo.API_KEY`
   meta-data and `KherjaMap` already renders a live `GoogleMap` when a key
   is present — zero code change needed once the key exists. The user must
   create a Google Cloud project with Maps SDK for Android enabled and
   supply the key (billing must be enabled on the project; Google gives a
   monthly free credit). Until then, ship (1). Do NOT invent a key and do
   NOT switch map providers (Maps Compose 4.4.2 + play-services-maps 19.0.0
   are already wired).

---

## 4. File-by-file screen plan (priority order)

### P0 — Home + bottom nav (the first thing the user sees)

**`ui/screens/passenger/PassengerFlow.kt`** — `PassengerHomeScreen`
- Layout (mirror iOS `PassengerHomeView`): map FIRST (240 dp, full width,
  12 dp corners), then greeting "Hello, Samira" (24 sp bold), then a white
  `KherjaCard` containing pickup → destination rows (pin icons, divider
  between them) — replace the two separate flat `PlaceCard`s.
- ONE primary button: "Book a ride" (royal blue, full width).
- Second row: two `KherjaSecondaryButton`s side by side — "Send goods" and
  "Request offline (SMS)" (same actions, same destinations).
- Saved places: replace the plain "• name" Texts with tappable
  `KherjaListRow`s (pin icon, place name, chevron) that set the destination
  and open Book Ride (same behaviour as iOS).
- "Nearby drivers": replace the grey small text with a small card row
  (car icon + "3 drivers nearby" + green dot). No invented data — the
  hardcoded `3` stays until the server supplies it.
- Screen root: light-grey background (see §2.1).

**`ui/screens/passenger/PassengerFlow.kt`** — `BookRideScreen`
- Pickup/destination fields inside ONE white card (two fields + divider),
  with pin icons; keep the same `OutlinedTextField` behaviour.
- Vehicle picker: replace the two `FilterChip`s with two `KherjaCard`
  options side by side (Car / Motorcycle) showing the icon, name and fare
  (850 DA / 400 DA) — selected card gets a royal-blue border + tint.
- Fare estimates: each `FareCard` becomes a white card (see §5
  `Common.kt`); the "Confirm" button is the single primary button.
- Payment method: same card-option treatment as vehicle (Cash / Card).

**`ui/screens/passenger/PassengerFlow.kt`** — `MyRidesScreen`, `ActivityScreen`
- Every ride/parcel row becomes a `KherjaCard`: route title (15 sp
  semibold), fare + vehicle + status line (grey), `SyncStateBadge` trailing.
  Keep the same data, order and empty-state strings.
- Activity: two sections ("Rides", "Parcels") with `KherjaSectionHeader`s
  and card rows instead of bullet Texts.

**`ui/screens/passenger/PassengerFlow.kt`** — `PassengerProfileScreen`
- Header card: `KherjaAvatar` (initials) + name (20 sp bold) + phone (grey)
  + ★ rating row. Replace the bare Texts.
- Replace the 4 blue pills (Settings / Notifications / Support / Sign out)
  with `KherjaListRow`s in ONE white card (icon + label + chevron);
  Sign out becomes a burgundy text row at the bottom of the same card
  (destructive, but not a full-width burgundy pill). Same destinations and
  same sign-out flow.

**`ui/screens/passenger/PassengerFlow.kt`** — `ActiveTripScreen`
- Map on top (240 dp), then a white driver card (avatar + name + car/plate
  + ★), then a fare card (fare large bold + ETA + sync badge), then
  SOS/Share as two secondary buttons (burgundy-outline SOS, blue-outline
  Share — keep the same intents). Payment + rating sections each in their
  own white card; stars row keeps the same 5-star buttons but larger
  (40 dp targets) with the selected star in royal blue.
- Remove the demo "driver_trip_complete" button's primary styling — it is a
  DEBUG progression control: render it as a small grey text button at the
  bottom, clearly secondary (do not delete it; the offline/DEBUG flow needs
  it).

**`ui/screens/driver/DriverFlow.kt`** — all five tabs (same bottom-nav fix
as §2.2)
- `DriverDashboardScreen`: greeting card (avatar + name + approval badge —
  the approval status becomes a coloured pill: green approved / amber
  under-review / burgundy rejected/suspended); online/offline becomes a
  full-width card with a big switch and a status dot (green online / grey
  offline); map 240 dp; "Today" becomes an earnings card (trips count +
  net earnings large bold); "Documents" becomes a secondary button, not a
  primary pill.
- `DriverRequestsScreen`: each request becomes a `KherjaCard` (route title,
  fare + vehicle, distance to pickup, sync/state); Accept = primary button,
  Decline = destructive TEXT button (not a second full-width pill);
  counter-offer section inside the same card (field + "Send counter" as a
  secondary button).
- `DriverActiveTripScreen`: same structure as passenger Active Trip (map,
  route card, fare card); the three trip-advance buttons become ONE primary
  button for the CURRENT step + the other steps as secondary/text buttons
  (the current step is the only primary action; today all three are
  identical blue pills).
- `DriverEarningsScreen`: earnings summary card (gross / commission / net
  with net large bold), withdraw section in its own card, trip history as
  card rows instead of bullet Texts.
- `DriverProfileScreen`: same treatment as passenger Profile (avatar header
  card + list rows for Settings / Documents / Sign out).
- `DriverRegisterScreen` / `DriverDocumentsScreen`: form fields inside a
  white card; vehicle-type picker as two card options; document-type chips
  become a `KherjaChip` row; uploaded documents as card rows with a status
  pill. Same fields, same validation, same upload flow.

### P1 — Auth, Settings, Parcel, Goods, Negotiation, Offline

**`ui/screens/auth/AuthFlow.kt`**
- Keep the BUBU image + `bubu_logo` (they already match the brand). Polish:
  put the phone/OTP/profile form inside a white card with 12 dp corners on
  the light-grey background; title 22 sp bold above the card; the role
  picker (Rider/Driver) becomes two card options side by side (same
  selection logic); error text gets a burgundy-tinted background chip
  instead of bare red text; "Send code" / "Verify" / "Continue" are the
  single primary buttons. OTP field: 6-digit, centred, 20 sp, letter
  spacing — same 6-digit logic.

**`ui/shared/SettingsScreens.kt`** — `SettingsScreen` (defect 5, the worst
offender)
- Group into white cards with section headers: Language card (language rows
  with a radio/check trailing instead of a Switch per language — keep the
  same `setLanguage` calls), BUBU card (two `SettingRow`s with switches,
  unchanged logic), Notifications card (one switch row), About card
  (version row).
- Replace the 8 full-width blue `Button`s with `KherjaListRow`s in ONE
  "Account" white card: Sync list, Support, Saved places, Payment methods,
  Privacy Policy, Terms of Service (icon + label + chevron each), then
  Delete account (burgundy text row) and Sign out (burgundy text row).
  Same destinations, same delete dialog, same sign-out.
- `SupportScreen`: category chips → `KherjaChip` row; subject/message
  fields in a white card; ticket rows → `KherjaCard`s with status pill.
- `NotificationsScreen`: toggle rows in a card; notification rows →
  `KherjaCard`s; "Mark as read" stays a text button.
- `PaymentMethodsScreen`: Cash card (green check + "works") and Card card
  (greyed "coming soon" + EDAHABIA note) — same copy, card presentation.
- `SyncListScreen` / `PendingSyncList`: pending rows → cards with
  `SyncStateBadge`; Retry stays primary.

**`ui/screens/passenger/ParcelScreens.kt`**
- `ParcelBookingScreen`: form fields in ONE white card; size picker as
  three card options (Small/Medium/Large with the size icon); price shown
  in a fare card (large bold + "estimated" caption); "Book parcel" single
  primary button; existing parcels as card rows.
- `ParcelTrackingScreen`: header card (recipient + price + sync badge +
  PIN shown in a burgundy-tinted chip — PIN display is existing behaviour,
  keep it); the 7 stages become a proper timeline: vertical royal-blue
  line, filled check circles for done stages, a pulsing royal-blue dot for
  the current stage, grey hollow circles for upcoming — replace the
  ✓/●/○ text glyphs. PIN entry in its own card; Confirm = primary,
  Retry = secondary, Cancel = destructive text.

**`ui/screens/passenger/GoodsDeliveryScreens.kt`**
- Category picker: 4 card options in a 2×2 grid (Food / Parcel / Clothes /
  Documents) with icons, selected = royal-blue border. Same categories,
  same food note.
- Form in a white card; fare + payment in a second card; created-delivery
  + PIN in a highlighted card (PIN large bold, same as today); delivery
  list rows → `KherjaCard`s with status pill; detail + PIN confirm in a
  card. No restaurant/menu feature (unchanged).

**`ui/screens/passenger/NegotiationScreens.kt`**
- `ProposedPriceSection`: price shown large bold in a card with the slider
  (royal-blue track) + exact field; suggested fare as grey caption.
- `DriverOffersList`: each offer → `KherjaCard` (driver name, price large
  bold, counter-offer badge in burgundy tint when applicable); Accept =
  primary, Decline = destructive text; counter field + "Send new offer" =
  secondary.
- `AgreedFareScreen`: success card — big check circle (royal blue), agreed
  fare 28 sp bold, route, driver card, "View trip" primary.
- `FindingDriverNegotiationScreen`: searching state gets a BUBU illustration
  (`bubu.png` 96 dp) + "Finding a driver…" + animated dots (already have
  the typing-dots pattern in `BubuChatScreen`); offers list as cards.

**`ui/screens/passenger/OfflineScreens.kt`**
- `OfflineRequestScreen`: explainer card at top (BUBU + "No internet? No
  problem." + how SMS works — same copy, card presentation); form in a
  white card; the SMS preview in a bordered monospace-ish card (same
  `smsText()`); Submit = primary, "Send SMS" = secondary; saved requests
  as card rows with status pill.
- `SmsConfirmationCard`: pending vs confirmed as a status card (amber
  pending / green confirmed) with the SMS text and "Check status" as a
  secondary button. Never show "booked" early (unchanged rule).

### P2 — Chat, companion, legal, saved places, banner (polish only)

**`ui/screens/shared/BubuChatScreen.kt`** — mostly good already (bubbles,
avatar, quick chips). Polish: header card with BUBU avatar + name + online
dot; user bubbles royal blue (keep), BUBU bubbles white with 1 dp border
(was flat light grey); input row in a white card with a round royal-blue
send button (icon `Send`) instead of the rectangular button; quick chips →
`KherjaChip`s. Same messages, actions, retry and rate-limit behaviour.

**`ui/shared/BubuCompanion.kt`** — keep size/logic; add the white ring +
shadow (§2.3); tip bubble becomes a white card with border.

**`ui/shared/LegalScreens.kt`** — body text in a white card, 15 sp,
1.5 line height; "updated / cached" as grey captions in a header row.
Same fetch/cache logic.

**`ui/shared/SavedPlacesScreen.kt`** — place rows → `KherjaCard`s with pin
icon; Add = primary button; Edit/Delete = text buttons inside the card.
Same dialog, same CRUD.

**`ui/shared/OfflineBanner.kt`** — offline banner: amber-tinted card with
an icon (was a flat `#FFE8CC` strip); pending-sync banner: light-grey card
with the count; keep the same wording and honesty rules.

**`ui/screens/shared/SplashIntroScreen.kt`** — NO CHANGE. The intro
(logo → video → app) is approved and working. Verify only: it already
respects reduced motion and tap-to-skip.

### P3 — Shared components (`ui/shared/Common.kt`)

- `KherjaButton`: KEEP the name/signature (every screen calls it) but
  re-implement it as the primary style from §1.2 (14 dp corners, semibold
  15 sp label) and ADD `KherjaSecondaryButton` /
  `KherjaDestructiveButton` / `KherjaTextButton` siblings. Screens migrate
  call-by-call per §4 (mechanical: pick the right variant per the plan).
- `PlaceCard` / `FareCard` / `DriverCard`: rebuild on `KherjaCard`
  (white, border, elevation) + leading icon + avatar where applicable.
  `DriverCard` gains the `KherjaAvatar` and a ★ row with the rating in
  royal blue.
- `SyncStateBadge`: keep colours/labels; add a 6 dp status dot before the
  label.
- `SosShareRow`: SOS = burgundy-outline secondary button, Share = secondary
  button; note stays grey caption.
- `SectionTitle`: delegate to `KherjaSectionHeader`.
- `MapPlaceholder`: see §3.

---

## 5. What is OUT of scope (do not do)

- No new features, no new screens, no new navigation, no string changes
  (all copy stays; only presentation changes).
- No Google Maps API key invention — the key comes from the user (§3.2).
- No new design direction, no gradients/gloss/glassmorphism, no colour
  changes (official palette is fixed), no BUBU redesign (approved light
  sky-blue blob only).
- No QR/barcode scan anywhere; parcel stays PIN-only.
- No functional/logic changes: same ViewModel calls, same API, same
  validation, same offline honesty rules, same reduced-motion behaviour.
- iOS is untouched by this plan (Android only). The iOS app already mirrors
  the approved design; it is the reference, not the patient.

---

## 6. Implementation order (suggested commit sequence)

1. §1.1–1.2 design system (`Theme.kt`, NEW `KherjaDesign.kt`,
   `build.gradle.kts` icons dep, `themes.xml`) — build must stay green.
2. §2.1 transitions + solid backgrounds (all three NavHosts).
3. §2.2 bottom nav (both flows) + §2.3 BUBU placement.
4. §3 placeholder-map redesign.
5. §4 P0: Home, Book Ride, My Rides, Activity, Profile (passenger) +
   Driver dashboard/requests/trip/earnings/profile.
6. §4 P1: Auth, Settings (+Support/Notifications/Payment/Sync),
   Parcel, Goods, Negotiation, Offline.
7. §4 P2 polish: chat, companion, legal, saved places, banner.
8. §5 `Common.kt` component migration (can ride along with 5–7 per screen;
   keep `KherjaButton` signature stable so screens compile throughout).

## 7. Verification (after implementation, before telling the user)

- Bitrise build on branch `fix/android-kotlin-56` (or `main` once merged)
  must succeed; install the APK on Appetize.io.
- Visual checklist against the recording's timestamps: Home (map, greeting,
  one primary CTA, saved places as rows), tab switch Home → My Rides (NO
  ghost text), Profile (avatar header + list rows, BUBU clear of the nav
  labels), Settings (cards + list rows, no blue-pill stack), Parcel
  tracking (timeline, not glyphs), Driver dashboard (status pill, earnings
  card).
- Regression: login with demo account `+213555123456` / OTP `123456`
  against `https://bubu-api.onrender.com`, book a ride, open parcel,
  toggle driver online/offline — all flows must work exactly as before.
- Accessibility spot-check: 48 dp touch targets (already enforced),
  TalkBack labels (kept from the existing `semantics` blocks), large-text
  layout (cards must not clip).

---

## 8. File inventory (20 files)

| File | Change |
|---|---|
| `ui/theme/Theme.kt` | Background → `#F7F8FC`, Typography + Shapes |
| `ui/theme/KherjaDesign.kt` | NEW: cards, button hierarchy, list rows, chips, avatar, spacing |
| `app/build.gradle.kts` | Add material-icons-extended |
| `res/values/themes.xml` | Status bar → light grey |
| `MainActivity.kt` | Outer NavHost transitions; move BUBU out of outer Scaffold FAB |
| `ui/shared/Common.kt` | Button/card components, map placeholder, badges |
| `ui/screens/passenger/PassengerFlow.kt` | Bottom nav, Home, Book Ride, My Rides, Activity, Profile, Active Trip |
| `ui/screens/driver/DriverFlow.kt` | Bottom nav, Dashboard, Requests, Active Trip, Earnings, Profile, Register, Documents |
| `ui/screens/auth/AuthFlow.kt` | Card-wrapped forms, card-option role picker |
| `ui/shared/SettingsScreens.kt` | Cards + list rows (Settings/Support/Notifications/Payment/Sync) |
| `ui/screens/passenger/ParcelScreens.kt` | Card forms, 7-stage timeline, PIN card |
| `ui/screens/passenger/GoodsDeliveryScreens.kt` | 2×2 category grid, card forms, PIN card |
| `ui/screens/passenger/NegotiationScreens.kt` | Offer cards, agreed card, searching state with BUBU |
| `ui/screens/passenger/OfflineScreens.kt` | Explainer card, SMS preview card, status card |
| `ui/screens/shared/BubuChatScreen.kt` | Header card, white BUBU bubbles, round send button |
| `ui/shared/BubuCompanion.kt` | White ring + shadow, card tip bubble |
| `ui/shared/LegalScreens.kt` | Card body, caption header row |
| `ui/shared/SavedPlacesScreen.kt` | Card rows |
| `ui/shared/OfflineBanner.kt` | Card banners with icon |
| `ui/screens/shared/SplashIntroScreen.kt` | NO CHANGE (verify only) |
| `AndroidManifest.xml` | NO CODE CHANGE — Maps key is a user decision (§3.2) |

---

## 9. Refinement — reference design (2026-11-30, user voice call, confirmed)

The user confirmed the target is the reference photo EXACTLY:
`workspace/user/files/59EAF7CB-FBA0-4A2C-8313-C2F18C578E51-photo-A651B170-F4CA-4311-A35F-6B401CDEA849.jpg`
— three screens: (1) "Book a Ride" with the cute smiling blue car on a soft
blue sky background with city/palm silhouette; (2) "Hello, Samira" home with
quick actions + "Where to today?" banner + "Your week at a glance" stats;
(3) map with the driver card (Karim B., ★ 4.9, Dacia Logan, plate,
ETA 4 min, Call/Message). All agreed functions stay exactly as they are;
only the look changes to match the picture. Everything must look
aesthetic/premium, not just functional. Colours stay `#075BFF` / `#85003F` /
white / `#F7F8FC`; BUBU stays light sky-blue.

### 9.1 The car image + sky background (the key asset)
- The asset IS in the project: `workspace/bubu/media-generation-bubu-driving-blue-car-0-a4ecdb17-4647-4c26-aa83-a7322784bd7a.webp`
  — the cute smiling blue 3D car with BUBU driving, on the EXACT soft blue
  sky background with mosque domes/minarets, palm trees and city silhouette
  seen behind the car in the reference. (Checked against the alternatives:
  `media-generation-bubu-splash-closeup-car-…webp` is the scared-BUBU splash
  frame with a real street background — wrong mood, do NOT use;
  `media-generation-bubu-3d-hero-…png` is the OLD BUBU design with burgundy
  cap + white face/belly — rejected design, do NOT use.)
- Copied into the app as `res/drawable/bubu_car_hero.webp` (236 KB, WebP
  drawable, loaded with `painterResource` like the other BUBU drawables).
- New shared composable `BubuCarHero(modifier)` in `ui/theme/KherjaDesign.kt`
  (`Image`, `ContentScale.Crop`, `contentDescription = null`, decorative).

### 9.2 `ui/screens/passenger/PassengerFlow.kt` — Home / Book Ride / Active Trip
- **Home** (was: map first + booking card): now matches reference screen 2.
  Greeting split in two lines — "Hello," small grey, first name big bold
  RoyalBlue (new `home_hello_small` string; the old single-line `home_hello`
  stays in strings but is no longer used on Home). Quick-action row of three
  icon + label actions (new strings `home_quick_ride` / `home_quick_food` /
  `home_quick_parcel`): Ride → `BOOK_RIDE`, Food → `GOODS_DELIVERY`
  (the existing Goods flow, Restaurant category — no new feature),
  Parcel → `PARCEL_HOME`. "Where to today?" banner card: text on the left
  ("Where to" dark + "today?" burgundy, new strings `home_where_to_1` /
  `home_where_to_2`, subtext `home_where_to_sub` = "Move around Alger with
  BUBU." — BUBU, not KHERJA, per the rebrand) + `BubuCarHero` cropped on the
  right + burgundy circular arrow button → `BOOK_RIDE`. "Your week at a
  glance" stats row (new strings `home_week_glance`, `home_stats_rides`,
  `home_stats_parcels`): REAL counts only — rides and parcels created in the
  last 7 days from `PassengerViewModel.history` (`StoredRide.createdAtMillis`)
  and `ParcelViewModel.parcels` (`StoredParcel.createdAtMillis`); NO fake
  percentages (the reference's +20%/+10%/+15% have no prior-week baseline,
  so deltas are omitted) and NO Meals column (no data source exists for
  meals). Below the banner/stats, the agreed functions stay in the same
  visual language: pickup → destination card, ONE primary "Book a ride",
  Goods / Offline secondary buttons, saved places rows, nearby-drivers card.
- **Book Ride** (was: plain title + card): now matches reference screen 1.
  Hero area at the top — `BubuCarHero` full-width (~260 dp, Crop) with the
  back affordance + "Book a Ride" title overlaid on the sky; then the white
  card: pickup row (royal-blue pin) / destination row (burgundy pin) with the
  swap control, vehicle pills Car (850 DA) / Moto (400 DA) with radio circles
  (existing `OptionCard`, now with radio indicator), "Total" row (new string
  `ride_total`): selected fare large bold RoyalBlue + "DA". Confirm button
  uses the existing `ride_confirm` string ("Confirm booking", the only
  caller). Fare estimates, `ProposedPriceSection`, payment OptionCards and
  the confirm logic are unchanged, below the main card.
- **Active Trip driver card** (was: plain `DriverCard`): `Common.kt`
  `DriverCard` restyled to reference screen 3 — avatar + name + ★ rating
  (royal blue), vehicle + plate, and the ETA as a big bold RoyalBlue
  "N min" using the REAL `RideRequest.etaMinutes` (existing `?: 4` fallback
  kept). The reference's Call / Message buttons are NOT added: the native
  app's agreed driver-contact actions are SOS + Share (`SosShareRow`,
  unchanged below the card) — adding call/message would be a new function.
- Bottom nav: the reference shows a burgundy circular button in the middle
  of the nav — that is the QR/scan button the user had removed. It stays
  OUT. The 5-tab nav from §4 is unchanged.

### 9.3 `ui/screens/auth/AuthFlow.kt` — start screens after the splash video
- The native app has no separate onboarding/welcome screen (splash →
  phone entry directly); the start screens are the three AuthFlow steps.
- Each step now opens with the car hero: `BubuCarHero` full-bleed at the top
  (image + sky background, ~220 dp), form card below — Phone entry (the old
  `bubu` + `bubu_logo` images at the top are removed), OTP, Profile setup.
  All fields, validation, role picker, OTP logic and navigation unchanged.
- See §10 for the logo on these screens (pending approval — nothing applied).

### 9.4 New strings (EN + FR + AR, added alongside the existing ones)
`home_hello_small`, `home_quick_ride`, `home_quick_food`, `home_quick_parcel`,
`home_where_to_1`, `home_where_to_2`, `home_where_to_sub`,
`home_week_glance`, `home_stats_rides`, `home_stats_parcels`, `ride_total`.
No existing string value is changed. FR/AR translations are the
straightforward equivalents of the EN copy.

### 9.5 File inventory additions (on top of §8)
| File | Change |
|---|---|
| `res/drawable/bubu_car_hero.webp` | NEW: car + sky background asset |
| `res/values/strings.xml` (+ `-ar`, `-fr`) | New reference-copy strings (§9.4) |
| `ui/theme/KherjaDesign.kt` | NEW `BubuCarHero` composable |
| `ui/shared/Common.kt` | `DriverCard` restyled (ETA row, reference layout) |
| `ui/screens/passenger/PassengerFlow.kt` | Home / Book Ride / Active Trip per §9.2 |
| `ui/screens/auth/AuthFlow.kt` | Car hero on all three auth steps per §9.3 |

---

## 10. PENDING APPROVAL — new BU monogram logo (2026-11-30 ~02:45 CET, user voice call)

**Do NOT apply this to code yet. A preview image was generated and sent to
the user for approval in the call; wait for the approval before touching any
logo file.**

- **Approved (keep exactly):** the start-screen layout as previewed — car
  image + sky background + Get Started button. Layout, functions and colours
  stay as approved.
- **Rejected:** the small "BUBU" text logo at the top of the start screen —
  the user said it looks amateurish ("يبان بداية قليلا").
- **New direction (once approved):** a proper app-icon style logo with a
  BLUE background — the same royal blue `#075BFF` as the Get Started button —
  containing ONLY the letters B and U, the two letters joined/stuck together
  as one interlocked monogram, aesthetic and premium.
- **Once approved, apply in two places for consistency:**
  1. In-app logo on the start screens — the new monogram replaces the old
     top "BUBU" text logo (the auth screens in §9.3 currently show the car
     hero with NO logo at the top; the approved monogram goes there).
  2. Launcher icon — update to match (blue background, white BU monogram):
     Android launcher + round + adaptive icons, and the iOS AppIcon set
     (iOS is out of scope for this Android pass — record it for the iOS pass).
- **Until approval:** no logo code changes, no new logo asset committed.
  Do not re-add any "BUBU" text logo to the auth screens.
- **Open question for the parent/user:** the approved preview has a
  "Get Started" button on the start screen, but the native auth flow today
  goes splash → phone entry with no welcome / Get Started step. Confirm
  whether a welcome screen with Get Started should be added to the native
  flow, or whether the preview was a mockup only. Do not add the screen
  unilaterally — it would be a new step in the auth flow.
