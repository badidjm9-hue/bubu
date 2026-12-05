package dz.kherja.app.i18n

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import dz.kherja.app.data.api.SettingsStore
import dz.kherja.app.data.model.Language
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Language logic: what the device asks for → which of AR / FR / EN the app uses, RTL for Arabic, and that the choice is
 * persisted (a brand-new DataStore instance on the same file — i.e. a process restart — reads the same language back).
 * Applying the locale to a live Activity (AppCompatDelegate) is NOT covered here: that needs a device/emulator.
 */
class AppLocaleTest {
    @Test fun fromTagUsesTheLanguageSubtagOnly() {
        assertEquals(Language.ARABIC, AppLocale.fromTag("ar"))
        assertEquals(Language.ARABIC, AppLocale.fromTag("ar-DZ"))
        assertEquals(Language.ARABIC, AppLocale.fromTag("AR_dz"))
        assertEquals(Language.FRENCH, AppLocale.fromTag("fr-FR"))
        assertEquals(Language.ENGLISH, AppLocale.fromTag("en_GB"))
        assertNull(AppLocale.fromTag("de-DE"))
        assertNull(AppLocale.fromTag(""))
        assertNull(AppLocale.fromTag(null))
    }

    @Test fun deviceLanguageIsUsedWhenSupported() {
        assertEquals(Language.FRENCH, AppLocale.resolve(listOf("fr-DZ")))
        assertEquals(Language.ARABIC, AppLocale.resolve(listOf("ar-DZ", "en-US")))
    }

    @Test fun firstSupportedDeviceLocaleWinsOverUnsupportedOnes() {
        assertEquals(Language.FRENCH, AppLocale.resolve(listOf("de-DE", "fr-CA", "en-US")))
    }

    @Test fun unsupportedDeviceFallsBackToEnglishTheDefaultResources() {
        assertEquals(Language.ENGLISH, AppLocale.resolve(listOf("de-DE", "ja-JP")))
        assertEquals(Language.ENGLISH, AppLocale.resolve(emptyList()))
    }

    @Test fun chooserOrderIsArabicFrenchEnglishAndOnlyArabicIsRtl() {
        assertEquals(listOf(Language.ARABIC, Language.FRENCH, Language.ENGLISH), AppLocale.supported)
        assertEquals(listOf(true, false, false), AppLocale.supported.map { AppLocale.isRtl(it) })
    }

    @Test fun everySupportedLanguageHasAMatchingLocaleTag() {
        AppLocale.supported.forEach { assertEquals(it, AppLocale.fromTag(it.localeTag)) }
    }

    private fun newStore(file: File, scope: CoroutineScope) = SettingsStore(PreferenceDataStoreFactory.create(scope = scope) { file })

    @Test fun languageChoiceSurvivesARestart() = runBlocking {
        val file = File.createTempFile("bubu_settings", ".preferences_pb").also { it.delete(); it.deleteOnExit() }
        val s1 = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val first = newStore(file, s1)
        assertNull("nothing chosen yet → the device decides", first.loadLanguageCode())
        assertEquals("unset falls back to the app fallback, never a hard-coded Arabic", AppLocale.fallback, first.loadLanguage())
        for (lang in AppLocale.supported) {
            first.saveLanguage(lang)
            assertEquals(lang.code, first.loadLanguageCode())
        }
        first.saveLanguage(Language.FRENCH)
        s1.coroutineContext[Job]!!.cancelAndJoin() // process death (scope fully released)
        val s2 = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val second = newStore(file, s2)
        assertEquals(Language.FRENCH, second.loadLanguage())
        assertEquals("fr", second.loadLanguageCode())
        s2.cancel()
    }

    @Test fun unknownStoredCodeIsIgnored() {
        assertFalse(AppLocale.fromTag("xx") != null)
        assertTrue(AppLocale.fromTag("fr") != null)
    }
}
