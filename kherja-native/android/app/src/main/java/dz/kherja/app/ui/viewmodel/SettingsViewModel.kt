package dz.kherja.app.ui.viewmodel

import android.content.Context
import android.provider.Settings
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dz.kherja.app.data.api.SettingsStore
import dz.kherja.app.data.model.Language
import dz.kherja.app.i18n.AppLocale
import dz.kherja.app.ui.screens.shared.SplashPrefs
import dz.kherja.app.ui.screens.shared.SplashStyle
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Settings: language (AR/FR/EN), BUBU on/off + animations, notifications
 * (mirrors iOS SettingsViewModel). Reduced motion is respected via the
 * system animation scale (Settings.Global.TRANSITION_ANIMATION_SCALE == 0)
 * plus the manual BUBU-animations toggle.
 */
class SettingsViewModel(
    private val context: Context,
    private val store: SettingsStore
) : ViewModel() {
    private val _language = MutableStateFlow(AppLocale.current())
    val language: StateFlow<Language> = _language.asStateFlow()

    private val _bubuEnabled = MutableStateFlow(true)
    val bubuEnabled: StateFlow<Boolean> = _bubuEnabled.asStateFlow()

    private val _bubuAnimationsDisabled = MutableStateFlow(false)
    val bubuAnimationsDisabled: StateFlow<Boolean> = _bubuAnimationsDisabled.asStateFlow()

    private val _notificationsEnabled = MutableStateFlow(true)
    val notificationsEnabled: StateFlow<Boolean> = _notificationsEnabled.asStateFlow()

    private val _notifRides = MutableStateFlow(true)
    val notifRides: StateFlow<Boolean> = _notifRides.asStateFlow()

    private val _notifParcels = MutableStateFlow(true)
    val notifParcels: StateFlow<Boolean> = _notifParcels.asStateFlow()

    private val _notifSupport = MutableStateFlow(true)
    val notifSupport: StateFlow<Boolean> = _notifSupport.asStateFlow()

    // Splash style (Aqua default | classic BUBU video) + its sound: local prefs, read synchronously so the intro never flips.
    private val splashPrefs = SplashPrefs(context)
    private val _splashStyle = MutableStateFlow(splashPrefs.style)
    val splashStyle: StateFlow<SplashStyle> = _splashStyle.asStateFlow()
    private val _splashSound = MutableStateFlow(splashPrefs.sound)
    val splashSound: StateFlow<Boolean> = _splashSound.asStateFlow()
    fun setSplashStyle(style: SplashStyle) { splashPrefs.style = style; _splashStyle.value = style }
    fun setSplashSound(on: Boolean) { splashPrefs.sound = on; _splashSound.value = on }

    val animationsAllowed: Boolean
        get() = !_bubuAnimationsDisabled.value && !systemReduceMotionOn

    val systemReduceMotionOn: Boolean
        get() = try {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.TRANSITION_ANIMATION_SCALE, 1f
            ) == 0f
        } catch (e: Exception) {
            false
        }

    init {
        viewModelScope.launch {
            _bubuEnabled.value = store.loadBubuEnabled()
            _bubuAnimationsDisabled.value = !store.loadBubuAnimationsEnabled()
            _notificationsEnabled.value = store.loadNotificationsEnabled()
            _notifRides.value = store.loadNotifRides()
            _notifParcels.value = store.loadNotifParcels()
            _notifSupport.value = store.loadNotifSupport()
        }
    }

    /**
     * Choose the app language. Applies it app-wide IMMEDIATELY (AppLocale → AppCompatDelegate.setApplicationLocales:
     * the activity is re-created with the new strings / fonts / layout direction) and persists it (AppCompat's own store
     * for the UI, DataStore for the API language header).
     */
    fun setLanguage(language: Language) {
        _language.value = language
        viewModelScope.launch { store.saveLanguage(language) }
        AppLocale.apply(language)
    }

    fun setBubuEnabled(enabled: Boolean) {
        _bubuEnabled.value = enabled
        viewModelScope.launch { store.saveBubuEnabled(enabled) }
    }

    fun setBubuAnimationsEnabled(enabled: Boolean) {
        _bubuAnimationsDisabled.value = !enabled
        viewModelScope.launch { store.saveBubuAnimationsEnabled(enabled) }
    }

    fun setNotificationsEnabled(enabled: Boolean) {
        _notificationsEnabled.value = enabled
        viewModelScope.launch { store.saveNotificationsEnabled(enabled) }
    }

    fun setNotifRides(enabled: Boolean) {
        _notifRides.value = enabled
        viewModelScope.launch { store.saveNotifRides(enabled) }
    }

    fun setNotifParcels(enabled: Boolean) {
        _notifParcels.value = enabled
        viewModelScope.launch { store.saveNotifParcels(enabled) }
    }

    fun setNotifSupport(enabled: Boolean) {
        _notifSupport.value = enabled
        viewModelScope.launch { store.saveNotifSupport(enabled) }
    }
}
