# Android legacy purge — old look removed, Aqua everywhere (both apps)

Branch `redesign/bubu-premium`, 2026-12-04. Agent `ui-shell` (owns `ui/glass/**`, theme, navigation, splash/onboarding, shared screens, MainActivity, res/ infrastructure).
Honesty line: nothing here was run on a device or emulator (none available). "Verified" = compiled + JVM unit tests + Paparazzi stills; see the last section.

## Why the user saw "old + new mixed"
1. The **system launch window** (Android 12 splash / windowBackground) used `Theme.KHERJA` = Material3 DayNight, `royal_blue #075BFF` primary, `burgundy #85003F` secondary, a light-grey status bar and the launcher icon on a white/plain background -> a blue/grey flash before the Aqua UI.
2. `MainActivity` wrapped the whole app in `KherjaTheme` = **royal-blue / burgundy Material scheme** (and a *dark* scheme!). Any screen reading `MaterialTheme` colours drew old colours.
3. The **outer NavHost** still served the **old Material screens** (Settings, Notifications, Support, Payment methods, Saved places, Sync list, Privacy/Terms body, BUBU chat) — and the driver app navigates to exactly those routes (`Routes.SETTINGS/NOTIFICATIONS/SUPPORT`).
4. The **BUBU companion button** floated over every signed-in screen with the old pastel mascot bitmap (`bubu.png`).
5. The splash itself was the glass `SplashContent` with a *low-res photo* of a car and, in the legacy path, a 10 s video of the old blue car. The language was forced to **Arabic on every start** (`MutableStateFlow(Language.ARABIC)` + `LaunchedEffect(language){ setApplicationLocales }`).

## Inventory and fix (every row = done unless marked)
| # | Leftover | Where | Fix |
|---|---|---|---|
| 1 | Old Material3 DayNight theme, royal blue/burgundy attrs, light-grey status bar | `res/values/themes.xml` | Rewritten: `Theme.KHERJA.Base` (Material3 **Light**, Aqua teal/navy attrs), `windowBackground=@drawable/bubu_window_bg`, transparent bars. `values-v27` (light nav bar), `values-v31` (system splash). |
| 2 | Android 12+ system splash with launcher-letter icon / no brand colour | new `values-v31/themes.xml`, `src/{passenger,driver}/res/drawable/splash_mark.xml` | `windowSplashScreenBackground=#E6F8FD` (aqua sky), `windowSplashScreenAnimatedIcon=@drawable/splash_mark` (the Aqua squircle + white wave-B, driver flavor with its badge; same paths as the launcher icon; sized to sit inside the 192 dp mask). Icon-background transparent. |
| 3 | Pre-12 launch window (flash of old colours) | `res/drawable/bubu_window_bg.xml` | Same aqua sky gradient as the Compose splash + the mark centred -> process start, system splash and first Compose frame are the same picture. |
| 4 | Old brand colours | `res/values/colors.xml` (`royal_blue`, `burgundy`, `light_gray`, `bubu_fur`, `ic_launcher_background`) | Removed. Replaced by `bubu_aqua/teal/navy/sky_top/sky_mid/background` (mirror of `tokens.json`). |
| 5 | Old launcher bitmaps + adaptive XML in `main` | `res/mipmap-{hdpi..xxxhdpi}/ic_launcher*.png`, `main/res/mipmap-anydpi-v26/*` | Deleted (minSdk 26; each flavor ships its own Aqua adaptive vector icon in `src/<flavor>/res/mipmap-anydpi-v26`). |
| 6 | `KherjaTheme` royal-blue/burgundy light + dark scheme | `ui/theme/Theme.kt` | One light **Aqua** `ColorScheme` built from `BubuColor`. Legacy constants `RoyalBlue`, `Burgundy`, `LightGray`, `BubuFur/Face`, `SecondaryGray`, `CardBorderGray` now **alias Aqua tokens** so even dead legacy composables cannot draw the old colours. `darkTheme` param kept (ignored) for legacy test call sites. |
| 7 | Old Material Settings / Notifications / Support / Payments / Saved places / Sync / Legal screens on the outer NavHost | `ui/shared/SettingsScreens.kt`, `SavedPlacesScreen.kt`, `LegalScreens.kt`, `MainActivity` | Outer routes now register the **glass** screens (`SettingsScreenGlass`, `NotificationsScreenGlass`, `SupportScreenGlass` + `support_new` + `Routes.SUPPORT_TICKET`, `PaymentMethodsScreenGlass`, `SavedPlacesScreenGlass`, `SyncListScreenGlass`, `LegalScreenGlass`, `LanguageScreenGlass`, `PrivacySecurityScreenGlass`, `delete_account`). Old bodies deleted; three tiny wrappers keep the legacy test call sites compiling (they render glass content). |
| 8 | `OfflineBanner` amber Material card | `ui/shared/OfflineBanner.kt` | Rebuilt on `BubuNoticeBanner` (glass); same honest wording. `PendingSyncList` (unused) removed. |
| 9 | Old BUBU companion (pastel mascot PNG over every screen) | `ui/shared/BubuCompanion.kt` | Aqua assistant button: gradient disc + sparkle (`BubuAiMark`), float token from `BubuMotionSpec`, 48 dp hide control with label, frozen under Reduce Motion. |
| 10 | Old Material chat screen (RoyalBlue bubbles, grey, "×" text button, TextField) | `ui/screens/shared/BubuChatScreen.kt` | Rewritten as Aqua glass (glass back button, white/blue bubbles with RTL-aware tails, 48 dp chips, pill input, offline notice). VM behaviour untouched. `TypingDots` kept public. |
| 11 | Video splash + engine/horn audio + media3 | `SplashIntroScreen.kt`, `MotoEngineSound.kt`, `res/raw/*` (4.3 MB), `media3-*` dependency | Removed. `SplashIntroScreen`/`OnboardingScreen` are 5-line wrappers around the new Aqua composables (legacy test call sites). |
| 12 | Old splash/onboarding with photo crops, blue "Get Started" art | `ui/screens/shared/OnboardingScreen.kt`, `passenger/glass/OnboardingAuthGlass.kt` stages | New `BubuAquaSplash` + `BubuLanguageChooser` + `BubuIntroPages` (Compose-drawn art) wired from `MainActivity`. The old glass stages are now unreachable -> note in `shared_android_requests.md` (passenger-flow owns that file). |
| 13 | Legacy Material auth flow (702 lines, `screenBackground`, `BubuCarHeroCard`) | `ui/screens/auth/AuthFlow.kt` | Deleted (was imported but never called; the real flow is `AuthFlowGlass`). |
| 14 | Periwinkle/lilac map & card tints from the pre-Aqua "glass-v1" palette | `ui/glass/BubuForms.kt` (`BubuMapView`, `BubuHeroCard`), `BubuStates.kt`, `BubuDriver.kt` | Recoloured to Aqua tints (`#E6F8FD/#DBF5FF/#8ADFF2/#CDEEF7`, wordmark B `#00B4D8`). |
| 15 | Fabricated map labels "Hydra" / "Grande Poste", hard-coded "Driver" marker, "ETA" literal | `ui/shared/Common.kt` | Labels/marker title removed, "ETA" -> `R.string.common_eta` (EN/FR/AR). |
| 16 | Unreferenced old bitmaps | `res/drawable/bubu.png, bubu_hero.png, bubu_light_blue.png, bubu_shades.png, bubu_logo_bu.png` | Deleted. |
| 17 | Language forced to Arabic on every launch | `MainActivity`, `SettingsViewModel`, `SettingsStore` | See "Language" below. |

