# BUBU Icon-Family Contract

**Phase 3 — Passenger (premium redesign). Date: 2026-12-02.**
**Phase 4 — Driver extension added 2026-12-02 (§8–§9).**
**Status: contract only — no screen file was edited to adopt it yet. Platform builders apply it screen by screen in Phase 3 (passenger) / Phase 4 (driver).**

## 1. The family

One consistent icon family for the whole product: **soft 3D, rounded geometric, glossy, soft shadows, blue / burgundy / white / navy** (audit §5.5).

- **Android:** `androidx.compose.material.icons.rounded.*` only — `Icons.Rounded.<Name>`.
  `material-icons-extended` is already a dependency (`android/app/build.gradle.kts:202`), so every name below is available. No other icon set.
- **iOS:** **SF Symbols** only, in the matching weight (use `.semibold` for tab-bar / primary icons, `.regular` for list rows), tinted with the BUBU tokens. No other icon set.
- **Admin web (Phase 5):** inline SVG drawn from the same shapes — not part of this contract yet.

## 2. The rule — never mix

- **Never mix flat / emoji / outlined / 3D icons in one screen, one flow, or one component.** One family, everywhere.
- **No emoji as icons, ever.** Android onboarding emoji (👋 🚗 🍔 📦) are replaced by the illustration assets in `design-assets/` (see §5). Admin emoji nav icons are a Phase 5 item.
- **No outlined icons.** Current code has two (`outlined.Person`, `outlined.Navigation`) — both must be migrated to their `rounded` equivalents in Phase 3. Current code otherwise uses `filled.*`; the contract moves everything to `rounded.*` (softer, matches the board).
- **No raw text glyphs as icons:** ★ / ☆ / ✓ / ⚠ / → in UI are forbidden. Stars are covered by §4; checkmarks use the Check icon; arrows use Chevron / Navigation.
- **Illustration art (1920×1280 glossy 3D) is for empty states, onboarding and language selection — never as a small inline icon.** Icons are for buttons, rows, tabs and badges.

## 3. Tint rules (from Phase 2 palette)

| Tint | Meaning | Token (Android / iOS) |
|---|---|---|
| **Royal Blue** | Primary interaction — tappable, active, selected, primary action | `RoyalBlue #075BFF` / `KHERJAColor.royalBlue` |
| **Burgundy** | Secondary brand — secondary emphasis, brand moments, SOS | `Burgundy #85003F` / `KHERJAColor.burgundy` |
| **Dark Navy** | Neutral — default icon colour on light surfaces, inactive states | `DarkNavy #101A3C` / `KHERJAColor.darkNavy` |
| **Green** | Online / verified / success **only** | `PremiumSuccessGreen #15803D` / `KHERJAColor.success` |
| **Red** | Error / destructive **only** | `PremiumErrorRed #DC2626` / `KHERJAColor.error` |
| **Gray** | Disabled / placeholder | `PremiumInk` at 38% / `KHERJAColor.secondary` |

- Amber (`PremiumAmber #B45309`) is for warnings/pending only — never as an icon default.
- Icons inside a filled blue button are **white**; icons inside a glass/frosted surface are **blue** (primary) or **navy** (neutral).
- Never tint an icon burgundy *and* blue at the same time in one component.

### Bottom navigation

- **Active tab:** filled-style icon (rounded, weight semibold on iOS), **blue tint**, on a **Soft Blue `#EAF1FF` indicator pill** (`bubuNavItemColors()` on Android; `.bubuTabBar()` on iOS).
- **Inactive tab:** same icon, **navy/gray tint** (`DarkNavy` at 60%), no pill.
- Same icon in both states — only tint + pill change. Never swap the glyph between states.

## 4. Stars — replaced, not drawn

- **Star glyphs (★ / ☆) are replaced by `BubuPebbleStars` (Android, `BubuMoments.kt`) / `BubuPebbleStars` (iOS, `BubuMotion.swift`)** everywhere a rating is shown or collected (driver card, trip rating, ratings lists).
- The `Star` row in the table below exists only so the glyph is findable; do **not** use a bare `Star` icon or a ★ character in a rating row.
- iOS: remove the remaining ★ in code (rating views) when the screen is restyled; Android: same for ★/☆ strings.

## 5. Illustration assets (not icons)

Glossy 3D art, 1920×1280, no text / letters / watermark. Used for empty states and onboarding — they **replace onboarding emoji** (audit §5.5).

