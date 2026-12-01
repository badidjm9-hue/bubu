package dz.kherja.app.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dz.kherja.app.data.api.AuthService
import dz.kherja.app.data.model.Language
import dz.kherja.app.data.model.User
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Auth flow: phone entry → OTP → profile setup (mirrors iOS AuthViewModel).
 * The selected app language flows in from Settings so OTP verification
 * sends the user's language, never a hardcoded one.
 */
class AuthViewModel(
    private val auth: AuthService,
    languageFlow: StateFlow<Language>? = null
) : ViewModel() {
    enum class Step { PHONE, OTP, PROFILE_SETUP, LOCATION_ACCESS }

    /** New accounts continue to the location-access screen after profile setup. */
    fun goToLocationStep() { _step.value = Step.LOCATION_ACCESS }

    init {
        if (languageFlow != null) {
            viewModelScope.launch {
                languageFlow.collect { auth.language = it }
            }
        }
    }

    private val _phone = MutableStateFlow("")
    val phone: StateFlow<String> = _phone.asStateFlow()
    fun setPhone(value: String) { _phone.value = value }

    private val _otpCode = MutableStateFlow("")
    val otpCode: StateFlow<String> = _otpCode.asStateFlow()
    /** The OTP is a 4-digit code (board: 4 boxes, demo code 1234). */
    fun setOtpCode(value: String) { _otpCode.value = value.filter { it.isDigit() }.take(4) }

    private val _fullName = MutableStateFlow("")
    val fullName: StateFlow<String> = _fullName.asStateFlow()
    fun setFullName(value: String) { _fullName.value = value }

    /** Optional email from the signup form (board Row 1: Email (optional)). */
    private val _email = MutableStateFlow("")
    val email: StateFlow<String> = _email.asStateFlow()
    fun setEmail(value: String) { _email.value = value }

    private val _step = MutableStateFlow(Step.PHONE)
    val step: StateFlow<Step> = _step.asStateFlow()

    /**
     * Back to phone entry (wrong number typed, or the code expired): clears
     * the typed code and any OTP error so the user can start over. Without
     * this the OTP screen was a dead end — system-back exits the app
     * because AUTH_PHONE is the NavHost start destination.
     */
    fun backToPhone() {
        _otpCode.value = ""
        _errorMessage.value = null
        _step.value = Step.PHONE
    }

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    val canRequestOtp: Boolean get() = _phone.value.isNotBlank()

    fun requestOtp(onSent: () -> Unit) {
        viewModelScope.launch {
            _isLoading.value = true
            auth.phone = _phone.value
            try {
                if (auth.requestOtp()) {
                    _step.value = Step.OTP
                    onSent()
                } else {
                    _errorMessage.value = (auth.state.value as? AuthService.State.Error)?.message
                }
            } finally {
                _isLoading.value = false
            }
        }
    }

    fun verifyOtp(onSignedIn: (User) -> Unit) {
        viewModelScope.launch {
            _isLoading.value = true
            auth.otpCode = _otpCode.value
            auth.email = _email.value
            try {
                val user = auth.verifyOtp()
                if (user != null) {
                    // New accounts still carry the server placeholder name:
                    // route to profile setup INSTEAD of signing in — the old
                    // code called onSignedIn unconditionally, which navigated
                    // away and made profile setup unreachable.
                    if (auth.needsProfileSetup(user)) {
                        auth.fullName = ""
                        _step.value = Step.PROFILE_SETUP
                    } else {
                        onSignedIn(user)
                    }
                } else {
                    _errorMessage.value = (auth.state.value as? AuthService.State.Error)?.message
                        ?: "Invalid code. Try again."
                }
            } finally {
                _isLoading.value = false
            }
        }
    }

    fun completeProfile(onSignedIn: (User) -> Unit) {
        viewModelScope.launch {
            _isLoading.value = true
            auth.fullName = _fullName.value
            auth.email = _email.value
            try {
                val user = auth.completeProfile()
                if (user != null) onSignedIn(user)
                else _errorMessage.value = (auth.state.value as? AuthService.State.Error)?.message
            } finally {
                _isLoading.value = false
            }
        }
    }

    fun setRole(role: dz.kherja.app.data.model.UserRole) {
        auth.role = role
    }
}
