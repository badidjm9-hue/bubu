package dz.kherja.app.ui.glass

/**
 * Maps the legacy BUBU icon names used by early screens to the Material Symbols the Stitch designs use.
 * A name that is already a Material Symbol passes through unchanged.
 */
object BubuSymbolAlias {
    private val map = mapOf(
        "back" to "arrow_back", "chevron_left" to "chevron_left", "chevron_right" to "chevron_right", "plus" to "add", "minus" to "remove",
        "filter" to "tune", "filter_admin" to "tune", "trend_up" to "trending_up", "trend_down" to "trending_down", "car" to "directions_car",
        "trips" to "directions_car", "ride" to "directions_car", "rides" to "directions_car", "motorcycle" to "two_wheeler", "delivery" to "local_shipping",
        "deliveries" to "local_shipping", "food_delivery" to "restaurant", "goods_delivery" to "inventory_2", "parcel" to "inventory_2", "parcels" to "inventory_2",
        "profile" to "person", "passenger" to "person", "driver" to "badge", "map_pin" to "location_on", "pickup_location" to "my_location",
        "destination" to "location_on", "error_circle" to "error", "success_circle" to "check_circle", "wallet" to "account_balance_wallet",
        "cash" to "payments", "payment" to "payments", "earnings" to "payments", "support" to "support_agent", "history" to "history",
        "receipt" to "receipt_long", "documents" to "description", "document" to "description", "verified" to "verified", "shield" to "verified_user",
        "security" to "shield", "settings" to "settings", "language" to "translate", "camera" to "photo_camera", "upload" to "upload_file",
        "tracking" to "route", "navigation" to "navigation", "phone" to "call", "chat" to "chat", "offers" to "sell", "favorites" to "favorite",
        "online" to "radio_button_checked", "offline" to "wifi_off", "analytics" to "analytics", "dashboard" to "dashboard", "users" to "group",
        "drivers" to "local_taxi", "staff" to "badge", "permissions" to "admin_panel_settings", "finance" to "account_balance", "commission" to "sell",
        "commissions" to "sell", "settlements" to "account_balance", "pricing" to "sell", "configuration" to "settings", "audit_log" to "fact_check",
        "notifications_admin" to "notifications", "menu" to "menu", "logout" to "logout", "pin_code" to "pin", "parcel_pin" to "pin",
    )
    fun resolve(name: String): String = map[name] ?: name
}
