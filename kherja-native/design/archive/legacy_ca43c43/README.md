# Legacy files frozen from remote `ca43c43` (redesign/bubu-premium, 2026-12-05)

Byte-exact copies (verified with `git hash-object` against `ca43c43`) of every app file that the BUBU v5 work
**deleted or replaced on purpose** after remote `ca43c43476a3a0b58827c515b25952dab8b87148`: the old blue/burgundy
Android screens, the video splash and its audio, the old launcher icons, the old iOS earnings screen and Xcode scheme,
the old unit tests of the deleted logic, and the old backend `test-admin.js`. A few superseded *whole-file* versions that
carry replaced behaviour (old splash, old theme, old iOS app icons, old admin console, old view-model/repository wiring)
are kept too.

**Nothing here is part of any build.**

- Gradle: the Android project only reads `kherja-native/android/**`. This folder is outside it.
- Xcode: `KHERJA.xcodeproj` references nothing under `design/`; `ios/scripts/verify-project.py` and
  `design/tools/check_ios_assets.py` only walk `ios/KHERJA`.
- APK/AAB: nothing here is under `src/*/res` or `src/*/java`, so none of it can be packaged.
- graphify: excluded by `kherja-native/.graphifyignore` and `.graphifyignore` at the repo root.
- Node tests: `backend/server/test-*.js` globbing stays in `backend/server`.

The paths below this folder are the original paths **relative to `kherja-native/`**, e.g.
`android/app/src/main/java/dz/kherja/app/ui/shared/MotoEngineSound.kt`.

## Restore one file

```bash
# from the repository root; <path> is the path under this folder
git show ca43c43:kherja-native/<path> > kherja-native/<path>
# or simply copy it back from the archive
cp kherja-native/design/archive/legacy_ca43c43/<path> kherja-native/<path>
```

To look at the old version of any file that is *not* archived here (anything changed since `ca43c43`):
`git show ca43c43:kherja-native/<path>`; to compare with today: `git diff ca43c43 HEAD -- kherja-native/<path>`.

A restored old screen will not compile on its own: it uses the removed `BubuComponents.kt` / old `KherjaDesign` palette and
the removed routes. Prefer re-implementing a missing *feature* with the Aqua `ui/glass` components (see
`design/status/MERGE_DIFF_REVIEW.md` for where each feature lives now).

## What is here (69 files)

| Group | Files |
|---|---|
| Android logic (removed, tested) | `data/model/{BookingRules,PlaceSelection,RideStage,TripSummary}.kt`, `data/repository/TripSettlement.kt` (TripSettlement was **restored** to `src/main` after the review; the archived copy is the original), and their 5 unit tests under `src/test/java/dz/kherja/app/` |
| Android old screens | `ui/screens/auth/AuthFlow.kt`, `ui/screens/passenger/{DriverMatchScreens,GoodsDeliveryScreens,LocationPickerScreen,NegotiationScreens,OfflineScreens,ParcelScreens,PassengerFlow,TripEndScreens}.kt`, `ui/theme/BubuComponents.kt`, `ui/shared/MotoEngineSound.kt` |
| Android old assets | `res/drawable/bubu*.png` (5), old launcher icons (`res/mipmap-*`, 13 files), `res/raw/bubu_splash_scare_final.mp4` (old video splash), `res/raw/moto_horn.mp3` |
| Android replaced whole files | `SplashIntroScreen.kt`, `KherjaDesign.kt`, `Theme.kt`, `values/colors.xml`, `values/themes.xml`, `AndroidManifest.xml`, `PassengerViewModel.kt`, `RideRepository.kt`, `ApiService.kt` (remote versions, for reference) |
| iOS | `KHERJA/Views/Driver/EarningsView.swift`, `KHERJA.xcodeproj/xcshareddata/xcschemes/KHERJA.xcscheme`, `KHERJA/Views/Shared/SplashIntroView.swift`, the 12 old `AppIcon.appiconset/icon-*.png` |
| Backend | `backend/server/test-admin.js` (the remote admin/commission test; superseded, see the review), remote `test-smoke.js` and `test-security.js`, remote `backend/admin/admin.html` (the console that called `/admin/commissions`, `/admin/stats/overview`, ...) |
