package dz.kherja.app.ui.screens.shared

import android.content.Context

/** Which intro the app plays. Aqua (vector, drawn in Compose) is the default; Classic is the original BUBU video + horn. */
enum class SplashStyle(val key: String) {
    AQUA("aqua"), CLASSIC("classic");

    companion object {
        /** Anything unknown / missing (first run, corrupt value) means the default Aqua splash. */
        fun fromKey(key: String?): SplashStyle = entries.firstOrNull { it.key == key } ?: AQUA
    }
}

sealed interface SplashPlan {
    data object Aqua : SplashPlan
    data class Classic(val withSound: Boolean) : SplashPlan
}

/** Pure decision logic (unit-tested): the Classic video only plays when it can, otherwise the Aqua splash is shown. */
object SplashChoice {
    fun plan(style: SplashStyle, reduceMotion: Boolean, videoAvailable: Boolean, soundPref: Boolean, deviceSilent: Boolean): SplashPlan =
        if (style == SplashStyle.CLASSIC && !reduceMotion && videoAvailable) SplashPlan.Classic(withSound = soundPref && !deviceSilent) else SplashPlan.Aqua
}

/** Local, synchronous preference (read before the first frame, so the intro never flips style). */
class SplashPrefs(context: Context) {
    private val sp = context.applicationContext.getSharedPreferences("bubu_splash", Context.MODE_PRIVATE)
    var style: SplashStyle
        get() = try { SplashStyle.fromKey(sp.getString(KEY_STYLE, null)) } catch (e: Exception) { SplashStyle.AQUA }
        set(v) { try { sp.edit().putString(KEY_STYLE, v.key).apply() } catch (_: Exception) { } }
    var sound: Boolean
        get() = try { sp.getBoolean(KEY_SOUND, true) } catch (e: Exception) { true }
        set(v) { try { sp.edit().putBoolean(KEY_SOUND, v).apply() } catch (_: Exception) { } }
    private companion object { const val KEY_STYLE = "style"; const val KEY_SOUND = "sound" }
}
