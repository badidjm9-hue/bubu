# BUBU Android: real-phone test plan (passenger + driver)

Date 2026-12-06. **No Android device or emulator was available to the authors (no KVM): nothing in this plan has ever been run on a phone.** Every row below is `NOT-TESTED` until you fill the result table. Companion script (install/launch/log/crash/jank snapshot only): `design/tools/android_device_smoke.sh` (`bash -n` + `shellcheck` clean; its control flow was exercised with a stub `adb`, never with a real device).

## 0. Setup (once)
**Phones**: ideally two (passenger + driver) or one phone and the other app installed side by side (different `applicationId`s: `dz.bubu.passenger`, `dz.bubu.driver`). Cover at least: one Android 8-10 (API 26-29, minSdk 26), one Android 13+ (notification permission, per-app language, predictive back), one low-RAM/low-end device if you have one; one Xiaomi/Huawei/Oppo/Samsung if possible (aggressive battery killers).
**Backend**: the staging API (`render_staging_plan.md`) with `TESTER_MODE`. Run `node backend/scripts/staging-smoke.js https://<staging>` first: if that is red, the phone test only finds server problems.
**APK that talks to staging** (the release APKs built earlier carry the dummy `https://api.bubu.invalid/api/v1`, and the plain debug default is the emulator-only `http://10.0.2.2:8080/api/v1`):
```
cd kherja-native/android
./gradlew :app:assemblePassengerDebug :app:assembleDriverDebug -Pkherja.api.base.url=https://<staging>.onrender.com/api/v1
# or release (needs your keystore props OUTSIDE the repo):
./gradlew :app:assemblePassengerRelease :app:assembleDriverRelease -Pkherja.api.base.url.release=https://<staging>.onrender.com/api/v1 -Pbubu.allowMissingFirebase=true -PbubuKeystoreProps=/abs/path/keystore.properties
```
APKs land in `app/build/outputs/apk/{passenger,driver}/{debug,release}/`. Without `google-services.json` push is OFF by design (see 12).
**Phone**: Developer options > USB debugging; `adb devices` shows `device`. Stay-awake while charging for the long runs. Free storage > 1 GB. Note build id (`adb shell dumpsys package dz.bubu.passenger | grep versionName`).
**Logins** (fictional, `design/status/tester_accounts.md`; OTP = your `TESTER_OTP`): Passenger `+213555010001` (male), Driver `+213555010002` (male), Passenger F `+213555010003`, Driver F `+213555010004` (verified female). Real phone numbers cannot sign in on staging (no SMS provider).

## 1. Capture recipes
| What | Command |
|---|---|
| Install / reinstall keeping data | `adb install -r -d app-passenger-debug.apk` (add `-g` only if you want all permissions pre-granted; default off so prompts are tested) |
| Fresh state | `adb shell pm clear dz.bubu.passenger` |
| Filtered log | `adb logcat -c; adb logcat -v threadtime \| grep -E "dz\.(bubu\|kherja)\|AndroidRuntime\|ANR\|FATAL"` or `adb logcat --pid=$(adb shell pidof -s dz.bubu.passenger)` |
| Crash only | `adb logcat -b crash` |
| Screenshot / video | `adb exec-out screencap -p > s.png`; `adb shell screenrecord --time-limit 180 /sdcard/r.mp4 && adb pull /sdcard/r.mp4` (180 s max per take) |
| Bug report | `adb bugreport out/` (zip incl. ANR traces, battery stats) |
| Frame stats | `adb shell dumpsys gfxinfo dz.bubu.passenger reset` ... use the app 60 s ... `adb shell dumpsys gfxinfo dz.bubu.passenger framestats` (janky %, 90/95/99th percentile) |
| Cold start time | `adb shell am force-stop <pkg>; adb shell am start -W -n <pkg>/dz.kherja.app.MainActivity` (TotalTime) |
| Deep link | `adb shell am start -a android.intent.action.VIEW -d "kherja://bubu" dz.bubu.passenger` (also `kherja://ride/<id>`, `kherja://parcel/<id>`) |
| Language (13+) | Settings > System > Languages > App languages > BUBU; also in-app switch. Older: change system language |
| Font scale 1.3 | `adb shell settings put system font_scale 1.3` (restore: `1.0`) |
| Dark mode | `adb shell cmd uimode night yes` (restore `no`) |
| Rotation | `adb shell settings put system accelerometer_rotation 0; adb shell settings put system user_rotation 1` (0 = portrait again) |
| Low / no network | toggle `adb shell svc wifi disable`, `svc data disable`; airplane: `adb shell cmd connectivity airplane-mode enable` (API 30+); poor link: use a router/shaper or a hotspot with weak signal (adb has no throttling on real phones) |
| Doze / battery | `adb shell dumpsys battery unplug`; `adb shell dumpsys deviceidle force-idle`; wake: `adb shell dumpsys deviceidle unforce; adb shell dumpsys battery reset` |
| Screen reader | `adb shell settings put secure enabled_accessibility_services com.google.android.marvin.talkback/com.google.android.marvin.talkback.TalkBackService; adb shell settings put secure accessibility_enabled 1` (or Settings > Accessibility > TalkBack) |
| Location mock (driver) | Developer options > Select mock location app; or just walk/drive; the emulator is not available here |
| Process kill test | `adb shell am kill dz.bubu.passenger` (background kill) and swipe from recents |

