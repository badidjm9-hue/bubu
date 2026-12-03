# BUBU — Building screens from the Stitch designs (SUPERSEDES the board-image rules in README.md)

**Source of truth = `design/stitch_reference/`** (70 Stitch screens: `html/<id>.html` + rendered `png/<id>.png`, plus
`bubu_design_system.md`). The old board image (`design/reference/bubu-reference.png`) is NO LONGER the authority.
Tokens in `design/tokens.json` already equal Stitch's tailwind.config values (colours, radii 8/12/16/20/24/pill, spacing, fonts
Instrument Sans / Plus Jakarta Sans / Red Hat Mono + Cairo for Arabic, motion 150/280/180 ms). Never hard-code values.

## How to implement one screen (do exactly this)
1. Open `design/stitch_reference/png/<id>.png` (Read) and the HTML (`html/<id>.html`; strip base64 first, e.g. python re.sub).
2. Translate the Tailwind classes literally: 1 unit = 4 dp/pt (`p-3.5`=14, `gap-3`=12, `px-page-margin`=16, `text-[20px]`=20),
   `rounded-xl`=24 `rounded-lg`=20 `rounded-md`=16 `rounded`=12 `rounded-full`=pill, `bg-light-surface/90`=white @90%,
   `border-bubu-white`=1 px white, shadows `0_12px_28px_-8px rgba(7,91,255,.12)` → bubuShadow(y=12, blur=28, blue, .12)
   (ignore negative spread), type tokens `headline-md`/`label-lg`/`body-sm`… map to `BubuType.*` / `BubuTypeScale.*`.
   Active nav/tab icons use FILL 1 (`filled = true`). Buttons: solid BUBU blue / burgundy (no gradients), `active:scale-[.98]`.
3. Icons = Material Symbols Outlined, the SAME glyphs as Stitch: `BubuIcon("<material_symbol_name>")` (Android),
   `BubuIc`→ see iOS twin, admin `assets/symbols/<name>.svg`. 224 symbols are installed (design/tools/build_material_symbols.py; add
   names with `python3 design/tools/build_material_symbols.py name1 name2`).
4. Art = photoreal panels extracted from the approved board (`photo_*`; Android `BubuIllustration("photo_car_road")`, iOS
   `BubuIll_PhotoCarRoad`, admin `assets/ill/photo_*.png`): photo_car_road, photo_splash_city, photo_food_panel, photo_courier_panel,
   photo_parcel_panel, photo_trolley_panel, photo_tile_car/scooter/parcel/bag, photo_driver_banner_car. Stitch's own 3D images are
   private Google URLs and are NOT available — use these. No fake people photos: avatars = initials.
5. Real data only. Stitch contains sample copy ("Alex Morgan", "Get 20% OFF", "From 150 DZD", ride ids). Keep static LABELS verbatim,
   but values come from the API; never ship an invented promo/price/balance. (Home hero says "You set the fare".)
6. Screens Stitch does not draw (≈130 of the 201): build them with the same components, spacing and tokens — extrapolate, never invent a new style.
7. Out of scope until a backend exists (list them as DEFERRED in the status file, do not fake): BUBU AI (ai01–04), offline BLE mesh
   (m01–m08), SOS (m07, m08, a62), mesh monitoring (a61), live demand map data (ai03).
8. Render + compare: Android = Paparazzi PNG next to the Stitch PNG; fix every visible difference (size, radius, shadow, colour,
   font weight, icon) before marking done. iOS = NOT VERIFIED (no Xcode). Admin = Playwright screenshot at 1440 vs Stitch PNG.

## Model implementations (already done, copy the approach)
- Android: `ui/glass/*` (components) and `ui/screens/passenger/glass/PassengerHomeGlass.kt`; rendered PNG
  `android/app/src/test/snapshots/images/dz.kherja.app.glass_GlassScreenshotTest_p13_passenger_home.png` vs `design/stitch_reference/png/p13_passenger_home_dashboard.png`.
- Known honest deviation: Android avatar = initials, hero/tile art = photoreal crops from the board.

## Motion (premium pass — separate step, after screens)
Tokens: press 45 ms ease `cubic-bezier(.2,.8,.2,1)` scale .98; return `cubic-bezier(.2,.9,.34,1.16)`; state 150 ms; surface-in 280 ms
`cubic-bezier(.2,0,0,1)`; surface-out 180 ms. Animate transform/opacity/colour only; honour Reduce Motion.
