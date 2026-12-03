package dz.kherja.app.ui.screens.driver.glass

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.navigation.NavController
import dz.kherja.app.R
import dz.kherja.app.data.model.*
import dz.kherja.app.ui.navigation.Routes
import dz.kherja.app.ui.viewmodel.DriverViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** D02 — welcome / role (replaces the board-style DriverRoleScreen). */
@Composable
fun DriverRoleScreenGlass(vm: DriverViewModel, navController: NavController) {
    val role by vm.driverRole.collectAsState()
    DriverWelcomeContent(
        if (role == DriverViewModel.DriverRole.COURIER) DriverRoleUi.COURIER else DriverRoleUi.RIDE_DELIVERY,
        { vm.setDriverRole(if (it == DriverRoleUi.COURIER) DriverViewModel.DriverRole.COURIER else DriverViewModel.DriverRole.RIDE_DELIVERY) },
        { navController.navigate(Routes.DRIVER_REGISTER) }, { navController.popBackStack() }
    )
}

/** D03 / D10 / D11 — registration with car or motorcycle information (POST /drivers/register). */
@Composable
fun DriverRegisterScreenGlass(vm: DriverViewModel, navController: NavController) {
    val done by vm.registrationDone.collectAsState(); val role by vm.driverRole.collectAsState()
    var moto by remember { mutableStateOf(role == DriverViewModel.DriverRole.COURIER) }
    var licence by remember { mutableStateOf(vm.licenceNumber.value) }
    var make by remember { mutableStateOf("") }; var model by remember { mutableStateOf("") }; var year by remember { mutableStateOf("") }
    var color by remember { mutableStateOf("") }; var plate by remember { mutableStateOf("") }
    var show by remember { mutableStateOf(false) }; var submitting by remember { mutableStateOf(false) }; var err by remember { mutableStateOf<String?>(null) }
    val generic = stringResource(R.string.gd_err_generic)
    LaunchedEffect(done) { if (done) navController.navigate(Routes.DRIVER_DOCUMENTS) { popUpTo(Routes.DRIVER_REGISTER) { inclusive = true } } }
    LaunchedEffect(submitting) { if (submitting) { delay(15000); if (!done) { submitting = false; err = generic } } }
    DriverVehicleFormContent(
        DriverVehicleFormUi(moto, licence, make, model, year, color, plate, show, submitting, err, false, stepText = stringResource(R.string.gd_step_of, 2, 3)),
        DriverVehicleFormActions(
            onMoto = { moto = it }, onLicence = { licence = it }, onMake = { make = it }, onModel = { model = it }, onYear = { year = it.filter { c -> c.isDigit() }.take(4) },
            onColor = { color = it }, onPlate = { plate = it }, onBack = { navController.popBackStack() },
            onSubmit = {
                show = true
                if (licence.isNotBlank() && make.isNotBlank() && model.isNotBlank() && plate.isNotBlank()) {
                    err = null; submitting = true; vm.setLicenceNumber(licence)
                    vm.register(VehicleInput(if (moto) VehicleType.MOTORCYCLE else VehicleType.CAR, make, model, year.toIntOrNull(), color.ifBlank { null }, plate.ifBlank { null }))
                }
            },
        )
    )
}

private fun docTitle(t: DocumentType, moto: Boolean) = when (t) {
    DocumentType.DRIVING_LICENCE -> if (moto) R.string.gd_doc_title_licence_moto else R.string.gd_doc_title_licence
    DocumentType.VEHICLE_REGISTRATION -> if (moto) R.string.gd_doc_title_registration_moto else R.string.gd_doc_title_registration
    DocumentType.INSURANCE -> R.string.gd_doc_title_insurance
    DocumentType.NATIONAL_ID -> R.string.gd_doc_title_id
    DocumentType.PROFILE_PHOTO -> R.string.gd_doc_title_photo
}
private fun docBody(t: DocumentType, moto: Boolean) = when (t) {
    DocumentType.DRIVING_LICENCE -> if (moto) R.string.gd_doc_body_licence_moto else R.string.gd_doc_licence_body
    DocumentType.VEHICLE_REGISTRATION -> if (moto) R.string.gd_doc_body_registration_moto else R.string.gd_doc_body_registration
    DocumentType.INSURANCE -> R.string.gd_doc_body_insurance
    DocumentType.NATIONAL_ID -> R.string.gd_doc_body_id
    DocumentType.PROFILE_PHOTO -> R.string.gd_doc_body_photo
}

