import java.util.Properties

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

// Firebase (push): the google-services plugin reads app/google-services.json, which is git-ignored (it comes from the Firebase
// console). Apply it only when the file is a real one, so builds without the file (CI, other machines) still work, without push.
run {
    val gs = file("google-services.json")
    if (gs.exists() && !gs.readText().contains("REPLACE_ME")) apply(plugin = "com.google.gms.google-services")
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
// Release signing — two apps (passenger + driver), one keystore.properties.
// The path comes ONLY from the command line / a machine-local property:
//   ./gradlew bundlePassengerRelease -PbubuKeystoreProps=/abs/path/keystore.properties
// The file (NEVER committed — see .gitignore) contains:
//   storeFile=/abs/path/bubu-release.jks
//   storePassword=...
//   keyAlias=...
//   keyPassword=...
// Per-flavor overrides are optional: `passenger.keyAlias=...`,
// `driver.storeFile=...` etc. win over the unprefixed keys for that flavor.
// No keystore and no password exist in this repository. Without
// -PbubuKeystoreProps a release build is produced UNSIGNED
// (app-<flavor>-release-unsigned.apk / unsigned AAB) — sign it later or
// pass the properties file. Legacy fallback: the old
// kherja.release.keystore.* properties / KHERJA_KEYSTORE_* env vars.
// ---------------------------------------------------------------------------
val bubuKeystoreProps: Properties? =
    (project.findProperty("bubuKeystoreProps") as String?)?.trim()?.takeIf { it.isNotEmpty() }?.let { path ->
        val f = file(path)
        if (!f.exists()) throw GradleException("BUBU signing: -PbubuKeystoreProps points to a missing file: $path")
        Properties().apply { f.inputStream().use { stream -> this.load(stream) } }
    }

fun legacySigning(key: String, env: String): String? =
    (project.findProperty(key) as String?)?.trim()?.takeIf { it.isNotEmpty() }
        ?: System.getenv(env)?.trim()?.takeIf { it.isNotEmpty() }

/** storeFile/storePassword/keyAlias/keyPassword for [flavor], or null when nothing is configured. */
fun signingValues(flavor: String): Map<String, String>? {
    val props = bubuKeystoreProps
    if (props != null) {
        fun v(k: String) = (props.getProperty("$flavor.$k") ?: props.getProperty(k))?.trim()?.takeIf { it.isNotEmpty() }
        val values = listOf("storeFile", "storePassword", "keyAlias", "keyPassword").associateWith { v(it) }
        val missing = values.filterValues { it == null }.keys
        if (missing.isNotEmpty()) throw GradleException("BUBU signing ($flavor): keystore.properties is missing $missing")
        @Suppress("UNCHECKED_CAST")
        return values as Map<String, String>
    }
    val path = legacySigning("kherja.release.keystore.path", "KHERJA_KEYSTORE_PATH") ?: return null
    if (!file(path).exists()) return null
    return mapOf(
        "storeFile" to path,
        "storePassword" to (legacySigning("kherja.release.keystore.password", "KHERJA_KEYSTORE_PASSWORD") ?: ""),
        "keyAlias" to (legacySigning("kherja.release.key.alias", "KHERJA_KEY_ALIAS") ?: ""),
        "keyPassword" to (legacySigning("kherja.release.key.password", "KHERJA_KEY_PASSWORD") ?: ""),
    )
}

android {
    namespace = "dz.kherja.app"
    compileSdk = 34

    defaultConfig {
        // applicationId is set per flavor (dz.bubu.passenger / dz.bubu.driver).
        // The Kotlin namespace (R / BuildConfig package) stays dz.kherja.app.
        minSdk = 26
        targetSdk = 34
        // Diagnostic builds only (-Pbubu.diagCrash=true): an uncaught crash is saved and shown on the next launch. Off by default.
        buildConfigField("boolean", "DIAG_CRASH", ((project.findProperty("bubu.diagCrash") as String?) == "true").toString())
        // Both apps ship the same version. Bump versionCode by +1 for every
        // Play upload; bump versionName for each user-visible release.
        versionCode = 15
        versionName = "1.2.0-beta3"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        vectorDrawables {
            useSupportLibrary = true
        }
    }

    signingConfigs {
        // One release signing config per app; only created when values exist.
        listOf("passenger", "driver").forEach { flavor ->
            val v = signingValues(flavor) ?: return@forEach
            create("${flavor}Release") {
                storeFile = file(v.getValue("storeFile"))
                storePassword = v.getValue("storePassword")
                keyAlias = v.getValue("keyAlias")
                keyPassword = v.getValue("keyPassword")
            }
        }
    }

    // ---------------------------------------------------------------------
    // Two applications from ONE codebase (design/CONTRACTS_V2.md §5).
    // Shared code stays in src/main; the flavor only sets the id, the
    // launcher label/icon and BuildConfig.APP_ROLE / IS_DRIVER_APP, which
    // MainActivity / auth use to hide the other role's entry points.
    // ---------------------------------------------------------------------
    flavorDimensions += "app"
    productFlavors {
        create("passenger") {
            dimension = "app"
            applicationId = "dz.bubu.passenger"
            buildConfigField("String", "APP_ROLE", "\"passenger\"")
            buildConfigField("boolean", "IS_DRIVER_APP", "false")
            buildConfigField("String", "OTHER_APP_ID", "\"dz.bubu.driver\"")
            buildConfigField("String", "SMS_GATEWAY_NUMBER", "\"${(project.findProperty("bubu.smsGateway") as String?) ?: ""}\"") // empty = SMS fallback hidden
            signingConfigs.findByName("passengerRelease")?.let { signingConfig = it }
        }
        create("driver") {
            dimension = "app"
            applicationId = "dz.bubu.driver"
            buildConfigField("String", "APP_ROLE", "\"driver\"")
            buildConfigField("boolean", "IS_DRIVER_APP", "true")
            buildConfigField("String", "OTHER_APP_ID", "\"dz.bubu.passenger\"")
            buildConfigField("String", "SMS_GATEWAY_NUMBER", "\"${(project.findProperty("bubu.smsGateway") as String?) ?: ""}\"") // empty = SMS fallback hidden
            signingConfigs.findByName("driverRelease")?.let { signingConfig = it }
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
            // Signing comes from the flavor (passengerRelease / driverRelease,
            // see signingConfigs above). No keystore -> unsigned output.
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
    testOptions {
        unitTests.isIncludeAndroidResources = true
        unitTests.all { test ->
            // FlavorConfigTest: both apps must read the SAME base-URL property.
            test.systemProperty("bubu.expectedDebugBaseUrl", debugBaseUrl)
            test.systemProperty("bubu.roomSchemaDir", "$projectDir/schemas")
            // Snapshot review in another theme: ./gradlew recordPaparazzi... -Pbubu.testTheme=pop (never commit those images).
            (project.findProperty("bubu.testTheme") as String?)?.let { test.systemProperty("bubu.testTheme", it) }
        }
    }
    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

// Room schema export (app/schemas/<db>/<version>.json) — RoomMigrationTest checks the migrated
// v1 -> current database against it.
kapt {
    arguments { arg("room.schemaLocation", "$projectDir/schemas") }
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
        // -Pbubu.allowMissingFirebase=true builds a release WITHOUT push
        // (the google-services plugin is not applied anyway, so the file is
        // not consumed by the build) — for beta/QA artefacts only.
        val allowNoFirebase = (project.findProperty("bubu.allowMissingFirebase") as String?) == "true"
        if (googleServicesIsPlaceholder && allowNoFirebase) {
            logger.warn("BUBU: release built WITHOUT google-services.json (-Pbubu.allowMissingFirebase=true): push notifications disabled.")
        }
        if (googleServicesIsPlaceholder && !allowNoFirebase) {
            throw GradleException(
                "BUBU release build blocked: app/google-services.json is missing or still the template. " +
                    "Create a Firebase project, download the real google-services.json from the Firebase console, " +
                    "and place it at android/app/google-services.json (see android/app/google-services.json.example). " +
                    "Debug builds are unaffected — without Firebase, notifications stay in-app only. " +
                    "For a beta build without push pass -Pbubu.allowMissingFirebase=true."
            )
        }
    }
    if (buildingRelease && releaseBaseUrl.isBlank()) {
        throw GradleException(
            "KHERJA release build blocked: kherja.api.base.url.release is not set. " +
                "Deploy the backend, then set it (HTTPS, e.g. https://api.kherja.dz/api/v1) " +
                "in local.properties / gradle.properties or pass -Pkherja.api.base.url.release=https://… . See android/RELEASE.md."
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

    // Live maps: OpenStreetMap through osmdroid (free, no API key). Tiles come from the OSM servers (light use); see ui/shared/OsmMap.kt.
    implementation("org.osmdroid:osmdroid-android:6.1.20")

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

    // (Splash is Compose-drawn now: the ExoPlayer/media3 video splash and its dependency were removed.)

    debugImplementation("androidx.compose.ui:ui-tooling")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
    testImplementation("junit:junit:4.13.2")
    // Paparazzi screenshot tests (recordPaparazziDebug / verifyPaparazziDebug):
    // the Paparazzi rule + the Mockito fakes the tests use for repositories.
    // 1.3.5 verified on Maven Central 2026-11-30 (latest stable for this
    // AGP/Kotlin); mockito-core 5.25.0 is the latest release there.
    testImplementation("app.cash.paparazzi:paparazzi:1.3.5")
    testImplementation("org.mockito:mockito-core:5.25.0")
    // RoomMigrationTest: real SQLite on the JVM to run the migration SQL (no emulator here).
    testImplementation("org.xerial:sqlite-jdbc:3.46.1.3")
    // Startup smoke test (real Application + MainActivity on the JVM).
    testImplementation("org.robolectric:robolectric:4.13")
    testImplementation("androidx.test:core:1.6.1")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test.espresso:espresso-core:3.6.1")
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
}
