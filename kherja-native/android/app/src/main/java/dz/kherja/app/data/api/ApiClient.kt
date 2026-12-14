package dz.kherja.app.data.api

import android.content.Context
import android.content.SharedPreferences
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import dz.kherja.app.BuildConfig
import dz.kherja.app.data.model.Language
import dz.kherja.app.data.model.RefreshRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.serialization.InternalSerializationApi
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.serializer
import okhttp3.Authenticator
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.Route
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Converter
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.io.IOException
import java.lang.reflect.Type

/** Thrown when the device has no connectivity (mirrors iOS APIError.offline). */
class ApiException(message: String, val httpStatus: Int? = null) : IOException(message)
class UnauthorizedException : IOException("Session expired. Please sign in again.")
class ServerException(val status: Int) : IOException("Server error ($status)")

/**
 * HTTP 429 rate limit (Phase 5: BUBU `POST /bubu/chat` returns a real 429
 * since Phase 4, with `details.retry_after_seconds` in the error body).
 * Retrofit surfaces it as [retrofit2.HttpException]; use
 * [HttpException.rateLimitRetryAfterSeconds] to read the wait time from
 * the error body (falling back to the `Retry-After` header) instead of
 * treating every 429 as a generic failure.
 */
class RateLimitedException(val retryAfterSeconds: Int) :
    IOException("Rate limited. Retry after $retryAfterSeconds seconds.")

/** Extracts `details.retry_after_seconds` from a 429 error body, or the
 * `Retry-After` header. Returns null when this is not a 429 or when the
 * server sent no usable wait time. The error body is consumed once. */
fun retrofit2.HttpException.rateLimitRetryAfterSeconds(): Int? {
    if (code() != 429) return null
    val headerRetryAfter = response()?.headers()?.get("Retry-After")?.toIntOrNull()
    val bodyText = try {
        response()?.errorBody()?.string()
    } catch (e: Exception) {
        null
    } ?: return headerRetryAfter
    return try {
        val root = ApiClient.json.parseToJsonElement(bodyText).jsonObject
        root["details"]?.jsonObject
            ?.get("retry_after_seconds")?.jsonPrimitive?.intOrNull
            ?: headerRetryAfter
    } catch (e: Exception) {
        headerRetryAfter
    }
}

val Context.tokenDataStore: DataStore<Preferences> by preferencesDataStore(name = "kherja_auth")
val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "kherja_settings")

/**
 * Auth tokens, stored in EncryptedSharedPreferences backed by the Android
 * Keystore (AES256-GCM value encryption, AES256-SIV key encryption). Tokens
 * are NEVER stored in plain DataStore/UserDefaults.
 *
 * The interceptor reads the access token from the in-memory cache only —
 * no `runBlocking` DataStore read on the network thread. The cache is
 * populated synchronously in the constructor (EncryptedSharedPreferences
 * reads are synchronous) and updated on every [save]/[clear], so it is
 * always in step with disk.
 *
 * One-time migration: tokens written by the old plain-DataStore build
 * (`kherja_auth` preferences) are copied into the encrypted store on first
 * launch by [migrateLegacyTokens] (called from `KherjaApp.onCreate`) and
 * then deleted from the legacy store.
 */
class TokenStore(context: Context) {
    private val accessKey = "access_token"
    private val refreshKey = "refresh_token"
    private val userKey = "user_json"

