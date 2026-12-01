plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
    id("org.jetbrains.kotlin.kapt")
    // Paparazzi screenshot tests (app/src/test/.../ScreenshotTest):
    // renders Compose screens on the JVM, no emulator. Version is
    // declared in the root build file (1.3.5, latest stable for AGP 8.5.2).
    id("app.cash.paparazzi")
    // NOTE: com.google.gms.google-services is deliberately NOT applied here:
    // it fails the build without app/google-services.json, which does not
    // exist yet (see README.md "Push notifications (FCM)" and RELEASE.md).
}

// ---------------------------------------------------------------------------
// API base URLs — debug vs release (see RELEASE.md).
// Debug/local:  kherja.api.base.url (gradle.properties, default
//   http://10.0.2.2:8080/api/v1 — the host backend as seen from the
//   emulator). Overridable in local.properties.
// Release:      kherja.api.base.url.release — INTENTIONALLY EMPTY here.
//   There is no production backend deployed yet, so no production URL is
//   invented or committed. Set it (HTTPS only) in local.properties or in
//   gradle.properties on the release machine before building a release.
//   A release assemble/bundle task fails fast with a clear error while
//   this is blank (see the taskGraph check below) instead of silently
//   shipping a build pointed at the local dev backend.
// ---------------------------------------------------------------------------
val debugBaseUrl: String =
    (project.findProperty("kherja.api.base.url") as String?)?.trim()?.takeIf { it.isNotEmpty() }
        ?: "http://10.0.2.2:8080/api/v1"
val releaseBaseUrl: String =
    (project.findProperty("kherja.api.base.url.release") as String?)?.trim().orEmpty()

// ---------------------------------------------------------------------------
// Release signing — read from gradle.properties (or local.properties) or
// from environment variables. ALL values are empty/unset here on purpose:
// the release keystore does not exist yet and no password is invented.
// The user must create the keystore with keytool and fill these in (see
// RELEASE.md). A release build without them is built UNSIGNED (Android
// Studio's "Generate Signed Bundle / APK" flow supplies signing itself);
// the signingConfig below is only wired up when the keystore file exists.
// Env vars (CI): KHERJA_KEYSTORE_PATH, KHERJA_KEYSTORE_PASSWORD,
//   KHERJA_KEY_ALIAS, KHERJA_KEY_PASSWORD.
// ---------------------------------------------------------------------------
val releaseKeystorePath: String? =
    (project.findProperty("kherja.release.keystore.path") as String?)?.trim()?.takeIf { it.isNotEmpty() }
        ?: System.getenv("KHERJA_KEYSTORE_PATH")?.trim()?.takeIf { it.isNotEmpty() }
val releaseKeystorePassword: String? =
    (project.findProperty("kherja.release.keystore.password") as String?)?.trim()?.takeIf { it.isNotEmpty() }
        ?: System.getenv("KHERJA_KEYSTORE_PASSWORD")?.trim()?.takeIf { it.isNotEmpty() }
val releaseKeyAlias: String? =
    (project.findProperty("kherja.release.key.alias") as String?)?.trim()?.takeIf { it.isNotEmpty() }
        ?: System.getenv("KHERJA_KEY_ALIAS")?.trim()?.takeIf { it.isNotEmpty() }
val releaseKeyPassword: String? =
    (project.findProperty("kherja.release.key.password") as String?)?.trim()?.takeIf { it.isNotEmpty() }
        ?: System.getenv("KHERJA_KEY_PASSWORD")?.trim()?.takeIf { it.isNotEmpty() }
val hasReleaseKeystore: Boolean =
    !releaseKeystorePath.isNullOrBlank() && file(releaseKeystorePath).exists()
val releaseKeystoreFile = releaseKeystorePath?.takeIf { it.isNotBlank() }?.let { file(it) }

