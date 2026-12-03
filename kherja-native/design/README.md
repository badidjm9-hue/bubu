> **UPDATE 2026-12-03:** the visual authority is now the Stitch designs — read `design/STITCH_WORKFLOW.md` first. The board-image sections below are historical.

# BUBU Design System — "Soft 3D Glass" (single source of truth)

The approved reference image is the **only** visual authority (`design/reference/bubu-reference.png`,
a 14-phone board: splash · onboarding · home · map · ride-on-the-way · delivery · parcels · wallet ·
profile · driver home · driver map · admin). The pre-existing KHERJA/BUBU look in the code (flat white
cards on #F7F8FC, royal-blue stadium buttons, M3 defaults, `KherjaDesign.kt`, `KherjaCard`, `Common.kt`
widgets) is **void**: never reuse its widgets, layouts or styles.

## 1. What the reference actually shows (measured, not guessed)

| Element | Reference value |
|---|---|
| Page | soft periwinkle gradient `#E6EBFD → #F7F8FC`, with blurred blue/burgundy blooms |
| Glass card | white @62–82 %, 1 px white→transparent gradient border, soft **blue-tinted** shadow (y 8, blur 24, `#1E3A8A` @12 %), radius 24 |
| Icon tile | frosted rounded square (radius 20, 56 px), glyph inside; selected = 2 px blue ring |
| Primary button | full pill, 56 px, blue gradient `#3D8BFF → #075BFF`, white 16/700 label, top sheen, blue glow |
| Brand button | full pill, burgundy gradient `#A3174F → #85003F` ("Book a Ride →") |
| Glass button | white pill, navy label, green dot ("Go Online") |
| Balance card | blue gradient `#4B90FD → #0A5BFF`, white big number, white circular "+" |
| Driver header | navy→blue `#102868 → #1F4FC0`, rounded bottom (32), frosted "Today Earnings" card |
| Bottom bar | floating glass pill bar, 72 px, selected = blue icon+label on a light-blue pill |
| Amounts | white capsule; negative `#85003F`, positive green `#12A150` |
| Type | geometric bold sans (Plus Jakarta Sans), titles 800, navy `#101A3C`; secondary `#5B6788` |
| Admin | dark navy glass sidebar `#0F2466`, tabs as glass pills, KPI glass cards, blue area chart |

Tokens live in `design/tokens.json`. **Regenerate platform files with `python3 design/tools/gen_tokens.py`**:
`BubuTokens.kt` (Android), `BubuTokens.swift` (iOS), `admin-site/bubu-tokens.css` (Admin). Never hard-code a colour,
radius, spacing or font size in a screen — use the generated tokens.

## 2. Fonts
Plus Jakarta Sans (EN/FR) and Cairo (AR), TTF in `design/fonts/`, installed into `android/.../res/font/` and
(iOS) `ios/KHERJA/Resources/Fonts/`. Arabic automatically uses Cairo with +18 % line height.

## 3. Android component library (`dz.kherja.app.ui.glass`)
Wrap every screen in `BubuTheme { }`. Use ONLY these (do not use `KherjaCard`, `KherjaButton`, M3 `Button/Card/TextField`):

`BubuScreen` · `BubuBackground` · `GlassCard` · `BubuButton(style = Primary|Burgundy|Glass|Destructive|Ghost)` · `BubuTextButton` ·
`GlassIconButton` · `BubuTextField` · `BubuSearchBar` · `GlassTile` · `GlassIconTile` · `ServiceTile` · `StatusBadge` ·
`BubuBadge` · `BubuAvatar` · `SectionHeader` · `GlassListRow` · `AmountPill` · `BubuBottomBar` · `BubuTopBar` ·
`BubuGreetingHeader` · `BubuSegmentedTabs` · `BubuRouteProgress` · `BubuTimeline` · `BubuHeroCard` · `BubuBalanceCard` ·
`BubuNavyHeader` · `BubuEarningsCard` · `BubuStatCard` · `BubuLineChart` · `SkeletonBox/SkeletonCard` · `EmptyState` ·
`ErrorState` · `SuccessState` · `BubuNoticeBanner` · `BubuDialog` · `BubuBottomSheet` · `BubuIcon(name)` · `BubuIllustration(name)`.
Typography: `BubuType.display/title/heading/section/body/bodySm/caption/label/button/price`.

Icons: `BubuIcon("car")` → drawable `bubu_ic_car`. Illustrations: `BubuIllustration("sedan_white")` → `bubu_ill_sedan_white`.
The asset list is `design/assets/MANIFEST.md`. A missing asset renders a neutral dot and is reported by `BubuAssetAuditTest`.

If a component you need is missing, **add it to `ui/glass/` (and the iOS/CSS twin) instead of styling ad hoc in a screen.**

## 4. Non-negotiable screen rules
1. Keep the existing ViewModel, repository, API and navigation wiring. Redesign = replace the *visual layer* only.
2. Strings: every user-visible string in `values/`, `values-ar/`, `values-fr/` (run `python3 design/tools/check_strings.py`).
3. RTL: use `start/end` (never left/right); mirror directional icons with `mirrorInRtl()`; numbers/currency are formatted per locale.
4. States: each screen implements default, loading (skeleton), empty, error (retry), success where relevant, disabled and offline.
5. No fake data in operational screens (no invented promos, balances or prices). If a value has no backend, hide it or label it honestly.
6. Parcel/delivery confirmation is **PIN only**. No QR / barcode / scan anywhere.
7. Ride payment is **cash**; the driver's weekly **commission** is separate (Flexy / BaridiMob / Chargily + proof).
8. Touch targets ≥ 44 dp, `contentDescription` on every icon-only control.

## 5. Evidence
Android screens are rendered with Paparazzi (JVM, no emulator): `./gradlew :app:recordPaparazziDebug` writes PNGs to
`android/app/src/test/snapshots/images/`. iOS cannot be built or rendered in this Linux environment — every iOS item is
marked **NOT VERIFIED (needs macOS)**. Admin pages are screenshot with Playwright/Chromium.

## 6. Known, accepted deviations from the reference (be explicit about them)
* 3D hero art (white sedan, scooter, parcels, bag) is **hand-authored vector** soft-3D, not the photographic AI renders in
  the board. The paid image-generation service was not used.
* Reference passenger bottom bar shows `Home · My Trips · Wallet · Profile`; the written spec says
  `Home · My Trips · My Deliveries · Profile`. The spec's functional list is followed (there is no passenger wallet backend).
* Reference driver bottom bar has 3 items; the spec lists 4 (Home · My Trips · Earnings · Profile). The spec is followed.
* Reference "Ride Smart — Get 20 % OFF" is placeholder marketing; BUBU has no discount backend, so the hero uses true copy
  ("You set the fare").