| Asset | Android | iOS | Reference copy | Used for |
|---|---|---|---|---|
| `bubu_moto_courier` | `res/drawable/bubu_moto_courier.webp` | `Assets.xcassets/bubu_moto_courier.imageset/` | `design-assets/bubu_moto_courier.png` | Moto / courier, onboarding |
| `bubu_parcel_boxes` | `res/drawable/bubu_parcel_boxes.webp` | `Assets.xcassets/bubu_parcel_boxes.imageset/` | `design-assets/bubu_parcel_boxes.png` | Parcel, onboarding |
| `bubu_delivery_bag` | `res/drawable/bubu_delivery_bag.webp` | `Assets.xcassets/bubu_delivery_bag.imageset/` | `design-assets/bubu_delivery_bag.png` | Food delivery, onboarding |
| `bubu_searching_radar` *(new, Phase 3)* | `res/drawable/bubu_searching_radar.webp` | `Assets.xcassets/bubu_searching_radar.imageset/` | `design-assets/bubu_searching_radar.png` | "Searching for driver" state (`FindingDriverScreen` / `FindingDriverView`) — fixes the blank `p04_searching` render from build #15 |
| `bubu_language_globe` *(new, Phase 3)* | `res/drawable/bubu_language_globe.webp` | `Assets.xcassets/bubu_language_globe.imageset/` | `design-assets/bubu_language_globe.png` | Language selection (AR / FR / EN) |
| `bubu_driver_hero` *(new, Phase 4)* | `res/drawable/bubu_driver_hero.webp` | `Assets.xcassets/bubu_driver_hero.imageset/` | `design-assets/bubu_driver_hero.png` | Driver dashboard hero art (`DriverDashboardScreen` / `DriverDashboardView`) |
| `bubu_earnings_wallet` *(new, Phase 4)* | `res/drawable/bubu_earnings_wallet.webp` | `Assets.xcassets/bubu_earnings_wallet.imageset/` | `design-assets/bubu_earnings_wallet.png` | Driver earnings / wallet hero art (`DriverEarningsScreen` / `EarningsView`) |

## 6. The mapping — every passenger icon

One row per icon. Android = `Icons.Rounded.<name>`; iOS = SF Symbol name. Where two icons would collide, the table picks distinct glyphs and says so.