## 2. Checklist (fill the result column; `P` pass, `F` fail, `B` blocked, `N/A`)
Expected-result wording is what the product/docs promise. Anything marked **EXPECTED-OFF** must be absent or honestly disabled, not faked.

### A. Install and start
| ID | Step | Expected | Result | Evidence |
|---|---|---|---|---|
| A1 | `android_device_smoke.sh --passenger ... --driver ...` | both install on API 26+, launch, no crash in 20 s, summary.txt written | | |
| A2 | Install passenger on a phone that has the OLD app (`dz.kherja.app`) | both coexist (different id); old account does not auto-login in the new app; sign in again works (server identity verified earlier, app side NOT) | | |
| A3 | Cold start time, release build | splash/ripple 2.4 s then intro; TotalTime recorded | | |
| A4 | Airplane mode at first launch | app opens, shows an offline state, no crash | | |
| A5 | API 26-28 | no layout/font fallback problems (Arabic font), no missing icons | | |

### B. Permissions
| ID | Step | Expected | Result | Evidence |
|---|---|---|---|---|
| B1 | Location prompt (passenger map / driver online) | rationale then system prompt; deny -> app stays usable (manual address), no loop | | |
| B2 | Approx vs precise location (Android 12+) | app works with approximate; driver tracking warns if not precise | | |
| B3 | Notifications (13+) | prompt shown once at a sensible moment; deny -> in-app notification list still works | | |
| B4 | Microphone (passenger BUBU voice only) | prompt only when tapping the mic; **driver app never asks for the microphone** | | |
| B5 | Bluetooth permissions (mesh, 12+: scan/advertise/connect) | asked only when enabling Offline Mesh; deny -> feature off, rest unaffected | | |
| B6 | Photos (driver documents) | picker or READ_MEDIA_IMAGES prompt; deny handled | | |
| B7 | Revoke each permission in Settings while the app runs | no crash on return | | |

### C. Sign-in, languages, RTL
| ID | Step | Expected | Result | Evidence |
|---|---|---|---|---|
| C1 | Sign in as each tester (phone + OTP) | success; session survives app restart | | |
| C2 | Wrong OTP / expired OTP | clear error, no crash | | |
| C3 | Real (non-tester) phone | honest error (SMS not configured on staging), no fake success | | |
| C4 | Switch AR / FR / EN in-app, then via system app-language | whole UI changes, persists after process kill; AR = RTL (back arrows, bottom bar order, progress direction, numbers/prices readable) | | |
| C5 | Arabic text shaping and the font (IBM Plex Arabic) | no clipped glyphs; mixed Latin/Arabic (plates, prices, DZD) correct | | |
| C6 | Logout / account | returns to sign-in; no stale data from the previous user | | |

