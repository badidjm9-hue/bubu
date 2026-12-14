package dz.kherja.app.data.api

import dz.kherja.app.data.model.AuthTokens
import dz.kherja.app.data.model.Language
import dz.kherja.app.data.model.LoginRequest
import dz.kherja.app.data.model.LogoutRequest
import dz.kherja.app.data.model.RefreshRequest
import dz.kherja.app.data.model.SendOtpRequest
import dz.kherja.app.data.model.UpdateProfileRequest
import dz.kherja.app.data.model.User
import dz.kherja.app.data.model.UserRole
import dz.kherja.app.data.model.VerifyOtpRequest
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import retrofit2.HttpException

/**
 * Phone + OTP authentication (mirrors iOS AuthService).
 *
 * PRODUCTION WARNING: OTP delivery needs a real SMS provider (an Algerian SMS
 * gateway / Twilio) wired server-side. This service only calls the backend
 * OTP endpoints from backend/openapi.yaml. There is NO real SMS integration
 * in this build, and there is NO demo-OTP bypass anywhere in the app: the
 * code must come from the server, in every build.
 *
 * Sign-in path: `POST /auth/login` is the returning-user path (404 when the
 * phone has no account yet); `POST /auth/phone/verify-otp` is the
 * registration path (it creates the account on first use). [verifyOtp]
 * tries login first and falls back to verify-otp on 404 — the OTP is only
 * consumed by the call that succeeds, because the server checks the user
 * exists before it checks the code.
 *
 * New users: the server creates the account with the placeholder name
 * "BUBU User" when no `full_name` is supplied, so [needsProfileSetup]
 * treats exactly that placeholder (or a blank name) as "profile not set
 * up yet" and the UI routes to profile setup, which saves via
 * `PATCH /users/me` — never via `POST /auth/register` (that endpoint 409s
 * for an already-created account).
 */
