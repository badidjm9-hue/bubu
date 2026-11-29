# KHERJA — ProGuard / R8 rules (release builds).
# Keep the kotlinx.serialization DTOs and Retrofit service interfaces so the
# OpenAPI wire format (snake_case JSON, enum values) survives minification.

# kotlinx.serialization
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.**
-keepclassmembers class kotlinx.serialization.json.** { *; }
-keep @kotlinx.serialization.Serializable class ** { *; }
-keepclassmembers @kotlinx.serialization.Serializable class ** { *; }

# Retrofit / OkHttp
-keepattributes Signature, InnerClasses, EnclosingMethod
-keepattributes RuntimeVisibleAnnotations, RuntimeVisibleParameterAnnotations
-keepclassmembers,allowshrinking,allowobfuscation interface * {
    @retrofit2.http.* <methods>;
}
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn javax.annotation.**

# Room
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class *
-dontwarn androidx.room.**

# WorkManager (offline sync worker)
-keep class dz.kherja.app.data.sync.SyncWorker { *; }
-keep class * extends androidx.work.Worker { *; }
-keep class * extends androidx.work.ListenableWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}

# Firebase Cloud Messaging (Phase 5: KherjaMessagingService + PushRegistrar).
# Firebase ships consumer ProGuard rules of its own; these keeps only make
# sure the app's own entry points survive R8. No google-services.json
# exists yet — these rules are inert until Firebase is configured.
-keep class dz.kherja.app.data.api.KherjaMessagingService { *; }
-keep class dz.kherja.app.data.api.PushRegistrar { *; }
-dontwarn com.google.firebase.**
-keep class com.google.firebase.messaging.FirebaseMessagingService { *; }

# Google Play services / Maps (KherjaMap, Fused Location Provider).
# Play services ship consumer rules; keep the warnings quiet.
-dontwarn com.google.android.gms.**
-keep class com.google.android.gms.maps.** { *; }

# EncryptedSharedPreferences / Keystore (TokenStore) and DataStore.
-dontwarn androidx.security.crypto.**
-keep class androidx.security.crypto.** { *; }
-dontwarn androidx.datastore.**
-keep class androidx.datastore.preferences.** { *; }

# Compose / navigation — R8 handles these via the libraries' own rules;
# keep the app's own navigation entry points referenced from the manifest.
-keep class dz.kherja.app.MainActivity { *; }
-keep class dz.kherja.app.KherjaApp { *; }
