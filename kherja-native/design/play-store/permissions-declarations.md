# Permissions and Play declarations

Real lists from `aapt2 dump badging` of `BUBU-Passenger-v5.apk` / `BUBU-Driver-v5.apk` (both versionCode 2, versionName 1.1.0-beta1, minSdk 26, targetSdk 34, compileSdk 34) and the manifests in `android/app/src/{main,passenger}`. Re-run `aapt2 dump permissions <aab/apk>` on the final build before submitting.

Play target-API note: Play's required target API level moves every year (new apps/updates usually must target a recent level). targetSdk 34 may be too low at submission time: **NEEDS-OWNER-CONFIRMATION on Play's "Target API level requirements" help page**; bumping it needs a code/QA pass (not done here).

## 1. Permission table
| Permission | Passenger | Driver | Where declared | User-facing justification (use for Console/in-app text) | Play form? |
|---|---|---|---|---|---|
| INTERNET, ACCESS_NETWORK_STATE | yes | yes | main | Talk to the BUBU server and detect offline mode. | No |
| ACCESS_FINE_LOCATION, ACCESS_COARSE_LOCATION | yes | yes | main | Passenger: set the pickup to your position and attach it to an SOS alert. Driver: let nearby passengers be matched to you while you are online. Foreground use only. | No form (not background). Data safety: location |
| ACCESS_BACKGROUND_LOCATION | **no** | **no** | not present | n/a | **Not needed: do not request it** |
| POST_NOTIFICATIONS | yes | yes | main | Show notifications about your rides and deliveries. **Push is not wired yet** (no `google-services.json` in the beta), so today the permission has no visible use: consider declaring it only when push goes live | No form; runtime prompt on Android 13+ |
| READ_MEDIA_IMAGES | yes | yes | main | Comment in manifest says "driver document upload". The code uses `GetContent()` and `TakePicturePreview()`, which need **no** storage permission. **Recommend removing it from both apps**; otherwise Play's "Photo and video permissions" declaration may apply (core-functionality justification, and photo picker preferred). Passenger has no photo feature at all | **Yes, if kept** |
| RECORD_AUDIO | yes | **no** | `src/passenger` | Push-to-talk with the optional BUBU AI assistant: your voice is turned into text by your phone's speech recognition service. The recording is not sent to BUBU; the phone's recognition service may send audio to Google. Optional: typing works without it. | No dedicated form; Data safety + in-app disclosure; confirm in-app wording is shown before the system prompt |
| BLUETOOTH, BLUETOOTH_ADMIN | yes | yes | main, `maxSdkVersion=30` | Legacy Bluetooth LE access on Android 10 and older for the offline mesh relay. | No |
| BLUETOOTH_SCAN (`neverForLocation`), BLUETOOTH_ADVERTISE, BLUETOOTH_CONNECT | yes | yes | main | Nearby BUBU phones relay ride and SOS messages when there is no internet, only if you turn on "BUBU Mesh" and consent. | No form of its own, but they underpin the foreground-service declaration below |
| FOREGROUND_SERVICE | yes | yes | main | Keeps the mesh relay alive with a visible notification after you start it. | See below |
| FOREGROUND_SERVICE_CONNECTED_DEVICE | yes | yes | main (`MeshRelayService`, `foregroundServiceType=connectedDevice`) | Same | **Yes: Foreground service permissions declaration + demo video** |
| FOREGROUND_SERVICE_LOCATION | no | no | not present | n/a | Not needed. The driver location tracking is NOT a foreground service |
| WAKE_LOCK, RECEIVE_BOOT_COMPLETED | yes | yes | merged from WorkManager | Reschedule the offline sync queue. | No |
| com.google.android.c2dm.permission.RECEIVE | yes | yes | merged from Firebase Messaging | Receive push (inactive until Firebase is configured). | No |
| `<package>.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION` | yes | yes | AndroidX | Internal. | No |
| SMS (SEND_SMS, READ_SMS...), CALL_PHONE, READ_CONTACTS, CAMERA, storage | **none** | **none** | not present | Confirmed absent in the APKs. SOS/messages use `ACTION_SENDTO smsto:` and calls use `ACTION_DIAL tel:` (the user presses Send / Call; `SafetyWiring.kt`, `PassengerGlassUtils.kt`, `DriverGlassFlow.kt`). So **no SMS/Call Log permissions declaration form applies** | No |

