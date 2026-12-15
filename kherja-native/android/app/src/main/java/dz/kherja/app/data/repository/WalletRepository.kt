package dz.kherja.app.data.repository

import dz.kherja.app.data.api.ApiService
import dz.kherja.app.data.model.*
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody

/** The driver wallet routes (GET/POST /drivers/wallet...). Typed errors come from [DriverWorkRepository.call] (offline, network, HTTP code + message). */
class WalletRepository(private val api: ApiService, private val work: DriverWorkRepository) {
    private val text = "text/plain".toMediaTypeOrNull()

    suspend fun summary(): DResult<WalletSummary> = work.call { api.getDriverWallet() }
    suspend fun ledger(cursor: String?, limit: Int = 20): DResult<WalletLedgerPage> = work.call { WalletParsers.ledger(api.getWalletLedger(cursor, limit)) }
    suspend fun packages(): DResult<List<WalletPackage>> = work.call { WalletParsers.packages(api.getWalletPackages()) }
    suspend fun instructions(): DResult<WalletInstructions> = work.call { WalletParsers.instructions(api.getWalletInstructions()) }
    suspend fun topups(): DResult<List<WalletTopup>> = work.call { WalletParsers.topups(api.listWalletTopups()) }

    /** One top-up request with the receipt photo. [idemKey] is chosen once per attempt so a retry re-sends the same key. */
    suspend fun submitTopup(idemKey: String, method: String, amountDzd: Int, packageId: String?, reference: String?, proof: ProofFile?): DResult<WalletTopup?> = work.call {
        val part = proof?.let { MultipartBody.Part.createFormData("proof", it.name, java.io.File(it.path).asRequestBody(it.mime.toMediaTypeOrNull())) }
        WalletParsers.topup(api.submitWalletTopup(idemKey, method.toRequestBody(text), amountDzd.toString().toRequestBody(text), packageId?.toRequestBody(text), reference?.trim()?.takeIf { it.isNotEmpty() }?.toRequestBody(text), part))
    }
}
