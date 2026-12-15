package dz.kherja.app.ui.screens.driver.stage

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import dz.kherja.app.R
import dz.kherja.app.data.model.*
import dz.kherja.app.ui.navigation.Routes
import dz.kherja.app.ui.screens.driver.glass.EnsureDriverWork
import dz.kherja.app.ui.viewmodel.DriverViewModel
import dz.kherja.app.ui.viewmodel.VehicleWizardViewModel
import kotlinx.coroutines.launch

/** Pure rules of "Vérifier les informations" (unit-tested). */
object WizardReview {
    /** [docs] maps a document type to its server status ("pending" | "approved" | "rejected") or nothing when not uploaded. */
    fun rows(infoOk: Boolean, vehiclePhoto: Boolean, criminalPhoto: Boolean, criminalSkipped: Boolean, docs: Map<DocumentType, Pair<String, String?>>, moto: Boolean, required: List<DocumentType>): List<ReviewRow> = buildList {
        add(ReviewRow("info", R.string.dp_rv_info, if (infoOk) ReviewStatus.OK else ReviewStatus.FIX, page = WizardPage.INFO))
        add(ReviewRow("vphoto", R.string.dp_rv_vphoto, if (vehiclePhoto) ReviewStatus.OK else ReviewStatus.MISSING, page = WizardPage.VEHICLE_PHOTO))
        required.forEach { t ->
            val d = docs[t]
            val st = when (d?.first) { null -> ReviewStatus.MISSING; "rejected" -> ReviewStatus.FIX; else -> ReviewStatus.OK }
            val title = when (t) {
                DocumentType.VEHICLE_REGISTRATION -> R.string.dp_rv_cert; DocumentType.NATIONAL_ID -> R.string.dp_rv_id
                DocumentType.DRIVING_LICENCE -> R.string.dp_rv_licence; DocumentType.INSURANCE -> R.string.dp_rv_insurance; DocumentType.PROFILE_PHOTO -> R.string.dp_rv_selfie
            }
            add(ReviewRow(t.name, title, st, detail = d?.second, page = if (t == DocumentType.VEHICLE_REGISTRATION) WizardPage.CERT_PHOTO else null))
        }
        add(ReviewRow("criminal", R.string.dp_rv_criminal, if (criminalPhoto) ReviewStatus.OK else ReviewStatus.OPTIONAL, page = WizardPage.CRIMINAL, required = false))
    }

    fun sendEnabled(rows: List<ReviewRow>) = rows.filter { it.required }.all { it.status == ReviewStatus.OK }
}

private fun decode(context: android.content.Context, uri: Uri): Bitmap? = try {
    val o = BitmapFactory.Options().apply { inSampleSize = 4 }
    context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, o) }
} catch (_: Exception) { null }

/**
 * Wiring of the wizard. Server calls: POST /drivers/register (page 4), POST /drivers/documents (registration certificate photo, and the other required
 * documents through the existing documents screen), GET /drivers/documents and /drivers/approval-status (review and status pages), submit for review.
 * Local only: engine capacity, certificate type, the vehicle photo and the criminal record extract (the backend has no field for them).
 */
