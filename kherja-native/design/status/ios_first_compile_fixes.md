# iOS first real compile (Bitrise build 7, Xcode 27.2): fixes

NOTHING was compiled by Xcode after these changes (no Xcode here). Only `swiftc -parse`, LinuxTests (345 pass), verify-project.py and check_ios_assets.py were run. Re-run Bitrise; expect a possible second layer of errors.

| # | Error | Root cause | Fix |
|---|---|---|---|
| 1 | BubuGlass.swift:400/402 `()` cannot conform to View | `fill = ...` assignments inside a ViewBuilder `body` | New private computed `tileFill` returning the gradient; body uses `let fill = tileFill` |
| 2 | User.swift:25 not Encodable | CodingKey `privacy_consent` has no stored property, so synthesis fails (`init(from:)` is hand-written) | Hand-written `encode(to:)` in the `User` extension (all stored fields, no privacy consent) |
| 3 | AIVoiceEngine.swift:39 | Protocol method `release()` clashes with `NSObject.release` | Renamed to `releaseAudio()` (protocol, SystemVoiceEngine, one caller in AIChatViewModel) |
| 4 | APIClient.swift:162 | `applying(query:)` returns non-optional | Removed the `?` after `applying(query:)` |
| 5 | BubuMotion.swift:89 | `.screen` is on `BubuMotion`, not `Animation` | Default is `BubuMotion.screen` |
| 6 | AuthFlowView.swift:117 | `AuthService` is `@MainActor`; `normalizedPhone` is pure but called from a free function | `nonisolated static func normalizedPhone` |
| 7 | DriverRegisterView.swift:65 | Argument order vs `BubuButton.init` (style, enabled, loading, leadingIcon, trailingIcon) | Reordered to `enabled, loading, trailingIcon` |
| 8 | DriverDocumentsView.swift:135 | same | Reordered to `enabled, trailingIcon` |
| 9 | WithdrawalView.swift:50 | same | Reordered to `enabled, loading` |
| 10 | BookRideView.swift:449 | `BookRideContent` declares `actions` before `showWomenToggle` / `womenPreference` | Moved the two women-toggle arguments after `actions:` |
| 11 | #Predicate pendingSync (OfflineSyncService.swift:57) | Enum case (`SyncState.pendingSync.rawValue`) inside `#Predicate` | Hoisted the two raw values into local `let`s captured by the predicate |

## Proactive fixes
- DriverCommissionViews.swift:279: same `BubuButton(loading:, enabled:)` order bug as #9, reordered.
- `import Combine` added to MeshViews, AIChatViews, AuthFlowView, DriverRequestsView (they use `Timer.publish`/`.autoconnect()`; the log had Combine-not-imported warnings).

## Checked, nothing found
- Argument order and labels of every call to a struct/class initializer in KHERJA (script over explicit and memberwise inits). Only DriverCommissionViews was real; the rest were script noise (property-wrapper views, one-line structs).
- Other `#Predicate` uses compare only captured locals and stored ids.
- `CodingKeys` cases without a stored property: only `User` on an Encodable type (others are Decodable-only).
- `let x: T` + if/else assignment inside `var body` ViewBuilders: none left.
- `@MainActor` members used from nonisolated code: repositories, services and view models are all `@MainActor`; APIClient uses `MainActor.run`; location/Bluetooth delegates are `nonisolated` with hops.
- Other NSObject-name collisions (release, copy, description, hash...): none.
- APIs newer than iOS 17: none (presentationBackground/CornerRadius iOS 16.4, UnevenRoundedRectangle 16.4).
- APP_DRIVER / APP_PASSENGER conditional compilation untouched.
