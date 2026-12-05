# BUBU Android — motion system status (both apps)

Branch `redesign/bubu-premium`, 2026-12-04. Design authority: `design-reference/` (Aqua Splash) — motion = the generated
`ui/glass/BubuMotionSpec.kt` (from the reference CSS). **No animation library added** (Compose `androidx.compose.animation` only).

**Honesty line:** nothing below was run on a device or emulator (none in this environment). "Snapshot frames" = Paparazzi PNGs of
pinned frames rendered with the SAME frame math the runtime uses; "unit test" = JVM test of specs/state machines.
On-device timing, jank and gesture feel are **NOT VERIFIED**.

## Module — `app/src/main/java/dz/kherja/app/ui/glass/motion/`
| File | What |
|---|---|
| `BubuMotionKit.kt` | `BubuMotionTokens` — every duration/easing read from `BubuMotionSpec` (state 150, surface-in 280, surface-out 180, pageIn 360 + scale .992, enter 420 / delay 50+60·i / translateY 14, sheetUp 440 delay 120, popIn 450, press .96 / 220 ms, ripple 550). Splash durations (2.4 s ripple, 0.7 s logoSpring, 0.6 s wordmarkRise, 1.4 s dotPulse) are copied from `p01_…aqua_splash.html` because the generated spec does not export them yet (flagged in code). `LocalReduceMotion`, `systemReduceMotion()` (Settings.Global ANIMATOR_DURATION_SCALE **or** TRANSITION_ANIMATION_SCALE == 0), `ProvideBubuMotion`, `BubuMotionSpecs` (Full / Reduced — Reduced returns `snap()` / `EnterTransition.None` / null placement for everything). Page, card, sheet, collapse/expand, odometer, state fade-through transforms. |
| `BubuMotionComponents.kt` | `BubuEnterItem` (+ pure `BubuEnterFrame`), `BubuStateContent`, `AnimatedAmount` (odometer), `AnimatedCounter`, `CountdownRing`, `drawTrimmedPath` + `rememberRouteDraw`, `MarkerInterpolator`. |
| `ui/glass/BubuGlass.kt` `pressScale` | THE press modifier for every tappable glass element (buttons, cards, tiles, rows, chips, nav items): scale .96 / 220 ms / PressEasing in graphicsLayer + aqua ripple dot (64 dp, aqua @ .28, scale 0→2.6, opacity .45→0, 550 ms) from the touch point; optional `guardMs` double-tap guard. All former per-call press values (.95–.98) were removed so one spec applies everywhere. |
| `BubuButton` | loading-in-button (label ⇄ spinner fade-through, state token); taps ignored while loading + 600 ms double-tap guard on every async CTA. |

Reduce Motion source: `MainActivity` provides `reduceMotion = in-app toggle (Settings ▸ BUBU animations, existing SettingsViewModel.bubuAnimationsDisabled) || system Remove-animations`. With it on: no page transitions, no press scale/ripple, no enter stagger, no glide (indicator jumps), counters jump, shimmer becomes a static block, splash shows its final frame, route drawn at once, markers jump to the new fix, dialogs appear without popIn. The SOS hold ring still fills (it is information, not decoration).

