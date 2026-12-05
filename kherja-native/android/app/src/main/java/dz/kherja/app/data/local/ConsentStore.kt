package dz.kherja.app.data.local

import android.content.Context

/**
 * Local record of the privacy-policy consent: which policy VERSION was accepted and when. Bumping [CURRENT_VERSION] asks
 * everyone again. [pendingSync] stays true until the version has been sent to the backend — there is no consent endpoint yet
 * (see design/status/shared_android_requests.md), so for now it is only stored.
 */
class ConsentStore(context: Context) {
    private val prefs = context.getSharedPreferences("bubu_consent", Context.MODE_PRIVATE)
    val acceptedVersion: String? get() = prefs.getString(KEY_VERSION, null)
    val needsConsent: Boolean get() = acceptedVersion != CURRENT_VERSION
    val pendingSync: Boolean get() = prefs.getBoolean(KEY_PENDING, false)
    fun accept(now: Long = System.currentTimeMillis()) {
        prefs.edit().putString(KEY_VERSION, CURRENT_VERSION).putLong(KEY_AT, now).putBoolean(KEY_PENDING, true).apply()
    }
    fun markSynced() { prefs.edit().putBoolean(KEY_PENDING, false).apply() }
    companion object {
        const val CURRENT_VERSION = "2026-12-05"
        private const val KEY_VERSION = "privacy_version"; private const val KEY_AT = "privacy_accepted_at"; private const val KEY_PENDING = "privacy_pending_sync"
    }
}