    private val prefs: SharedPreferences = runCatching {
        EncryptedSharedPreferences.create(
            context.applicationContext,
            "kherja_auth_encrypted",
            MasterKey.Builder(context.applicationContext)
                .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                .build(),
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
    }.getOrElse {
        // Keystore unavailable (e.g. a broken device keystore): fall back to
        // private app storage rather than crashing at startup. This path is
        // not encrypted at rest — it must be investigated, never relied on.
        context.applicationContext.getSharedPreferences(
            "kherja_auth_fallback", Context.MODE_PRIVATE
        )
    }

    @Volatile
    private var cachedAccessToken: String? = prefs.getString(accessKey, null)

    @Volatile
    private var cachedRefreshToken: String? = prefs.getString(refreshKey, null)

    /** Synchronous in-memory read — the only token read on the network path. */
    fun accessTokenCached(): String? = cachedAccessToken

    /** Synchronous in-memory read (used by the authenticator's refresh). */
    fun refreshTokenCached(): String? = cachedRefreshToken

    suspend fun save(accessToken: String, refreshToken: String) {
        withContext(Dispatchers.IO) {
            prefs.edit()
                .putString(accessKey, accessToken)
                .putString(refreshKey, refreshToken)
                .apply()
        }
        cachedAccessToken = accessToken
        cachedRefreshToken = refreshToken
    }

    /** Cached copy of the signed-in user (JSON), so a cold start can open the app at once. Removed with the tokens. */
    fun userJsonCached(): String? = runCatching { prefs.getString(userKey, null) }.getOrNull()

    suspend fun saveUserJson(json: String) {
        withContext(Dispatchers.IO) { prefs.edit().putString(userKey, json).apply() }
    }

    suspend fun clear() {
        withContext(Dispatchers.IO) {
            prefs.edit().remove(accessKey).remove(refreshKey).remove(userKey).apply()
        }
        cachedAccessToken = null
        cachedRefreshToken = null
    }

    suspend fun accessToken(): String? =
        cachedAccessToken ?: prefs.getString(accessKey, null).also { cachedAccessToken = it }

    suspend fun refreshToken(): String? =
        cachedRefreshToken ?: prefs.getString(refreshKey, null).also { cachedRefreshToken = it }

    /**
     * Copies tokens from the legacy plain-DataStore (`kherja_auth`) into the
     * encrypted store once, then wipes the legacy copy. No-op when there is
     * nothing to migrate or the encrypted store already has tokens.
     */
    suspend fun migrateLegacyTokens(legacy: DataStore<Preferences>) {
        if (cachedAccessToken != null || cachedRefreshToken != null) return
        val legacyAccess = stringPreferencesKey("access_token")
        val legacyRefresh = stringPreferencesKey("refresh_token")
        val data = legacy.data.firstOrNull() ?: return
        val access = data[legacyAccess] ?: return
        val refresh = data[legacyRefresh] ?: return
        save(access, refresh)
        legacy.edit { it.remove(legacyAccess); it.remove(legacyRefresh) }
    }
}

/** Language / BUBU / notification settings, persisted in DataStore. */
class SettingsStore(private val dataStore: DataStore<Preferences>) {
    private val languageKey = stringPreferencesKey("language")
    private val bubuEnabledKey = stringPreferencesKey("bubu_enabled")
    private val bubuAnimationsKey = stringPreferencesKey("bubu_animations_enabled")
    private val notificationsKey = stringPreferencesKey("notifications_enabled")
    private val notifRidesKey = stringPreferencesKey("notifications_rides")
    private val notifParcelsKey = stringPreferencesKey("notifications_parcels")
    private val notifSupportKey = stringPreferencesKey("notifications_support")

    suspend fun saveLanguage(language: Language) {
        dataStore.edit { it[languageKey] = language.code }
    }

    /** The stored language code, or null when the user never chose one (no hard-coded default: the device decides). */
    suspend fun loadLanguageCode(): String? = dataStore.data.map { it[languageKey] }.firstOrNull()

    suspend fun loadLanguage(): Language {
        val code = loadLanguageCode()
        return Language.entries.firstOrNull { it.code == code } ?: dz.kherja.app.i18n.AppLocale.fallback
    }

    suspend fun saveBubuEnabled(enabled: Boolean) {
        dataStore.edit { it[bubuEnabledKey] = enabled.toString() }
    }

    suspend fun loadBubuEnabled(): Boolean =
        dataStore.data.map { it[bubuEnabledKey] }.firstOrNull()?.toBooleanStrictOrNull() ?: true

    suspend fun saveBubuAnimationsEnabled(enabled: Boolean) {
        dataStore.edit { it[bubuAnimationsKey] = enabled.toString() }
    }

    suspend fun loadBubuAnimationsEnabled(): Boolean =
        dataStore.data.map { it[bubuAnimationsKey] }.firstOrNull()?.toBooleanStrictOrNull() ?: true