## Per screen / element
| Where | Animation | Verified by | Reduce Motion |
|---|---|---|---|
| Outer NavHost (MainActivity) + passenger inner NavHost + driver inner NavHost | `pageIn` (fade + scale .992→1, 360 ms, starts after half the 180 ms exit — fade-through, no double-exposed text); exit = surface-out fade. Tab roots in outer host: none. | MotionSpecTest (`reduceMotionDisablesEverything`, tokens) | none |
| Every button / card / tile / list row / chip / nav item | press .96 + aqua ripple | MotionSpecTest (press spec = token); code: single `pressScale` | none |
| Every async CTA (`BubuButton loading`) | label→spinner fade-through, double-tap guard | snapshot `motion_static_amount_and_button` (settled loading state); guard = code review | instant swap |
| Bottom bar (passenger + driver) | light-aqua pill **glides** between tabs (spring 0.82, MediumLow), tint fades (state). Bar centred by full-width container + 16 dp margins (no offsets). Re-skinned to `ref_bottom_nav_detail.jpg` (pill + navy filled glyph). | snapshot frames `motion_bottom_bar_glide_f0..f4` (indicator at 0 → 0.8 → 1.9 → 3.04 overshoot → 3) | jumps |
| Dialogs (`BubuDialog`) | reference popIn keyframes (.94 → 1.015 @70 % → 1, fade) | NOT VERIFIED (Paparazzi cannot render Dialog windows) | static |
| Bottom sheets (`BubuBottomSheet`) | Material3 ModalBottomSheet's own slide (not re-timed to sheetUp) | NOT VERIFIED | Material default (honours system scale) |
| Lists: driver queue, driver history/earnings rows, chat | `Modifier.animateItem(fadeIn, placement, fadeOut)` with surface tokens | compile + MotionSpecTest (`placementSpec` null when reduced) | no animation |
| Lists built with Column: P22 offers | `BubuEnterItem` stagger (once per offer id) | snapshot frames `motion_enter_stagger_t0/120/250/400/600` + `_reduced` | rendered final |
| Skeletons | shimmer sweep | existing loading snapshots (static in Paparazzi) | static block |
| P22 offer card | enter on arrival; price **odometer** (`AnimatedAmount`, up/down by value); status badge fade-through; closed/expired/rejected → card dims (state) and action row collapses (surface-out shrink); accept shows in-button loading | odometer/collapse: NOT VERIFIED as frames (AnimatedContent cannot be pinned in Paparazzi 1.3.5); settled states in `glass_StitchOffersScreenshotTest_*` | instant |
| Passenger active trip (P24–P27) | status pill text fade-through per ride phase; SOS chip | settled snapshot only | instant |
| Driver Go Online/Offline | dot colour cross-fade + label fade-through | NOT VERIFIED as frames | instant |
| Driver incoming request (D22/D38/D46/D27) | `CountdownRing` (18 s window, 1 s linear steps between real server seconds, red ≤ 5 s) | snapshot `motion_countdown_ring` (18/9/4 s) | ring jumps per second |
| Driver earnings (D51) | gross amount counts to the server value (`AnimatedCounter`) | NOT VERIFIED as frames | jumps |
| Maps (schematic `BubuMapView`, `DriverMapBackdrop`) | route draw-in (PathMeasure trim, 840 ms surface-in) | NOT VERIFIED as frames (static render = full route) | full route |
| Live map (`KherjaMap`, when a Maps key exists) | driver marker glides ONLY between consecutive real server fixes over the observed interval (≤ 4 s), clamps on the newest fix (never extrapolates); camera eases to the new fix | MotionSpecTest `markerInterpolatesOnlyBetweenRealFixes`; map itself NOT VERIFIED (no key, no device) | jump / `move` |
| P01 splash (REBUILT 2026-12-04) | `ui/screens/shared/AquaSplash.kt` `BubuAquaSplash`, all Compose Canvas + launcher vectors (no bitmaps). First launch 2.2 s: system-splash mark hands over at the same place -> water-drop impact (3 ripples from `SplashAquaRipple*` spec, 10 droplets), logo surfaces (logoSpring-style keyframes), wordmark/tagline rise (`SplashWordmarkRise*`), route draws, car -> scooter -> parcel travels pickup -> drop-off (`BubuArt.kt`, RTL mirrored), aqua water level rises as the hand-off wash to the next screen. Returning: 0.8 s (logo settle + 1 ripple + wash). Skip pill (48 dp, from 350 ms) + tap anywhere. Reduce Motion (system or in-app): one still frame 0.7 s, no wash. Flow: splash -> language chooser -> 3 intro pages (passenger) via `BubuIntroFlow` (fade-through 280/180 ms). | Paparazzi stills `splash_first_t0/150/350/700/1100/1500/1850/2050/2200`, `splash_driver_*`, `splash_returning_*`, `splash_reduced_*`, `splash_ar_rtl_*`, `splash_font13_*` (AquaSplashScreenshotTest); beats/durations unit-tested (SplashTimelineTest). Viewed t350, t1100, t1500. | final frame |
| SOS hold-to-confirm (m07) | white ring fills over 1.5 s while held; release early → ring retracts | snapshot `v2_m07_sos_holding_50pct`; SosLogicTest | ring still fills (functional) |
| SOS / PIN / contacts state changes | fade-through (`stateTransform`), channel rows enter stagger, offline banner expand/collapse | settled snapshots `v2_m07_*`, `v2_d49_*`, `v2_m08_*` | instant |

## Not done / limits
- Paparazzi 1.3.5 `snapshot(view, offsetMillis)` does not advance Compose animations in a `ComposeView` (verified: identical PNGs at 0/100/220/800 ms) — so frames exist only for components with a pinned-time parameter (enter stagger, bottom bar, splash, countdown, SOS hold). Odometer, fade-throughs, popIn, route draw, counters: spec unit-tested, frames NOT rendered.
- Old pre-glass screens (`PassengerFlow.kt`, `DriverFlow.kt` legacy composables, `ui/theme/BubuMotion.kt`, `BubuMoments.kt`) still carry their own ad-hoc animations; they are unreferenced by the glass flows and were not migrated.
- Recomposition: animated values are read in `graphicsLayer {}` / draw lambdas (press, enter, splash, indicator, ripple) so they invalidate draw only; not profiled on a device.

## Splash — what is NOT verified (honest)
- No emulator/device: real frame pacing, jank, the Android 12+ system splash -> Compose hand-off (same mark/background by construction, never seen), and the Activity re-creation on a live language change are NOT verified.
- Ripple/wash/route durations are copied-and-shortened by hand (ripple 2.4 s -> 1.2 s so it fits 2.2 s); the generated `BubuMotionSpec` still lacks splash durations. Vehicle travel uses `SurfaceEnterEasing` (decelerate only).
- Paparazzi stills only; no video of the sequence.

## Splash v2 + shared-axis (2026-12-05)
- First launch 2.2 s: drop/ripples (0-0.7) -> wordmark letter-spacing tightens in + localized tagline (0.48-1.1) -> route draws, car -> scooter -> parcel travels, dashed line turns solid on arrival (0.7-1.46) -> aqua mass sweeps from the bottom (1.5-1.85) then recedes into the shared curved header while the logo shrinks into it (1.8-2.2, `HeaderEasing`, no overshoot) = the language-chooser header (`AquaHeader`, `BubuCurve.kt`). Chooser content cascades with `BubuEnterItem` (60 ms stagger, CTA last). Key frames: `splash_first_t0/150/350/500/700/1000/1100/1500/1650/1850/2050/2200`.
- Page transitions in every NavHost (`pageEnter/pageExit`): fade + scale + small x-axis travel (w/20 in, w/40 out), mirrored for Arabic; reduced motion = none. Verified only by compile + MotionSpecTest; feel NOT VERIFIED on device.
- New helpers `bubuDeblur(loading)`, `BubuSheetSlideUp` (spring .85): available, NOT yet adopted by offers/tracking/login (passenger files) — see shared_android_requests.md. Wipe/logo-from-0.6 spec: logo starts at scale 1.0 (not 0.6) so it matches the system splash; deliberate.