| # | Icon | Android (`Icons.Rounded.`) | iOS (SF Symbol) | Notes |
|---|---|---|---|---|
| 1 | Car | `DirectionsCar` | `car.fill` | Vehicle choice, ride tiers |
| 2 | Motorcycle | `TwoWheeler` | `motorcycle.fill` | Moto tier; iOS 17+ symbol |
| 3 | Location | `MyLocation` | `location.fill` | Current location / pickup point |
| 4 | Destination | `Place` | `mappin.and.ellipse` | Drop-off point — distinct from Location |
| 5 | Navigation | `Navigation` | `location.north.fill` | Navigate / turn-by-turn arrow |
| 6 | Driver | `DriveEta` | `steeringwheel` | Driver role; iOS 17+ symbol |
| 7 | Passenger | `Person` | `person.fill` | Rider role — distinct from Driver |
| 8 | Ride history | `History` | `clock.arrow.circlepath` | My Rides / Activity history |
| 9 | Delivery | `LocalShipping` | `box.truck.fill` | Goods delivery |
| 10 | Food delivery | `Fastfood` | `takeoutbag.and.cup.and.straw.fill` | Restaurants / food orders |
| 11 | Parcel | `Inventory2` | `shippingbox.fill` | Parcel send / tracking — distinct from Delivery |
| 12 | Wallet | `AccountBalanceWallet` | `wallet.pass.fill` | BUBU wallet / balance |
| 13 | Cash | `Payments` | `banknote.fill` | Cash payment method |
| 14 | Notifications | `Notifications` | `bell.fill` | Bell — use `BubuBellButton` (Android) / `BubuBellButton` (iOS) for the animated bell moment |
| 15 | Support | `SupportAgent` | `headset` | Help / support chat |
| 16 | Profile | `AccountCircle` | `person.crop.circle.fill` | Profile tab / account |
| 17 | Settings | `Settings` | `gearshape.fill` | Settings screen |
| 18 | Favorites | `Favorite` | `heart.fill` | Saved / favourite places |
| 19 | Offers | `LocalOffer` | `tag.fill` | Special offers / promos |
| 20 | Tracking | `LocationSearching` | `location.viewfinder` | Live trip / parcel tracking |
| 21 | Cancellation | `Cancel` | `xmark.circle.fill` | Cancel ride / parcel |
| 22 | Accept | `CheckCircle` | `checkmark.circle.fill` | Accept offer / request — green tint |
| 23 | Reject | `HighlightOff` | `xmark.octagon.fill` | Decline offer / request — distinct from Cancellation |
| 24 | Counteroffer | `SwapHoriz` | `arrow.left.arrow.right` | Counter-offer in negotiation |
| 25 | Earnings | `AttachMoney` | `dollarsign.circle.fill` | Driver earnings — distinct from Cash |
| 26 | Documents | `Description` | `doc.text.fill` | Driver documents / uploads |
| 27 | Vehicle | `Commute` | `car.2.fill` | Vehicle (generic, car or moto) — distinct from Car |
| 28 | Language | `Language` | `globe` | Language selection — pairs with `bubu_language_globe` art |
| 29 | Privacy | `PrivacyTip` | `lock.shield.fill` | Privacy policy |
| 30 | Delete | `Delete` | `trash.fill` | Delete account — **red tint only** |
| 31 | Search | `Search` | `magnifyingglass` | Search bar / search places |
| 32 | Star | `Star` | `star.fill` | **Do not use bare — see §4. Ratings use `BubuPebbleStars` only.** |
| 33 | Call | `Call` | `phone.fill` | Call driver — blue tint |
| 34 | Message | `Message` | `message.fill` | Message driver / BUBU chat |
| 35 | Home | `Home` | `house.fill` | Home tab; saved Home place |
| 36 | Work | `Work` | `briefcase.fill` | Saved Work place |
| 37 | PIN | `Dialpad` | `lock.fill` | Parcel / goods PIN confirmation — PIN-only, never QR/scan |
| 38 | Check | `Check` | `checkmark` | Generic done / selected state |
| 39 | Clock | `AccessTime` | `clock.fill` | ETA / time / schedule |
| 40 | Close | `Close` | `xmark` | Dismiss / close sheet |
| 41 | Chevron | `ChevronRight` (back: `ChevronLeft`) | `chevron.right` (back: `chevron.left`) | List-row disclosure; back navigation |
| 42 | Logout | `Logout` | `rectangle.portrait.and.arrow.right` | Sign out |
| 43 | Shield | `Shield` | `shield.fill` | Safety / verified / SOS |
| 44 | Globe | `Public` | `globe` | World / language context — same SF Symbol as Language; on Android `Public` vs `Language` are visually distinct, use `Language` for the language setting and `Public` for world/globe contexts |

## 7. How to apply (Phase 3 builders)

1. Replace `filled.*` imports with `rounded.*` per the table, one screen at a time; delete the two `outlined.*` usages.
2. Replace ★/☆ with `BubuPebbleStars` in the same pass.
3. Replace onboarding emoji with the illustration assets in §5 (Android `OnboardingScreen.kt`; iOS `OnboardingView.swift`).
4. Wire `bubu_searching_radar` into the finding-driver empty/searching state on both apps (Android `FindingDriverScreen`, iOS `FindingDriverView`) and `bubu_language_globe` into language selection / Settings.
5. Keep every icon's tint inside §3 — blue primary, burgundy secondary, navy neutral, green only for online/verified/success, red only for error/destructive.
6. Do not add an icon that is not in the table without updating this contract first — the table is the single source of truth for the passenger icon family. Driver (Phase 4) and Admin (Phase 5) icons extend this file, they do not fork it.

## 8. The mapping — driver icons (Phase 4)

Same family, same tint rules (§3). Rows marked **reuse** point at the passenger table (§6) — the glyph is identical on driver screens, so it is not duplicated here as a new icon. New driver-only rows are D1–D3, D8–D9, D14.

