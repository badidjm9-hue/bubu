package dz.kherja.app.v2

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import dz.kherja.app.data.model.EmergencyContact
import dz.kherja.app.data.model.SosChannel
import dz.kherja.app.data.repository.PinOutcome
import dz.kherja.app.ui.glass.BubuBackground
import dz.kherja.app.ui.glass.BubuTheme
import dz.kherja.app.ui.glass.BubuType
import dz.kherja.app.ui.glass.Text
import dz.kherja.app.ui.screens.driver.glass.DriverPinActions
import dz.kherja.app.ui.screens.driver.glass.DriverPinContent
import dz.kherja.app.ui.screens.driver.glass.DriverPinUi
import dz.kherja.app.ui.screens.driver.glass.PinProblem
import dz.kherja.app.ui.screens.driver.glass.RequestKind
import dz.kherja.app.ui.screens.passenger.glass.ParcelPinActions
import dz.kherja.app.ui.screens.passenger.glass.ParcelPinContent
import dz.kherja.app.ui.screens.passenger.glass.ParcelPinUiState
import dz.kherja.app.ui.screens.safety.*
import org.junit.Rule
import org.junit.Test

/**
 * v1.1 evidence: split-app screens + launcher icons, 6-digit PIN (sender + driver, online/offline/sync states),
 * SOS flow and emergency contacts. Fixture names/numbers are test data only (never shipped).
 */
