package dz.kherja.app.ui.screens.driver

import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import dz.kherja.app.R
import dz.kherja.app.data.model.Document
import dz.kherja.app.data.model.DocumentType
import dz.kherja.app.data.model.DriverApprovalStatus
import dz.kherja.app.data.model.FoodOrder
import dz.kherja.app.data.model.TripStatus
import dz.kherja.app.data.model.VehicleInput
import dz.kherja.app.data.model.VehicleType
import dz.kherja.app.ui.navigation.Routes
import dz.kherja.app.ui.shared.BubuCard
import dz.kherja.app.ui.shared.BubuDestructiveButton
import dz.kherja.app.ui.shared.BubuFeedbackBanner
import dz.kherja.app.ui.shared.BubuFeedbackKind
import dz.kherja.app.ui.shared.BubuPrimaryButton
import dz.kherja.app.ui.shared.BubuSecondaryButton
import dz.kherja.app.ui.shared.GlassCard
import dz.kherja.app.ui.shared.KherjaMap
import dz.kherja.app.ui.shared.OfflineBanner
import dz.kherja.app.ui.shared.formatDzd
import dz.kherja.app.ui.theme.BubuPebbleStars
import dz.kherja.app.ui.theme.BubuStepTrack
import dz.kherja.app.ui.theme.BubuStrokeCheck
import dz.kherja.app.ui.theme.Burgundy
import dz.kherja.app.ui.theme.DarkNavy
import dz.kherja.app.ui.theme.KherjaChip
import dz.kherja.app.ui.theme.KherjaSectionHeader
import dz.kherja.app.ui.theme.KherjaStatusPill
import dz.kherja.app.ui.theme.PremiumAmber
import dz.kherja.app.ui.theme.PremiumSuccessGreen
import dz.kherja.app.ui.theme.RoyalBlue
import dz.kherja.app.ui.theme.SecondaryGray
import dz.kherja.app.ui.theme.ScreenPadding
import dz.kherja.app.ui.theme.CardGap
import dz.kherja.app.ui.theme.premiumPageBackground
import dz.kherja.app.ui.viewmodel.DriverViewModel
import dz.kherja.app.ui.viewmodel.FoodViewModel
import dz.kherja.app.ui.viewmodel.SettingsViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Stitch driver screens (D07–D68, Dec 2026 masterplan) for Android.
 *
 * Data rules (same as the passenger phase): rider Samira; driver
 * Ahmed B. / Toyota Corolla / 4.9 / plate `12345 112 16` are the
 * *approved sample identity* — the screens below never hardcode them;
 * every name, vehicle, fare and figure comes from the signed-in driver,
 * the live request, or the server earnings summary. Fares are the real
 * agreed fares (Economy 320 / Comfort 470 / Moto 250 DZD); food fee is
 * the real order fee (flat 150 DZD); commission is 15% of the real
 * gross. Parcel/food confirmation is PIN-only — no QR/barcode scan
 * anywhere. No Business tile, no Google sign-in.
 *
 * Honesty notes (see the phase report for the full list):
 * - D07–D09 are the real document flow: uploads go to
 *   POST /drivers/documents; D09's policy number / expiry are read by
 *   the admin from the uploaded certificate — there is no endpoint that
 *   stores them separately.
 * - D51/D54/D60/D61 figures come from GET /drivers/earnings +
 *   GET /drivers/withdrawals only. There is NO commission-payment
 *   endpoint and no due-date API, so D55 shows the approved methods +
 *   instructions with an honest "not in the app yet" note and no fake
 *   Pay button, and D60 never claims a deadline or a restriction the
 *   server did not report.
 * - D38/D43 DO have real endpoints: the queue
 *   (GET /food-orders?scope=queue) lists unassigned placed orders plus
 *   the caller's assigned ones, so Accept wires to POST
 *   /food-orders/:id/accept (placed → confirmed) and "Picked Up" to
 *   PATCH /food-orders/:id/status (ready → picked_up); delivery is
 *   confirmed only with the PIN. There is no decline endpoint — a
 *   Decline button would be fake.
 */

// ---------------------------------------------------------------------------
// Shared upload buttons (camera or gallery) for one document type.
// ---------------------------------------------------------------------------

/** Camera / gallery upload for [type]; reports success via [onUploaded]. */
@Composable
private fun DocUploadButtons(
    type: DocumentType,
    vm: DriverViewModel,
    onUploaded: (Boolean) -> Unit
) {
    val scope = rememberCoroutineScope()
    val galleryPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) {
            scope.launch { onUploaded(vm.uploadDocument(type, uri)) }
        }
    }
    val cameraLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicturePreview()) { bitmap: Bitmap? ->
        if (bitmap != null) {
            scope.launch { onUploaded(vm.uploadDocumentBitmap(type, bitmap)) }
        }
    }
    Row {
        BubuSecondaryButton(
            text = stringResource(R.string.driver_documents_camera),
            onClick = { cameraLauncher.launch(null) },
            modifier = Modifier.weight(1f).padding(end = 4.dp)
        )
        BubuSecondaryButton(
            text = stringResource(R.string.driver_documents_gallery),
            onClick = { galleryPicker.launch("image/*") },
            modifier = Modifier.weight(1f).padding(start = 4.dp)
        )
    }
}

private fun docStatusColor(status: String?): androidx.compose.ui.graphics.Color = when (status?.lowercase()) {
    "approved", "verified" -> PremiumSuccessGreen
    "rejected" -> Burgundy
    "pending", "under_review" -> PremiumAmber
    else -> SecondaryGray
}

// ---------------------------------------------------------------------------
// D07 — Driver License (step 1 of 3)
// ---------------------------------------------------------------------------

/**
 * D07: front + back photos of the driving licence.
 * The backend keeps ONE licence document slot, so both photos upload
 * as DRIVING_LICENCE — the admin reviews both. Continue is enabled
 * once both sides are uploaded (or a licence already exists server-side).
 */
@Composable
fun DriverLicenceScreen(vm: DriverViewModel, navController: NavController) {
    var frontDone by remember { mutableStateOf(false) }
    var backDone by remember { mutableStateOf(false) }
    var uploadFailed by remember { mutableStateOf(false) }
    var existing by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        existing = vm.listDocuments().any { it.type == DocumentType.DRIVING_LICENCE }
    }
    val done = (frontDone && backDone) || existing
    Column(
        modifier = Modifier.fillMaxSize().premiumPageBackground().padding(ScreenPadding)
            .verticalScroll(rememberScrollState())
    ) {
        OfflineBanner()
        Text(stringResource(R.string.stitch_doc_step, 1), style = MaterialTheme.typography.labelMedium, color = SecondaryGray)
        Text(stringResource(R.string.stitch_doc_licence_title), style = MaterialTheme.typography.headlineSmall)
        Text(
            stringResource(R.string.stitch_doc_licence_sub),
            style = MaterialTheme.typography.bodyMedium, color = SecondaryGray,
            modifier = Modifier.padding(top = 4.dp)
        )
        Spacer(modifier = Modifier.height(CardGap))
        BubuStepTrack(
            currentStep = 0,
            labels = listOf(
                stringResource(R.string.stitch_doc_licence_title),
                stringResource(R.string.stitch_doc_reg_title),
                stringResource(R.string.stitch_doc_ins_title)
            )
        )
        Spacer(modifier = Modifier.height(CardGap))
        BubuCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                BubuStrokeCheck(checked = frontDone || existing, circular = true)
                Text(
                    stringResource(R.string.stitch_doc_front),
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.weight(1f).padding(start = 12.dp)
                )
            }
            Text(
                stringResource(R.string.stitch_doc_photo_hint),
                style = MaterialTheme.typography.bodySmall, color = SecondaryGray,
                modifier = Modifier.padding(top = 4.dp, bottom = 8.dp)
            )
            DocUploadButtons(type = DocumentType.DRIVING_LICENCE, vm = vm) { ok ->
                frontDone = ok
                uploadFailed = !ok
            }
        }
        Spacer(modifier = Modifier.height(CardGap))
        BubuCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                BubuStrokeCheck(checked = backDone || existing, circular = true)
                Text(
                    stringResource(R.string.stitch_doc_back),
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.weight(1f).padding(start = 12.dp)
                )
            }
            Text(
                stringResource(R.string.stitch_doc_dates_hint),
                style = MaterialTheme.typography.bodySmall, color = SecondaryGray,
                modifier = Modifier.padding(top = 4.dp, bottom = 8.dp)
            )
            DocUploadButtons(type = DocumentType.DRIVING_LICENCE, vm = vm) { ok ->
                backDone = ok
                uploadFailed = !ok
            }
        }
        if (uploadFailed) {
            Spacer(modifier = Modifier.height(8.dp))
            BubuFeedbackBanner(kind = BubuFeedbackKind.Error, message = stringResource(R.string.driver_documents_failed))
        }
        Text(
            stringResource(R.string.stitch_doc_two_photos_note),
            style = MaterialTheme.typography.bodySmall, color = SecondaryGray,
            modifier = Modifier.padding(top = 8.dp)
        )
        Spacer(modifier = Modifier.height(CardGap))
        BubuPrimaryButton(
            text = stringResource(R.string.stitch_doc_save_continue),
            onClick = { navController.navigate(Routes.DRIVER_DOC_REGISTRATION) },
            enabled = done
        )
    }
}