### D. Passenger: ride request, offers, negotiation, confirmation
| ID | Step | Expected | Result | Evidence |
|---|---|---|---|---|
| D1 | Home, pick pickup/drop-off (map placeholder or live map if a Maps key exists) | estimate in DZD from the server (never invented); map shows placeholder when no key (documented) | | |
| D2 | Request ride with proposed fare | request appears in "searching"; cancel works | | |
| D3 | Driver phone opens an offer (as-is) and another counters | passenger sees separate threads with isolated histories; **ride is NOT confirmed by any driver action** | | |
| D4 | Passenger counters; turn-taking | cannot counter twice in a row; stale version refused; bounds enforced (below 50% of estimate rejected) | | |
| D5 | Passenger confirms one offer | exactly one driver wins; others notified "chose another driver"; trip created | | |
| D6 | Driver advances en route / arrived / in progress / completed | passenger sees each stage, ETA, fare; rating prompt; cash receipt | | |
| D7 | Cancel before/after accept | allowed states only; reasons stored | | |
| D8 | Kill the app mid-ride, reopen | active trip restored | | |
| D9 | Women-driver toggle: male passenger | option hidden or refused with the clear message | | |
| D10 | Women-driver toggle: Passenger F | ride flagged; **male driver phone never shows it**; Driver F sees it | | |

### E. Delivery with PIN (parcels / goods)
| ID | Step | Expected | Result | Evidence |
|---|---|---|---|---|
| E1 | Create parcel; sender sees the **6-digit PIN** | PIN shown to the sender; can be re-opened by the owner until delivered | | |
| E2 | Driver app: accept, picked up, in transit | statuses reflected on the sender phone | | |
| E3 | Driver enters wrong PIN | counter of attempts; after 5 locks | | |
| E4 | Driver enters correct PIN online | delivered; PIN cannot be reused; receipt | | |
| E5 | Driver enters correct PIN **offline** (airplane mode) | stored locally, shown as "pending sync" (not as delivered by the server); on reconnect syncs and the server verifies the PIN | | |
| E6 | Expired PIN / 4-digit legacy order | explained, not a crash | | |
| E7 | Goods delivery / food (food EXPECTED-OFF unless capability on) | hidden when `food_ordering` is false | | |

### F. SOS and safety
| ID | Step | Expected | Result | Evidence |
|---|---|---|---|---|
| F1 | Add emergency contacts (max 5) | validation, duplicates refused | | |
| F2 | Trigger SOS during a test trip, with a clear test note | recorded (admin queue); **UI must say SMS to contacts is NOT sent** while no SMS provider (`sos_sms_to_contacts` false) | | |
| F3 | SOS offline | queued with `sms_fallback`/`mesh` source, synced later | | |
| F4 | Cancel SOS | state changes | | |

### G. Offline and sync
| ID | Step | Expected | Result | Evidence |
|---|---|---|---|---|
| G1 | Create a ride request in airplane mode | goes to the outbox, shown as "waiting for network", **never as booked** | | |
| G2 | Restore network | outbox replays once (no duplicate ride: `client_event_id`), item shows confirmed | | |
| G3 | Kill app while queue non-empty, reopen | queue intact | | |
| G4 | Poor network (weak hotspot) | spinners/skeletons then clear failure messages; no ANR | | |
| G5 | Offline SMS request flow (needs an SMS gateway) | **BLOCKED-external**: gateway not part of the repo | | |
| G6 | BLE mesh between two phones | **NOT-TESTED anywhere**: radio behaviour unverified; try only as an experiment, log with `adb logcat` on both | | |