class AuthService(
    private val api: ApiService,
    private val tokenStore: TokenStore,
    private val pushRegistrar: PushRegistrar? = null
) {
    sealed interface State {
        data object SignedOut : State
        data class OtpSent(val phone: String) : State
        data class Authenticated(val user: User) : State
        data class Error(val message: String) : State
    }

    private val _state = MutableStateFlow<State>(State.SignedOut)
    val state: StateFlow<State> = _state.asStateFlow()

    var phone: String = ""
    var otpCode: String = ""
    var fullName: String = ""
    /** Optional email from the signup form — sent as `email`, omitted when blank. */
    var email: String = ""
    var role: UserRole = UserRole.RIDER
    /** Optional self-declared gender (female | male | unspecified); null = not asked / not answered, never sent. */
    var gender: String? = null

    /** The user's selected app language, sent with OTP verification/profile. */
    var language: Language = Language.ARABIC

    /** Accepts +213 5/6/7 xx xx xx xx and 05/06/07 xx xx xx xx (mirrors iOS). */
    val isValidAlgerianPhone: Boolean
        get() {
            val digits = phone.filter { it.isDigit() }
            return if (digits.startsWith("213")) digits.length == 12 else digits.length == 10
        }

    /** Normalises a local 05/06/07 number to E.164 (+213…). */
    fun normalizedPhone(): String {
        val digits = phone.filter { it.isDigit() }
        return when {
            digits.startsWith("213") -> "+$digits"
            digits.length == 10 -> "+213" + digits.drop(1)
            else -> phone
        }
    }

    /**
     * Sends the OTP for [purpose] ("login" for returning users,
     * "register" for the create-account flow — the server's OTP
     * purposes are login | register | reset).
     */
    suspend fun requestOtp(purpose: String = "login"): Boolean {
        return try {
            api.sendOtp(SendOtpRequest(phone = normalizedPhone(), purpose = purpose))
            _state.value = State.OtpSent(normalizedPhone())
            true
        } catch (e: Exception) {
            _state.value = State.Error(e.message ?: "Could not send the code.")
            false
        }
    }

    /**
     * Verifies the 4-digit OTP. Returning users sign in via POST /auth/login;
     * new users are created via POST /auth/phone/verify-otp (404 fallback).
     * Returns the authenticated user, or null on failure.
     */
    suspend fun verifyOtp(): User? {
        return try {
            val tokens = try {
                api.login(LoginRequest(phone = normalizedPhone(), otp = otpCode))
            } catch (e: HttpException) {
                if (e.code() == 404) {
                    api.verifyOtp(
                        VerifyOtpRequest(
                            phone = normalizedPhone(), otp = otpCode,
                            role = role, fullName = fullName.ifBlank { null },
                            email = email.ifBlank { null },
                            language = language, gender = gender
                        )
                    )
                } else throw e
            }
            tokenStore.save(tokens.accessToken, tokens.refreshToken)
            _state.value = State.Authenticated(tokens.user)
            pushRegistrar?.fetchAndRegisterToken()
            tokens.user
        } catch (e: HttpException) {
            // Localised in the UI (AuthFlow maps the sentinel to a string
            // resource): 410 = expired code, 400/401 = wrong code. The raw
            // Retrofit message ("HTTP 400 …") is English-only and unreadable.
            _state.value = State.Error(
                when (e.code()) {
                    410 -> "auth.otp.expired"
                    400, 401 -> "auth.otp.invalid"
                    else -> e.message ?: "auth.otp.invalid"
                }
            )
            null
        } catch (e: Exception) {
            _state.value = State.Error(e.message ?: "Invalid code. Try again.")
            null
        }
    }

    /** True when the user still has the server's placeholder name and must complete their profile. */
    fun needsProfileSetup(user: User): Boolean =
        user.fullName.isBlank() || user.fullName == PLACEHOLDER_NAME

    /**
     * Profile setup for a newly created account: saves the name, the
     * optional email and the selected language with PATCH /users/me. The
     * account already exists at this point (created by verify-otp), so
     * POST /auth/register would 409 and must not be used here.
     */
    suspend fun completeProfile(): User? {
        return try {
            val updated = api.updateMyProfile(
                UpdateProfileRequest(
                    fullName = fullName, email = email.ifBlank { null }, language = language, gender = gender
                )
            )
            _state.value = State.Authenticated(updated)
            pushRegistrar?.fetchAndRegisterToken()
            updated
        } catch (e: Exception) {
            _state.value = State.Error(e.message ?: "Could not complete the profile.")
            null
        }
    }

    suspend fun refreshTokens(): AuthTokens? {
        val refresh = tokenStore.refreshToken() ?: return null
        return try {
            val tokens = api.refresh(RefreshRequest(refresh))
            tokenStore.save(tokens.accessToken, tokens.refreshToken)
            tokens
        } catch (e: Exception) {
            null
        }
    }

    /**
     * Signs out everywhere this matters: the current refresh token is sent
     * to POST /auth/logout so the server revokes it (best effort — local
     * sign-out happens regardless), then the local tokens are cleared.
     * This is the ONLY sign-out path: every UI sign-out button routes here
     * (via `AppState.onSignOut`).
     */
    suspend fun signOut() {
        // Deregister the push token first (needs the auth token, best-effort).
        pushRegistrar?.deregister()
        try {
            api.logout(
                LogoutRequest(
                    allDevices = false,
                    refreshToken = tokenStore.refreshTokenCached()
                )
            )
        } catch (e: Exception) {
            // Best effort: local sign-out happens regardless.
        }
        tokenStore.clear()
        _state.value = State.SignedOut
    }

    /**
     * Sends a fresh OTP to [phone] for the account-deletion re-check
     * (DELETE /users/me requires {otp} in the body). The server's OTP
     * purposes are login | register | reset, so the re-check code is sent
     * as a login code.
     */
    suspend fun sendDeleteOtp(phone: String): Boolean {
        return try {
            api.sendOtp(SendOtpRequest(phone = phone, purpose = "login"))
            true
        } catch (e: Exception) {
            false
        }
    }

    /**
     * Deletes the account server-side (DELETE /users/me, OTP re-check).
     * On success the tokens are cleared and the session ends; the server
     * anonymises the user row and deletes addresses, devices and OTP codes.
     */
    suspend fun deleteAccount(otp: String): Boolean {
        return try {
            val result = api.deleteAccount(dz.kherja.app.data.model.DeleteAccountRequest(otp))
            if (!result.deleted) return false
            tokenStore.clear()
            _state.value = State.SignedOut
            true
        } catch (e: Exception) {
            false
        }
    }

    // ---------------------------------------------------------------- Session restore (cold start)

    /** Keeps a copy of the signed-in user so the next cold start can open the app at once. */
    suspend fun rememberUser(user: User) {
        runCatching { tokenStore.saveUserJson(ApiClient.json.encodeToString(User.serializer(), user)) }
    }

    /**
     * Cold start: the tokens are stored, so the user must NOT be asked to sign in again. Returns the cached user at once, or
     * (first start after an update, no cache yet) fetches the profile, retrying while the server wakes up. Returns null only when
     * there is no session, or the server says the session is over (the tokens are then already cleared).
     */
    suspend fun restoreSession(): User? {
        if (tokenStore.refreshToken() == null) return null
        val cached = tokenStore.userJsonCached()?.let { runCatching { ApiClient.json.decodeFromString(User.serializer(), it) }.getOrNull() }
        if (cached != null) { _state.value = State.Authenticated(cached); return cached }
        var wait = 2000L
        repeat(5) {
            try {
                val u = api.getMyProfile()
                rememberUser(u)
                _state.value = State.Authenticated(u)
                return u
            } catch (e: HttpException) {
                if (e.code() == 401 || e.code() == 403) return null
            } catch (e: Exception) {
                // offline / timeout / server waking up: wait and retry, never drop the session for this
            }
            delay(wait); wait = (wait * 2).coerceAtMost(15000L)
            if (tokenStore.refreshToken() == null) return null
        }
        return null
    }

    /** Re-checks the session after a cached start. False only when the session is really over (the refresh token was rejected and cleared). */
    suspend fun sessionStillValid(): Boolean {
        try {
            val u = api.getMyProfile()
            rememberUser(u)
            _state.value = State.Authenticated(u)
        } catch (e: Exception) {
            // a transient failure keeps the session; a rejected refresh token has already cleared the tokens
        }
        return tokenStore.refreshToken() != null
    }

    companion object {
        /** The server's placeholder name for accounts created without a full_name. */
        const val PLACEHOLDER_NAME = "BUBU User"
    }
}
