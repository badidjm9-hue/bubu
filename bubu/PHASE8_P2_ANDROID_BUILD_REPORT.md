# BUBU Phase 8 — Workstream P2: Android build infrastructure — Report

**Date:** 2026-11-29. **Workstream:** P2 (Android build infrastructure).
**Scope:** `~/workspace/kherja-native/android/` only. No branding/icon assets touched.
**Starting state (Phase 7 report §2.1/§6):** `gradlew` + wrapper jar absent
(only `gradle-wrapper.properties` committed); no JVM, no Android SDK on the VM;
`./gradlew` → exit 127. App: Kotlin Jetpack Compose, 48 Kotlin files,
AGP 8.5.2, Kotlin 2.0.21, Gradle 8.7, compileSdk/targetSdk 34, minSdk 26.

## Verdict up front

- The Android app is **buildable in principle and closer than before, but no
  Gradle build has run on this VM** — and the remaining blocker is the
  sandbox, not the project (see §4).
- **Done and verified:** JDK 17 + Android SDK 34 installed; reproducible
  Gradle wrapper committed and verified (`./gradlew --version` works);
  two real build errors found and fixed without Gradle (`aapt2` resource
  compile now passes; missing XML theme parent fixed by adding the MDC
  dependency); release config / R8 rules reviewed (see §3); no secrets,
  keystores or passwords committed; BUBU icons untouched.
- **NOT done:** `testDebugUnitTest`, `assembleDebug`, `bundleRelease` —
  no debug APK and no release AAB were produced on this VM. Exact evidence
  and the precise remaining commands are in §4/§5.

## 1. Files changed / added

| File | Change |
|---|---|
| `android/gradlew` | **Added** (8,714 bytes, executable). Canonical script from the Gradle 8.7.0 tag (`github.com/gradle/gradle`, `v8.7.0/gradlew`). sha256 `bf2ca3f9d7c42b831380b47ab9e7594ddc33054b3e09253a0c4862353d5d604b`. `bash -n` syntax check OK. |
| `android/gradlew.bat` | **Added** (2,848 bytes). Canonical script from the same tag. sha256 `e54283c0f86074fa408c1161d08ef8f63992323a8c940c66f3626e8abc5bd8cc`. |
| `android/gradle/wrapper/gradle-wrapper.jar` | **Added** (43,453 bytes). Extracted from the official Gradle 8.7 distribution (`lib/plugins/gradle-wrapper-8.7.jar` → embedded `gradle-wrapper.jar`). Verified against Gradle's published Wrapper JAR checksum for 8.7: sha256 `cb0da6751c2b753a16ac168bb354870ebb1e162e9083f116729cec9c781156b8` (confirmed on `gradle.org/release-checksums/`). |
| `android/gradle/wrapper/gradle-wrapper.properties` | **Edited.** Header comment updated (jar is now committed); added `distributionSha256Sum=544c35d6bd849ae8a5ed0bcea39ba677dc40f49df7d1835561582da2009b961d` (official SHA-256 of `gradle-8.7-bin.zip`, verified against `services.gradle.org/distributions/gradle-8.7-bin.zip.sha256` and the local download). Distribution URL unchanged (`gradle-8.7-bin.zip`). |
| `android/app/build.gradle.kts` | **Edited (one dependency).** Added `implementation("com.google.android.material:material:1.12.0")` with an explanatory comment — see §2.2. Nothing else changed. |
| `android/app/src/main/res/values/strings.xml` | **Edited (2 lines).** Escaped apostrophes: line 89 `driver_online_blocked` (`can't` → `can\'t`), line 431 `rating_no_trip` (`Couldn't` → `Couldn\'t`). See §2.1. |
| `android/app/src/main/res/values-fr/strings.xml` | **Edited (2 lines).** Escaped apostrophes: line 89 `driver_online_blocked` (`n'est`, `l'approbation`), line 430 `bubu_chat_rate_limited` (`d'une`). See §2.1. |
| `android/README.md` | **Edited.** Step 2 (wrapper now committed, JDK/SDK install note), new section "Phase 8 / P2 — Android build infrastructure (2026-11-29)", and the "What was NOT verified" Gradle bullet updated to the current state. |
| `android/local.properties` | **Added (machine-local, gitignored).** Single line: `sdk.dir=/home/hatch/Android/Sdk`. Not part of the repo. |

