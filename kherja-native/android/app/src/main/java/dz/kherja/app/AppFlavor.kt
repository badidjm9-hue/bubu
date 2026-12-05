package dz.kherja.app

/**
 * Which of the two BUBU apps this build is (Gradle product flavor, see app/build.gradle.kts).
 * `passenger` = dz.bubu.passenger ("BUBU"), `driver` = dz.bubu.driver ("BUBU Driver").
 * Both share every screen, model and the API layer; only entry points differ.
 * [IS_DRIVER_APP] is a compile-time constant, so R8 strips the other role's flow.
 */
object AppFlavor {
    const val ROLE: String = BuildConfig.APP_ROLE
    const val IS_DRIVER_APP: Boolean = BuildConfig.IS_DRIVER_APP
    const val OTHER_APP_ID: String = BuildConfig.OTHER_APP_ID

    /** Value of the informational `X-Bubu-App` request header (CONTRACTS_V2 §5). */
    const val HEADER_VALUE: String = BuildConfig.APP_ROLE

    /** True when a signed-in account of [role] belongs in this app. */
    fun accepts(role: dz.kherja.app.data.model.UserRole): Boolean =
        if (IS_DRIVER_APP) role == dz.kherja.app.data.model.UserRole.DRIVER
        else role != dz.kherja.app.data.model.UserRole.DRIVER
}
