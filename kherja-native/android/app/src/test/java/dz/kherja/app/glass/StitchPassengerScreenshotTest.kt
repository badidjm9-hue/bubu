package dz.kherja.app.glass

import androidx.compose.foundation.layout.Box
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import dz.kherja.app.data.model.VehicleType
import dz.kherja.app.glass.PassengerSamples as S
import dz.kherja.app.ui.glass.BubuBottomBar
import dz.kherja.app.ui.glass.BubuStatus
import dz.kherja.app.ui.glass.BubuTheme
import dz.kherja.app.ui.screens.passenger.glass.*
import org.junit.Rule
import org.junit.Test

/** Stitch-style passenger screens (English / LTR). Each PNG is compared by eye with design/stitch_reference/png/<id>.png. */
class StitchPassengerScreenshotTest {
    @get:Rule
    val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5, theme = "android:Theme.Material.Light.NoActionBar")

    private fun snap(name: String, content: @androidx.compose.runtime.Composable () -> Unit) = paparazzi.snapshot(name) { BubuTheme { content() } }
    private fun withBar(selected: String, content: @androidx.compose.runtime.Composable () -> Unit): @androidx.compose.runtime.Composable () -> Unit = {
        Box(Modifier) { content(); BubuBottomBar(S.nav, selected, {}, Modifier.align(Alignment.BottomCenter)) }
    }

    @Test
    fun onboarding() {
        snap("s_p01_splash") { SplashContent() }
        snap("s_p02_welcome") { WelcomeAnimationContent(0.6f) }
        snap("s_p03_intro") { IntroContent(IntroActions()) }
        snap("s_p04_onboarding_rides") { OnboardingContent(OnboardingUiState(0), OnboardingActions()) }
        snap("s_p05_onboarding_delivery") { OnboardingContent(OnboardingUiState(1), OnboardingActions()) }
        snap("s_p06_onboarding_parcels") { OnboardingContent(OnboardingUiState(2), OnboardingActions()) }
        snap("s_p07_language") { OnbLanguageContent(OnbLangState(listOf(OnbLangOption("en", "EN", "English", "Left-to-right (LTR)"), OnbLangOption("fr", "FR", "Français", "Gauche à droite (LTR)"), OnbLangOption("ar", "AR", "العربية", "من اليمين إلى اليسار (RTL)")), "en"), OnbLangActions()) }
    }

    @Test
    fun auth() {
        snap("s_p08_login") { LoginContent(LoginUiState(), LoginActions()) }
        snap("s_p08_login_error") { LoginContent(LoginUiState("12", phoneError = true, serverError = "Could not send the code"), LoginActions()) }
        snap("s_p08_login_offline") { LoginContent(LoginUiState("555123456", offline = true), LoginActions()) }
        snap("s_p09_register") { RegisterContent(RegisterUiState("Amine B.", "555123456"), RegisterActions()) }
        snap("s_p10_otp") { OtpContent(OtpUiState("+213 555 123 456", "7392", resendSeconds = 21), OtpActions()) }
        snap("s_p10_otp_error") { OtpContent(OtpUiState("+213 555 123 456", "7392", serverError = "That code is not valid"), OtpActions()) }
        snap("s_p11_profile_setup") { ProfileSetupContent(ProfileSetupUiState("Amine Boudiaf"), ProfileSetupActions()) }
        snap("s_p12_permissions") { PermissionsContent(PermissionsUiState(locationGranted = true), PermissionsActions()) }
        snap("s_p14_all_services") { AllServicesContent(AllServicesActions()) }
        snap("s_p14_business_sheet") { AllServicesContent(AllServicesActions(), showBusinessSheet = true) }
        snap("s_p52_business") { BusinessHubContent {} }
    }

    @Test
    fun delivery() {
        snap("s_p32_delivery_home") { DeliveryHomeContent(DeliveryHomeUiState(deliverTo = "Hay Hydra"), DeliveryHomeActions()) }
        snap("s_p32_delivery_home_rate") { DeliveryHomeContent(DeliveryHomeUiState(offline = true, foodPerKm = 90, deliverTo = "Hay Hydra"), DeliveryHomeActions()) }
        snap("s_p40_parcel_home") { ParcelHomeContent(ParcelHomeUiState(activeCount = 1), ParcelHomeActions()) }
        snap("s_p49_my_trips") {
            withBar("trips") { MyTripsContent(MyTripsUiState(items = listOf(
                TripListItem("1", "Hay Hydra → Grande Poste", "Driver: Yassine Benali · Toyota Corolla", "In progress", BubuStatus.Info, 950.0, "directions_car"),
                TripListItem("2", "Bab Ezzouar → Kouba", "Dec 1, 14:30 · 7.2 km", "Completed", BubuStatus.Success, 850.0, "directions_car"),
                TripListItem("3", "El Biar → Cheraga", "Nov 29, 09:15", "Cancelled", BubuStatus.Danger, 0.0, "directions_car"))), MyTripsActions()) }()
        }
        snap("s_p49_my_trips_empty") { withBar("trips") { MyTripsContent(MyTripsUiState(), MyTripsActions()) }() }
        snap("s_p49_my_trips_loading") { withBar("trips") { MyTripsContent(MyTripsUiState(loading = true), MyTripsActions()) }() }
    }

    @Test
    fun account() {
        snap("s_p55_wallet") { WalletContent(WalletUiState(items = listOf(PaymentItem("1", "Ride payment (Cash)", "Dec 1, 14:30", "850 DZD", false), PaymentItem("2", "Parcel payment", "Nov 30, 18:20", "300 DZD", false))), WalletActions()) }
        snap("s_p55_wallet_empty") { WalletContent(WalletUiState(), WalletActions()) }
        snap("s_p58_profile") { withBar("profile") { ProfileContent(ProfileUiState("Amine Boudiaf", "+213 555 123 456", 4.9, 12, 2), ProfileActions()) }() }
        snap("s_p59_edit_profile") { EditProfileContent(EditProfileUiState("Amine Boudiaf", "amine@example.com", "+213 555 123 456"), EditProfileActions()) }
        snap("s_p60_saved_places") { SavedPlacesContent(SavedPlacesUiState(items = listOf(SavedPlaceItem("1", "home", "Home", "Hay Hydra, Rue des Frères Bouadou"), SavedPlaceItem("2", "work", "Work", "Bab Ezzouar Business District"), SavedPlaceItem("3", "other", "Family", "El Biar, Place Kennedy"))), SavedPlacesActions()) }
        snap("s_p61_support") { SupportContent(SupportUiState(tickets = listOf(TicketItem("1", "Lost item in ride", "Ride", "Open", BubuStatus.Warning))), SupportActions()) }
        snap("s_p62_settings") { SettingsContent(SettingsUiState("English", true, true, true, true, true, true, "1.0.0", 1), SettingsActions()) }
        snap("s_p63_privacy_security") { PrivacySecurityContent(PrivacySecurityActions()) }
        snap("s_p64_delete_account") { DeleteAccountContent(DeleteAccountUiState("+213 555 123 456"), DeleteAccountActions()) }
        snap("s_p64_delete_account_otp") { DeleteAccountContent(DeleteAccountUiState("+213 555 123 456", codeSent = true, otp = "12"), DeleteAccountActions()) }
        snap("s_p65_legal") { LegalContent(LegalUiState(true, body = "BUBU respects your privacy.\n\nWe collect only what we need to run rides, deliveries and parcels.", updated = "2026-12-01"), LegalActions()) }
    }

    @Test
    fun rides() {
        val route = RouteSummary("Hay Hydra, Algiers", "Grande Poste, Alger Centre", 5.4, 11)
        snap("s_p20_fare_proposal") { FareProposalContent(FareProposalUiState(route, VehicleType.CAR, 850.0, 850.0, etaMinutes = 9), FareProposalActions()) }
        snap("s_p20_fare_proposal_loading") { FareProposalContent(FareProposalUiState(route, VehicleType.CAR, null, 0.0, loadingEstimate = true), FareProposalActions()) }
        snap("s_p20_fare_proposal_error") { FareProposalContent(FareProposalUiState(route, VehicleType.MOTORCYCLE, null, 0.0, error = true, offline = true), FareProposalActions()) }
        fun t(p: TripPhase, eta: Int? = 3, progress: Float = 0.4f, extra: (ActiveTripUiState) -> ActiveTripUiState = { it }) = extra(ActiveTripUiState(p, S.driver, "Hay Hydra, Algiers", "Grande Poste, Alger Centre", eta, 950.0, progress))
        snap("s_p28_completed_cash_due") { ActiveTripContent(t(TripPhase.COMPLETED, null, 1f) { it.copy(distanceKm = 5.4, durationMin = 12) }, ActiveTripActions()) }
        snap("s_p28_completed_paid") { ActiveTripContent(t(TripPhase.COMPLETED, null, 1f) { it.copy(paymentConfirmed = true, distanceKm = 5.4, durationMin = 12) }, ActiveTripActions()) }
        snap("s_p29_rating") { RideRatingContent(RatingUiState("Yassine Benali", 5, listOf("Safe Driving", "Clean Car", "On Time", "Friendly"), setOf("Safe Driving", "Clean Car", "On Time", "Friendly"), subtitle = "Renault Clio • 950 DZD"), RatingActions()) }
        snap("s_p30_receipt") { RideReceiptContent(ReceiptUiState(receiptNumber = "BU-4821", date = "Dec 2, 2026 • 15:24", pickup = "Hay Hydra, Algiers", dropoff = "Grande Poste, Alger Centre", driverName = "Yassine Benali", vehicle = "Renault Clio", fareDzd = 950.0, paymentStatusPaid = true, distanceKm = 5.4), ReceiptActions()) }
    }

    @Test
    fun offers() {
        val route = RouteSummary("Hay Hydra, Algiers", "Grande Poste, Alger Centre", 5.4, 11)
        fun o(id: String, name: String, price: Double, rating: Double, veh: String, actor: String = "driver", status: String = "pending", exp: Int? = 84) =
            OfferItem(id, price, actor == "passenger" || price != 850.0, name, rating, veh, actor, status, exp)
        val one = listOf(o("a", "Yassine Benali", 950.0, 4.9, "Renault Clio"))
        val three = listOf(
            o("a", "Yassine Benali", 950.0, 4.9, "Renault Clio"),
            o("b", "Karim Haddad", 900.0, 4.7, "Dacia Logan", actor = "passenger"),
            o("c", "Samir Messaoud", 850.0, 4.8, "Toyota Yaris", status = "pending", exp = 31),
            o("d", "Nabil Cherif", 1000.0, 4.5, "Hyundai i10", status = "expired", exp = null),
        )
        snap("s_p22_offers_one") { RideSearchContent(RideSearchUiState(SearchPhase.OFFERS, route, proposedDzd = 850.0, offers = one), RideSearchActions()) }
        snap("s_p22_offers_three") { RideSearchContent(RideSearchUiState(SearchPhase.OFFERS, route, proposedDzd = 850.0, offers = three), RideSearchActions()) }
        snap("s_p22_offers_closed_other") { RideSearchContent(RideSearchUiState(SearchPhase.OFFERS, route, proposedDzd = 850.0, offers = three.map { if (it.id == "c") it.copy(status = "accepted", expiresInSeconds = null) else it.copy(status = "closed_other", expiresInSeconds = null) }), RideSearchActions()) }
        snap("s_p22_counter_sheet") { RideSearchContent(RideSearchUiState(SearchPhase.OFFERS, route, proposedDzd = 850.0, offers = three, counterFor = three[0], counterDzd = 900.0), RideSearchActions()) }
        snap("s_p21_searching") { RideSearchContent(RideSearchUiState(SearchPhase.SEARCHING, route, proposedDzd = 850.0), RideSearchActions()) }
    }
}