### H. BUBU AI (needs `GEMINI_API_KEY` on staging, else EXPECTED-OFF)
| ID | Step | Expected | Result | Evidence |
|---|---|---|---|---|
| H1 | Capability off (no key) | no AI floating button / entries (strict gate); if opened via `kherja://bubu`: honest "not available" | | |
| H2 | Capability on: consent screen before first use | no AI call before consent; withdraw consent works | | |
| H3 | Chat in AR/FR/EN | reply; failed send retry (same message id); offline = "needs internet" | | |
| H4 | Voice: tap mic, speak, review box, send | system SpeechRecognizer/TTS (needs Google speech services/offline pack); text goes to an editable review box before sending; denied mic handled | | |
| H5 | AI booking | server pending-action card (estimate flagged); nothing booked until Confirm; ride appears in My Trips | | |
| H6 | Memory/preferences: view, edit, forget | reflected on server | | |

### I. Scheduled rides, routines, night dispatch
| ID | Step | Expected | Result | Evidence |
|---|---|---|---|---|
| I1 | Schedule a ride for tomorrow (Algiers time), list, change time, cancel | shown with "not guaranteed" note, server estimate | | |
| I2 | Routine weekly (Sun-Thu), pause/resume/skip a day | occurrences planned, no duplicates | | |
| I3 | Driver phone: "Tomorrow's rides" proposals (after the 20:00 Algiers night run; admin can trigger on a non-staging server) | proposals appear; accept one / bundle all-or-nothing; "I'm ready" | | |
| I4 | Free-plan sleep | scheduler/night dispatch do not run while the instance sleeps: **record, do not file as an app bug** | | |

### J. Notifications
| ID | Step | Expected | Result | Evidence |
|---|---|---|---|---|
| J1 | System push | **EXPECTED-OFF**: no `google-services.json`, no FCM provider => no OS push. Record that none arrives | | |
| J2 | In-app notification list | events (offer received, accepted, delivered...) appear after refresh/foreground; tap routes to the right screen | | |
| J3 | Notification permission denied | list still works | | |

### K. Performance, battery, accessibility, display
| ID | Step | Expected | Result | Evidence |
|---|---|---|---|---|
| K1 | Animations: splash, enter cascades, sheets, price roll, route draw, press feedback | smooth, no stutter on the mid-range phone; `gfxinfo` janky < 5 %, 90th <= 16 ms while scrolling lists and opening sheets | | |
| K2 | Low-end phone | no ANR, acceptable jank; note worst screen | | |
| K3 | Battery/Doze: driver online for 30 min screen off; then `deviceidle force-idle` | location tracking behaviour documented; foreground-service notification visible; OEM battery killer notes | | |
| K4 | Battery drain: 1 h of driver online | % per hour recorded | | |
| K5 | TalkBack on | every actionable control has a label and is reachable; order logical; targets >= 48 dp | | |
| K6 | Font scale 1.3 (and 1.5 if possible) | no clipped text or hidden buttons | | |
| K7 | Dark mode | readable; note that the glass design may be light-only | | |
| K8 | Rotation, split-screen, tablet/foldable | no crash; layout acceptable (portrait is the supported target) | | |
| K9 | Background kill / return after 10 min | state restored, session valid | | |
| K10 | Memory: open every tab 3 times | no OOM | | |

### L. Admin / money (not on the phone) and legal
| ID | Step | Expected | Result | Evidence |
|---|---|---|---|---|
| L1 | Privacy policy link and consent (version shown, DRAFT) | opens the server page; **legal review pending** | | |
| L2 | Data export / deletion request from the app | works against staging | | |
| L3 | Commission overdue driver (needs local/admin) | blocked from offers with a clear message | | |

## 3. Result table template (copy per phone)
| Phone / OS / API / build | Tester | Date | Staging build id |
|---|---|---|---|
| | | | |

| ID | P/F/B/N-A | Severity (blocker/major/minor) | Evidence file | Notes / repro |
|---|---|---|---|---|

## 4. What to send back
`summary.txt`, `logcat-*.txt`, `gfxinfo-*.txt`, screenshots/videos of every F, `adb bugreport` for any ANR/crash, device model + Android version. Never include `DATABASE_URL` or any secret; tester OTP is fine to share privately.