class V2ScreenshotTest {
    @get:Rule
    val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5.copy(screenHeight = 2600), theme = "android:Theme.Material.Light.NoActionBar")
    private fun snap(name: String, content: @Composable () -> Unit) = paparazzi.snapshot(name) { BubuTheme { content() } }

    // ------------------------------------------------------------------ split apps
    @Test fun splitApps() {
        snap("v2_wrong_app_driver_account_in_passenger") { WrongAppContent(driverAccount = true, onOpenOtherApp = {}, onSignOut = {}) }
        snap("v2_wrong_app_rider_account_in_driver") { WrongAppContent(driverAccount = false, onOpenOtherApp = {}, onSignOut = {}) }
        snap("v2_launcher_icons") {
            BubuBackground {
                Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(24.dp)) {
                    Text("Adaptive icon (squircle mask) — BUBU · BUBU Driver", style = BubuType.label)
                    Row(horizontalArrangement = Arrangement.spacedBy(32.dp)) { AppMark(false, 160.dp); AppMark(true, 160.dp) }
                    Text("Round mask", style = BubuType.label)
                    Row(horizontalArrangement = Arrangement.spacedBy(32.dp)) {
                        Box(Modifier.clip(CircleShape)) { AppMark(false, 120.dp) }; Box(Modifier.clip(CircleShape)) { AppMark(true, 120.dp) }
                    }
                    Text("Launcher size (48 dp)", style = BubuType.label)
                    Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) { AppMark(false, 48.dp); AppMark(true, 48.dp) }
                }
            }
        }
    }

    // ------------------------------------------------------------------ 6-digit PIN
    @Test fun pinSender() {
        val st = ParcelPinUiState("004512", title = "Parcel #PR0832", subtitle = "El Biar • 480 DZD", pinLength = 6)
        snap("v2_p45_pin_6_digit") { ParcelPinContent(st, ParcelPinActions()) }
        snap("v2_p45_pin_legacy_4") { ParcelPinContent(st.copy(pin = "4829", pinLength = 4), ParcelPinActions()) }
        snap("v2_p45_pin_loading") { ParcelPinContent(st.copy(pin = null, pinLoading = true), ParcelPinActions()) }
        snap("v2_p45_pin_unavailable") { ParcelPinContent(st.copy(pin = null), ParcelPinActions()) }
        snap("v2_pin_card_only") { Box(Modifier.background(Color(0xFFF5FAFD)).padding(16.dp)) { DeliveryPinCard(DeliveryPinCardState("731905", title = "Parcel #PR0832", subtitle = "El Biar • 480 DZD"), {}, {}, {}) } }
    }

    @Test fun pinDriver() {
        fun ui(pin: String, problem: PinProblem = PinProblem.NONE, offline: Boolean = false, off: PinOutcome? = null, len: Int = 6) =
            DriverPinUi(RequestKind.PARCEL, "PR0832", "Amine K.", "El Biar", pin, problem, null, false, offline, len, off)
        snap("v2_d49_pin6_empty") { DriverPinContent(ui(""), DriverPinActions()) }
        snap("v2_d49_pin6_filled") { DriverPinContent(ui("731905"), DriverPinActions()) }
        snap("v2_d49_pin6_wrong") { DriverPinContent(ui("731900", PinProblem.WRONG), DriverPinActions()) }
        snap("v2_d49_pin6_locked") { DriverPinContent(ui("731900", PinProblem.LOCKED), DriverPinActions()) }
        snap("v2_d49_pin6_expired") { DriverPinContent(ui("731905", PinProblem.EXPIRED), DriverPinActions()) }
        snap("v2_d49_pin6_already_delivered") { DriverPinContent(ui("731905", PinProblem.ALREADY_DELIVERED), DriverPinActions()) }
        snap("v2_d49_pin4_legacy") { DriverPinContent(ui("4829", len = 4), DriverPinActions()) }
        snap("v2_d49_pin6_offline_entry") { DriverPinContent(ui("731905", offline = true), DriverPinActions()) }
        snap("v2_d49_pin6_offline_pending_sync") { DriverPinContent(ui("731905", offline = true, off = PinOutcome.PENDING_SYNC), DriverPinActions()) }
        snap("v2_d49_pin6_sync_verified") { DriverPinContent(ui("731905", off = PinOutcome.VERIFIED), DriverPinActions()) }
        snap("v2_d49_pin6_sync_rejected_pin") { DriverPinContent(ui("731905", off = PinOutcome.WRONG), DriverPinActions()) }
        snap("v2_d49_pin6_sync_rejected_signature") { DriverPinContent(ui("731905", off = PinOutcome.REJECTED_SIGNATURE), DriverPinActions()) }
    }

    // ------------------------------------------------------------------ SOS
    @Test fun sos() {
        val fix = SosFix(36.7521, 3.0489, 7, "2026-12-03T17:42:00Z")
        snap("v2_m07_sos_idle") { SosContent(SosUiState(eventLabel = "sos_7c21a9f0", fix = fix, contactsCount = 2), SosActions()) }
        snap("v2_m07_sos_idle_no_contacts_locating") { SosContent(SosUiState(eventLabel = "sos_7c21a9f0", locating = true), SosActions()) }
        snap("v2_m07_sos_holding_50pct") { SosContent(SosUiState(eventLabel = "sos_7c21a9f0", fix = fix, contactsCount = 2), SosActions(), holdProgressOverride = 0.5f) }
        snap("v2_m07_sos_sending") { SosContent(SosUiState(SosPhase.SENDING, "sos_7c21a9f0", fix = fix, contactsCount = 2), SosActions()) }
        snap("v2_m07_sos_sent_channels") {
            SosContent(SosUiState(SosPhase.SENT, "a1b2c3d4", fix = fix, contactsCount = 2, channels = listOf(
                SosChannel("push_contacts", "sent"), SosChannel("sms_contacts", "not_configured"), SosChannel("admin_queue", "queued"))), SosActions())
        }
        snap("v2_m07_sos_offline_stored") { SosContent(SosUiState(SosPhase.OFFLINE_STORED, "sos_7c21a9f0", fix = fix, contactsCount = 2, offline = true), SosActions()) }
        snap("v2_m07_sos_offline_sms_opened") { SosContent(SosUiState(SosPhase.OFFLINE_STORED, "sos_7c21a9f0", fix = fix, contactsCount = 2, offline = true, smsOpened = true), SosActions()) }
        snap("v2_m07_sos_failed") { SosContent(SosUiState(SosPhase.FAILED, "sos_7c21a9f0", fix = null, contactsCount = 1), SosActions()) }
        snap("v2_m07_sos_cancelled") { SosContent(SosUiState(SosPhase.CANCELLED, "a1b2c3d4", fix = fix, contactsCount = 2, channels = listOf(SosChannel("admin_queue", "queued"))), SosActions()) }
        snap("v2_sos_chip") { Box(Modifier.padding(16.dp)) { SosChip({}) } }
    }

    @Test fun emergencyContacts() {
        val list = listOf(EmergencyContact("1", "Nadia M.", "+213 555 014 892", "Sister"), EmergencyContact("2", "Karim B.", "+213 555 019 334", "Friend"))
        snap("v2_m08_contacts_list") { EmergencyContactsContent(EmergencyContactsUiState(contacts = list), EmergencyContactsActions()) }
        snap("v2_m08_contacts_empty") { EmergencyContactsContent(EmergencyContactsUiState(), EmergencyContactsActions()) }
        snap("v2_m08_contacts_loading") { EmergencyContactsContent(EmergencyContactsUiState(loading = true), EmergencyContactsActions()) }
        snap("v2_m08_contacts_offline_cached") { EmergencyContactsContent(EmergencyContactsUiState(contacts = list, offlineCached = true), EmergencyContactsActions()) }
        snap("v2_m08_contacts_full") { EmergencyContactsContent(EmergencyContactsUiState(contacts = (1..5).map { EmergencyContact("$it", "Contact $it", "+213 555 000 00$it") }), EmergencyContactsActions()) }
        snap("v2_m08_add_form_errors") { Box(Modifier.background(Color.White).padding(16.dp)) { AddContactForm(EmergencyContactsUiState(name = "N", phone = "12", showErrors = true), EmergencyContactsActions()) } }
    }
}
