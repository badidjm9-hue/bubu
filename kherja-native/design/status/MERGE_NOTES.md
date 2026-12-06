# Merge of origin/redesign/bubu-premium (ca43c43) into the BUBU v5 branch — 2026-12-06

The remote branch and the local branch had **no common commit** (different histories of the same project). They were joined with
`git merge --allow-unrelated-histories -s ours`: the resulting tree is the **v5 tree**; the remote tip is now an ancestor of HEAD, so
`git push origin redesign/bubu-premium` is a **fast-forward** (no force needed). Rollback point before the merge: tag `backup/pre-merge-175d81a`.

What the remote branch had that v5 does NOT (and what was done):
| Remote-only content | Decision |
|---|---|
| `.github/workflows/android-ci.yml` (unit tests + debug build on push/PR to this branch) | **Carried over unchanged.** It runs `./gradlew testDebugUnitTest` and `assembleDebug`; with the two product flavors these now cover both apps. Not run here (needs GitHub Actions). |
| iOS fixes: `project.pbxproj` stray `;,` build settings, shared scheme `KHERJA.xcscheme` (Bitrise) | **Not needed / superseded.** The v5 `project.pbxproj` has 0 malformed settings (checked) and the app targets were renamed `BUBU` and `BUBU Driver` with their own shared schemes. **In Bitrise, select scheme `BUBU` (passenger) / `BUBU Driver`** — a `KHERJA` scheme no longer exists. |
| `backend/server/test-admin.js` (Dec 2 admin authz matrix) | **Not carried over.** It targets the superseded admin/commission API (`finance.view`, `finance.manage`, old routes → 404/20 failures against v5). Equivalent v5 coverage: `test-commission.js` (65), `test-commission-engine.js` (46), `test-security*.js`, admin e2e suites. Still available in history at ca43c43. |
| Old Android screens, launcher icons, splash video/sound, `BookingRules/PlaceSelection/RideStage/TripSummary/TripSettlement` (+ tests) | **Intentionally not restored** (legacy UI purge requested by the owner; nothing in v5 references them). Recoverable from ca43c43. |
| `ios/KHERJA/Views/Driver/EarningsView.swift` | Not restored (superseded by the Aqua driver screens). Recoverable from ca43c43. |

Nothing was pushed. After you push, the Blueprint (`render.yaml`, branch `redesign/bubu-premium`) can read the file.
