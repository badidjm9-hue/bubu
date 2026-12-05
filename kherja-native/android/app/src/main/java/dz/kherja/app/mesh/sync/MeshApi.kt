package dz.kherja.app.mesh.sync

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import dz.kherja.app.BuildConfig
import dz.kherja.app.KherjaApp
import dz.kherja.app.data.api.ApiClient
import dz.kherja.app.mesh.MeshRuntime
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.ResponseBody
import retrofit2.HttpException
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.Path
import java.util.concurrent.TimeUnit

/** Mesh endpoints (CONTRACTS_V2 §3). Kept in the mesh package so the shared ApiService is not touched. */
interface MeshApi {
    @POST("devices/keys") suspend fun registerKey(@Body body: DeviceKeyRequest): Response<ResponseBody>
    @POST("mesh/sync") suspend fun sync(@Body body: MeshSyncRequest): MeshSyncResponse
    @GET("mesh/requests/{requestId}") suspend fun request(@Path("requestId") requestId: String): Response<MeshServerRequest>
    @PATCH("users/me") suspend fun patchMe(@Body body: MeshConsentPatch): Response<ResponseBody>
}

class RetrofitMeshBackend(private val api: MeshApi) : MeshBackend {
    override suspend fun registerDeviceKey(body: DeviceKeyRequest) {
        val r = api.registerKey(body)
        // 409 = this exact key is already the active one for user+device: treat as registered.
        if (!r.isSuccessful && r.code() != 409) throw HttpException(r)
    }
    override suspend fun sync(body: MeshSyncRequest) = api.sync(body)
    override suspend fun request(requestId: String): MeshServerRequest? {
        val r = api.request(requestId)
        if (r.code() == 404) return null
        if (!r.isSuccessful) throw HttpException(r)
        return r.body()
    }
    override suspend fun setRelayConsent(enabled: Boolean) {
        val r = api.patchMe(MeshConsentPatch(enabled))
        if (!r.isSuccessful) throw HttpException(r)
    }
}

object MeshApiFactory {
    fun create(context: Context, appRole: String?): MeshApi {
        val tokens = (context.applicationContext as? KherjaApp)?.container?.tokenStore
        val auth = Interceptor { chain ->
            val b = chain.request().newBuilder().header("User-Agent", "BUBU-Android/${BuildConfig.VERSION_NAME}")
            tokens?.accessTokenCached()?.takeIf { it.isNotBlank() }?.let { b.header("Authorization", "Bearer $it") }
            appRole?.let { b.header("X-Bubu-App", it) }
            chain.proceed(b.build())
        }
        val client = OkHttpClient.Builder().addInterceptor(auth).connectTimeout(15, TimeUnit.SECONDS).readTimeout(30, TimeUnit.SECONDS).build()
        val base = ApiClient.baseUrl.let { if (it.endsWith("/")) it else "$it/" }
        return Retrofit.Builder().baseUrl(base).client(client)
            .addConverterFactory(ApiClient.json.asConverterFactory("application/json".toMediaType()))
            .build().create(MeshApi::class.java)
    }
}

/** WorkManager job: runs POST /mesh/sync once the device has a network (NetworkType.CONNECTED), with backoff on failure. */
class MeshSyncWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        val graph = MeshRuntime.get(applicationContext)
        return when (graph.sync.syncOnce()) {
            MeshSyncOutcome.SYNCED, MeshSyncOutcome.NOTHING_TO_SYNC -> { runCatching { graph.sync.refreshWaiting() }; Result.success() }
            MeshSyncOutcome.KEY_NOT_REGISTERED, MeshSyncOutcome.FAILED -> if (runAttemptCount < 8) Result.retry() else Result.failure()
        }
    }

    companion object {
        private const val NAME = "bubu_mesh_sync"
        fun schedule(context: Context) {
            val req = OneTimeWorkRequestBuilder<MeshSyncWorker>()
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .setBackoffCriteria(androidx.work.BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
                .build()
            runCatching { WorkManager.getInstance(context).enqueueUniqueWork(NAME, ExistingWorkPolicy.REPLACE, req) }
        }
    }
}
