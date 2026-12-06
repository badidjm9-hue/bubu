package dz.kherja.app.i18n

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.android.resources.LayoutDirection
import dz.kherja.app.data.model.Language
import dz.kherja.app.ui.glass.BubuTheme
import dz.kherja.app.ui.screens.passenger.glass.LoginActions
import dz.kherja.app.ui.screens.passenger.glass.LoginContent
import dz.kherja.app.ui.screens.passenger.glass.LoginUiState
import dz.kherja.app.ui.screens.passenger.glass.SettingsActions
import dz.kherja.app.ui.screens.passenger.glass.SettingsContent
import dz.kherja.app.ui.screens.passenger.glass.SettingsUiState
import dz.kherja.app.ui.screens.shared.BubuIntroPages
import dz.kherja.app.ui.screens.shared.BubuLanguageChooser
import org.junit.Rule
import org.junit.Test

/**
 * Key screens in each language (strings from res/values{,-fr,-ar}; Arabic = RTL + Cairo). The chooser has the matching
 * language selected, as it is right after the user taps that card (the app re-renders in it).
 */
abstract class LocaleShots(private val locale: String, private val language: Language, private val rtl: Boolean) {
    @get:Rule
    val paparazzi = Paparazzi(
        deviceConfig = DeviceConfig.PIXEL_5.copy(locale = locale, layoutDirection = if (rtl) LayoutDirection.RTL else LayoutDirection.LTR),
        theme = "android:Theme.Material.Light.NoActionBar"
    )

    private fun snap(name: String, content: @Composable () -> Unit) = paparazzi.snapshot(name) {
        CompositionLocalProvider(LocalLayoutDirection provides if (rtl) androidx.compose.ui.unit.LayoutDirection.Rtl else androidx.compose.ui.unit.LayoutDirection.Ltr) { androidx.compose.runtime.CompositionLocalProvider(dz.kherja.app.ui.screens.passenger.glass.LocalEnterFrame provides 2_000L) { BubuTheme { content() } } }
    }

    @Test fun chooser() = snap("chooser_$locale") { BubuLanguageChooser(selected = language, onSelect = {}, onContinue = {}, frame = 2000) }

    @Test fun introPages() {
        for (p in 0..2) snap("intro_${locale}_p${p + 1}") { BubuIntroPages(page = p, onPage = {}, onSkip = {}, onNext = {}, frame = 450) }
    }

    @Test fun consent() { snap("consent_$locale") { dz.kherja.app.ui.screens.shared.BubuConsentScreen({}, initialChecked = true) }; snap("consent_policy_$locale") { dz.kherja.app.ui.screens.shared.BubuConsentScreen({}, showPolicy = true) } }

    @Test fun login() = snap("login_$locale") { LoginContent(LoginUiState(testerPhone = "555010001"), LoginActions()) }

    @Test fun settingsClassicSplash() = snap("settings_splash_classic_$locale") {
        SettingsContent(SettingsUiState(language.displayName, true, true, true, false, true, true, "1.1.0", 0, splashClassic = true, splashSound = true), SettingsActions())
    }

    @Test fun settings() = snap("settings_$locale") {
        SettingsContent(SettingsUiState(language.displayName, true, true, true, false, true, true, "1.1.0", 2), SettingsActions())
    }
}

class LocaleShotsEn : LocaleShots("en", Language.ENGLISH, false)
class LocaleShotsFr : LocaleShots("fr", Language.FRENCH, false)
class LocaleShotsAr : LocaleShots("ar", Language.ARABIC, true)

/** fontScale 1.3 (age-inclusive check): chooser + intro + settings must stay readable, nothing clipped. */
class LargeTextShots {
    @get:Rule
    val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5.copy(fontScale = 1.3f), theme = "android:Theme.Material.Light.NoActionBar")

    @Test fun chooser() = paparazzi.snapshot("chooser_font13") { BubuTheme { BubuLanguageChooser(Language.FRENCH, {}, {}, frame = 2000) } }
    @Test fun intro() = paparazzi.snapshot("intro_font13") { BubuTheme { BubuIntroPages(0, {}, {}, {}, frame = 450) } }
    @Test fun settings() = paparazzi.snapshot("settings_font13") { BubuTheme { SettingsContent(SettingsUiState("English", true, true, true, false, true, true, "1.1.0", 2), SettingsActions()) } }
}
