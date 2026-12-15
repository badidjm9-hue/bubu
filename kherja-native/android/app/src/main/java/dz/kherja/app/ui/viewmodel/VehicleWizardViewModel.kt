package dz.kherja.app.ui.viewmodel

import androidx.lifecycle.ViewModel
import dz.kherja.app.data.model.VehicleInput
import dz.kherja.app.data.model.VehicleType
import dz.kherja.app.ui.screens.driver.stage.CertType
import dz.kherja.app.ui.screens.driver.stage.EngineCapacity
import dz.kherja.app.ui.screens.driver.stage.VehicleWizardData
import dz.kherja.app.ui.screens.driver.stage.WizardPage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Local state of the vehicle wizard. Sent to the server: vehicle type, brand, model, colour, year, plate (POST /drivers/register) and the registration
 * certificate photo (POST /drivers/documents). Local only (the backend has no field): engine capacity, certificate type, the vehicle photo and the criminal record extract.
 */
data class WizardState(
    val page: WizardPage = WizardPage.VEHICLE,
    val moto: Boolean? = null, val capacity: EngineCapacity? = null, val cert: CertType? = null,
    val brand: String = "", val model: String = "", val colourId: String? = null, val colourName: String? = null, val year: String = "", val plate: String = "",
    val showErrors: Boolean = false, val registering: Boolean = false, val registered: Boolean = false,
    val vehiclePhoto: Boolean = false, val criminalPhoto: Boolean = false, val criminalSkipped: Boolean = false,
)

class VehicleWizardViewModel : ViewModel() {
    private val _s = MutableStateFlow(WizardState())
    val state: StateFlow<WizardState> = _s.asStateFlow()

    fun update(f: (WizardState) -> WizardState) = _s.update(f)
    fun go(p: WizardPage) = _s.update { it.copy(page = p, showErrors = false) }
    fun next() = _s.update { it.copy(page = VehicleWizardData.next(it.page, it.moto == true), showErrors = false) }
    fun back(): Boolean { val p = VehicleWizardData.previous(_s.value.page, _s.value.moto == true) ?: return false; go(p); return true }

    fun setMoto(m: Boolean) = _s.update { it.copy(moto = m, capacity = if (m) it.capacity else null, brand = if (it.moto != m) "" else it.brand) }

    fun vehicleInput(): VehicleInput? {
        val s = _s.value
        val year = s.year.toIntOrNull()
        return VehicleInput(if (s.moto == true) VehicleType.MOTORCYCLE else VehicleType.CAR, s.brand.trim(), s.model.trim(), year, s.colourName, s.plate.trim())
    }
}