    suspend fun saveNotificationsEnabled(enabled: Boolean) {
        dataStore.edit { it[notificationsKey] = enabled.toString() }
    }

    suspend fun loadNotificationsEnabled(): Boolean =
        dataStore.data.map { it[notificationsKey] }.firstOrNull()?.toBooleanStrictOrNull() ?: true

    /** Per-category notification toggles (ride / parcel / support replies). */
    suspend fun saveNotifRides(enabled: Boolean) {
        dataStore.edit { it[notifRidesKey] = enabled.toString() }
    }

    suspend fun loadNotifRides(): Boolean =
        dataStore.data.map { it[notifRidesKey] }.firstOrNull()?.toBooleanStrictOrNull() ?: true

    suspend fun saveNotifParcels(enabled: Boolean) {
        dataStore.edit { it[notifParcelsKey] = enabled.toString() }
    }

    suspend fun loadNotifParcels(): Boolean =
        dataStore.data.map { it[notifParcelsKey] }.firstOrNull()?.toBooleanStrictOrNull() ?: true

    suspend fun saveNotifSupport(enabled: Boolean) {
        dataStore.edit { it[notifSupportKey] = enabled.toString() }
    }

    suspend fun loadNotifSupport(): Boolean =
        dataStore.data.map { it[notifSupportKey] }.firstOrNull()?.toBooleanStrictOrNull() ?: true
}

/**
 * Retrofit string converter for `@Query` (and `@Path`) enums: sends the
 * `@SerialName` wire value (`"searching"`) instead of Retrofit's default
 * `toString()` (`"SEARCHING"`), which the server filters on lowercase
 * values and would answer with empty lists.
 */
class EnumQueryConverterFactory(private val json: Json) : Converter.Factory() {
    @OptIn(InternalSerializationApi::class)
    override fun stringConverter(
        type: Type,
        annotations: Array<out Annotation>,
        retrofit: Retrofit
    ): Converter<*, String>? {
        val raw = type as? Class<*> ?: return null
        if (!raw.isEnum) return null
        return Converter<Any, String> { value ->
            @Suppress("UNCHECKED_CAST")
            val serializer = (value::class.serializer() as KSerializer<Any>)
            json.encodeToString(serializer, value).trim('"')
        }
    }
}

/**
 * OkHttp [Authenticator]: on a 401, refreshes the access token once via
 * POST /auth/refresh and retries the request with the new token.
 * - Retries at most once per request (prior-response chain >= 2 → null).
 * - If another thread already refreshed (cached token differs from the one
 *   the failed request carried), retries with the cached token without a
 *   second refresh call.
 * - If the refresh itself fails (expired/revoked refresh token), the tokens
 *   are cleared — the user is signed out — and null is returned so the 401
 *   propagates to the caller.
 *
 * The refresh call runs on a plain Retrofit instance with no auth
 * interceptor, so it can never recurse into this authenticator.
 */
private class TokenAuthenticator(
    private val tokenStore: TokenStore,
    private val plainApi: ApiService
) : Authenticator {
    private val refreshLock = Any()

    override fun authenticate(route: Route?, response: Response): Request? {
        if (responseCount(response) >= 2) return null
        val requestToken = response.request.header("Authorization")
            ?.removePrefix("Bearer")?.trim()
        synchronized(refreshLock) {
            // Re-check after acquiring the lock: another thread may have
            // refreshed while we waited.
            val cached = tokenStore.accessTokenCached()
            if (!requestToken.isNullOrBlank() && cached != null && cached != requestToken) {
                return response.request.newBuilder()
                    .header("Authorization", "Bearer $cached")
                    .build()
            }
            val refresh = tokenStore.refreshTokenCached() ?: return null
            val tokens = try {
                runBlocking { plainApi.refresh(RefreshRequest(refresh)) }
            } catch (e: retrofit2.HttpException) {
                // Only an explicit rejection of the refresh token ends the session (expired / revoked / invalid):
                // clear the tokens so the app signs the user out instead of retrying forever.
                if (e.code() == 400 || e.code() == 401 || e.code() == 403) runBlocking { tokenStore.clear() }
                // Any other HTTP error (502/503 while the server wakes up or restarts, 429, ...) is transient: keep the session.
                return null
            } catch (e: Exception) {
                // Offline, timeout, DNS: transient too. The original request fails with its 401; the tokens stay, and the next try refreshes.
                return null
            }
            runBlocking { tokenStore.save(tokens.accessToken, tokens.refreshToken) }
            return response.request.newBuilder()
                .header("Authorization", "Bearer ${tokens.accessToken}")
                .build()
        }
    }

    private fun responseCount(response: Response): Int {
        var result = 1
        var prior = response.priorResponse
        while (prior != null) {
            result++
            prior = prior.priorResponse
        }
        return result
    }
}

object ApiClient {
    val json: Json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        isLenient = true
        // A notification type this build does not know yet becomes SYSTEM instead of failing the whole list.
        coerceInputValues = true
    }