No other files were modified. In particular: no icon/mipmap/drawable asset
was touched (`bubu_logo.png` md5 still `36cb53299cea4d04db819b64aeff0cf9`,
matching the Phase 7 report); no keystore, signing password, credential or
`google-services.json` was created or committed (scan: zero `*.jks`,
`*.keystore`, `google-services.json` in the repo; no hardcoded passwords in
`*.kts`/`*.properties`).

Machine-local (outside the repo, not committed):
- `~/Android/Sdk/` — the Android SDK (see §2).
- `~/.gradle/gradle.properties` — proxy settings for Gradle dependency
  downloads (`systemProp.http/https.proxyHost/Port/User/Password` derived
  from the VM's `$https_proxy`, plus non-proxy hosts). Mode 0600. The proxy
  credential value is intentionally not reproduced in this report.
- `~/opt/gradle-8.7/` — standalone Gradle 8.7 install used only to produce
  the wrapper files (the repo itself needs only `gradlew`).
- `~/.gradle/wrapper/dists/gradle-8.7-bin/bhs2wmbdwecv87pi65oeuq5iu/` —
  wrapper distribution cache, seeded from the checksum-verified download
  (the wrapper verified it itself and wrote the `.ok` marker).
- `~/android-dl/` — downloaded zips (kept for re-use / audit).

## 2. What was installed and verified (commands + actual output)

### 2.1 JDK 17

```bash
apt-get update -qq
DEBIAN_FRONTEND=noninteractive apt-get install -y -qq openjdk-17-jdk-headless unzip curl
java -version
```

Output:

```
openjdk version "17.0.21.1" 2026-11-17
OpenJDK Runtime Environment (build 17.0.21.1+2-1-24.04.1-Ubuntu)
OpenJDK 64-Bit Server VM (build 17.0.21.1+2-1-24.04.1-Ubuntu, mixed mode, sharing)
javac 17.0.21.1
```

JDK 17 satisfies AGP 8.5.2 (requires JDK 17) and Gradle 8.7. `keytool` is
available (used by RELEASE.md for keystore creation — no keystore created;
none is needed until a real release).

### 2.2 Android SDK 34

The VM's `sdkmanager` cannot fetch the remote repository: its Java
`HttpURLConnection` hits a JDK bug with the VM's authenticated egress proxy
(`java.util.NoSuchElementException` at `StringTokenizer.nextToken` in
`HttpURLConnection.doTunneling0`, `sdkmanager --licenses` exit 1; the
`--proxy_user`/`--proxy_password` flags do not exist in this sdkmanager
version). Workaround used: direct downloads with `curl` (which handles the
proxy correctly) from Google's public servers, URLs taken from the official
repository index `https://dl.google.com/android/repository/repository2-1.xml`.

```bash
curl -fSL -o cmdline-tools.zip "https://dl.google.com/android/repository/commandlinetools-linux-11076708_latest.zip"
# 153,607,504 bytes, sha256 2d2d50857e4eb553af5a6dc3ad507a17adf43d115264b1afc116f95c92e5e258
curl -fSL -o platform-34.zip "https://dl.google.com/android/repository/platform-34-ext12_r01.zip"
# 63,559,957 bytes (exact size from repository2-1.xml), sha256 b8349ff89d0bc40d26c712dcc5eb36ee60f40e203d7589bd4599b9237e98329a
curl -fSL -o build-tools-34.zip "https://dl.google.com/android/repository/build-tools_r34-linux.zip"
# 61,224,257 bytes (exact), sha256 e858c4b60069d0431051b225d384413b1643e1289b00a4825aed347f25bd510f
curl -fSL -o platform-tools.zip "https://dl.google.com/android/repository/platform-tools_r37.0.3-linux.zip"
# 9,571,024 bytes (exact), sha256 214548146cadb2ca3508143d8a1d4be4c59de5bb837253e3ede89ed74cf450d1
```

All three zips passed `unzip -t`. Installed to `~/Android/Sdk/` (zips contain
a top-level directory, flattened on install):

- `platforms/android-34/` — Android SDK Platform 34, extension level 12
  (`android.jar` present; `source.properties`: `AndroidVersion.ApiLevel=34`,
  `AndroidVersion.ExtensionLevel=12`)
- `build-tools/34.0.0/` — `aapt2 version` → `Android Asset Packaging Tool (aapt) 2.19-10229193`
- `platform-tools/` — `adb --version` → `Android Debug Bridge version 1.0.41`, `Version 37.0.3-16887417`
- `cmdline-tools/latest/` — cmdline-tools 11076708
- `licenses/` — `android-sdk-license` (8933bad1…), `android-sdk-preview-license`,
  `android-sdk-arm-dbt-license` accepted.

Note: `/tmp` on this VM is a 512 MB tmpfs and filled up during the first
Gradle download (curl error 23, truncated 78 MB file). Downloads were moved
to `~/android-dl/`; the Gradle zip was re-downloaded there complete
(134,184,980 bytes, `unzip -t` clean, sha256 matches the official value above).

### 2.3 Gradle wrapper — verified working

```bash
cd ~/workspace/kherja-native/android
./gradlew --version
```

Output (exit 0):

```
Gradle 8.7
Build time:   2024-03-22 15:52:46 UTC
Revision:     650af14d7653aa949fce5e886e685efc9cf97c10
Kotlin:       1.9.22
Groovy:       3.0.17
Ant:          Apache Ant(TM) version 1.10.13 compiled on January 4 2023
JVM:          17.0.21.1 (Ubuntu 17.0.21.1+2-1-24.04.1-Ubuntu)
OS:           Linux 7.0.0-44-generic amd64
```

This proves the committed `gradlew` + wrapper jar + properties + pinned
distribution checksum are all correct end-to-end (the wrapper downloaded /
verified / installed the distribution itself from the pre-seeded zip and
wrote the `.ok` marker). `--version` needs no daemon, which is why it works
while real tasks do not (see §4).

Compatibility checks (static, against the project's own config):
- AGP 8.5.2 requires Gradle 8.7+ → wrapper pins exactly 8.7. OK.
- Kotlin 2.0.21 + Compose compiler extension 1.7.1 → 1.7.x is the compiler
  for Kotlin 2.0.x. OK.
- compileSdk/targetSdk 34 == installed platform android-34; build-tools
  34.0.0 installed. OK.
- `gradle.properties` `org.gradle.jvmargs=-Xmx2048m` — note the VM has
  7.7 GB RAM with typically only ~700 MB available; a real build may need
  headroom (see §5).

### 2.4 Build errors found and fixed locally (via aapt2, no Gradle needed)

**A. Unescaped apostrophes in string resources — would fail `assembleDebug`.**

```bash
$ANDROID_HOME/build-tools/34.0.0/aapt2 compile --dir app/src/main/res -o /tmp/compiled-res.zip
# exit 1:
# app/src/main/res/values/strings.xml:89: error: not a valid string.
# app/src/main/res/values/strings.xml:431: error: unescaped apostrophe in string
#   "Couldn't find the trip to rate. Please try again.".
# app/src/main/res/values/strings.xml: error: file failed to compile.
```

Fixed 4 strings total (`'` → `\'`): `values/strings.xml:89`
(`driver_online_blocked`), `values/strings.xml:431` (`rating_no_trip`),
`values-fr/strings.xml:89` (`driver_online_blocked`),
`values-fr/strings.xml:430` (`bubu_chat_rate_limited`). A full scan found
no other unescaped apostrophes and no bare `%` in any locale, and no
`<string-array>`/`<plurals>` blocks. After the fix:

```bash
aapt2 compile --dir app/src/main/res -o /tmp/compiled-res.zip
# exit 0 (re-verified at the end of the workstream)
```

(Note: the Phase 2 README claim "all three strings.xml parse as valid XML"
was still true — XML parsing does not enforce Android's apostrophe rule;
`aapt2` does.)

**B. Missing XML theme parent — would fail resource linking.**

`app/src/main/res/values/themes.xml` uses parent
`Theme.Material3.DayNight.NoActionBar`, referenced from the manifest
(`android:theme="@style/Theme.KHERJA"`). Direct link test:

```bash
aapt2 link -o /tmp/linked.apk --manifest /tmp/AndroidManifest-test.xml \
  -I $ANDROID_HOME/platforms/android-34/android.jar /tmp/compiled-res.zip
# exit 1:
# error: resource style/Theme.Material3.DayNight.NoActionBar (aka dz.kherja.app:style/Theme.Material3.DayNight.NoActionBar) not found.
# app/src/main/res/values/themes.xml:4: error: style attribute 'attr/colorPrimary ...' not found.
# ... (colorPrimaryVariant, colorOnPrimary, colorSecondary likewise)
# error: failed linking references.
```

(The test manifest is a throwaway copy in `/tmp` with
`package="dz.kherja.app"` injected — AGP supplies the package from the
`namespace` at build time; the repo manifest is untouched.)

Root cause verified from the actual artifacts, not assumed:
- Compose BOM 2024.09.00 pins `androidx.compose.material3:material3:1.3.0`;
  that AAR contains **only** `AndroidManifest.xml` (290 bytes) — no `res/`.
  Its transitive `material3-android:1.3.0` AAR has `res/values` but defines
  no `Theme.Material3.*` style (only `EdgeToEdgeFloatingDialogTheme`).
- No other declared dependency provides it: the POMs of appcompat 1.7.0,
  activity-compose 1.9.2, play-services-maps 19.0.0, work-runtime-ktx 2.9.0,
  media3-exoplayer 1.4.1, navigation-compose 2.8.0 and security-crypto
  1.1.0-alpha06 were fetched and grepped — zero references to
  `com.google.android.material`.
- `com.google.android.material:material:1.12.0` **does** define
  `Theme.Material3.DayNight.NoActionBar` (verified by grep in its AAR's
  `res/values/values.xml`). Its POM requires appcompat 1.6.1; the project
  already declares appcompat 1.7.0, so the requirement is satisfied by
  version resolution.

Fix applied: added `implementation("com.google.android.material:material:1.12.0")`
to `app/build.gradle.kts` (with comment). Re-running the link with the MDC
resources included removes the original errors entirely; the only remaining
link errors are MDC→appcompat cross-references
(`Animation.AppCompat.Dialog`, `TextAppearance.AppCompat.*`,
`dialogPreferredPadding`, …) plus a `styleable/SearchView` merge conflict
when the two AARs are compiled separately — both are artefacts of invoking
`aapt2` by hand (AGP merges library resources with per-library package IDs
and resolves MDC's appcompat dependency automatically). They are **not**
project errors, and the app's own references all resolve with app+MDC
present. A full AGP link still needs a real Gradle run to confirm (§5).

### 2.5 Release config / R8 review (static — no build ran)

- `app/build.gradle.kts`: release has `isMinifyEnabled = true`,
  `isShrinkResources = true`, `proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")`.
- `app/proguard-rules.pro` (reviewed, unchanged): keeps for
  kotlinx.serialization (`@Serializable` classes + members), Retrofit
  interfaces, Room (`RoomDatabase`, `@Entity`), WorkManager
  (`SyncWorker`, `Worker`/`ListenableWorker` constructors), FCM
  (`KherjaMessagingService`, `PushRegistrar`), Play services/Maps,
  security-crypto/DataStore, and `MainActivity`/`KherjaApp`. Sensible and
  complete for the declared dependencies; nothing to fix by inspection.
  R8 behaviour itself is unverifiable here (needs a release build).
- Release fail-fast: `gradle.taskGraph.whenReady` throws unless
  `kherja.api.base.url.release` is set — correct and intentional (no
  production backend exists; no URL was invented). A release AAB therefore
  **cannot** be produced yet even on a capable machine until a real
  production URL exists (see §5).
- Release signing: `signingConfigs.release` is wired only when the keystore
  file exists; no keystore exists, none was created, no password invented —
  correct per RELEASE.md. A keystore-less `bundleRelease` would produce an
  unsigned AAB (signing is done in Android Studio / CI per RELEASE.md).
- `gradle.properties`: `kherja.api.base.url.release` is empty (intentional);
  no secrets present.
- `AndroidManifest.xml` + network security configs: unchanged, already
  reviewed in Phase 7 (cleartext forbidden in release, debug-only permit
  for 10.0.2.2/localhost).

## 3. What could NOT be built (exact evidence)

Every real Gradle task fails identically on this VM, before any compilation:

```bash
cd ~/workspace/kherja-native/android
./gradlew tasks --no-daemon
# exit 1:
# To honour the JVM settings for this build a single-use Daemon process will be forked. ...
# FAILURE: Build failed with an exception.
# * What went wrong:
# Could not receive a message from the daemon.
```

With `--stacktrace`, the cause chain is:

```
org.gradle.launcher.daemon.client.DaemonConnectionException: Could not receive a message from the daemon.
  at DaemonClientConnection.receive(DaemonClientConnection.java:83)
Caused by: org.gradle.internal.remote.internal.MessageIOException: Could not read message from '/127.0.0.1:36213'.
  at SocketConnection.receive(SocketConnection.java:94)
Caused by: java.lang.IllegalArgumentException: Unexpected type tag 109 found.
  at DefaultSerializerRegistry$TaggedTypeSerializer.read(DefaultSerializerRegistry.java:162)
```

The same failure occurs with the standalone Gradle 8.7 install, with and
without `--no-daemon`, with `GRADLE_USER_HOME` set correctly, and even for
a minimal empty Gradle project — it is environmental, not project-specific.
(Gradle 8.7's `--no-daemon` always forks a single-use daemon; decompiled
`SingleUseDaemonClient.execute()` unconditionally starts one, so there is no
in-process execution path to fall back on.)

**Root cause, proven with isolated socket tests:**

- The Gradle daemon starts fine and listens on 127.0.0.1 (verified in its
  log: `Listening on [... port:36213, addresses:[localhost/127.0.0.1]]`,
  `Daemon server started`), but its log shows **zero accepted connections**.
- A Java client connecting to that daemon socket receives, as its first
  byte, `109` (`'m'`) — the start of the sandbox's policy text:
  `muse: Other TCP connections is turned off for this assistant. To allow
  it, ask the user to open Muse settings -> Permissions -> Direct network
  protocols and switch other_tcp from Deny to Ask.`
- Controlled matrix (all on 127.0.0.1):
  - Python client → Python server (ports 18099 and 36213): **works**.
  - Python client → Java server: **works**.
  - curl → loopback HTTP server: **works**.
  - Java client → Python server (ports 18099 and 18102): **blocked**,
    receives the policy text above; the server never sees the connection.
  - Java client → egress proxy `198.19.0.1:3128`: **connects OK**
    (the proxy destination is allowlisted).
- Conclusion: the sandbox permits Java TCP **only** to the egress proxy and
  denies all other Java TCP, including loopback. Gradle's daemon IPC is
  loopback TCP between two Java processes, so the client can never talk to
  its daemon on this VM as configured. This is a sandbox permission
  (`other_tcp: Deny`), not a Gradle/Android misconfiguration — and it is
  not something this workstream can or should circumvent.

Related, secondary findings (same underlying proxy situation):
- `sdkmanager` cannot use the authenticated proxy (JDK
  `HttpURLConnection.doTunneling` bug — see §2.2); worked around with
  `curl` downloads.
- The first `./gradlew` run also failed to download the distribution
  through the proxy with the same `doTunneling0` exception; worked around
  by pre-seeding the wrapper dists cache from the checksum-verified zip
  (the wrapper then verified and installed it itself).
- An earlier red herring was eliminated: the JVM reports
  `user.home=/root` (from the passwd entry for uid 0) even though
  `$HOME=/home/hatch`, so Gradle initially used `/root/.gradle` while
  `~/.gradle/gradle.properties` (proxy config) lived under
  `/home/hatch/.gradle`. Fixed by exporting
  `GRADLE_USER_HOME=/home/hatch/.gradle` for all Gradle invocations.

**Consequences — nothing below was produced or run:**
- `testDebugUnitTest`: NOT RUN (unit tests in `app/src/test/` —
  `ModelsWireFormatTest.kt`, `SyncBackoffTest.kt` — remain unexecuted).
- `assembleDebug`: NOT RUN. **No debug APK exists.**
- `bundleRelease`: NOT RUN. **No release AAB exists.** (Also independently
  blocked by the missing production API URL — see §2.5/§5.)
- No Kotlin compilation, no R8 run, no dependency resolution has ever
  executed for this project.

## 4. Remaining blockers

1. **Sandbox network permission (`other_tcp: Deny`)** — blocks all Gradle
   builds on this VM (see §3). Remediation (choose one):
   - In Muse settings → Permissions → Direct network protocols, switch
     `other_tcp` from **Deny** to **Ask** (then approve the Gradle daemon
     loopback connection when prompted); or
   - Run the build on a normal machine / in Android Studio.
   Until one of those happens, no Gradle task can run here, regardless of
   any project change.
2. **No production backend / API URL** — `bundleRelease` is intentionally
   fail-fast blocked until `kherja.api.base.url.release` is set to a real
   HTTPS URL. Needs a deployed backend + real BUBU domain (Phase 7 §8
   items 2 and 8). Do not invent a URL.
3. **No release keystore** — needed for a signed AAB (create once with
   `keytool` per RELEASE.md, never commit it). An unsigned AAB can be
   built without it, but cannot be uploaded to Play.
4. **No `google-services.json`** — Firebase/FCM not configured (Phase 7
   §2.2); the build works without it (the Google Services plugin is
   deliberately not applied), but there will be no FCM token/push.
5. **No Google Maps API key** — the app builds and runs with the drawn map
   placeholder; live maps need a key (README "Maps").
6. **VM memory is tight** (7.7 GB total, ~700 MB typically available;
   `org.gradle.jvmargs=-Xmx2048m` + Kotlin daemon + AGP may swap heavily).
   If a build OOMs or is extremely slow here, lower the heap in
   `~/.gradle/gradle.properties` (`org.gradle.jvmargs=-Xmx1536m`) or run
   the build on a bigger machine.
7. **`/tmp` is a 512 MB tmpfs** — Gradle/Kotlin can spill temp files there;
   if a build fails with "no space left", set `TMPDIR` to a directory on
   the home disk (e.g. `export TMPDIR=$HOME/tmp`).

## 5. Precise remaining commands

On a machine where the Gradle daemon can run (after blocker 1 is cleared),
from `~/workspace/kherja-native/android/`, with
`JAVA_HOME=/usr/lib/jvm/java-17-openjdk-amd64`,
`ANDROID_HOME=$HOME/Android/Sdk` (or the machine's SDK path in
`local.properties`), and `GRADLE_USER_HOME=/home/hatch/.gradle`:

```bash
./gradlew testDebugUnitTest     # unit tests (ModelsWireFormatTest, SyncBackoffTest)
./gradlew assembleDebug         # debug APK -> app/build/outputs/apk/debug/app-debug.apk
```

Release (only after blockers 2 and 3 are cleared — real production URL +
keystore, see `RELEASE.md` for the full checklist):

```bash
# in local.properties (gitignored, never commit):
#   kherja.api.base.url.release=https://<real-bubu-domain>/api/v1
#   kherja.release.keystore.path=/absolute/path/to/bubu-release.keystore
#   kherja.release.keystore.password=<from a password manager>
#   kherja.release.key.alias=bubu
#   kherja.release.key.password=<from a password manager>
./gradlew bundleRelease         # AAB -> app/build/outputs/bundle/release/app-release.aab
```

Expected results to verify on that run: `testDebugUnitTest` all tests pass;
`assembleDebug` produces `app-debug.apk`; `bundleRelease` produces a
signed `app-release.aab` and the R8 mapping file
`app/build/outputs/mapping/release/mapping.txt`; re-run the `aapt2`
resource checks only if resource files change (they pass now).
