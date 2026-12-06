package dz.kherja.app.data.api

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull

/**
 * What the backend says this deployment can do (GET /config/capabilities). Tolerant on purpose: the endpoint may not exist yet
 * (404 / offline -> defaults: tester mode OFF, every feature available — the app never hides something it was not told is gone).
 * Accepted shapes: `{ "tester_mode": true, "features": { "bubu_ai": false } }`, or flat booleans `"bubu_ai": false` / `"bubu_ai_enabled": false`.
 */
class Capabilities(private val raw: JsonObject = JsonObject(emptyMap())) {
    private fun bool(e: JsonElement?): Boolean? = (e as? JsonPrimitive)?.booleanOrNull
    val testerMode: Boolean get() = bool(raw["tester_mode"]) ?: false
    /** false only when the backend explicitly reports [key] unavailable. */
    fun isAvailable(key: String): Boolean {
        val f = raw["features"] as? JsonObject
        return bool(f?.get(key)) ?: bool(f?.get(key + "_enabled")) ?: bool(raw[key]) ?: bool(raw[key + "_enabled"]) ?: true
    }
    /** true ONLY when the backend explicitly says [key] is on (BUBU AI: an unreachable/old backend must never show an AI entry). */
    fun isEnabled(key: String): Boolean = bool((raw["features"] as? JsonObject)?.get(key)) ?: bool(raw[key]) ?: false
    companion object { const val BUBU_AI = "bubu_ai" }
}

class CapabilitiesRepository(private val api: ApiService) {
    private val _caps = MutableStateFlow(Capabilities())
    val capabilities: StateFlow<Capabilities> = _caps.asStateFlow()
    suspend fun refresh() { try { _caps.value = Capabilities(api.capabilities()) } catch (_: Exception) { /* keep last / defaults */ } }
}
