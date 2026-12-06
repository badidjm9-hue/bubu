package dz.kherja.app.data.repository

import dz.kherja.app.data.api.ApiService
import dz.kherja.app.data.api.NetworkMonitor
import dz.kherja.app.data.model.*
import retrofit2.HttpException
import java.util.UUID

/** Result of a scheduled-ride read / write that is not an accept: either the value or WHY it failed. */
sealed class SchedCall<out T> {
    data class Ok<T>(val value: T) : SchedCall<T>()
    data class Err(val failure: DispatchFailure) : SchedCall<Nothing>()
}

/** Driver scheduled rides / night dispatch calls. The server decides everything; nothing here guesses an outcome. */
class ScheduledDriverRepository(private val api: ApiService, private val network: NetworkMonitor?) {
    private fun online() = network?.isOnline?.value != false
    private fun key() = UUID.randomUUID().toString()

    private suspend fun <T> call(block: suspend () -> T): SchedCall<T> {
        if (!online()) return SchedCall.Err(DispatchFailure.OFFLINE)
        return try { SchedCall.Ok(block()) }
        catch (e: HttpException) { SchedCall.Err(SchedWire.failureOf(e.code(), errBody(e)).failure) }
        catch (_: java.io.IOException) { SchedCall.Err(DispatchFailure.NETWORK) }
        catch (_: Exception) { SchedCall.Err(DispatchFailure.GENERIC) }
    }
    private fun errBody(e: HttpException) = try { e.response()?.errorBody()?.string() } catch (_: Exception) { null }

    suspend fun proposals() = call { api.listScheduledProposals().data }
    suspend fun rides() = call { api.listScheduledDriverRides().data }
    suspend fun decline(id: String) = call { api.declineScheduledProposal(id); Unit }
    suspend fun ready(id: String): SchedCall<Boolean> = call { api.markScheduledReady(id).ready }
    /** Value = number of replacement proposals the server sent to other drivers. */
    suspend fun cancel(id: String): SchedCall<Int> = call { api.cancelScheduledDriverRide(id, key(), SchedCancelRequest()).replacementProposals }

    suspend fun accept(id: String): AcceptResult = accepting { api.acceptScheduledProposal(id, key()) }
    /** All-or-nothing (allow_partial = false): either every ride is assigned or none. */
    suspend fun acceptBundle(ids: List<String>): AcceptResult = accepting { api.acceptScheduledBundle(key(), AcceptBundleRequest(ids, allowPartial = false)) }

    private suspend fun accepting(block: suspend () -> SchedAcceptResponse): AcceptResult {
        if (!online()) return AcceptResult.Failed(DispatchFailure.OFFLINE)
        return try { SchedWire.fromResponse(block()) }
        catch (e: HttpException) { SchedWire.failureOf(e.code(), errBody(e)) }
        // A lost reply is NOT a success: the screen reloads the programme from the server to learn the truth.
        catch (_: java.io.IOException) { AcceptResult.Failed(DispatchFailure.NETWORK) }
        catch (_: Exception) { AcceptResult.Failed(DispatchFailure.GENERIC) }
    }
}