@Composable
fun VehicleWizardScreen(vm: DriverViewModel, navController: NavController, wvm: VehicleWizardViewModel = viewModel()) {
    EnsureDriverWork(vm)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val ws by wvm.state.collectAsState()
    val done by vm.registrationDone.collectAsState(); val regError by vm.registerError.collectAsState()
    val approval by vm.approvalStatus.collectAsState(); val reason by vm.rejectionReason.collectAsState()
    var docs by remember { mutableStateOf<List<Document>>(emptyList()) }
    var sheet by remember { mutableStateOf<WizardSheet?>(null) }; var brandQuery by remember { mutableStateOf("") }
    var sending by remember { mutableStateOf(false) }
    var target by remember { mutableStateOf(WizardPage.VEHICLE_PHOTO) }
    var vehicleBmp by remember { mutableStateOf<ImageBitmap?>(null) }; var certBmp by remember { mutableStateOf<ImageBitmap?>(null) }; var crimBmp by remember { mutableStateOf<ImageBitmap?>(null) }
    var certBusy by remember { mutableStateOf(false) }; var certFailed by remember { mutableStateOf(false) }
    val errOffline = stringResource(R.string.dp_err_offline); val errNetwork = stringResource(R.string.dp_err_network); val errFailed = stringResource(R.string.dp_register_failed)
    val moto = ws.moto == true
    val type = if (moto) VehicleType.MOTORCYCLE else VehicleType.CAR
    val currentYear = remember { java.util.Calendar.getInstance().get(java.util.Calendar.YEAR) }

    suspend fun reload() { docs = vm.listDocuments() }
    LaunchedEffect(Unit) { vm.refreshApproval(); reload() }
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val o = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) { vm.refreshApproval(); scope.launch { reload() } } }
        owner.lifecycle.addObserver(o); onDispose { owner.lifecycle.removeObserver(o) }
    }
    LaunchedEffect(done) { if (done && !ws.registered) { wvm.update { it.copy(registered = true, registering = false) }; wvm.go(WizardPage.VEHICLE_PHOTO) } }
    LaunchedEffect(regError) { if (regError != null) wvm.update { it.copy(registering = false) } }

    fun photo(bmp: Bitmap?, uri: Uri?) {
        val prev = bmp?.asImageBitmap() ?: uri?.let { decode(context, it)?.asImageBitmap() }
        when (target) {
            WizardPage.VEHICLE_PHOTO -> { vehicleBmp = prev; wvm.update { it.copy(vehiclePhoto = true) } }
            WizardPage.CRIMINAL -> { crimBmp = prev; wvm.update { it.copy(criminalPhoto = true, criminalSkipped = false) } }
            WizardPage.CERT_PHOTO -> { certBmp = prev; scope.launch { certBusy = true; certFailed = false
                val ok = if (bmp != null) vm.uploadDocumentBitmap(DocumentType.VEHICLE_REGISTRATION, bmp) else vm.uploadDocument(DocumentType.VEHICLE_REGISTRATION, uri!!)
                certBusy = false; certFailed = !ok; reload() } }
            else -> Unit
        }
    }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicturePreview()) { b -> if (b != null) photo(b, null) }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { u -> if (u != null) photo(null, u) }

    val err: String? = when (val e = regError) {
        null -> null
        DriverApiError.Offline -> errOffline; DriverApiError.Network -> errNetwork
        is DriverApiError.Http -> if (e.status == 400 && !e.message.isNullOrBlank()) e.message else errFailed
        else -> errFailed
    }
    val infoOk = VehicleWizardData.infoValid(ws.brand, ws.model, ws.colourId, ws.year, ws.plate, currentYear)
    val byType = docs.associate { it.type to (it.status to it.rejectionReason) }
    val rows = WizardReview.rows(infoOk || ws.registered, ws.vehiclePhoto, ws.criminalPhoto, ws.criminalSkipped, byType, moto, vm.requiredDocuments(type))
    val colourName = VehicleWizardData.colours.firstOrNull { it.id == ws.colourId }?.let { stringResource(it.nameRes) }
    fun slot(page: WizardPage) = when (page) {
        WizardPage.VEHICLE_PHOTO -> PhotoUi(if (ws.vehiclePhoto) PhotoState.DONE else PhotoState.EMPTY, vehicleBmp)
        WizardPage.CRIMINAL -> PhotoUi(if (ws.criminalPhoto) PhotoState.DONE else PhotoState.EMPTY, crimBmp)
        else -> PhotoUi(when { certBusy -> PhotoState.UPLOADING; certFailed -> PhotoState.ERROR; byType[DocumentType.VEHICLE_REGISTRATION] != null -> PhotoState.DONE; else -> PhotoState.EMPTY }, certBmp)
    }
    val notificationsOn = androidx.core.app.NotificationManagerCompat.from(context).areNotificationsEnabled()
    val ui = WizardUi(
        ws.page, ws.moto, ws.capacity, ws.cert, ws.brand, ws.model, ws.colourId, ws.year, ws.plate, ws.showErrors, ws.registering, err, false,
        slot(WizardPage.VEHICLE_PHOTO), slot(WizardPage.CERT_PHOTO), slot(WizardPage.CRIMINAL), rows, WizardReview.sendEnabled(rows), sending, sheet, brandQuery, currentYear,
        VerifyUi(notificationsOn, approval == DriverApprovalStatus.APPROVED, reason, docs.none { it.type == DocumentType.PROFILE_PHOTO }),
    )
    val leave = { if (!wvm.back()) { if (ws.registered) navController.navigate(Routes.DRIVER_DASHBOARD) { popUpTo(0) { inclusive = true } } else navController.popBackStack() } }
    androidx.activity.compose.BackHandler(enabled = sheet == null && ws.page != WizardPage.STATUS) { leave() }
    WizardContent(ui, WizardActions(
        onBack = leave, onClose = { if (ws.registered) navController.navigate(Routes.DRIVER_DASHBOARD) { popUpTo(0) { inclusive = true } } else navController.popBackStack() }, onHelp = { sheet = WizardSheet.HELP },
        onContinue = {
            when (ws.page) {
                WizardPage.INFO -> {
                    wvm.update { it.copy(showErrors = true) }
                    if (infoOk && !ws.registering) { vm.clearRegisterError(); wvm.update { it.copy(registering = true) }; wvm.vehicleInput()?.let { vm.register(it) } }
                }
                WizardPage.CERT_PHOTO -> wvm.next()
                else -> wvm.next()
            }
        },
        onMoto = { wvm.setMoto(it) }, onCapacity = { c -> wvm.update { it.copy(capacity = c) } }, onCert = { c -> wvm.update { it.copy(cert = c) } },
        onBrand = { b -> wvm.update { it.copy(brand = b) }; sheet = null; brandQuery = "" }, onModel = { m -> wvm.update { it.copy(model = m) } },
        onColour = { id -> wvm.update { it.copy(colourId = id, colourName = null) }; }, onYear = { y -> wvm.update { it.copy(year = y.filter { c -> c.isDigit() }.take(4)) } }, onPlate = { p -> wvm.update { it.copy(plate = p) } },
        onSheet = { s -> sheet = s; if (s == null) brandQuery = "" }, onBrandQuery = { brandQuery = it },
        onCamera = { target = ws.page; camera.launch(null) }, onGallery = { target = ws.page; gallery.launch("image/*") },
        onSkip = { wvm.update { it.copy(criminalSkipped = true) }; wvm.next() },
        onFix = { r -> if (r.page != null && r.page != WizardPage.INFO) wvm.go(r.page) else if (r.page == null) navController.navigate(Routes.DRIVER_DOCUMENTS) },
        onSend = { sending = true; vm.submitForReview(); wvm.go(WizardPage.STATUS); sending = false },
        onNotifications = { navController.navigate(Routes.DRIVER_ACCESS) }, onOptionalDocs = { navController.navigate(Routes.DRIVER_DOCUMENTS) },
        onDone = { navController.navigate(if (approval == DriverApprovalStatus.APPROVED) Routes.DRIVER_ACCESS else Routes.DRIVER_DASHBOARD) { popUpTo(0) { inclusive = true } } },
        onSupport = { navController.navigate(Routes.SUPPORT) },
    ))
    // The colour name sent to the server is the one the driver saw, in the app language (the field is free text on the server).
    LaunchedEffect(ws.colourId, colourName) { if (colourName != null && ws.colourName != colourName) wvm.update { it.copy(colourName = colourName) } }
}