// ---------------------------------------------------------------------------
// D08 — Vehicle Registration / Carte Grise (step 2 of 3)
// ---------------------------------------------------------------------------

/**
 * D08: plate + make/model prefilled from the registered vehicle, saved
 * for real via PUT /drivers/me (UpdateDriverRequest.vehicle), plus the
 * Carte Grise upload (front & back, same VEHICLE_REGISTRATION slot).
 */
@Composable
fun DriverRegistrationDocScreen(vm: DriverViewModel, navController: NavController) {
    val driver by vm.driver.collectAsState()
    val scope = rememberCoroutineScope()
    var make by remember(driver?.vehicle) { mutableStateOf(driver?.vehicle?.make ?: "") }
    var model by remember(driver?.vehicle) { mutableStateOf(driver?.vehicle?.model ?: "") }
    var plate by remember(driver?.vehicle) { mutableStateOf(driver?.vehicle?.plateNumber ?: "") }
    val vehicleType by vm.registrationVehicleType.collectAsState()
    var frontDone by remember { mutableStateOf(false) }
    var backDone by remember { mutableStateOf(false) }
    var uploadFailed by remember { mutableStateOf(false) }
    var existing by remember { mutableStateOf(false) }
    var saved by remember { mutableStateOf(false) }
    var saveFailed by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        existing = vm.listDocuments().any { it.type == DocumentType.VEHICLE_REGISTRATION }
    }
    val uploaded = (frontDone && backDone) || existing
    Column(
        modifier = Modifier.fillMaxSize().premiumPageBackground().padding(ScreenPadding)
            .verticalScroll(rememberScrollState())
    ) {
        OfflineBanner()
        Text(stringResource(R.string.stitch_doc_step, 2), style = MaterialTheme.typography.labelMedium, color = SecondaryGray)
        Text(stringResource(R.string.stitch_doc_reg_title), style = MaterialTheme.typography.headlineSmall)
        Text(
            stringResource(R.string.stitch_doc_reg_sub),
            style = MaterialTheme.typography.bodyMedium, color = SecondaryGray,
            modifier = Modifier.padding(top = 4.dp)
        )
        Spacer(modifier = Modifier.height(CardGap))
        BubuStepTrack(
            currentStep = 1,
            labels = listOf(
                stringResource(R.string.stitch_doc_licence_title),
                stringResource(R.string.stitch_doc_reg_title),
                stringResource(R.string.stitch_doc_ins_title)
            )
        )
        Spacer(modifier = Modifier.height(CardGap))
        BubuCard {
            OutlinedTextField(
                value = plate, onValueChange = { plate = it },
                label = { Text(stringResource(R.string.driver_vehicle_plate)) },
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
            )
            OutlinedTextField(
                value = "$make $model".trim(), onValueChange = {
                    val parts = it.trim().split(" ", limit = 2)
                    make = parts.getOrElse(0) { "" }
                    model = parts.getOrElse(1) { "" }
                },
                label = { Text(stringResource(R.string.driver_vehicle_make)) },
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
            )
        }
        Spacer(modifier = Modifier.height(CardGap))
        BubuCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                BubuStrokeCheck(checked = frontDone || existing, circular = true)
                Text(
                    stringResource(R.string.stitch_doc_reg_upload),
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.weight(1f).padding(start = 12.dp)
                )
            }
            Text(
                stringResource(R.string.stitch_doc_reg_hint),
                style = MaterialTheme.typography.bodySmall, color = SecondaryGray,
                modifier = Modifier.padding(top = 4.dp, bottom = 8.dp)
            )
            DocUploadButtons(type = DocumentType.VEHICLE_REGISTRATION, vm = vm) { ok ->
                frontDone = ok
                uploadFailed = !ok
            }
            Spacer(modifier = Modifier.height(8.dp))
            DocUploadButtons(type = DocumentType.VEHICLE_REGISTRATION, vm = vm) { ok ->
                backDone = ok
                uploadFailed = !ok
            }
        }
        if (uploadFailed) {
            Spacer(modifier = Modifier.height(8.dp))
            BubuFeedbackBanner(kind = BubuFeedbackKind.Error, message = stringResource(R.string.driver_documents_failed))
        }
        if (saveFailed) {
            Spacer(modifier = Modifier.height(8.dp))
            BubuFeedbackBanner(kind = BubuFeedbackKind.Error, message = stringResource(R.string.driver_documents_failed))
        }
        if (saved) {
            Spacer(modifier = Modifier.height(8.dp))
            BubuFeedbackBanner(kind = BubuFeedbackKind.Success, message = stringResource(R.string.driver_documents_uploaded))
        }
        Spacer(modifier = Modifier.height(CardGap))
        BubuPrimaryButton(
            text = stringResource(R.string.stitch_doc_save_continue),
            onClick = {
                scope.launch {
                    vm.updateVehicle(
                        VehicleInput(
                            type = vehicleType,
                            make = make.ifBlank { driver?.vehicle?.make ?: "" },
                            model = model.ifBlank { driver?.vehicle?.model ?: "" },
                            year = driver?.vehicle?.year,
                            color = driver?.vehicle?.color,
                            plateNumber = plate.ifBlank { null }
                        )
                    ) { ok ->
                        saveFailed = !ok
                        saved = ok
                        if (ok) navController.navigate(Routes.DRIVER_DOC_INSURANCE)
                    }
                }
            },
            enabled = plate.isNotBlank() && make.isNotBlank() && uploaded
        )
    }
}

// ---------------------------------------------------------------------------
// D09 — Vehicle Insurance (step 3 of 3)
// ---------------------------------------------------------------------------

/**
 * D09: insurance certificate upload + policy number / expiry.
 * There is no endpoint that stores the policy number or expiry
 * separately — the admin reads them from the uploaded certificate, so
 * the fields are shown as entered and the real action is the upload
 * + "Submit Documents" (submitForReview → manual admin review).
 */
@Composable
fun DriverInsuranceScreen(vm: DriverViewModel, navController: NavController) {
    var policy by remember { mutableStateOf("") }
    var expiry by remember { mutableStateOf("") }
    var uploaded by remember { mutableStateOf(false) }
    var uploadFailed by remember { mutableStateOf(false) }
    var existing by remember { mutableStateOf(false) }
    val driver by vm.driver.collectAsState()
    LaunchedEffect(Unit) {
        existing = vm.listDocuments().any { it.type == DocumentType.INSURANCE }
    }
    val done = uploaded || existing
    Column(
        modifier = Modifier.fillMaxSize().premiumPageBackground().padding(ScreenPadding)
            .verticalScroll(rememberScrollState())
    ) {
        OfflineBanner()
        Text(stringResource(R.string.stitch_doc_step, 3), style = MaterialTheme.typography.labelMedium, color = SecondaryGray)
        Text(stringResource(R.string.stitch_doc_ins_title), style = MaterialTheme.typography.headlineSmall)
        Text(
            stringResource(R.string.stitch_doc_ins_sub),
            style = MaterialTheme.typography.bodyMedium, color = SecondaryGray,
            modifier = Modifier.padding(top = 4.dp)
        )
        Spacer(modifier = Modifier.height(CardGap))
        BubuStepTrack(
            currentStep = 2,
            labels = listOf(
                stringResource(R.string.stitch_doc_licence_title),
                stringResource(R.string.stitch_doc_reg_title),
                stringResource(R.string.stitch_doc_ins_title)
            )
        )
        Spacer(modifier = Modifier.height(CardGap))
        BubuCard {
            OutlinedTextField(
                value = policy, onValueChange = { policy = it },
                label = { Text(stringResource(R.string.stitch_doc_policy)) },
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
            )
            OutlinedTextField(
                value = expiry, onValueChange = { expiry = it },
                label = { Text(stringResource(R.string.stitch_doc_expiry)) },
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
            )
        }
        Spacer(modifier = Modifier.height(CardGap))
        BubuCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                BubuStrokeCheck(checked = done, circular = true)
                Text(
                    stringResource(R.string.stitch_doc_ins_upload),
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.weight(1f).padding(start = 12.dp)
                )
            }
            val plate = driver?.vehicle?.plateNumber
            if (!plate.isNullOrBlank()) {
                Text(
                    stringResource(R.string.stitch_doc_ins_hint) + " — $plate",
                    style = MaterialTheme.typography.bodySmall, color = SecondaryGray,
                    modifier = Modifier.padding(top = 4.dp, bottom = 8.dp)
                )
            }
            DocUploadButtons(type = DocumentType.INSURANCE, vm = vm) { ok ->
                uploaded = ok
                uploadFailed = !ok
            }
        }
        if (uploadFailed) {
            Spacer(modifier = Modifier.height(8.dp))
            BubuFeedbackBanner(kind = BubuFeedbackKind.Error, message = stringResource(R.string.driver_documents_failed))
        }
        Spacer(modifier = Modifier.height(CardGap))
        BubuPrimaryButton(
            text = stringResource(R.string.stitch_doc_submit),
            onClick = {
                vm.submitForReview()
                navController.navigate(Routes.DRIVER_PENDING)
            },
            enabled = done
        )
    }
}

