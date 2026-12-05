package dz.kherja.app.data.api

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** Error codes the passenger app reacts to. */
object ApiCodes {
    /** The server refused `prefer_female_driver` (profile gender is not female). The spec drafts used the first name; the live backend sends the second. */
    val FEMALE_NOT_ALLOWED = setOf("FEMALE_PREFERENCE_NOT_ALLOWED", "WOMEN_DRIVER_NOT_ALLOWED")
}

/** `{error:{code}}` (or a flat `{code}`) from an error body; null when absent or unparsable. Pure: unit-testable. */
fun apiErrorCodeOf(body: String?): String? = try {
    val root = ApiClient.json.parseToJsonElement(body ?: return null) as? JsonObject
    val err = (root?.get("error") as? JsonObject) ?: root
    (err?.get("code") as? JsonPrimitive)?.content
} catch (_: Exception) { null }

/** The server's error code of a failed call (the body is consumed once). */
fun retrofit2.HttpException.apiErrorCode(): String? = apiErrorCodeOf(try { response()?.errorBody()?.string() } catch (_: Exception) { null })
