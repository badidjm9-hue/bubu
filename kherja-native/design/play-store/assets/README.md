# Store assets

| Asset | Files | Spec |
|---|---|---|
| App icon | `icon-512-passenger.png`, `icon-512-driver.png` | 512x512 PNG, 32-bit RGBA, fully opaque (alpha 255), full-bleed square (Play applies its own mask). Cropped from the glass squircle of `design-reference/images/bubu_logo_aqua.jpg`. Driver = same plus the steering-wheel badge (the Android driver launcher icon, `ic_bubu_fg_driver.xml`, has this badge). |
| Feature graphic | `feature-graphics/<passenger\|driver>_<en\|fr\|ar>_feature-graphic-1024x500.png` | 1024x500, Aqua gradient #DBF5FF to #00677D (`design/tokens.json`), Plus Jakarta Sans (Latin) / IBM Plex Sans Arabic (Arabic) from `android/app/src/main/res/font`. Arabic versions are mirrored (RTL). Taglines restate real features only. |
| Phone screenshots | `screenshots/<app>/<lang>/NN_<screen>.png` | 1080x1920 PNG (ratio 16:9, within Play's 320-3840 px, long side <= 2x short side). Passenger: EN 8, FR 6, AR 7. Driver: 8 per language. |

## Honest notes
- **The screenshots are UI renders, not device captures.** They are the Paparazzi snapshots in `android/app/src/test/snapshots/images` (461x1000 or 415x1000) scaled about 1.5x into a simple device frame with a translated caption. They contain **fictional sample data** (names, plates, fares, "Commission 15%", dates). Replace them with real-device screenshots (real language, real data, no tester names) before the final production submission; the renders are acceptable for an internal/closed track at most.
- Each language set uses only renders that exist in that language. EN passenger has two extra screens (live tracking, parcel PIN) that have no FR render; AR has the tracking screen. SOS was left out on purpose: its render shows a BLE-mesh row and a debug-style event id.
- Not shown on purpose: BUBU AI chat/voice, BLE mesh, in-app payment screens, maps.
- The driver "Scheduled rides" screen and the passenger parcel/delivery screens depend on server capabilities (`where available`); keep the captions as they are.
- Rebuild everything: `python3 tools/build_icons.py` then `python3 tools/build_assets.py` (needs Playwright + Pillow + the repo's snapshot PNGs).
