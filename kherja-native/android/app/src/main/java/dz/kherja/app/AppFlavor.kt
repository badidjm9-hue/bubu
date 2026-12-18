package dz.kherja.app

import android.content.Context
import androidx.compose.runtime.mutableStateOf
import dz.kherja.app.data.model.UserRole

/**
 * One BUBU app with two sides of the same account: PASSENGER and DRIVER (the old split into two apps is gone).
 * The current side is a runtime choice, remembered on the phone and observable from Compose. A signed-in driver account opens on the
 * side it last used (driver by default); everyone else opens as a passenger. The switch button in the app changes it.
 */
object AppFlavor {
    /** Informational build constant kept from the two-app days (always "passenger": the unified app uses the passenger application id). */
    const val ROLE: String = BuildConfig.APP_ROLE
    const val OTHER_APP_ID: String = BuildConfig.OTHER_APP_ID

    private const val PREFS = "bubu_prefs"
    private const val KEY_DRIVER_MODE = "app_mode_driver"

    private val driverModeState = mutableStateOf(false)

    /** True while the app shows the driver side. Reading it inside a composable recomposes when the side changes. */
    val driverMode: Boolean get() = driverModeState.value

    /** Same value under the old name, so existing call sites keep working. */
    val IS_DRIVER_APP: Boolean get() = driverMode

    /** Value of the informational `X-Bubu-App` request header (CONTRACTS_V2 §5): the side the user is on. */
    val HEADER_VALUE: String get() = if (driverMode) "driver" else "passenger"

    /** Reads the remembered side once at start-up. */
    fun load(context: Context) {
        driverModeState.value = runCatching { context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_DRIVER_MODE, false) }.getOrDefault(false)
    }

    /** Switches the side and remembers it. */
    fun setDriverMode(context: Context, driver: Boolean) {
        driverModeState.value = driver
        runCatching { context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_DRIVER_MODE, driver).apply() }
    }

    /** Both sides live in the one app, so every signed-in account belongs here. */
    @Suppress("UNUSED_PARAMETER")
    fun accepts(role: UserRole): Boolean = true

    /** True when the account already has a driver profile (registration turns a rider into a driver). */
    fun hasDriverProfile(role: UserRole): Boolean = role == UserRole.DRIVER

    /**
     * The side to open on after sign-in or session restore: a driver account opens on the side it last used,
     * a rider account has only the passenger side. Updates and remembers the side, returns it.
     */
    fun sideAfterSignIn(context: Context, role: UserRole): Boolean {
        val driver = hasDriverProfile(role) && driverMode
        // First sign-in of a driver account on this phone (nothing remembered yet) opens on the driver side.
        val remembered = runCatching { context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).contains(KEY_DRIVER_MODE) }.getOrDefault(false)
        val target = if (!hasDriverProfile(role)) false else if (remembered) driver else true
        setDriverMode(context, target)
        return target
    }
}
