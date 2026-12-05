package dz.kherja.app.i18n

import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import dz.kherja.app.data.model.Language
import java.util.Locale

/**
 * The ONE place that knows how the in-app language is chosen, applied and read.
 *
 * - Source of truth at runtime: AppCompat's per-app locale (`AppCompatDelegate.setApplicationLocales`), which the
 *   platform (API 33+) or AppCompat's AppLocalesMetadataHolderService (API 26-32, see AndroidManifest) persists and
 *   applies BEFORE the first frame — so there is no flash of the wrong language on start.
 * - [SettingsStore] keeps a copy of the choice (DataStore) for the backend `Accept-Language` / support language and as a
 *   migration source for installs that chose a language before per-app locales existed ([bootstrapFromSaved]).
 * - Applying a language re-creates MainActivity (locale/layoutDirection are not in configChanges), so strings, fonts
 *   (IBM Plex Sans Arabic), layout direction (RTL for Arabic) and mirrored icons all switch together, app-wide, at once.
 *
 * Pure helpers ([resolve], [fromTag]) have no Android dependency and are unit-tested (AppLocaleTest).
 */
object AppLocale {
    /** Languages the app ships strings for. Order = the order of the chooser (Algeria: Arabic, French, English). */
    val supported: List<Language> = listOf(Language.ARABIC, Language.FRENCH, Language.ENGLISH)

    /** Fallback when neither the user nor the device offers a supported language: English = the default `values/` set. */
    val fallback: Language = Language.ENGLISH

    /** BCP-47 tag / "fr_DZ" / "ar-DZ" → [Language], or null when unsupported. Only the language subtag matters. */
    fun fromTag(tag: String?): Language? {
        val lang = tag?.trim()?.replace('_', '-')?.substringBefore('-')?.lowercase(Locale.ROOT).orEmpty()
        return supported.firstOrNull { it.code == lang }
    }

    /** First device-preferred locale (in order) that the app supports, else [fallback]. */
    fun resolve(deviceTags: List<String>): Language = deviceTags.firstNotNullOfOrNull(::fromTag) ?: fallback

    /** Layout direction the chosen language implies (Arabic = RTL). */
    fun isRtl(language: Language): Boolean = language.isRtl

    /** The language the UI is actually shown in right now (app locale when set, else the best device match). */
    fun current(): Language {
        val app = AppCompatDelegate.getApplicationLocales()
        val tags = if (!app.isEmpty) listOf(app.toLanguageTags()) else deviceTags()
        return resolve(tags)
    }

    /** True once a per-app locale has been set (the user — or the migration — picked a language). */
    fun isExplicit(): Boolean = !AppCompatDelegate.getApplicationLocales().isEmpty

    /** Apply [language] app-wide, right now. No-op when it is already the active per-app language. */
    fun apply(language: Language) {
        val active = AppCompatDelegate.getApplicationLocales()
        if (!active.isEmpty && fromTag(active.toLanguageTags()) == language) return
        AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(language.code))
    }

    /**
     * Installs that stored a language in DataStore (older builds) but have no per-app locale yet: apply the stored one
     * once. [saved] = the stored language code or null. Returns true when a locale was applied.
     */
    fun bootstrapFromSaved(saved: String?): Boolean {
        if (isExplicit()) return false
        val lang = fromTag(saved) ?: return false
        apply(lang)
        return true
    }

    private fun deviceTags(): List<String> {
        val list = LocaleListCompat.getAdjustedDefault()
        return (0 until list.size()).mapNotNull { list.get(it)?.toLanguageTag() }
    }
}
