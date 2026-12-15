package dz.kherja.app.data.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

// Driver wallet V3 (design/WALLET_V3.md). Routes under /drivers/wallet. Every number shown comes from the server; nothing is computed
// or invented here, and the per-ride fee is never part of these models.

/** GET /drivers/wallet. */
@Serializable
data class WalletSummary(
    @SerialName("balance_dzd") val balanceDzd: Double = 0.0,
    @SerialName("rides_left") val ridesLeft: Int = 0,
    val blocked: Boolean = false,
    @SerialName("blocked_reason") val blockedReason: String? = null,
    @SerialName("pending_topup_dzd") val pendingTopupDzd: Double = 0.0,
)

/** One ledger line. kind: topup | ride_fee | refund | adjustment (anything else is shown generically). amount_dzd is signed. */
@Serializable
data class WalletLedgerLine(
    val id: String = "",
    val kind: String = "",
    @SerialName("amount_dzd") val amountDzd: Double = 0.0,
    @SerialName("created_at") val createdAt: String? = null,
    @SerialName("label_key") val labelKey: String? = null,
)

data class WalletLedgerPage(val lines: List<WalletLedgerLine>, val nextCursor: String?)

/** GET /drivers/wallet/packages: a price and the number of rides it buys (both from the server). */
@Serializable
data class WalletPackage(val id: String = "", @SerialName("price_dzd") val priceDzd: Double = 0.0, val rides: Int = 0)

/** A top-up request: status pending | approved | rejected | needs_info (others are shown as a generic status). */
@Serializable
data class WalletTopup(
    val id: String = "",
    @SerialName("amount_dzd") val amountDzd: Double = 0.0,
    val method: String = "",
    val status: String = "pending",
    @SerialName("created_at") val createdAt: String? = null,
    @SerialName("rejection_reason") val rejectionReason: String? = null,
    val reference: String? = null,
)

/** GET /drivers/wallet/topup-instructions: the manual methods (BaridiMob RIP, Flexy number) with holder, same shape as the commission V2 instructions. */
data class WalletInstructions(val methods: List<InstructionMethod>, val steps: List<String>) {
    val usable: List<InstructionMethod> get() = methods.filter { it.enabled && (it.method == "flexy" || it.method == "baridimob") }
}

/** Tolerant readers: the endpoints are being built at the same time, so a bare array and {data:[...]} are both accepted. */
object WalletParsers {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    private fun rows(e: JsonElement): JsonArray = when (e) {
        is JsonArray -> e
        is JsonObject -> (e["data"] ?: e["items"] ?: e["lines"] ?: e["topups"] ?: e["packages"]) as? JsonArray ?: JsonArray(emptyList())
        else -> JsonArray(emptyList())
    }

    fun ledger(e: JsonElement): WalletLedgerPage {
        val next = ((e as? JsonObject)?.get("next_cursor") as? JsonPrimitive)?.content?.takeIf { it.isNotBlank() && it != "null" }
        return WalletLedgerPage(rows(e).mapNotNull { runCatching { json.decodeFromJsonElement(WalletLedgerLine.serializer(), it) }.getOrNull() }, next)
    }

    fun packages(e: JsonElement): List<WalletPackage> =
        rows(e).mapNotNull { runCatching { json.decodeFromJsonElement(WalletPackage.serializer(), it) }.getOrNull() }.filter { it.priceDzd > 0 && it.rides > 0 }

    fun topups(e: JsonElement): List<WalletTopup> =
        rows(e).mapNotNull { runCatching { json.decodeFromJsonElement(WalletTopup.serializer(), it) }.getOrNull() }

    fun topup(e: JsonElement): WalletTopup? = runCatching { json.decodeFromJsonElement(WalletTopup.serializer(), (e as? JsonObject)?.get("topup") ?: e) }.getOrNull()

    fun instructions(e: JsonElement): WalletInstructions {
        val o = e as? JsonObject
        val methods = ((o?.get("methods") ?: o?.get("payment_methods")) as? JsonArray).orEmpty()
            .mapNotNull { runCatching { json.decodeFromJsonElement(InstructionMethod.serializer(), it) }.getOrNull() }
        val steps = (o?.get("steps") as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.content }
        return WalletInstructions(methods, steps)
    }
}

/**
 * Rules of the top-up form (pure, unit-tested). The server has the final say; these only stop an obviously empty or unreadable submit.
 * A custom amount is whole dinars between [MIN_CUSTOM_DZD] and [MAX_CUSTOM_DZD].
 */
object WalletTopupRules {
    const val MIN_CUSTOM_DZD = 100
    const val MAX_CUSTOM_DZD = 100_000

    fun customAmount(text: String): Int? = text.filter { it.isDigit() }.take(7).toIntOrNull()?.takeIf { it in MIN_CUSTOM_DZD..MAX_CUSTOM_DZD }

    /** The amount to send: the chosen package's price, else the valid custom amount, else null. */
    fun amount(pkg: WalletPackage?, custom: String): Int? = pkg?.priceDzd?.toInt() ?: customAmount(custom)

    fun canSubmit(amount: Int?, method: String?, hasProof: Boolean): Boolean = amount != null && method != null && hasProof
}

/** Ledger row grouping for the Transactions list: ISO date prefix (yyyy-MM-dd) is the section key, newest first. */
object WalletLedgerLogic {
    fun dayKey(createdAt: String?): String = createdAt?.take(10)?.takeIf { it.length == 10 && it[4] == '-' } ?: ""
    fun grouped(lines: List<WalletLedgerLine>): List<Pair<String, List<WalletLedgerLine>>> =
        lines.sortedByDescending { it.createdAt ?: "" }.groupBy { dayKey(it.createdAt) }.toList()
}

/** Suggested counter prices from the proposed price only: +5 %, +10 %, +15 %, each rounded to the nearest 5 DA, clamped to [min, max], distinct, above the proposal. */
object CounterSuggestions {
    val PERCENTS = listOf(5, 10, 15)

    fun of(proposed: Double, maxDzd: Double = Double.MAX_VALUE): List<Double> {
        if (proposed <= 0.0) return emptyList()
        return PERCENTS.map { Math.round(proposed * (100 + it) / 100.0 / 5.0) * 5.0 }.map { it.coerceAtMost(maxDzd) }.filter { it > proposed }.distinct()
    }
}
