package dz.kherja.app.ui.screens.shared

import android.content.Context
import dz.kherja.app.ui.glass.BubuThemeMode

/** Which look the app uses. Fresh Pop (violet and lime, chosen 2026-12) is the default on a fresh install; Aqua (the original Aqua Splash identity) and Night (dark green) stay selectable. */
enum class ThemeStyle(val key: String) {
    AQUA("aqua"), NIGHT("night"), POP("pop");

    companion object {
        /** Anything unknown / missing (first run, corrupt value) means the default Aqua look. */
        fun fromKey(key: String?): ThemeStyle = entries.firstOrNull { it.key == key } ?: DEFAULT
        /** Default look for a fresh install (no saved choice). Night is the new design; Aqua stays selectable in Settings. */
        val DEFAULT = POP
    }
}

/** Local, synchronous preference: read before the first frame so colours never flip mid-session. */
class ThemePrefs(context: Context) {
    private val sp = context.applicationContext.getSharedPreferences("bubu_theme", Context.MODE_PRIVATE)
    var style: ThemeStyle
        get() = try { ThemeStyle.fromKey(sp.getString("style", null)) } catch (e: Exception) { ThemeStyle.DEFAULT }
        set(v) { try { sp.edit().putString("style", v.key).apply() } catch (_: Exception) { } }

    companion object {
        /** Call once, as early as possible (Application.onCreate), before any BubuColor is read. */
        fun apply(context: Context) { val s = ThemePrefs(context).style; BubuThemeMode.night = s == ThemeStyle.NIGHT; BubuThemeMode.pop = s == ThemeStyle.POP }
    }
}

/** Saves the choice and restarts the app: colours are read once per process, so a clean relaunch is the only fully consistent switch. */
object ThemeSwitch {
    fun set(context: Context, style: ThemeStyle) {
        val app = context.applicationContext
        val prefs = ThemePrefs(app)
        val target = style
        if (prefs.style == target) return
        prefs.style = target
        val launch = app.packageManager.getLaunchIntentForPackage(app.packageName)?.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK or android.content.Intent.FLAG_ACTIVITY_CLEAR_TASK)
        if (launch != null) { app.startActivity(launch); Runtime.getRuntime().exit(0) }
    }
}