/** D06–D09, D12–D17 — documents hub: per-document upload + review / approved / rejected states (GET/POST /drivers/documents, approval-status). */
@Composable
fun DriverDocumentsScreenGlass(vm: DriverViewModel, navController: NavController?) {
    val scope = rememberCoroutineScope()
    val driver by vm.driver.collectAsState(); val approval by vm.approvalStatus.collectAsState(); val reason by vm.rejectionReason.collectAsState(); val submitted by vm.submittedForReview.collectAsState()
    val type = driver?.vehicle?.type ?: vm.registrationVehicleType.collectAsState().value
    val moto = type == VehicleType.MOTORCYCLE
    var docs by remember { mutableStateOf<List<Document>>(emptyList()) }; var loading by remember { mutableStateOf(true) }
    var selected by remember { mutableStateOf<DocumentType?>(null) }; var uploading by remember { mutableStateOf(false) }; var uploadFailed by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    suspend fun reload() { docs = vm.listDocuments(); loading = false }
    LaunchedEffect(Unit) { vm.refreshApproval(); reload() }
    fun upload(block: suspend () -> Boolean) { scope.launch { uploading = true; uploadFailed = false; val ok = block(); uploading = false; uploadFailed = !ok; reload() } }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicturePreview()) { bmp -> val t = selected; if (bmp != null && t != null) upload { vm.uploadDocumentBitmap(t, bmp) } }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri -> val t = selected; if (uri != null && t != null) upload { vm.uploadDocument(t, uri) } }
    val required = vm.requiredDocuments(type); val optional = vm.optionalDocuments(type)
    val t = selected
    if (t != null) {
        val d = docs.firstOrNull { it.type == t }
        val slot = when { uploading -> DocSlot.UPLOADING; uploadFailed -> DocSlot.ERROR; d?.status == "approved" -> DocSlot.APPROVED; d?.status == "rejected" -> DocSlot.REJECTED; d != null -> DocSlot.UPLOADED; else -> DocSlot.EMPTY }
        val idx = required.indexOf(t)
        DriverDocUploadContent(
            DriverDocUploadUi(docTitle(t, moto), docBody(t, moto), R.string.gd_doc_hint, slot, d?.rejectionReason, if (idx >= 0) stringResource(R.string.gd_step_of, idx + 1, required.size) else null, false, null),
            DriverDocUploadActions(onCamera = { camera.launch(null) }, onGallery = { gallery.launch("image/*") }, onContinue = { selected = null }, onBack = { selected = null })
        )
        return
    }
    val rows = (required + optional.filter { it !in required }).map { ty -> val d = docs.firstOrNull { it.type == ty }; DocRowUi(ty.name, docTitle(ty, moto), d?.status, d?.rejectionReason, ty in required) }
    DriverVerificationContent(
        DriverVerificationUi(approval, rows, reason, vm.requiredDocumentsUploaded(docs, type), submitted, loading, null, false, busy),
        DriverVerificationActions(
            onOpenDoc = { k -> selected = DocumentType.values().firstOrNull { it.name == k } },
            onSubmit = { vm.submitForReview() }, onRefresh = { scope.launch { busy = true; vm.refreshApproval(); reload(); busy = false } },
            onSupport = { navController?.navigate(Routes.SUPPORT) },
            onHome = { navController?.navigate(Routes.DRIVER_DASHBOARD) { popUpTo(Routes.DRIVER_DASHBOARD) { inclusive = true } } },
        )
    )
}
