# BUBU AI on iOS (passenger + driver), status 2026-12-06

Parity pass with Android (`ai_android.md`, `ai_driver_android.md`) against `design/AI_CONTRACT_V1.md`. Identity: Aqua Splash tokens only (`BubuColor`, glass components). **Nothing here was built in Xcode**: no SDK, no simulator, no device, no IPA, no microphone, no real Gemini, no live backend.

## What changed
**New pure logic (Foundation only, compiled + tested on Linux)** `KHERJA/AI/`
- `AIModels.swift` lenient JSON models (status, consent, conversations, messages, pending action + `summary`, prefs, scheduled rides, routines + `AIRoutineDraft` JSON builder, driver proposals/rides/accept/cancel), strict capability rule `aiEnabled` (only an explicit `true`), `scheduledRidesVisible` / `routinesVisible` / `nightDispatchVisible` (hidden only when explicitly false).
- `AILogic.swift` `AIFailure` mapping (503 not configured, 403 consent, 409 mismatch/expired/cancelled, 429 rate vs daily cap, 502 upstream), `PendingMachine` (a booking exists only after server CONFIRMED), `VoiceMachine` (idle/listening/review/sending/speaking, live mode, barge-in), `AILocale` tags (ar-DZ, fr-DZ, en-US), `AIChatState` reducer (send/retry with same `client_message_id`, history card = last card only, text only, 10 min), gate rules, notification routing + icons for the 8 passenger + 10 driver types.
- `AISchedLogic.swift` driver `SchedReducer` / `SchedWire` / `RejectReason` / `DispatchFailure` (accepted only from `confirmed_by_backend` + ride in `accepted`; all-or-nothing bundle with per-ride reasons; overlap selection from server `conflicts`).

**App layer (SDK code, parse-checked only)**
- `Services/AIClient.swift` all endpoints (consent, conversations, send, confirm/cancel, prefs, scheduled rides, routines, driver proposals/programme) + error mapping. `Services/AIVoiceEngine.swift` on-device `SFSpeechRecognizer` (prefers on-device) + `AVSpeechSynthesizer`, `.voiceChat` mode (echo cancel), silence close 1.6 s, no-speech 7 s; wrapped in `#if !APP_DRIVER` (driver binary has no Speech/AVFoundation voice code).
- `ViewModels/AIChatViewModel.swift`, `AIAccountViewModels.swift` (scheduled, routines, memory), `DriverScheduledViewModel.swift`.
- `Views/AI/`: consent (before first use), chat (bubbles, processing indicator, confirm card Confirm/Change/Cancel from server summary + text verbatim, estimate flagged, honest "not available", offline = needs internet, rate-limit banner), history (open/new/delete one/all), voice panel (push-to-talk, live mode, editable review before send, problems: no permission + Open settings / unsupported / offline / no speech / no TTS), scheduled rides (stage strictly from server, driver brief, change time, cancel), routines (list, pause/resume, skip/restore day, edit, delete, form, create via chat), memory & preferences (toggle, edit home/work, forget one/all, proactive toggle, read-only quiet hours, consent withdrawal). `Views/Driver/DriverScheduledViews.swift`: "Tomorrow's rides" (accept one, select non-overlapping set + accept together, decline, fare labelled "Expected fare per BUBU data" + "not guaranteed"), "My accepted rides" (programme summary, ready-check, confirmed cancel with replacement note).
- Motion: skeletons, deblur-in (`aiDeblurIn`), `bubuEnter` stagger, `bubuSheetUp` on sheets; every animation checks Reduce Motion. Targets: buttons 48 pt (primary 52), icon buttons 44, FAB 56. RTL via existing root layout direction; chevrons mirrored.
- Wiring: `KHERJAApp.swift` (passenger-only `AIFab`, strict gate; old companion unreferenced), `PassengerHomeView` (chat full-screen cover, scheduled/routines sheets from deep links, Home AI card gated), `AccountViews` (3 profile rows), `SupportViews` ("Ask BUBU AI" row gated; `NotificationsView` shows AI icons and routes taps), `DriverDashboardView` (banner + route + deep-link sheet, hidden when `night_dispatch` false), `DeepLink` (`kherja://scheduled[/id]`, `kherja://routines`, `bubudriver://tomorrow`, `bubudriver://accepted`; scheme-scoped). A notification only opens a list; nothing accepts or books from it.
- Shared edit: `APIError.api` gained a 4th value `details` (12 pattern sites updated) so `details.rejected` reaches the driver screen; `AI_DAILY_CAP` (429) is kept as `.api`, not folded into rate limit.
- `Info.plist` (passenger only): `NSSpeechRecognitionUsageDescription`, `NSMicrophoneUsageDescription`; `InfoPlist.xcstrings` (ar/fr/en) added to both Resources phases; `Info-Driver.plist` has neither key (verify-project now asserts both).
- Strings: 258 keys via `design/tools/gen_ai_ios_strings.py` from the Android generators (single source; `%1$s` -> `%1$@`); catalog 1294 keys, all en/ar/fr. `check_ios_assets.py` also checks plain-literal AI keys.
- Project: 12 new Swift files + `InfoPlist.xcstrings` in both targets (120/120 Sources).

