package dz.kherja.app.data.ai

import dz.kherja.app.data.api.ApiClient
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull
import retrofit2.HttpException
import java.io.IOException

/** Why an AI / scheduling call did not succeed. The UI maps each to an honest message; nothing is ever shown as success. */
sealed interface AiFailure {
    data object Offline : AiFailure
    data object NotConfigured : AiFailure          // 503 AI_NOT_CONFIGURED
    data object ConsentRequired : AiFailure        // 403 AI_CONSENT_REQUIRED
    data object ConsentMismatch : AiFailure        // 409 CONSENT_VERSION_MISMATCH
    data object ActionExpired : AiFailure          // 409 PENDING_ACTION_EXPIRED
    data object ActionCancelled : AiFailure        // 409 PENDING_ACTION_CANCELLED
    data class RateLimited(val seconds: Int) : AiFailure
    data object DailyCap : AiFailure
    data object Upstream : AiFailure               // 502 AI_UPSTREAM_ERROR: nothing was changed
    data object MemoryDisabled : AiFailure
    data class Server(val http: Int, val code: String?, val message: String?) : AiFailure
    data object Unknown : AiFailure
}

object AiErrors {
    /** Pure: [http] status + raw JSON error body (+ Retry-After header) -> failure. */
    fun fromHttp(http: Int, body: String?, retryAfterHeader: Int? = null): AiFailure {
        val root = try { ApiClient.json.parseToJsonElement(body ?: "") as? JsonObject } catch (_: Exception) { null }
        val err = (root?.get("error") as? JsonObject) ?: root
        val code = (err?.get("code") as? JsonPrimitive)?.content
        val msg = (err?.get("message") as? JsonPrimitive)?.content
        val retry = ((err?.get("details") as? JsonObject)?.get("retry_after_seconds") as? JsonPrimitive)?.intOrNull ?: retryAfterHeader
        return when {
            code == "AI_NOT_CONFIGURED" -> AiFailure.NotConfigured
            code == "AI_CONSENT_REQUIRED" -> AiFailure.ConsentRequired
            code == "CONSENT_VERSION_MISMATCH" -> AiFailure.ConsentMismatch
            code == "PENDING_ACTION_EXPIRED" -> AiFailure.ActionExpired
            code == "PENDING_ACTION_CANCELLED" -> AiFailure.ActionCancelled
            code == "AI_DAILY_CAP" -> AiFailure.DailyCap
            code == "AI_UPSTREAM_ERROR" || http == 502 -> AiFailure.Upstream
            code == "MEMORY_DISABLED" -> AiFailure.MemoryDisabled
            http == 429 || code == "RATE_LIMITED" -> AiFailure.RateLimited((retry ?: 30).coerceAtLeast(1))
            http == 503 -> AiFailure.NotConfigured
            else -> AiFailure.Server(http, code, msg)
        }
    }

    fun map(t: Throwable): AiFailure = when (t) {
        is HttpException -> fromHttp(t.code(), try { t.response()?.errorBody()?.string() } catch (_: Exception) { null }, t.response()?.headers()?.get("Retry-After")?.toIntOrNull())
        is IOException -> AiFailure.Offline
        else -> AiFailure.Unknown
    }
}

/** Result of a server call. [Ok] is only produced from a real 2xx response. */
sealed interface AiResult<out T> {
    data class Ok<T>(val value: T) : AiResult<T>
    data class Fail(val failure: AiFailure) : AiResult<Nothing>
}

/** Runs [block]; coroutine cancellation is rethrown, every other error becomes [AiResult.Fail]. */
suspend inline fun <T> aiCall(block: () -> T): AiResult<T> = try {
    AiResult.Ok(block())
} catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { AiResult.Fail(AiErrors.map(e)) }