// ---------------------------------------------------------------------------
// D15 — Verification Pending
// ---------------------------------------------------------------------------

/** D15: manual-review status per document + overall approval state. */
@Composable
fun DriverPendingScreen(vm: DriverViewModel, navController: NavController) {
    val approval by vm.approvalStatus.collectAsState()
    val rejectionReason by vm.rejectionReason.collectAsState()
    var documents by remember { mutableStateOf<List<Document>>(emptyList()) }
    val scope = rememberCoroutineScope()
    fun reload() {
        scope.launch {
            documents = vm.listDocuments()
            vm.refreshApproval()
        }
    }
    LaunchedEffect(Unit) { reload() }
    LazyColumn(modifier = Modifier.fillMaxSize().premiumPageBackground().padding(ScreenPadding)) {
        item {
            OfflineBanner()
            GlassCard {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                    Text(
                        stringResource(R.string.stitch_pending_title),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = DarkNavy
                    )
                    Text(
                        stringResource(R.string.stitch_pending_sub),
                        style = MaterialTheme.typography.bodyMedium,
                        color = SecondaryGray,
                        modifier = Modifier.padding(top = 8.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(CardGap))
            BubuCard {
                val rows = listOf(
                    DocumentType.DRIVING_LICENCE to R.string.driver_doc_driving_licence,
                    DocumentType.VEHICLE_REGISTRATION to R.string.driver_doc_vehicle_registration,
                    DocumentType.INSURANCE to R.string.driver_doc_insurance
                )
                rows.forEach { (type, labelRes) ->
                    val doc = documents.firstOrNull { it.type == type }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)
                    ) {
                        Text(
                            stringResource(labelRes),
                            style = MaterialTheme.typography.titleSmall,
                            modifier = Modifier.weight(1f)
                        )
                        KherjaStatusPill(
                            text = doc?.status ?: stringResource(R.string.driver_doc_missing),
                            color = docStatusColor(doc?.status)
                        )
                    }
                }
                if (approval == DriverApprovalStatus.REJECTED && !rejectionReason.isNullOrBlank()) {
                    Text(
                        rejectionReason ?: "",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Burgundy,
                        modifier = Modifier.padding(top = 8.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(CardGap))
            BubuPrimaryButton(
                text = stringResource(R.string.stitch_pending_refresh),
                onClick = { reload() }
            )
            Spacer(modifier = Modifier.height(8.dp))
            BubuSecondaryButton(
                text = stringResource(R.string.stitch_pending_contact),
                onClick = { navController.navigate(Routes.SUPPORT) }
            )
            if (approval == DriverApprovalStatus.APPROVED) {
                Spacer(modifier = Modifier.height(8.dp))
                BubuFeedbackBanner(
                    kind = BubuFeedbackKind.Success,
                    message = stringResource(R.string.driver_approval_approved)
                )
                Spacer(modifier = Modifier.height(8.dp))
                BubuPrimaryButton(
                    text = stringResource(R.string.driver_dashboard_title),
                    onClick = {
                        navController.navigate(Routes.DRIVER_DASHBOARD) {
                            popUpTo(Routes.DRIVER_PENDING) { inclusive = true }
                        }
                    }
                )
            }
        }
    }
}

// ---------------------------------------------------------------------------
// D22 — Incoming Ride Request (detail)
// ---------------------------------------------------------------------------

/**
 * D22: one incoming request in full. The proposed fare is the
 * passenger's live offer (latest pending offer, else the ride's
 * proposed fare, else the fare) — never a sample figure. The
 * countdown is the real 120 s expiry from GET /drivers/requests
 * (expires_at); the server marks the request no_driver_found when
 * it passes, and Accept disables at zero.
 */
@Composable
fun DriverRequestDetailScreen(vm: DriverViewModel, navController: NavController, requestId: String) {
    val requests by vm.requests.collectAsState()
    val offers by vm.offers.collectAsState()
    val request = requests.firstOrNull { it.id == requestId }
    val ride = request?.ride
    val scope = rememberCoroutineScope()
    // Real 120 s expiry (GET /drivers/requests exposes expires_at).
    var nowMs by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(request?.id) {
        while (true) {
            delay(1000)
            nowMs = System.currentTimeMillis()
        }
    }
    val expiresMs = remember(request?.expiresAt) {
        try {
            request?.expiresAt?.let { java.time.Instant.parse(it).toEpochMilli() }
        } catch (e: Exception) {
            null
        }
    }
    val remainingSec = expiresMs?.let { ((it - nowMs) / 1000).toInt() }
    val expired = remainingSec != null && remainingSec <= 0
    LaunchedEffect(ride?.id) {
        ride?.let { vm.loadOffers(it.id) }
    }
    Column(
        modifier = Modifier.fillMaxSize().premiumPageBackground().padding(ScreenPadding)
            .verticalScroll(rememberScrollState())
    ) {
        OfflineBanner()
        Text(stringResource(R.string.stitch_req_detail_title), style = MaterialTheme.typography.headlineSmall)
        if (request == null) {
            Text(
                stringResource(R.string.driver_requests_empty),
                color = SecondaryGray,
                modifier = Modifier.padding(top = 8.dp)
            )
            return
        }
        Text(
            stringResource(R.string.stitch_req_sent_to),
            style = MaterialTheme.typography.bodySmall, color = SecondaryGray,
            modifier = Modifier.padding(top = 4.dp)
        )
        if (remainingSec != null) {
            Text(
                if (expired) stringResource(R.string.stitch_req_expired)
                else stringResource(R.string.stitch_req_expires_in, remainingSec),
                style = MaterialTheme.typography.bodyMedium,
                color = if (expired) MaterialTheme.colorScheme.error else PremiumAmber,
                modifier = Modifier.padding(top = 4.dp)
            )
        }
        Spacer(modifier = Modifier.height(CardGap))
        if (ride != null) {
            GlassCard {
                Text(
                    "${ride.pickup.displayName} → ${ride.dropoff.displayName}",
                    style = MaterialTheme.typography.titleMedium,
                    color = DarkNavy
                )
                ride.distanceKm?.let {
                    Text(
                        stringResource(R.string.ride_distance, "%.1f".format(it)),
                        style = MaterialTheme.typography.bodySmall,
                        color = SecondaryGray,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
                ride.durationMinutes?.let {
                    Text(
                        stringResource(R.string.receipt_duration) + ": $it min",
                        style = MaterialTheme.typography.bodySmall,
                        color = SecondaryGray
                    )
                }
            }
            Spacer(modifier = Modifier.height(CardGap))
            BubuCard {
                Text(stringResource(R.string.stitch_req_passenger), style = MaterialTheme.typography.labelMedium, color = SecondaryGray)
                val riderName = ride.rider?.fullName ?: "—"
                Text(riderName, style = MaterialTheme.typography.titleMedium)
                ride.rider?.averageRating?.let {
                    Text(
                        "%.1f ★".format(it),
                        style = MaterialTheme.typography.bodySmall,
                        color = RoyalBlue,
                        modifier = Modifier.padding(top = 2.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(CardGap))
            val latestOffer = offers.filter { it.status == "pending" }.maxByOrNull { it.createdAt ?: "" }
            val proposedFare = latestOffer?.priceDzd ?: ride.proposedFare ?: ride.fareDzd
            BubuCard {
                Text(stringResource(R.string.stitch_req_proposed), style = MaterialTheme.typography.labelMedium, color = SecondaryGray)
                Text(formatDzd(proposedFare), style = MaterialTheme.typography.headlineMedium, color = RoyalBlue)
            }
            Spacer(modifier = Modifier.height(CardGap))
            Row {
                BubuDestructiveButton(
                    text = stringResource(R.string.driver_requests_decline),
                    onClick = {
                        scope.launch { vm.decline(request) }
                        navController.popBackStack()
                    },
                    modifier = Modifier.weight(1f).padding(end = 4.dp)
                )
                BubuPrimaryButton(
                    text = stringResource(R.string.stitch_req_offer_fare, proposedFare.toInt()),
                    onClick = {
                        // Accept the passenger's price as-is. Navigation
                        // happens only after the server confirms (the
                        // callback), never on a tap that failed.
                        if (latestOffer != null) {
                            vm.acceptPassengerOffer(ride.id, latestOffer.id) { ok ->
                                if (ok) {
                                    navController.navigate(Routes.DRIVER_ACTIVE_TRIP) {
                                        popUpTo(Routes.DRIVER_REQUESTS) { inclusive = false }
                                    }
                                }
                            }
                        } else {
                            vm.accept(request)
                            navController.navigate(Routes.DRIVER_ACTIVE_TRIP) {
                                popUpTo(Routes.DRIVER_REQUESTS) { inclusive = false }
                            }
                        }
                    },
                    enabled = !expired,
                    modifier = Modifier.weight(1f).padding(start = 4.dp)
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            BubuSecondaryButton(
                text = stringResource(R.string.stitch_req_propose_diff),
                onClick = { navController.navigate(Routes.DRIVER_COUNTEROFFER.replace("{rideId}", ride.id)) }
            )
        } else {
            // Parcel request detail lives on D46.
            BubuSecondaryButton(
                text = stringResource(R.string.stitch_parcel_req_title),
                onClick = { navController.navigate(Routes.DRIVER_PARCEL_DETAIL.replace("{requestId}", request.id)) }
            )
        }
    }
}

// ---------------------------------------------------------------------------
// D26 — Driver Counteroffer
// ---------------------------------------------------------------------------

/**
 * D26: counter the passenger's price. History is the real offer list
 * (GET /rides/{id}/offers); quick chips are the proposed fare and
 * +50 / +100 DZD steps — never Stitch's sample 600/700/750 figures.
 */
@Composable
fun DriverCounterofferScreen(vm: DriverViewModel, navController: NavController, rideId: String) {
    val requests by vm.requests.collectAsState()
    val offers by vm.offers.collectAsState()
    val ride = requests.firstOrNull { it.ride?.id == rideId }?.ride
    var counter by remember { mutableStateOf(0) }
    var sent by remember { mutableStateOf(false) }
    var accepted by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(rideId) { vm.loadOffers(rideId) }
    val proposedFare = offers.filter { !it.isCounterOffer }
        .maxByOrNull { it.createdAt ?: "" }?.priceDzd
        ?: ride?.proposedFare ?: ride?.fareDzd ?: 320.0
    LaunchedEffect(proposedFare) {
        if (counter == 0) counter = proposedFare.toInt()
    }
    val latestPassengerOffer = offers.filter { !it.isCounterOffer && it.status == "pending" }
        .maxByOrNull { it.createdAt ?: "" }
    Column(
        modifier = Modifier.fillMaxSize().premiumPageBackground().padding(ScreenPadding)
            .verticalScroll(rememberScrollState())
    ) {
        OfflineBanner()
        Text(stringResource(R.string.driver_counter_title), style = MaterialTheme.typography.headlineSmall)
        Spacer(modifier = Modifier.height(CardGap))
        BubuCard {
            Text(stringResource(R.string.stitch_counter_passenger_offer), style = MaterialTheme.typography.labelMedium, color = SecondaryGray)
            Text(formatDzd(proposedFare), style = MaterialTheme.typography.headlineMedium, color = RoyalBlue)
            ride?.let {
                Text(
                    "${it.pickup.displayName} → ${it.dropoff.displayName}",
                    style = MaterialTheme.typography.bodySmall,
                    color = SecondaryGray,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(CardGap))
        Text(stringResource(R.string.stitch_counter_your), style = MaterialTheme.typography.titleMedium)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
            horizontalArrangement = Arrangement.Center
        ) {
            IconButton(onClick = { counter = (counter - 50).coerceAtLeast(50) }) {
                Icon(Icons.Filled.Remove, contentDescription = null)
            }
            Text(
                formatDzd(counter.toDouble()),
                style = MaterialTheme.typography.headlineMedium,
                modifier = Modifier.padding(horizontal = 16.dp)
            )
            IconButton(onClick = { counter += 50 }) {
                Icon(Icons.Filled.Add, contentDescription = null)
            }
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(proposedFare.toInt(), proposedFare.toInt() + 50, proposedFare.toInt() + 100)
                .distinct().forEach { value ->
                    KherjaChip(
                        selected = counter == value,
                        onClick = { counter = value },
                        label = formatDzd(value.toDouble())
                    )
                }
        }
        Spacer(modifier = Modifier.height(CardGap))
        KherjaSectionHeader(stringResource(R.string.stitch_counter_history))
        if (offers.isEmpty()) {
            Text(
                stringResource(R.string.stitch_counter_awaiting),
                style = MaterialTheme.typography.bodySmall, color = SecondaryGray
            )
        } else {
            BubuCard {
                offers.sortedBy { it.createdAt ?: "" }.forEach { offer ->
                    val line = when {
                        offer.isCounterOffer -> stringResource(R.string.stitch_counter_you_proposed, offer.priceDzd.toInt())
                        else -> stringResource(R.string.stitch_counter_passenger_proposed, offer.priceDzd.toInt())
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
                    ) {
                        Text(line, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                        KherjaStatusPill(
                            text = offer.status,
                            color = when (offer.status) {
                                "accepted" -> PremiumSuccessGreen
                                "declined" -> Burgundy
                                else -> PremiumAmber
                            }
                        )
                    }
                    offer.createdAt?.let {
                        Text(it, style = MaterialTheme.typography.labelSmall, color = SecondaryGray)
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(CardGap))
        BubuPrimaryButton(
            text = stringResource(R.string.stitch_counter_send_amount, counter),
            onClick = {
                vm.counterOffer(rideId, counter.toDouble()) { sent = it }
            }
        )
        if (sent) {
            Spacer(modifier = Modifier.height(8.dp))
            BubuFeedbackBanner(kind = BubuFeedbackKind.Success, message = stringResource(R.string.stitch_counter_sent))
        }
        Spacer(modifier = Modifier.height(8.dp))
        Row {
            BubuDestructiveButton(
                text = stringResource(R.string.stitch_counter_reject),
                onClick = {
                    scope.launch {
                        requests.firstOrNull { it.ride?.id == rideId }?.let { vm.decline(it) }
                        navController.popBackStack()
                    }
                },
                modifier = Modifier.weight(1f).padding(end = 4.dp)
            )
            if (latestPassengerOffer != null) {
                BubuSecondaryButton(
                    text = stringResource(R.string.stitch_counter_accept_offer, latestPassengerOffer.priceDzd.toInt()),
                    onClick = {
                        vm.acceptPassengerOffer(rideId, latestPassengerOffer.id) { ok ->
                            accepted = ok
                            if (ok) navController.navigate(Routes.DRIVER_ACTIVE_TRIP)
                        }
                    },
                    modifier = Modifier.weight(1f).padding(start = 4.dp)
                )
            }
        }
        if (accepted) {
            Spacer(modifier = Modifier.height(8.dp))
            BubuFeedbackBanner(kind = BubuFeedbackKind.Success, message = stringResource(R.string.stitch_counter_accepted))
        }
    }
}

// ---------------------------------------------------------------------------
// D30 — Navigate to Pickup
// ---------------------------------------------------------------------------

/** Opens the pickup in the system maps app (geo: intent). */
private fun openInMaps(context: android.content.Context, ride: dz.kherja.app.data.model.RideRequest) {
    val dest = ride.pickup
    val uri = if (dest.latitude != null && dest.longitude != null) {
        Uri.parse("geo:${dest.latitude},${dest.longitude}?q=${dest.latitude},${dest.longitude}(${Uri.encode(dest.displayName)})")
    } else {
        Uri.parse("geo:0,0?q=${Uri.encode(dest.addressText)}")
    }
    context.startActivity(Intent(Intent.ACTION_VIEW, uri))
}

/**
 * D30: heading to pickup. No turn-by-turn instructions exist (no
 * navigation SDK) — the screen shows the real pickup, distance, cash
 * fare and passenger, with Call / Message (real phone when known),
 * Arrived (the next legal trip transition) and Open in Maps.
 */
@Composable
fun DriverNavigateScreen(vm: DriverViewModel, navController: NavController) {
    val context = LocalContext.current
    val trip by vm.activeTrip.collectAsState()
    val ride by vm.activeRide.collectAsState()
    val scope = rememberCoroutineScope()
    var cancelled by remember { mutableStateOf(false) }
    Column(
        modifier = Modifier.fillMaxSize().premiumPageBackground().padding(ScreenPadding)
            .verticalScroll(rememberScrollState())
    ) {
        OfflineBanner()
        Text(stringResource(R.string.stitch_nav_title), style = MaterialTheme.typography.headlineSmall)
        if (ride == null || trip == null) {
            Text(
                stringResource(R.string.driver_trip_none),
                color = SecondaryGray,
                modifier = Modifier.padding(top = 8.dp)
            )
            return
        }
        Spacer(modifier = Modifier.height(CardGap))
        Text(stringResource(R.string.stitch_nav_heading), style = MaterialTheme.typography.titleMedium)
        ride?.distanceKm?.let {
            Text(
                stringResource(R.string.ride_distance, "%.1f".format(it)),
                style = MaterialTheme.typography.bodyMedium, color = SecondaryGray,
                modifier = Modifier.padding(top = 4.dp)
            )
        }
        Spacer(modifier = Modifier.height(CardGap))
        KherjaMap(pickup = ride?.pickup, dropoff = ride?.dropoff)
        Spacer(modifier = Modifier.height(CardGap))
        BubuCard {
            Text(stringResource(R.string.stitch_nav_cash_fare), style = MaterialTheme.typography.labelMedium, color = SecondaryGray)
            Text(formatDzd(ride!!.fareDzd), style = MaterialTheme.typography.headlineMedium, color = RoyalBlue)
            Text(
                "${ride!!.pickup.displayName} → ${ride!!.dropoff.displayName}",
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(top = 4.dp)
            )
            val riderName = ride!!.rider?.fullName
            if (!riderName.isNullOrBlank()) {
                Text(riderName, style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 8.dp))
                Text(ride!!.pickup.addressText, style = MaterialTheme.typography.bodySmall, color = SecondaryGray)
            }
        }
        Spacer(modifier = Modifier.height(CardGap))
        val phone = ride!!.rider?.phone
        Row {
            BubuSecondaryButton(
                text = stringResource(R.string.stitch_nav_call),
                onClick = {
                    if (!phone.isNullOrBlank()) {
                        context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$phone")))
                    }
                },
                enabled = !phone.isNullOrBlank(),
                modifier = Modifier.weight(1f).padding(end = 4.dp)
            )
            BubuSecondaryButton(
                text = stringResource(R.string.stitch_nav_message),
                onClick = {
                    if (!phone.isNullOrBlank()) {
                        context.startActivity(Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:$phone")))
                    }
                },
                enabled = !phone.isNullOrBlank(),
                modifier = Modifier.weight(1f).padding(start = 4.dp)
            )
        }
        Spacer(modifier = Modifier.height(CardGap))
        when (trip!!.status) {
            TripStatus.MATCHED -> BubuPrimaryButton(
                text = stringResource(R.string.driver_trip_start),
                onClick = { vm.advanceTrip(TripStatus.DRIVER_EN_ROUTE) }
            )
            TripStatus.DRIVER_EN_ROUTE -> BubuPrimaryButton(
                text = stringResource(R.string.stitch_nav_arrived),
                onClick = { vm.advanceTrip(TripStatus.ARRIVED) }
            )
            else -> Text(
                trip!!.status.name,
                style = MaterialTheme.typography.bodyMedium,
                color = SecondaryGray
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        BubuSecondaryButton(
            text = stringResource(R.string.stitch_nav_open_maps),
            onClick = { ride?.let { openInMaps(context, it) } }
        )
        Spacer(modifier = Modifier.height(8.dp))
        BubuDestructiveButton(
            text = stringResource(R.string.stitch_nav_cancel),
            onClick = {
                vm.cancelActiveTrip { ok ->
                    cancelled = ok
                    if (ok) navController.navigate(Routes.DRIVER_DASHBOARD) {
                        popUpTo(Routes.DRIVER_NAVIGATE) { inclusive = true }
                    }
                }
            }
        )
        if (cancelled) {
            Spacer(modifier = Modifier.height(8.dp))
            BubuFeedbackBanner(kind = BubuFeedbackKind.Success, message = stringResource(R.string.stitch_nav_cancelled))
        }
    }
}

// ---------------------------------------------------------------------------
// D35 — Ride Completed
// ---------------------------------------------------------------------------

/**
 * D35: the just-completed trip. Gross is the real final fare,
 * commission is 15% of it (the real rate — Stitch's 12% is a sample),
 * net is gross minus commission. Rating the passenger is real
 * (POST /ratings, target_type=rider).
 */
@Composable
fun DriverRideCompletedScreen(vm: DriverViewModel, navController: NavController) {
    val completed by vm.completedTrip.collectAsState()
    var stars by remember { mutableStateOf(0) }
    var rated by remember { mutableStateOf(false) }
    Column(
        modifier = Modifier.fillMaxSize().premiumPageBackground().padding(ScreenPadding)
            .verticalScroll(rememberScrollState())
    ) {
        OfflineBanner()
        val trip = completed?.first
        val ride = completed?.second
        if (trip == null || ride == null) {
            Text(stringResource(R.string.driver_trip_none), color = SecondaryGray)
            Spacer(modifier = Modifier.height(CardGap))
            BubuPrimaryButton(
                text = stringResource(R.string.stitch_done_home),
                onClick = { navController.navigate(Routes.DRIVER_DASHBOARD) }
            )
            return
        }
        GlassCard {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                Text(
                    stringResource(R.string.stitch_done_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = DarkNavy
                )
                Text(
                    "${ride.pickup.displayName} → ${ride.dropoff.displayName}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = SecondaryGray,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(CardGap))
        val gross = trip.finalFareDzd ?: ride.fareDzd
        val commission = gross * 0.15
        val net = gross - commission
        BubuCard {
            Text(stringResource(R.string.stitch_done_collect), style = MaterialTheme.typography.titleMedium)
            Text(formatDzd(gross), style = MaterialTheme.typography.headlineMedium, color = RoyalBlue)
            Spacer(modifier = Modifier.height(8.dp))
            Row(modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.stitch_done_gross), modifier = Modifier.weight(1f))
                Text(formatDzd(gross), fontWeight = FontWeight.SemiBold)
            }
            Row(modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.stitch_done_commission), modifier = Modifier.weight(1f))
                Text("−" + formatDzd(commission), fontWeight = FontWeight.SemiBold, color = Burgundy)
            }
            Row(modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.stitch_done_net), modifier = Modifier.weight(1f))
                Text(formatDzd(net), fontWeight = FontWeight.Bold, color = PremiumSuccessGreen)
            }
        }
        Spacer(modifier = Modifier.height(CardGap))
        val riderId = ride.riderId ?: ride.rider?.id
        val riderName = ride.rider?.fullName ?: "—"
        if (riderId != null) {
            BubuCard {
                Text(
                    stringResource(R.string.stitch_done_rate, riderName),
                    style = MaterialTheme.typography.titleMedium
                )
                Text(
                    stringResource(R.string.stitch_done_rate_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = SecondaryGray,
                    modifier = Modifier.padding(vertical = 4.dp)
                )
                BubuPebbleStars(
                    stars = stars,
                    onStarsChange = { value ->
                        stars = value
                        vm.ratePassenger(riderId, value) { rated = it }
                    }
                )
                if (rated) {
                    Text(
                        stringResource(R.string.stitch_done_rated),
                        style = MaterialTheme.typography.bodySmall,
                        color = PremiumSuccessGreen,
                        modifier = Modifier.padding(top = 8.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(CardGap))
        }
        BubuPrimaryButton(
            text = stringResource(R.string.stitch_done_home),
            onClick = {
                vm.clearCompletedTrip()
                navController.navigate(Routes.DRIVER_DASHBOARD) {
                    popUpTo(Routes.DRIVER_RIDE_COMPLETED) { inclusive = true }
                }
            }
        )
    }
}

// ---------------------------------------------------------------------------
// D38 + D43 — Food Delivery Request / Active Food Delivery (detail)
// ---------------------------------------------------------------------------

/**
 * D38/D43 share one detail screen: the queue (GET /food-orders?scope=queue)
 * lists unassigned placed orders plus the caller's assigned ones.
 * Actions follow the server state machine exactly: placed → Accept
 * (POST /food-orders/:id/accept, atomic claim); ready → Picked Up
 * (PATCH /food-orders/:id/status → picked_up); picked_up → PIN
 * confirmation (POST /food-orders/{id}/confirm-delivery). While the
 * restaurant prepares the order (confirmed/preparing) there is no
 * courier action — the screen says so instead of a fake button. There
 * is no decline endpoint, so no Decline button. D38 is the
 * assigned-but-not-picked-up state, D43 the picked-up state — both
 * come from the order's real `status`.
 */
@Composable
fun FoodDeliveryDetailScreen(foodVm: FoodViewModel, navController: NavController, orderId: String) {
    val orders by foodVm.courierOrders.collectAsState()
    val error by foodVm.orderError.collectAsState()
    var pin by remember { mutableStateOf("") }
    var showPin by remember { mutableStateOf(false) }
    val context = LocalContext.current
    LaunchedEffect(Unit) { foodVm.loadCourierQueue() }
    val order: FoodOrder? = orders.firstOrNull { it.id == orderId }
    Column(
        modifier = Modifier.fillMaxSize().premiumPageBackground().padding(ScreenPadding)
            .verticalScroll(rememberScrollState())
    ) {
        OfflineBanner()
        Text(stringResource(R.string.stitch_food_detail_title), style = MaterialTheme.typography.headlineSmall)
        if (order == null) {
            Text(
                stringResource(R.string.stitch_food_not_assigned),
                color = SecondaryGray,
                modifier = Modifier.padding(top = 8.dp)
            )
            return
        }
        val delivered = order.status == "delivered"
        val status = order.status
        Spacer(modifier = Modifier.height(CardGap))
        GlassCard {
            Text(
                order.restaurant?.name ?: stringResource(R.string.stitch_food_restaurant),
                style = MaterialTheme.typography.titleMedium,
                color = DarkNavy
            )
            Text(
                order.deliveryAddress,
                style = MaterialTheme.typography.bodyMedium,
                color = SecondaryGray,
                modifier = Modifier.padding(top = 4.dp)
            )
            if (order.items.isNotEmpty()) {
                Text(
                    order.items.joinToString(", ") { "${it.quantity}x ${it.name}" },
                    style = MaterialTheme.typography.bodySmall,
                    color = SecondaryGray,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(CardGap))
        BubuCard {
            Text(stringResource(R.string.stitch_food_customer), style = MaterialTheme.typography.labelMedium, color = SecondaryGray)
            Text(order.user?.fullName ?: "—", style = MaterialTheme.typography.titleMedium)
            Spacer(modifier = Modifier.height(8.dp))
            Row(modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.stitch_food_collect, formatDzd(order.totalDzd)), modifier = Modifier.weight(1f))
            }
            Row(modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.stitch_food_fee), modifier = Modifier.weight(1f))
                Text(formatDzd(order.deliveryFeeDzd), fontWeight = FontWeight.SemiBold)
            }
            Row(modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.food_order_status, order.status), modifier = Modifier.weight(1f))
                KherjaStatusPill(
                    text = order.status,
                    color = if (delivered) PremiumSuccessGreen else PremiumAmber
                )
            }
        }
        Spacer(modifier = Modifier.height(CardGap))
        Row {
            BubuSecondaryButton(
                text = stringResource(R.string.stitch_food_navigate),
                onClick = {
                    val uri = Uri.parse("geo:0,0?q=${Uri.encode(order.deliveryAddress)}")
                    context.startActivity(Intent(Intent.ACTION_VIEW, uri))
                },
                modifier = Modifier.weight(1f).padding(end = 4.dp)
            )
            val phone = order.user?.phone
            BubuSecondaryButton(
                text = stringResource(R.string.stitch_nav_call),
                onClick = {
                    if (!phone.isNullOrBlank()) {
                        context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$phone")))
                    }
                },
                enabled = !phone.isNullOrBlank(),
                modifier = Modifier.weight(1f).padding(start = 4.dp)
            )
        }
        Spacer(modifier = Modifier.height(CardGap))
        if (delivered) {
            BubuFeedbackBanner(kind = BubuFeedbackKind.Success, message = stringResource(R.string.stitch_food_delivered))
        } else if (status == "placed") {
            // Unassigned order in the queue: claim it for real
            // (POST /food-orders/:id/accept, placed → confirmed).
            BubuPrimaryButton(
                text = stringResource(R.string.stitch_food_accept),
                onClick = { foodVm.acceptFoodOrder(order.id) }
            )
        } else if (status == "ready") {
            // Restaurant finished preparing: the courier picks the order
            // up (PATCH /food-orders/:id/status → picked_up).
            BubuPrimaryButton(
                text = stringResource(R.string.stitch_food_picked_up),
                onClick = { foodVm.advanceFoodOrderStatus(order.id, "picked_up") }
            )
        } else if (status == "picked_up" && showPin) {
            BubuCard {
                Text(stringResource(R.string.food_courier_pin_title), style = MaterialTheme.typography.titleMedium)
                Text(
                    stringResource(R.string.food_courier_pin_hint),
                    style = MaterialTheme.typography.bodySmall, color = SecondaryGray,
                    modifier = Modifier.padding(top = 4.dp, bottom = 8.dp)
                )
                OutlinedTextField(
                    value = pin,
                    onValueChange = { pin = it.filter { c -> c.isDigit() }.take(4) },
                    label = { Text(stringResource(R.string.food_courier_pin_hint)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                BubuPrimaryButton(
                    text = stringResource(R.string.stitch_food_confirm),
                    onClick = {
                        foodVm.confirmDelivery(pin, order.id)
                        showPin = false
                        pin = ""
                    },
                    enabled = pin.length == 4
                )
            }
        } else if (status == "picked_up") {
            BubuPrimaryButton(
                text = stringResource(R.string.stitch_food_confirm),
                onClick = { showPin = true }
            )
        } else if (status != "cancelled") {
            // confirmed / preparing: the restaurant is working on the
            // order; the courier waits — no button to fake.
            Text(
                stringResource(R.string.stitch_food_waiting_restaurant),
                style = MaterialTheme.typography.bodyMedium,
                color = SecondaryGray
            )
        }
        error?.let {
            Spacer(modifier = Modifier.height(8.dp))
            BubuFeedbackBanner(kind = BubuFeedbackKind.Error, message = it)
        }
    }
}

// ---------------------------------------------------------------------------
// D46 — Parcel Delivery Request (detail)
// ---------------------------------------------------------------------------

/**
 * D46: one incoming parcel request. The fee is the server's real
 * parcel price (never a per-km figure); the PIN note is real — the
 * recipient's 4-digit PIN confirms delivery on D49. Parcels are
 * assigned by the admin only (POST /parcels/:id/assign); there is no
 * driver claim endpoint, so this screen has no Accept/Decline — the
 * parcel reaches D49 only once assigned to this driver.
 */
@Composable
fun DriverParcelDetailScreen(vm: DriverViewModel, navController: NavController, requestId: String) {
    val requests by vm.requests.collectAsState()
    val request = requests.firstOrNull { it.id == requestId }
    val parcel = request?.parcel
    Column(
        modifier = Modifier.fillMaxSize().premiumPageBackground().padding(ScreenPadding)
            .verticalScroll(rememberScrollState())
    ) {
        OfflineBanner()
        Text(stringResource(R.string.stitch_parcel_req_title), style = MaterialTheme.typography.headlineSmall)
        if (parcel == null) {
            Text(
                stringResource(R.string.driver_requests_empty),
                color = SecondaryGray,
                modifier = Modifier.padding(top = 8.dp)
            )
            return
        }
        Spacer(modifier = Modifier.height(CardGap))
        GlassCard {
            Text(
                "${parcel.pickup.displayName} → ${parcel.dropoff.displayName}",
                style = MaterialTheme.typography.titleMedium,
                color = DarkNavy
            )
            Text(
                stringResource(R.string.stitch_pin_recipient, parcel.recipientName),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(top = 4.dp)
            )
        }
        Spacer(modifier = Modifier.height(CardGap))
        BubuCard {
            Row(modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.stitch_parcel_fee), modifier = Modifier.weight(1f))
                Text(formatDzd(parcel.priceDzd), fontWeight = FontWeight.Bold, color = RoyalBlue)
            }
            Text(
                "${parcel.size} · ${parcel.weightKg} kg",
                style = MaterialTheme.typography.bodySmall,
                color = SecondaryGray,
                modifier = Modifier.padding(top = 4.dp)
            )
            parcel.description?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = SecondaryGray)
            }
            Text(
                stringResource(R.string.stitch_parcel_pin_note),
                style = MaterialTheme.typography.bodySmall,
                color = PremiumAmber,
                modifier = Modifier.padding(top = 8.dp)
            )
        }
        Spacer(modifier = Modifier.height(CardGap))
        // Parcels are assigned by the admin (POST /parcels/:id/assign) —
        // there is no driver claim endpoint. The old Accept button called
        // the ride-only /drivers/requests/:id/accept, which 404s for a
        // parcel id, then navigated to the PIN screen anyway: a live lie.
        // No Accept/Decline here; the parcel appears in the driver's
        // active deliveries once the admin assigns it.
        Text(
            stringResource(R.string.stitch_parcel_admin_note),
            style = MaterialTheme.typography.bodyMedium,
            color = SecondaryGray
        )
        Spacer(modifier = Modifier.height(CardGap))
        BubuSecondaryButton(
            text = stringResource(R.string.stitch_back_requests),
            onClick = { navController.popBackStack() },
            modifier = Modifier.fillMaxWidth()
        )
    }
}

// ---------------------------------------------------------------------------
// D49 — Parcel PIN Verification
// ---------------------------------------------------------------------------

/**
 * D49: PIN-only handover. The PIN goes to the real
 * POST /parcels/{id}/confirm-delivery; delivery is confirmed only
 * when the server says so. Offline the confirmation is queued and
 * the screen says so — never "delivered". No QR/barcode scan button.
 */
@Composable
fun DriverParcelPinScreen(vm: DriverViewModel, navController: NavController, parcelId: String) {
    val requests by vm.requests.collectAsState()
    val result by vm.parcelPinResult.collectAsState()
    val parcel = requests.mapNotNull { it.parcel }.firstOrNull { it.id == parcelId }
    var pin by remember { mutableStateOf("") }
    Column(
        modifier = Modifier.fillMaxSize().premiumPageBackground().padding(ScreenPadding)
            .verticalScroll(rememberScrollState())
    ) {
        OfflineBanner()
        Text(stringResource(R.string.stitch_pin_title), style = MaterialTheme.typography.headlineSmall)
        Text(
            stringResource(R.string.stitch_pin_sub),
            style = MaterialTheme.typography.bodySmall, color = SecondaryGray,
            modifier = Modifier.padding(top = 4.dp)
        )
        Spacer(modifier = Modifier.height(CardGap))
        GlassCard {
            Text(
                "Parcel #$parcelId",
                style = MaterialTheme.typography.titleMedium,
                color = DarkNavy
            )
            parcel?.let {
                Text(
                    stringResource(R.string.stitch_pin_recipient, it.recipientName) + " • ${it.dropoff.displayName}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = SecondaryGray,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(CardGap))
        BubuCard {
            Text(stringResource(R.string.stitch_pin_ask), style = MaterialTheme.typography.titleMedium)
            Text(
                stringResource(R.string.stitch_pin_note),
                style = MaterialTheme.typography.bodySmall,
                color = SecondaryGray,
                modifier = Modifier.padding(vertical = 8.dp)
            )
            OutlinedTextField(
                value = pin,
                onValueChange = { pin = it.filter { c -> c.isDigit() }.take(4) },
                label = { Text(stringResource(R.string.parcel_pin_enter_prompt)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                modifier = Modifier.fillMaxWidth()
            )
        }
        Spacer(modifier = Modifier.height(CardGap))
        BubuPrimaryButton(
            text = stringResource(R.string.stitch_pin_verify),
            onClick = { vm.confirmParcelPin(parcelId, pin) },
            enabled = pin.length == 4
        )
        when (result) {
            "confirmed" -> {
                Spacer(modifier = Modifier.height(8.dp))
                BubuFeedbackBanner(kind = BubuFeedbackKind.Success, message = stringResource(R.string.stitch_pin_confirmed))
                Spacer(modifier = Modifier.height(8.dp))
                BubuSecondaryButton(
                    text = stringResource(R.string.driver_requests_title),
                    onClick = {
                        vm.clearParcelPinResult()
                        navController.navigate(Routes.DRIVER_REQUESTS) {
                            popUpTo(Routes.DRIVER_PARCEL_PIN.replace("{parcelId}", parcelId)) { inclusive = true }
                        }
                    }
                )
            }
            "queued" -> {
                Spacer(modifier = Modifier.height(8.dp))
                BubuFeedbackBanner(kind = BubuFeedbackKind.Info, message = stringResource(R.string.stitch_pin_queued))
            }
            "failed" -> {
                Spacer(modifier = Modifier.height(8.dp))
                BubuFeedbackBanner(kind = BubuFeedbackKind.Error, message = stringResource(R.string.stitch_pin_failed))
            }
            else -> Unit
        }
    }
}

// ---------------------------------------------------------------------------
// D54 — Commission Dashboard
// ---------------------------------------------------------------------------

/**
 * D54: outstanding commission = the real week commission from
 * GET /drivers/earnings. "Paid this week" has no API, so it is not
 * shown as a figure; recent rows are the real withdrawals
 * (GET /drivers/withdrawals). There is no due-date API — no deadline
 * is claimed.
 */
@Composable
fun CommissionDashboardScreen(vm: DriverViewModel, navController: NavController) {
    val earnings by vm.earnings.collectAsState()
    val withdrawals by vm.withdrawals.collectAsState()
    LaunchedEffect(Unit) {
        vm.refreshEarnings("week")
        vm.loadWithdrawals()
    }
    val outstanding = earnings?.commissionDzd ?: 0.0
    LazyColumn(modifier = Modifier.fillMaxSize().premiumPageBackground().padding(ScreenPadding)) {
        item {
            OfflineBanner()
            Text(stringResource(R.string.stitch_comm_title), style = MaterialTheme.typography.headlineSmall)
            Text(
                stringResource(R.string.stitch_comm_rate),
                style = MaterialTheme.typography.bodySmall, color = SecondaryGray,
                modifier = Modifier.padding(top = 4.dp)
            )
            Spacer(modifier = Modifier.height(CardGap))
            GlassCard {
                Text(stringResource(R.string.stitch_comm_outstanding), style = MaterialTheme.typography.labelMedium, color = SecondaryGray)
                Text(formatDzd(outstanding), style = MaterialTheme.typography.headlineMedium, color = RoyalBlue)
                Text(
                    stringResource(R.string.stitch_comm_total_due) + ": " + formatDzd(outstanding),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
            Spacer(modifier = Modifier.height(CardGap))
            Text(
                stringResource(R.string.stitch_comm_note),
                style = MaterialTheme.typography.bodySmall, color = SecondaryGray
            )
            if (outstanding > 0) {
                Spacer(modifier = Modifier.height(CardGap))
                BubuFeedbackBanner(
                    kind = BubuFeedbackKind.Info,
                    message = stringResource(R.string.stitch_warn_body)
                )
                Spacer(modifier = Modifier.height(8.dp))
                BubuSecondaryButton(
                    text = stringResource(R.string.stitch_warn_title),
                    onClick = { navController.navigate(Routes.DRIVER_COMMISSION_WARNING) }
                )
            } else {
                Spacer(modifier = Modifier.height(CardGap))
                BubuFeedbackBanner(
                    kind = BubuFeedbackKind.Success,
                    message = stringResource(R.string.stitch_comm_empty)
                )
            }
            Spacer(modifier = Modifier.height(CardGap))
            KherjaSectionHeader(stringResource(R.string.stitch_comm_recent))
            if (withdrawals.isEmpty()) {
                Text(stringResource(R.string.stitch_settle_empty), color = SecondaryGray)
            } else {
                withdrawals.take(3).forEach { w ->
                    BubuCard(modifier = Modifier.padding(bottom = 8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(w.method, style = MaterialTheme.typography.titleSmall)
                                w.createdAt?.let {
                                    Text(it, style = MaterialTheme.typography.bodySmall, color = SecondaryGray)
                                }
                            }
                            Text(formatDzd(w.amountDzd), fontWeight = FontWeight.Bold)
                        }
                        KherjaStatusPill(
                            text = w.status,
                            color = when (w.status) {
                                "paid" -> PremiumSuccessGreen
                                "rejected" -> Burgundy
                                else -> PremiumAmber
                            },
                            modifier = Modifier.padding(top = 6.dp)
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(CardGap))
            BubuPrimaryButton(
                text = stringResource(R.string.stitch_comm_pay, outstanding.toInt()),
                onClick = { navController.navigate(Routes.DRIVER_COMMISSION_PAY) },
                enabled = outstanding > 0
            )
            Spacer(modifier = Modifier.height(8.dp))
            BubuSecondaryButton(
                text = stringResource(R.string.stitch_warn_history),
                onClick = { navController.navigate(Routes.DRIVER_SETTLEMENTS) }
            )
        }
    }
}

// ---------------------------------------------------------------------------
// D55 — Commission Payment
// ---------------------------------------------------------------------------

/**
 * D55: approved methods + instructions. There is NO commission-payment
 * endpoint, so there is deliberately no Pay button that pretends to
 * pay: the driver pays outside the app, keeps the receipt, and an
 * admin confirms the settlement. No account number is invented.
 */
@Composable
fun CommissionPaymentScreen(vm: DriverViewModel) {
    val earnings by vm.earnings.collectAsState()
    var selected by remember { mutableStateOf("baridimob") }
    var showInstructions by remember { mutableStateOf(false) }
    val outstanding = earnings?.commissionDzd ?: 0.0
    Column(
        modifier = Modifier.fillMaxSize().premiumPageBackground().padding(ScreenPadding)
            .verticalScroll(rememberScrollState())
    ) {
        OfflineBanner()
        Text(stringResource(R.string.stitch_pay_title), style = MaterialTheme.typography.headlineSmall)
        Spacer(modifier = Modifier.height(CardGap))
        GlassCard {
            Text(stringResource(R.string.stitch_pay_amount), style = MaterialTheme.typography.labelMedium, color = SecondaryGray)
            Text(formatDzd(outstanding), style = MaterialTheme.typography.headlineMedium, color = RoyalBlue)
        }
        Spacer(modifier = Modifier.height(CardGap))
        Text(stringResource(R.string.stitch_pay_method), style = MaterialTheme.typography.titleMedium)
        Spacer(modifier = Modifier.height(8.dp))
        BubuCard {
            listOf(
                "baridimob" to (R.string.stitch_pay_baridi to R.string.stitch_pay_baridi_sub),
                "chargily" to (R.string.stitch_pay_chargily to R.string.stitch_pay_chargily_sub),
                "flexy" to (R.string.stitch_pay_flexy to R.string.stitch_pay_flexy_sub)
            ).forEach { (value, labels) ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)
                ) {
                    BubuStrokeCheck(
                        checked = selected == value,
                        circular = true,
                        modifier = Modifier.padding(end = 8.dp)
                    )
                    KherjaChip(
                        selected = selected == value,
                        onClick = { selected = value },
                        label = stringResource(labels.first),
                        modifier = Modifier.weight(1f)
                    )
                }
                Text(
                    stringResource(labels.second),
                    style = MaterialTheme.typography.bodySmall,
                    color = SecondaryGray,
                    modifier = Modifier.padding(start = 32.dp, bottom = 4.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(CardGap))
        BubuSecondaryButton(
            text = stringResource(R.string.stitch_pay_instructions),
            onClick = { showInstructions = !showInstructions }
        )
        if (showInstructions) {
            Spacer(modifier = Modifier.height(8.dp))
            BubuCard {
                Text(
                    when (selected) {
                        "chargily" -> stringResource(R.string.stitch_pay_instr_chargily)
                        "flexy" -> stringResource(R.string.stitch_pay_instr_flexy)
                        else -> stringResource(R.string.stitch_pay_instr_baridi)
                    },
                    style = MaterialTheme.typography.bodyMedium
                )
                Text(
                    stringResource(R.string.stitch_pay_no_account),
                    style = MaterialTheme.typography.bodySmall,
                    color = SecondaryGray,
                    modifier = Modifier.padding(top = 8.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(CardGap))
        BubuFeedbackBanner(
            kind = BubuFeedbackKind.Info,
            message = stringResource(R.string.stitch_pay_not_in_app)
        )
    }
}

// ---------------------------------------------------------------------------
// D60 — Unpaid Commission Warning
// ---------------------------------------------------------------------------

/** D60: outstanding balance warning. No deadline is claimed (no due-date API). */
@Composable
fun CommissionWarningScreen(vm: DriverViewModel, navController: NavController) {
    val earnings by vm.earnings.collectAsState()
    val outstanding = earnings?.commissionDzd ?: 0.0
    Column(
        modifier = Modifier.fillMaxSize().premiumPageBackground().padding(ScreenPadding)
            .verticalScroll(rememberScrollState())
    ) {
        OfflineBanner()
        GlassCard {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                Text(
                    stringResource(R.string.stitch_warn_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = Burgundy
                )
                Text(
                    stringResource(R.string.stitch_warn_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = SecondaryGray,
                    modifier = Modifier.padding(top = 8.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(CardGap))
        BubuCard {
            Text(stringResource(R.string.stitch_warn_outstanding), style = MaterialTheme.typography.labelMedium, color = SecondaryGray)
            Text(formatDzd(outstanding), style = MaterialTheme.typography.headlineMedium, color = Burgundy)
        }
        Spacer(modifier = Modifier.height(CardGap))
        BubuPrimaryButton(
            text = stringResource(R.string.stitch_warn_settle),
            onClick = { navController.navigate(Routes.DRIVER_COMMISSION_PAY) },
            enabled = outstanding > 0
        )
        Spacer(modifier = Modifier.height(8.dp))
        BubuSecondaryButton(
            text = stringResource(R.string.stitch_warn_history),
            onClick = { navController.navigate(Routes.DRIVER_SETTLEMENTS) }
        )
    }
}

// ---------------------------------------------------------------------------
// D61 — Settlement History
// ---------------------------------------------------------------------------

/**
 * D61: the real withdrawal history (GET /drivers/withdrawals).
 * Commission settlements themselves are admin-confirmed and have no
 * in-app record — the screen says so instead of showing Stitch's
 * sample BaridiMob/Chargily/Flexy rows.
 */
@Composable
fun SettlementHistoryScreen(vm: DriverViewModel) {
    val withdrawals by vm.withdrawals.collectAsState()
    LaunchedEffect(Unit) { vm.loadWithdrawals() }
    LazyColumn(modifier = Modifier.fillMaxSize().premiumPageBackground().padding(ScreenPadding)) {
        item {
            OfflineBanner()
            Text(stringResource(R.string.stitch_settle_title), style = MaterialTheme.typography.headlineSmall)
            Text(
                stringResource(R.string.stitch_settle_note),
                style = MaterialTheme.typography.bodySmall,
                color = SecondaryGray,
                modifier = Modifier.padding(top = 4.dp)
            )
            Spacer(modifier = Modifier.height(CardGap))
            KherjaSectionHeader(stringResource(R.string.stitch_settle_withdrawals))
            if (withdrawals.isEmpty()) {
                Text(stringResource(R.string.stitch_settle_empty), color = SecondaryGray)
            }
        }
        items(withdrawals) { w ->
            BubuCard(modifier = Modifier.padding(bottom = 8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(w.method, style = MaterialTheme.typography.titleSmall)
                        w.createdAt?.let {
                            Text(it, style = MaterialTheme.typography.bodySmall, color = SecondaryGray)
                        }
                    }
                    Text(formatDzd(w.amountDzd), fontWeight = FontWeight.Bold)
                }
                KherjaStatusPill(
                    text = w.status,
                    color = when (w.status) {
                        "paid" -> PremiumSuccessGreen
                        "rejected" -> Burgundy
                        else -> PremiumAmber
                    },
                    modifier = Modifier.padding(top = 6.dp)
                )
            }
        }
    }
}

// ---------------------------------------------------------------------------
// D65 — Vehicle Details
// ---------------------------------------------------------------------------

/** D65: the registered vehicle + its real document statuses + service modes. */
@Composable
fun DriverVehicleScreen(vm: DriverViewModel, outerNav: NavController) {
    val driver by vm.driver.collectAsState()
    val vehicleType by vm.registrationVehicleType.collectAsState()
    var documents by remember { mutableStateOf<List<Document>>(emptyList()) }
    LaunchedEffect(Unit) { documents = vm.listDocuments() }
    Column(
        modifier = Modifier.fillMaxSize().premiumPageBackground().padding(ScreenPadding)
            .verticalScroll(rememberScrollState())
    ) {
        OfflineBanner()
        Text(stringResource(R.string.stitch_vehicle_title), style = MaterialTheme.typography.headlineSmall)
        val vehicle = driver?.vehicle
        if (vehicle == null) {
            Text(
                stringResource(R.string.stitch_vehicle_no_vehicle),
                color = SecondaryGray,
                modifier = Modifier.padding(top = 8.dp)
            )
            return
        }
        Spacer(modifier = Modifier.height(CardGap))
        GlassCard {
            Text(vehicle.displayName, style = MaterialTheme.typography.titleLarge, color = DarkNavy)
            vehicle.year?.let {
                Text("$it", style = MaterialTheme.typography.bodyMedium, color = SecondaryGray)
            }
            vehicle.color?.let {
                Text(it, style = MaterialTheme.typography.bodyMedium, color = SecondaryGray)
            }
            vehicle.plateNumber?.let {
                Text(it, style = MaterialTheme.typography.titleMedium, color = RoyalBlue, modifier = Modifier.padding(top = 4.dp))
            }
        }
        Spacer(modifier = Modifier.height(CardGap))
        KherjaSectionHeader(stringResource(R.string.stitch_vehicle_docs))
        BubuCard {
            listOf(
                DocumentType.DRIVING_LICENCE to R.string.driver_doc_driving_licence,
                DocumentType.VEHICLE_REGISTRATION to R.string.driver_doc_vehicle_registration,
                DocumentType.INSURANCE to R.string.driver_doc_insurance
            ).forEach { (type, labelRes) ->
                val doc = documents.firstOrNull { it.type == type }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)
                ) {
                    BubuStrokeCheck(checked = doc?.status?.lowercase() == "approved" || doc?.status?.lowercase() == "verified", circular = true)
                    Text(
                        stringResource(labelRes),
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.weight(1f).padding(start = 12.dp)
                    )
                    KherjaStatusPill(
                        text = doc?.status ?: stringResource(R.string.driver_doc_missing),
                        color = docStatusColor(doc?.status)
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(CardGap))
        KherjaSectionHeader(stringResource(R.string.stitch_vehicle_modes))
        BubuCard {
            val modes = buildList {
                add(if (vehicleType == VehicleType.MOTORCYCLE) R.string.stitch_vehicle_mode_moto else R.string.stitch_vehicle_mode_car)
                add(R.string.stitch_vehicle_mode_parcel)
                if (vehicleType == VehicleType.MOTORCYCLE) add(R.string.stitch_vehicle_mode_food)
            }
            modes.forEach { modeRes ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)
                ) {
                    BubuStrokeCheck(checked = true, circular = true)
                    Text(
                        stringResource(modeRes),
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.padding(start = 12.dp)
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(CardGap))
        BubuSecondaryButton(
            text = stringResource(R.string.stitch_vehicle_update),
            onClick = { outerNav.navigate(Routes.DRIVER_REGISTER) }
        )
    }
}

// ---------------------------------------------------------------------------
// D68 — Language & Support (driver)
// ---------------------------------------------------------------------------

/** D68: driver language picker + driver FAQ + support chat. No dispatch number is invented. */
@Composable
fun DriverLanguageSupportScreen(
    settingsVm: SettingsViewModel,
    vm: DriverViewModel,
    outerNav: NavController
) {
    val language by settingsVm.language.collectAsState()
    var expandedFaq by remember { mutableStateOf<Int?>(null) }
    LazyColumn(modifier = Modifier.fillMaxSize().premiumPageBackground().padding(ScreenPadding)) {
        item {
            OfflineBanner()
            Text(stringResource(R.string.stitch_support_title), style = MaterialTheme.typography.headlineSmall)
            Spacer(modifier = Modifier.height(CardGap))
            KherjaSectionHeader(stringResource(R.string.stitch_support_lang))
            BubuCard {
                listOf(
                    dz.kherja.app.data.model.Language.ENGLISH,
                    dz.kherja.app.data.model.Language.FRENCH,
                    dz.kherja.app.data.model.Language.ARABIC
                ).forEach { lang ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)
                    ) {
                        BubuStrokeCheck(checked = language == lang, circular = true)
                        KherjaChip(
                            selected = language == lang,
                            onClick = { settingsVm.setLanguage(lang) },
                            label = lang.displayName,
                            modifier = Modifier.weight(1f).padding(start = 12.dp)
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(CardGap))
            val faqs = listOf(
                R.string.stitch_support_faq_commission to R.string.stitch_support_faq_commission_a,
                R.string.stitch_support_faq_pin to R.string.stitch_support_faq_pin_a,
                R.string.stitch_support_faq_docs to R.string.stitch_support_faq_docs_a
            )
            faqs.forEachIndexed { index, (q, a) ->
                BubuCard(
                    modifier = Modifier.padding(bottom = 8.dp),
                    onClick = { expandedFaq = if (expandedFaq == index) null else index }
                ) {
                    Text(stringResource(q), style = MaterialTheme.typography.titleSmall)
                    if (expandedFaq == index) {
                        Text(
                            stringResource(a),
                            style = MaterialTheme.typography.bodyMedium,
                            color = SecondaryGray,
                            modifier = Modifier.padding(top = 6.dp)
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(CardGap))
            BubuPrimaryButton(
                text = stringResource(R.string.stitch_support_chat),
                onClick = { outerNav.navigate(Routes.BUBU_CHAT) }
            )
            Spacer(modifier = Modifier.height(8.dp))
            BubuSecondaryButton(
                text = stringResource(R.string.profile_support),
                onClick = { outerNav.navigate(Routes.SUPPORT) }
            )
        }
    }
}