## What the checks cover
| Check | Result |
|---|---|
| `swiftc -parse` every file under `ios/KHERJA` | 120 files, 0 diagnostics (also `-D APP_DRIVER`) |
| `ios/LinuxTests/run.sh` (passenger + driver flavors) | 345 passed / 0 failed each (+172 new: capability strictness, gate, failure mapping, locale tags, JSON decode, pending machine, chat reducer, voice machine incl. barge-in/live/fallbacks, routines JSON + validation, rides stages, notification routing, deep links, driver reducer/wire) |
| `swiftc -typecheck` of models + client + 3 view models against Foundation-only stubs (Combine/APIClient/NetworkMonitor stubbed; real `APIError`/`JSONValue` copied) | 0 errors (scratch check, not a repo test) |
| `ios/scripts/verify-project.py` | ALL CHECKS PASS (102 checks; passenger-only mic/speech keys) |
| `design/tools/check_ios_assets.py` | PASS (120 Swift, 373 imagesets, every key en/ar/fr) |

## NOT VERIFIED
- Xcode build, type-check of any SwiftUI view, Simulator, device, IPA. Views, `AIVoiceEngine`, `KHERJAApp` edits were only parsed; a first build may show cross-file/SDK errors (e.g. actor-isolation, modifier signatures).
- Microphone, `SFSpeechRecognizer` (ar-DZ/fr-DZ availability, on-device support, silence timer 1.6 s, 7 s no-speech), `AVSpeechSynthesizer` voices, permission dialogs, echo cancellation and the 2-word barge-in rule against speaker output, background/interruption behaviour.
- Real Gemini, live backend, push delivery; JSON shapes come from the contract + Android (driver `vehicle`, summary rows for modify/cancel/pref actions decoded tolerantly, only the server sentence shown).
- Rendering: layout, RTL, Dynamic Type clipping, Reduce Motion paths, skeleton/deblur/slide-up feel, VoiceOver reading, glass look.
- Arabic/French copy is the Android text (assistant-written, no native review).

## Known gaps / decisions
- Tapping a system push only opens the app (no `userNotificationCenter(didReceive:)` routing); the in-app notifications list routes.
- "Change" cancels the server action and prefills the input (backend has no in-place edit). A card rebuilt from history has no summary rows (no GET endpoint).
- Scheduled rides / routines rows follow their own flags (work without Gemini); the AI entries (FAB, Home card, Support row, Memory row) need `bubu_ai == true`.
- Routine/scheduled date and time are text fields (`YYYY-MM-DD`, `HH:MM`) like Android; start date is not editable on edit; no scheduled-ride creation form (chat only).
- `ai.err_rate` etc. use `String(format:)` positional args; `km` unit in driver cards is not localized.
