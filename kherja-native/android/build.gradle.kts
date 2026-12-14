// BUBU — Android (Kotlin / Jetpack Compose). Top-level build file.
plugins {
    id("com.android.application") version "8.5.2" apply false
    id("org.jetbrains.kotlin.android") version "2.0.21" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.0.21" apply false
    id("org.jetbrains.kotlin.plugin.serialization") version "2.0.21" apply false
    id("org.jetbrains.kotlin.kapt") version "2.0.21" apply false
    // Paparazzi screenshot tests (see app/src/test/.../ScreenshotTest):
    // renders Compose screens on the JVM with no emulator and saves PNGs
    // as build artifacts, so the design can be checked visually without
    // a human taking screenshots. 1.3.5 is the latest stable line that
    // supports AGP 8.5.2 / Gradle 8.7 / Kotlin 2.0.21 (verified on Maven
    // Central 2026-11-30); the 2.0.0 line is alpha-only, so it is NOT used.
    id("app.cash.paparazzi") version "1.3.5" apply false
    // Firebase config plugin: declared (not applied) so app/build.gradle.kts can apply it only when google-services.json exists.
    id("com.google.gms.google-services") version "4.4.2" apply false
    // NOTE: the Google Services plugin (com.google.gms.google-services)
    // is deliberately NOT declared here yet: it fails the build without
    // app/google-services.json, which does not exist (see README.md
    // "Push notifications (FCM)" and RELEASE.md). Add
    //   id("com.google.gms.google-services") version "4.4.2" apply false
    // here — and id("com.google.gms.google-services") in
    // app/build.gradle.kts — only after google-services.json is in place.
}
