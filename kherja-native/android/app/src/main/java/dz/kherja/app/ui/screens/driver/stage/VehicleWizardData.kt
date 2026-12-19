package dz.kherja.app.ui.screens.driver.stage

import androidx.compose.ui.graphics.Color
import dz.kherja.app.R
import java.text.Normalizer

// Static app data and pure rules of the vehicle registration wizard (DRIVER_PAGES_V3.md section 1). Unit-tested in VehicleWizardLogicTest.

enum class WizardPage { VEHICLE, CAPACITY, CERT, INFO, VEHICLE_PHOTO, CERT_PHOTO, CRIMINAL, REVIEW, STATUS }

/** Moto engine capacity. Kept in the wizard only: the backend vehicle has no such field. */
enum class EngineCapacity { UNDER_125, OVER_125 }

/** Registration certificate type. Kept in the wizard only: the backend vehicle has no such field. */
enum class CertType { PERMANENT, TEMPORARY }

class VehicleColour(val id: String, val nameRes: Int, val swatch: Color)

object VehicleWizardData {
    /** Review time shown on the status page. 12 h is the reference value from the owner's references; the owner still has to confirm the real figure. */
    const val VERIFY_HOURS = 12
    const val MIN_YEAR = 1980

    val colours = listOf(
        VehicleColour("beige", R.string.dp_col_beige, Color(0xFFFBE3D9)), VehicleColour("black", R.string.dp_col_black, Color(0xFF111416)),
        VehicleColour("blue", R.string.dp_col_blue, Color(0xFF5F646A)), VehicleColour("bronze", R.string.dp_col_bronze, Color(0xFFE4572E)),
        VehicleColour("brown", R.string.dp_col_brown, Color(0xFFB45309)), VehicleColour("burgundy", R.string.dp_col_burgundy, Color(0xFFC0262D)),
        VehicleColour("darkgrey", R.string.dp_col_darkgrey, Color(0xFF2B3137)), VehicleColour("gold", R.string.dp_col_gold, Color(0xFFFBE3D9)),
        VehicleColour("grey", R.string.dp_col_grey, Color(0xFF80868C)), VehicleColour("green", R.string.dp_col_green, Color(0xFF0F6E5C)),
        VehicleColour("lightblue", R.string.dp_col_lightblue, Color(0xFFA8AEB4)), VehicleColour("orange", R.string.dp_col_orange, Color(0xFFE4572E)),
        VehicleColour("pink", R.string.dp_col_pink, Color(0xFFFF6B73)), VehicleColour("violet", R.string.dp_col_violet, Color(0xFF5F646A)),
        VehicleColour("red", R.string.dp_col_red, Color(0xFFC0262D)), VehicleColour("white", R.string.dp_col_white, Color(0xFFFFFFFF)),
    )

    val carBrands = listOf(
        "Audi", "BMW", "Chery", "Chevrolet", "Citroën", "Dacia", "Daewoo", "Dongfeng", "Fiat", "Ford", "Geely", "Honda", "Hyundai", "Isuzu", "Jeep", "Kia", "Land Rover",
        "Mazda", "Mercedes-Benz", "MG", "Mitsubishi", "Nissan", "Opel", "Peugeot", "Renault", "Seat", "Škoda", "Suzuki", "Toyota", "Volkswagen", "Volvo",
    )
    val motoBrands = listOf("Bajaj", "Benelli", "Haojue", "Honda", "Kymco", "Piaggio", "Sanya", "Suzuki", "SYM", "TVS", "Vespa", "Yamaha", "Zontes")

    fun brands(moto: Boolean) = if (moto) motoBrands else carBrands

    private fun letterOf(s: String): String =
        Normalizer.normalize(s.trim().take(1), Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "").uppercase().ifEmpty { "#" }

    private fun fold(s: String) = Normalizer.normalize(s, Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "").lowercase().trim()

    /** Brands that contain [query] (accent- and case-insensitive), grouped under A-Z letter headers, in order. */
    fun grouped(list: List<String>, query: String): List<Pair<String, List<String>>> {
        val q = fold(query)
        return list.filter { q.isEmpty() || fold(it).contains(q) }.sortedBy { fold(it) }.groupBy { letterOf(it) }.toList().sortedBy { it.first }
    }

    fun yearOk(text: String, currentYear: Int): Boolean = text.length == 4 && text.toIntOrNull()?.let { it in MIN_YEAR..(currentYear + 1) } == true
    fun plateOk(text: String): Boolean = text.trim().length >= 4

    fun infoValid(brand: String, model: String, colourId: String?, year: String, plate: String, currentYear: Int) =
        brand.isNotBlank() && model.isNotBlank() && colourId != null && yearOk(year, currentYear) && plateOk(plate)

    /** The thin progress bar groups the pages in three parts: vehicle choice (1), vehicle information and photo (2), documents (3). */
    fun stepOf(page: WizardPage): Pair<Int, Int>? = when (page) {
        WizardPage.VEHICLE, WizardPage.CAPACITY, WizardPage.CERT -> 1 to 3
        WizardPage.INFO, WizardPage.VEHICLE_PHOTO -> 2 to 3
        WizardPage.CERT_PHOTO, WizardPage.CRIMINAL -> 3 to 3
        WizardPage.REVIEW, WizardPage.STATUS -> null
    }

    /** Next page in the flow; the capacity page exists for motorcycles only. */
    fun next(page: WizardPage, moto: Boolean): WizardPage = when (page) {
        WizardPage.VEHICLE -> if (moto) WizardPage.CAPACITY else WizardPage.CERT
        WizardPage.CAPACITY -> WizardPage.CERT
        WizardPage.CERT -> WizardPage.INFO
        WizardPage.INFO -> WizardPage.VEHICLE_PHOTO
        WizardPage.VEHICLE_PHOTO -> WizardPage.CERT_PHOTO
        WizardPage.CERT_PHOTO -> WizardPage.CRIMINAL
        WizardPage.CRIMINAL -> WizardPage.REVIEW
        WizardPage.REVIEW, WizardPage.STATUS -> WizardPage.STATUS
    }

    fun previous(page: WizardPage, moto: Boolean): WizardPage? = when (page) {
        WizardPage.VEHICLE -> null
        WizardPage.CAPACITY -> WizardPage.VEHICLE
        WizardPage.CERT -> if (moto) WizardPage.CAPACITY else WizardPage.VEHICLE
        WizardPage.INFO -> WizardPage.CERT
        // After registration the vehicle information is sent: going back from the photos must not edit it (the server has it), so the photos pages chain among themselves.
        WizardPage.VEHICLE_PHOTO -> null
        WizardPage.CERT_PHOTO -> WizardPage.VEHICLE_PHOTO
        WizardPage.CRIMINAL -> WizardPage.CERT_PHOTO
        WizardPage.REVIEW -> WizardPage.CRIMINAL
        WizardPage.STATUS -> null
    }
}