## Still present, NOT reachable (documented, not deleted)
* `ui/theme/KherjaDesign.kt`, `ui/theme/BubuMoments.kt`, `ui/theme/BubuMotion.kt`, `ui/shared/Common.kt` (old `Kherja*` cards/buttons, `PlaceCard`, `FareCard`, `DriverCard`, `MapPlaceholder`): only referenced by themselves / dead legacy screens; their colours are Aqua aliases now. `Common.kt` is still used for `formatDzd`, status-label helpers, `formatIsoDate`, `KherjaMap` (live map when a Maps key exists).
* `res/drawable/bubu_car_hero.webp` (used only by `BubuCarHeroCard` in KherjaDesign.kt) and `bubu_logo.png` (used by the unreachable `OnboardingAuthGlass.BubuLogo`).
* `bubu_ill_photo_*.webp` low-res board crops still used by passenger/driver glass screens (their folders) -> request in `shared_android_requests.md`.
* The pastel "Burgundy" token is the Aqua palette's amber accent (`#914D00`), not the old `#85003F`.

## Language (details in `motion_android.md` is only for splash; language below)
* `i18n/AppLocale.kt`: single owner. `supported = [ar, fr, en]`, `resolve(deviceTags)` (device language if supported, else English = default resources), `apply(language)` -> `AppCompatDelegate.setApplicationLocales`, `current()`, one-time migration `bootstrapFromSaved`.
* `MainActivity` is now an `AppCompatActivity` (required for per-app locales on API 26-32); manifest adds `AppLocalesMetadataHolderService(autoStoreLocales)`, `android:localeConfig` (`xml/locales_config.xml`: ar, fr, en), and **removes `locale|layoutDirection` from `configChanges`** so the Activity is re-created and strings, Cairo font (Arabic), RTL layout direction and mirrored icons switch together, immediately, app-wide.
* `SettingsViewModel.language` starts from `AppLocale.current()` (no hard-coded Arabic); `setLanguage()` applies + persists (DataStore copy for the API language). The old `LaunchedEffect` that re-applied a stale default on every start is gone.
* First run: `BubuLanguageChooser` (AR/FR/EN, native names 26 sp, titles in all three languages, device language pre-selected, tap applies at once). Settings -> Language uses the same `setLanguage`.
* Strings: `values`, `values-ar`, `values-fr` parity = 0 missing (`python3 design/tools/check_strings.py`, now ignoring `translatable="false"`). Hard-coded user-visible literals found by grep in non-passenger/driver code: "ETA", "Driver" (marker), "Hydra", "Grande Poste", "BUBU"/"BuBu" brand wordmarks (brand, not translated) — fixed or intentional. Remaining literal "BuBu"/"BuBu Driver" are brand names.
* Numbers/currency: `BubuFormat` (DZD / دج / DA, grouping per language, Latin digits as the Algerian market uses). Dates use `java.text.DateFormat` with the default (per-app) locale.

## Verified / not verified
See `design/status/motion_android.md` ("P01 splash" section) for the splash evidence and the final test log in the agent report. Not verifiable here: real Android 12+ system-splash rendering, the Activity re-creation on a live language switch, TalkBack, jank/timing.
