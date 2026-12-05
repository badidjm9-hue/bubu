package dz.kherja.app.ui.screens.safety

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import dz.kherja.app.AppContainer
import dz.kherja.app.AppFlavor
import dz.kherja.app.R
import dz.kherja.app.data.repository.SosLogic
import dz.kherja.app.ui.glass.BubuTheme
import dz.kherja.app.ui.navigation.Routes
import dz.kherja.app.ui.viewmodel.EmergencyContactsViewModel
import dz.kherja.app.ui.viewmodel.SosViewModel
import dz.kherja.app.viewModelFactory

/** Copies [text] to the clipboard and confirms with a short toast. */
fun copyText(context: Context, label: String, text: String, toast: String) {
    (context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager)?.setPrimaryClip(ClipData.newPlainText(label, text))
    Toast.makeText(context, toast, Toast.LENGTH_SHORT).show()
}

/** System share sheet (the user picks the app). */
fun shareText(context: Context, text: String) {
    val send = Intent(Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(Intent.EXTRA_TEXT, text) }
    context.startActivity(Intent.createChooser(send, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}

/** Opens the other BUBU app if installed, else its Play Store page. */
fun openOtherApp(context: Context) {
    val pkg = AppFlavor.OTHER_APP_ID
    val launch = context.packageManager.getLaunchIntentForPackage(pkg)
    val intent = launch ?: Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$pkg"))
    try { context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (e: Exception) {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=$pkg")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}

/** Opens the dialer pre-filled (ACTION_DIAL — the user places the call; no CALL_PHONE permission). */
fun dial(context: Context, number: String) {
    try { context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$number")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (_: Exception) { }
}

@Composable
fun WrongAppRoute(driverAccount: Boolean, onSignOut: () -> Unit) {
    val ctx = LocalContext.current
    BubuTheme { WrongAppContent(driverAccount, onOpenOtherApp = { openOtherApp(ctx) }, onSignOut = onSignOut) }
}

@Composable
fun SosRoute(container: AppContainer, rideId: String?, tripId: String?, nav: NavController) {
    val ctx = LocalContext.current
    val vm: SosViewModel = viewModel(key = "sos_${rideId}_${tripId}", factory = viewModelFactory { SosViewModel(container.sosRepository, container.locationService, container.networkMonitor, rideId, tripId) })
    val s by vm.state.collectAsState()
    val tripText = (tripId ?: rideId)?.takeIf { it.isNotBlank() }?.let { stringResource(R.string.v2_sos_sms_trip, it) }.orEmpty()
    val body = s.fix?.let { f -> stringResource(R.string.v2_sos_sms_body, SosLogic.mapsLink(f.lat, f.lng), f.accuracyM, SosLogic.utcClock(f.capturedAtIso), tripText) }
        ?: stringResource(R.string.v2_sos_sms_body_noloc, tripText)
    BubuTheme {
        SosContent(
            s,
            SosActions(
                onBack = { nav.popBackStack() }, onContacts = { nav.navigate(Routes.EMERGENCY_CONTACTS) }, onSend = vm::send,
                onSms = {
                    // ACTION_SENDTO opens the user's SMS app pre-filled; nothing is sent until they press Send there.
                    val phones = vm.phones()
                    if (phones.isNotEmpty()) {
                        val i = Intent(Intent.ACTION_SENDTO, Uri.parse(SosLogic.smsUri(phones))).putExtra("sms_body", body)
                        try { ctx.startActivity(i); vm.smsOpened() } catch (_: Exception) { }
                    }
                },
                onCancelSos = vm::cancel, onCall17 = { dial(ctx, "17") }, onCall14 = { dial(ctx, "14") },
            )
        )
    }
}

@Composable
fun EmergencyContactsRoute(container: AppContainer, nav: NavController) {
    val vm: EmergencyContactsViewModel = viewModel(factory = viewModelFactory { EmergencyContactsViewModel(container.sosRepository) })
    val s by vm.state.collectAsState()
    BubuTheme {
        EmergencyContactsContent(
            s,
            EmergencyContactsActions(
                onBack = { nav.popBackStack() }, onAdd = vm::openSheet, onDismissSheet = vm::closeSheet, onName = vm::setName, onPhone = vm::setPhone,
                onRelation = vm::setRelation, onSave = vm::save, onDelete = { vm.delete(it) }, onRetry = { vm.load() },
            )
        )
    }
}