## 2. Decision for the mesh (owner)
`mesh_android.md` and READINESS_CHECKLIST say BLE mesh is **NOT verified on any device and NOT production-ready**. Shipping it means a Foreground-service declaration with a demo of a feature nobody has run. Options: (a) release 1.1.0-beta1 to the internal/closed track only, with the declaration written and a video recorded on a real phone; (b) before the public track, remove the mesh service + BLUETOOTH_* + FOREGROUND_SERVICE* permissions from the manifests (and set the server capability `mesh_sync=false`; the driver app already hides the entry when false, passenger gating not verified here: NEEDS-OWNER-CONFIRMATION) and add them back when the feature is proven. Either way the store text does not mention mesh.

## 3. Foreground service declaration (connectedDevice, mesh relay), only if the service stays
**Justification text (paste into the form, adapt after real testing):**
"BUBU Mesh is an optional, user-started feature. When a user has no internet, they can switch on BUBU Mesh in Profile > Offline Mesh and accept a consent screen. The app then runs a foreground service of type connectedDevice that scans for, advertises to and connects with nearby phones running BUBU over Bluetooth LE, so a signed ride request or SOS message can be passed from phone to phone until one has internet and uploads it. The service shows a persistent notification, the user can stop it at any time, and it never starts by itself. Location is not derived from Bluetooth scans (BLUETOOTH_SCAN has neverForLocation). Without a foreground service Android would stop the Bluetooth relay as soon as the screen is off, so the feature (relaying a message while the user's phone is in a pocket) could not work."
(Do not submit this until the relay has really been tested on two phones; today it is code-only.)

**Demo video must show (screen recording on a real Android 14 device, 30-60 s, upload to YouTube unlisted or a private link, no login wall for the reviewer):**
1. App icon, open the app, sign in (use the reviewer account, app-access.md).
2. Navigate Profile > Offline Mesh (passenger: All services > Offline Mesh). Show the consent/explanation screen and tap the user action that starts the relay.
3. Show the Android permission prompts for Nearby devices (Bluetooth) being granted.
4. Show the persistent notification of the foreground service in the notification shade, with its stop action.
5. Show a second phone (or the mesh progress screen) proving a message is relayed.
6. Press Home / lock the screen, show the notification still present; reopen and stop the service; show the notification disappears.
7. Optionally show Settings > Apps > BUBU > Permissions listing only the granted ones.

## 4. Background location: not applicable
No ACCESS_BACKGROUND_LOCATION and no location foreground service in either APK, so **no background-location declaration, prominent-disclosure video or in-app disclosure for background use is needed**. If a future driver build tracks the position with the screen off, you must then: add `ACCESS_BACKGROUND_LOCATION` and `FOREGROUND_SERVICE_LOCATION` + a `location`-type service, add a prominent in-app disclosure before the permission prompt, complete the Console "Location permissions" form, and record a video showing (1) the disclosure screen, (2) the OS prompt, (3) the feature using location in the background (driver online, app minimised, position updates visible to a passenger on a second phone), (4) the persistent notification. Today a driver must keep the app open while online (not tested on real devices: NEEDS-OWNER-CONFIRMATION; the app may be killed in background).

## 5. Other items to declare in the Console
- **Permissions in-app disclosure (RECORD_AUDIO, location):** the system prompt alone is not a disclosure for data collection; the Data safety form + privacy policy must mention them.
- **Health/other declaration forms:** none apply. **Financial features declaration:** the apps do not offer loans, banking or crypto; payment-proof upload and commission settlement are manual (answer accordingly).