android {
    namespace = "dz.kherja.app"
    compileSdk = 34

    defaultConfig {
        applicationId = "dz.kherja.app"
        minSdk = 26
        targetSdk = 34
        // First public release: version 1.0.0, versionCode 1.
        // Bump versionCode by +1 for every Play upload (Play rejects a
        // re-upload of the same versionCode); bump versionName for each
        // user-visible release (1.0.1, 1.1.0, ...).
        versionCode = 1
        versionName = "1.0.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        vectorDrawables {
            useSupportLibrary = true
        }
    }

    signingConfigs {
        create("release") {
            // Values are null until the user creates the keystore (see
            // RELEASE.md). This config is only attached to the release
            // build type when the keystore file actually exists.
            if (releaseKeystoreFile != null) storeFile = releaseKeystoreFile
            storePassword = releaseKeystorePassword
            keyAlias = releaseKeyAlias
            keyPassword = releaseKeyPassword
        }
    }

    buildTypes {
        debug {
            // Debug talks to the local backend on the emulator. Plain HTTP
            // is permitted in DEBUG builds only, only to 10.0.2.2/localhost
            // (see src/debug/res/xml/network_security_config.xml).
            buildConfigField("String", "KHERJA_API_BASE_URL", "\"$debugBaseUrl\"")
        }
        release {
            // Release: R8 minification + resource shrinking. Rules in
            // proguard-rules.pro (Retrofit/OkHttp/kotlinx-serialization/
            // Room/Firebase/WorkManager). A release build pointed at an
            // http:// URL fails to connect by design: the main network
            // security config forbids cleartext (see
            // src/main/res/xml/network_security_config.xml).
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            // Production API base URL (HTTPS). Empty until the backend is
            // deployed and kherja.api.base.url.release is set — the
            // taskGraph check below stops a release build while it is.
            buildConfigField("String", "KHERJA_API_BASE_URL", "\"$releaseBaseUrl\"")
            // Release signing, only when the keystore exists. Without it
            // the bundle is unsigned: sign it in Android Studio
            // (Build > Generate Signed Bundle / APK) — see RELEASE.md.
            if (hasReleaseKeystore) signingConfig = signingConfigs.getByName("release")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    // NOTE: with Kotlin 2.0 the Compose compiler comes from the
    // org.jetbrains.kotlin.plugin.compose Gradle plugin (applied above),
    // so no composeOptions.kotlinCompilerExtensionVersion is set here.
    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

// Bundle (AAB): the release artefact for Google Play is produced by
// ./gradlew bundleRelease (or Build > Generate Signed Bundle / APK > AAB
// in Android Studio) — app/build/outputs/bundle/release/app-release.aab.
// No extra bundle configuration is needed: language/resource splits stay
// enabled by default and the AAB is the upload format Play wants.

// Fail fast: never ship a release build without a production API URL.
// This runs only when a release assemble/bundle task is actually
// requested, so debug builds and Gradle sync are unaffected.
gradle.taskGraph.whenReady {
    val buildingRelease = allTasks.any {
        (it.name.startsWith("assemble") || it.name.startsWith("bundle")) &&
            it.name.contains("Release", ignoreCase = true)
    }
    if (buildingRelease) {
        // Firebase config guard: a release build needs the REAL
        // google-services.json from the user's Firebase project. The file
        // is git-ignored and must never contain invented keys — see
        // app/google-services.json.example + README.md "Push notifications
        // (FCM)". Debug builds are unaffected (in-app notifications only).
        val googleServices = file("google-services.json")
        val googleServicesIsPlaceholder = !googleServices.exists() ||
            googleServices.readText().contains("REPLACE_ME")
        if (googleServicesIsPlaceholder) {
            throw GradleException(
                "BUBU release build blocked: app/google-services.json is missing or still the template. " +
                    "Create a Firebase project, download the real google-services.json from the Firebase console, " +
                    "and place it at android/app/google-services.json (see android/app/google-services.json.example). " +
                    "Debug builds are unaffected — without Firebase, notifications stay in-app only."
            )
        }
    }
    if (buildingRelease && releaseBaseUrl.isBlank()) {
        throw GradleException(
            "KHERJA release build blocked: kherja.api.base.url.release is not set. " +
                "Deploy the backend, then set it (HTTPS, e.g. https://api.kherja.dz/api/v1) " +
                "in local.properties or gradle.properties. See android/RELEASE.md."
        )
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.09.00")
    implementation(composeBom)
    androidTestImplementation(composeBom)

    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.5")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.5")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.5")
    implementation("androidx.activity:activity-compose:1.9.2")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    // Extended Material icons (bottom nav, list rows, cards). Same BOM
    // as the other Compose deps; no Icons.* usage existed before this.
    implementation("androidx.compose.material:material-icons-extended")
    // Material Components for Android — REQUIRED for the XML Activity theme:
    // res/values/themes.xml uses parent Theme.Material3.DayNight.NoActionBar,
    // which is defined by this library, not by Compose Material3 (the
    // androidx.compose.material3 AAR ships no Android XML theme). Without
    // it the resource-link step fails with "resource
    // style/Theme.Material3.DayNight.NoActionBar not found" (found by
    // aapt2 link check, Phase 8 / P2, 2026-11-29). 1.12.0 is the MDC
    // release contemporary with Compose BOM 2024.09.00.
    implementation("com.google.android.material:material:1.12.0")
    implementation("androidx.navigation:navigation-compose:2.8.0")

    // Room — offline-first persistence (mirrors iOS SwiftData store).
    implementation("androidx.room:room-runtime:2.6.1")
    implementation("androidx.room:room-ktx:2.6.1")
    kapt("androidx.room:room-compiler:2.6.1")

    // DataStore — non-sensitive settings only. Auth tokens live in
    // EncryptedSharedPreferences / Keystore (see TokenStore).
    implementation("androidx.datastore:datastore-preferences:1.1.1")

    // Networking — Retrofit + kotlinx.serialization against backend/openapi.yaml.
    implementation("com.squareup.retrofit2:retrofit:2.11.0")
    implementation("com.squareup.retrofit2:converter-kotlinx-serialization:2.11.0")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("com.squareup.okhttp3:logging-interceptor:4.12.0")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.2")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")

    // AppCompat — per-app locales (AppCompatDelegate.setApplicationLocales).
    implementation("androidx.appcompat:appcompat:1.7.0")

    // EncryptedSharedPreferences (Keystore) — auth tokens (see TokenStore).
    implementation("androidx.security:security-crypto:1.1.0-alpha06")

    // Live maps (Maps Compose) — KherjaMap falls back to the drawn
    // placeholder until a Google Maps API key is configured (see README).
    implementation("com.google.android.gms:play-services-maps:19.0.0")
    implementation("com.google.maps.android:maps-compose:4.4.2")

    // GPS — Fused Location Provider (mirrors iOS CoreLocation wrapper).
    implementation("com.google.android.gms:play-services-location:21.3.0")

    // Push notifications (FCM) — the dependency is present, but Firebase is
    // NOT configured: google-services.json must come from the user's
    // Firebase project (see README.md "Push notifications"). Without it
    // there is no token and KherjaMessagingService never fires, so
    // notifications stay in-app only. The google-services Gradle plugin is
    // deliberately NOT applied: it fails the build without google-services.json.
    implementation(platform("com.google.firebase:firebase-bom:33.1.2"))
    implementation("com.google.firebase:firebase-messaging")

    // Background sync — WorkManager runs the offline queue with exponential
    // backoff when connectivity returns (mirrors iOS OfflineSyncService).
    implementation("androidx.work:work-runtime-ktx:2.9.0")

    // Splash intro video — ExoPlayer (Media3) plays the single merged
    // portrait clip full-screen (PlayerView RESIZE_MODE_FILL). Used only
    // by SplashIntroScreen; no other screen depends on it. media3-ui is
    // required for PlayerView / AspectRatioFrameLayout.
    implementation("androidx.media3:media3-exoplayer:1.4.1")
    implementation("androidx.media3:media3-ui:1.4.1")

    debugImplementation("androidx.compose.ui:ui-tooling")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
    testImplementation("junit:junit:4.13.2")
    // Paparazzi screenshot tests (recordPaparazziDebug / verifyPaparazziDebug):
    // the Paparazzi rule + the Mockito fakes the tests use for repositories.
    // 1.3.5 verified on Maven Central 2026-11-30 (latest stable for this
    // AGP/Kotlin); mockito-core 5.25.0 is the latest release there.
    testImplementation("app.cash.paparazzi:paparazzi:1.3.5")
    testImplementation("org.mockito:mockito-core:5.25.0")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test.espresso:espresso-core:3.6.1")
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
}