| # | Icon | Android (`Icons.Rounded.`) | iOS (SF Symbol) | Notes |
|---|---|---|---|---|
| D1 | Online status | `Circle` | `circle.fill` | Status dot, **green tint only** (`PremiumSuccessGreen` / `KHERJAColor.success`). The online toggle itself is `BubuInkToggle` (Android) / `BubuInkToggleStyle` (iOS) — a switch, not an icon. |
| D2 | Offline status | `Circle` | `circle` | Same glyph as Online — **tint only changes** (navy/gray, never a glyph swap), per the bottom-nav rule in §3. |
| D3 | Incoming ride | `NotificationsActive` | `bell.badge.fill` | New ride / delivery request alert — distinct from Notifications (#14, plain bell). |
| D4 | Accept | `CheckCircle` | `checkmark.circle.fill` | **Reuse #22** — green tint. |
| D5 | Reject | `HighlightOff` | `xmark.octagon.fill` | **Reuse #23** — red tint only. Distinct from Cancellation (#21). |
| D6 | Counteroffer | `SwapHoriz` | `arrow.left.arrow.right` | **Reuse #24.** |
| D7 | Earnings | `AttachMoney` | `dollarsign.circle.fill` | **Reuse #25** — distinct from Cash (#13). |
| D8 | Weekly commission | `Percent` | `percent` | Commission rate / amount on the earnings screen. |
| D9 | Settlements (payouts / withdrawals) | `AccountBalance` | `building.columns.fill` | Bank payout / withdrawal — distinct from Cash (#13) and Wallet (#12). |
| D10 | Documents | `Description` | `doc.text.fill` | **Reuse #26** — driver documents / uploads. |
| D11 | Vehicle | `Commute` | `car.2.fill` | **Reuse #27** — vehicle (generic, car or moto). |
| D12 | Motorcycle | `TwoWheeler` | `motorcycle.fill` | **Reuse #2** — iOS 17+ symbol. |
| D13 | Navigation | `Navigation` | `location.north.fill` | **Reuse #5** — navigate / turn-by-turn. |
| D14 | Completed ride | `TaskAlt` | `checkmark.circle` | Unfilled check-circle — **distinct from Accept (#22, filled variant)**. Green tint (completed = success). |
| D15 | Delivery | `LocalShipping` | `box.truck.fill` | **Reuse #9** — goods delivery. |
| D16 | Parcel PIN | `Dialpad` | `lock.fill` | **Reuse #37** — PIN-only, never QR/scan. |
| D17 | Wallet | `AccountBalanceWallet` | `wallet.pass.fill` | **Reuse #12** — BUBU wallet / balance. |
| D18 | Support | `SupportAgent` | `headset` | **Reuse #15** — help / support chat. |
| D19 | Notifications | `Notifications` | `bell.fill` | **Reuse #14** — use `BubuBellButton` for the animated bell moment. |
| D20 | Profile | `AccountCircle` | `person.crop.circle.fill` | **Reuse #16.** |
| D21 | Settings | `Settings` | `gearshape.fill` | **Reuse #17.** |

### Gaps — no exact glyph exists in one or both sets (closest real one picked, not invented)

- **Online / offline (D1–D2):** neither set has a dedicated "driver online" glyph. Mapped as a status dot + the existing `BubuInkToggle` / `BubuInkToggleStyle` switch; do not draw a custom "online" icon.
- **Incoming ride (D3):** no dedicated "incoming ride request" glyph in either set. `NotificationsActive` / `bell.badge.fill` (alert bell with badge) is the closest real one; it reads as "new request" only in the Requests context.
- **Weekly commission (D8):** no dedicated "commission" glyph in either set. `Percent` / `percent` is the closest real one (commission is a percentage).
- **Settlements (D9):** no dedicated "payout / settlement" glyph in either set. `AccountBalance` / `building.columns.fill` (bank) is the closest real one — a payout lands in the driver's bank, not in cash.
- **Motorcycle (D12):** Material Rounded has no icon literally named `Motorcycle`; `TwoWheeler` is the closest real one (already the passenger-table pick, §6 #2).

## 9. How to apply (Phase 4 builders)

1. Apply the §8 table on driver screens one screen at a time; reuse rows (§6) keep the exact same glyph as passenger screens — never re-pick a different glyph for the same meaning.
2. Wire the Phase 4 hero art (§5): `bubu_driver_hero` into the driver dashboard hero area (`DriverDashboardScreen` / `DriverDashboardView`), `bubu_earnings_wallet` into the earnings screen (`DriverEarningsScreen` / `EarningsView`). Art is for hero/empty states only — never as a small inline icon.
3. Driver hero/earnings cards use the Phase 2 card components (`BubuCard` / `GlassCard` on Android, `BubuCard` / `BubuGlassCard` on iOS) — no ad-hoc white cards.
4. Keep every icon's tint inside §3 — green only for online/accept/completed/success, red only for reject/error/destructive, blue primary, burgundy secondary, navy neutral.
5. Do not add a driver icon that is not in §8 without updating this contract first — the table is the single source of truth for the driver icon family. Admin (Phase 5) icons extend this file, they do not fork it.