    /**
     * Base URL, from BuildConfig.KHERJA_API_BASE_URL — which is set
     * PER BUILD TYPE in app/build.gradle.kts (Phase 6):
     * - debug:   `kherja.api.base.url` (default `http://10.0.2.2:8080/api/v1`,
     *            the host backend as seen from the emulator);
     * - release: `kherja.api.base.url.release` (HTTPS production URL,
     *            EMPTY until the backend is deployed — a release build
     *            fails fast while it is unset instead of shipping
     *            pointed at the dev backend).
     *
     * The default is plain HTTP for local development only. Cleartext is
     * permitted ONLY in debug builds, only to 10.0.2.2/localhost — see
     * `res/xml/network_security_config.xml` (main: cleartext forbidden) and
     * `src/debug/res/xml/network_security_config.xml`. Production MUST use
     * HTTPS; a release build pointing at an http:// URL will fail to
     * connect by design.
     */
    val baseUrl: String get() = BuildConfig.KHERJA_API_BASE_URL

    fun create(tokenStore: TokenStore): ApiService {
        val authInterceptor = Interceptor { chain ->
            // In-memory cached token only — never a blocking store read here.
            val token = tokenStore.accessTokenCached()
            val builder = chain.request().newBuilder()
                // Real app version (BuildConfig.VERSION_NAME), e.g.
                // "BUBU-Android/1.0.0" — never a hardcoded string.
                .addHeader("User-Agent", "BUBU-Android/${BuildConfig.VERSION_NAME}")
                // Which app is calling (informational; auth stays role-based server-side).
                .addHeader("X-Bubu-App", dz.kherja.app.AppFlavor.HEADER_VALUE)
            if (!token.isNullOrBlank()) {
                builder.addHeader("Authorization", "Bearer $token")
            }
            chain.proceed(builder.build())
        }
        val logging = HttpLoggingInterceptor().apply {
            level = if (BuildConfig.DEBUG) HttpLoggingInterceptor.Level.BODY
            else HttpLoggingInterceptor.Level.NONE
        }
        // Plain client for the token refresh: no auth interceptor, so the
        // authenticator can never recurse into itself.
        val plainClient = OkHttpClient.Builder()
            .addInterceptor { chain ->
                chain.proceed(chain.request().newBuilder().header("X-Bubu-App", dz.kherja.app.AppFlavor.HEADER_VALUE).build())
            }
            .addInterceptor(logging)
            .build()
        val plainApi = Retrofit.Builder()
            .baseUrl(baseUrl.ensureTrailingSlash())
            .client(plainClient)
            .addConverterFactory(EnumQueryConverterFactory(json))
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
            .create(ApiService::class.java)
        val client = OkHttpClient.Builder()
            .authenticator(TokenAuthenticator(tokenStore, plainApi))
            .addInterceptor(authInterceptor)
            .addInterceptor(logging)
            .build()
        return Retrofit.Builder()
            .baseUrl(baseUrl.ensureTrailingSlash())
            .client(client)
            .addConverterFactory(EnumQueryConverterFactory(json))
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
            .create(ApiService::class.java)
    }

    private fun String.ensureTrailingSlash(): String =
        if (endsWith("/")) this else "$this/"
}
