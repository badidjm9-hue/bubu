package dz.kherja.app.ui.screens.driver.stage

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import dz.kherja.app.R
import dz.kherja.app.ui.glass.*
import dz.kherja.app.ui.glass.motion.BubuEnterItem

// =====================================================================================================================
// "Paramétrer l'accès aux demandes de courses" (DRIVER_PAGES_V3.md section 2). Three rows with a green tick read from the REAL system status.
//
// What the app really needs to receive requests: notifications (a request arrives as a push while the app is closed), precise location while the app
// is open (the position is sent only while the driver is online with the app running), and the battery exemption so the phone does not delay pushes
// with the screen off. Background ("all the time") location is deliberately NOT requested: nothing in the app reads the position from the background
// (no foreground location service), and asking for it would be a permission the app does not need.
// =====================================================================================================================

enum class AccessItem { NOTIFICATIONS, LOCATION, BATTERY }

data class AccessUi(val notifications: Boolean = false, val location: Boolean = false, val battery: Boolean = false, val sheet: AccessItem? = null, val sheetActionIsSettings: Boolean = false) {
    val allDone: Boolean get() = notifications && location && battery
    fun done(i: AccessItem) = when (i) { AccessItem.NOTIFICATIONS -> notifications; AccessItem.LOCATION -> location; AccessItem.BATTERY -> battery }
}

data class AccessActions(val onBack: () -> Unit = {}, val onOpen: (AccessItem) -> Unit = {}, val onSheetClose: () -> Unit = {}, val onSheetAction: (AccessItem) -> Unit = {}, val onDone: () -> Unit = {}, val onLater: () -> Unit = {})

@Composable
fun AccessSetupContent(ui: AccessUi, a: AccessActions) {
    Box(Modifier.fillMaxSize()) {
        StagePage(
            title = stringResource(R.string.dp_acc_title), onBack = a.onBack, eyebrow = stringResource(R.string.dp_acc_eyebrow),
            footer = {
                StageButton(stringResource(if (ui.allDone) R.string.dp_acc_finish else R.string.dp_continue), a.onDone, enabled = true, trailingIcon = "arrow_forward")
                if (!ui.allDone) StageTextLink(stringResource(R.string.dp_later), a.onLater)
            },
        ) {
            Text(stringResource(R.string.dp_acc_body), style = StageBody)
            AccessItem.values().forEachIndexed { i, item -> BubuEnterItem(i) { AccessRow(item, ui.done(item)) { a.onOpen(item) } } }
            Text(stringResource(R.string.dp_acc_note), style = StageBodyMuted)
        }
        val s = ui.sheet
        StageSheet(s != null, a.onSheetClose, stringResource(s?.let { sheetTitle(it) } ?: R.string.dp_acc_title)) {
            if (s != null) AccessSheetBody(s, ui, a)
        }
    }
}

private fun sheetTitle(i: AccessItem) = when (i) { AccessItem.NOTIFICATIONS -> R.string.dp_acc_n_title; AccessItem.LOCATION -> R.string.dp_acc_l_title; AccessItem.BATTERY -> R.string.dp_acc_b_title }

@Composable
private fun AccessRow(item: AccessItem, done: Boolean, onSetup: () -> Unit) {
    val shape = RoundedCornerShape(24.dp)
    val (title, sub, icon) = when (item) {
        AccessItem.NOTIFICATIONS -> Triple(R.string.dp_acc_n_title, R.string.dp_acc_n_sub, "notifications")
        AccessItem.LOCATION -> Triple(R.string.dp_acc_l_title, R.string.dp_acc_l_sub, "location_on")
        AccessItem.BATTERY -> Triple(R.string.dp_acc_b_title, R.string.dp_acc_b_sub, "settings")
    }
    Column(Modifier.fillMaxWidth().clip(shape).background(BubuColor.Tint).border(1.dp, if (done) BubuColor.Success.copy(alpha = 0.5f) else BubuColor.Lavender, shape).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.size(44.dp).clip(CircleShape).background(Color.White), contentAlignment = Alignment.Center) { BubuIcon(icon, size = 22.dp, tint = BubuColor.StageDeep) }
            Column(Modifier.weight(1f)) {
                Text(stringResource(title), style = StageLabel.copy(fontWeight = FontWeight.Bold, fontSize = 18.sp, lineHeight = 24.sp), maxLines = 3)
                Text(stringResource(sub), style = StageBodyMuted, maxLines = 5)
            }
            StageTick(done)
        }
        if (!done) StageButton(stringResource(R.string.dp_acc_setup), onSetup, fill = false, kind = StageButtonKind.Lime)
        else Text(stringResource(R.string.dp_acc_on), style = StageLabel.copy(color = BubuColor.Success, fontWeight = FontWeight.Bold))
    }
}

@Composable
private fun AccessSheetBody(item: AccessItem, ui: AccessUi, a: AccessActions) {
    val steps = when (item) {
        AccessItem.NOTIFICATIONS -> listOf(R.string.dp_acc_n_s1, R.string.dp_acc_n_s2, R.string.dp_acc_n_s3)
        AccessItem.LOCATION -> listOf(R.string.dp_acc_l_s1, R.string.dp_acc_l_s2, R.string.dp_acc_l_s3, R.string.dp_acc_l_s4)
        AccessItem.BATTERY -> listOf(R.string.dp_acc_b_s1, R.string.dp_acc_b_s2, R.string.dp_acc_b_s3)
    }
    Text(stringResource(when (item) { AccessItem.NOTIFICATIONS -> R.string.dp_acc_n_why; AccessItem.LOCATION -> R.string.dp_acc_l_why; AccessItem.BATTERY -> R.string.dp_acc_b_why }), style = StageBodyMuted)
    steps.forEachIndexed { i, r ->
        Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.size(28.dp).clip(CircleShape).background(BubuColor.StageDeep), contentAlignment = Alignment.Center) { Text("${i + 1}", style = BubuType.label.copy(color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)) }
            Text(stringResource(r), style = StageBody, modifier = Modifier.weight(1f))
        }
    }
    StageButton(stringResource(if (ui.sheetActionIsSettings) R.string.dp_acc_open_settings else R.string.dp_acc_allow), { a.onSheetAction(item) }, modifier = Modifier.padding(top = 8.dp))
}

// ---------------------------------------------------------------------------------------------------------------- real status + intents
internal object AccessStatus {
    fun notifications(c: Context) = NotificationManagerCompat.from(c).areNotificationsEnabled()
    fun location(c: Context) = ContextCompat.checkSelfPermission(c, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
    fun battery(c: Context): Boolean = try { (c.getSystemService(Context.POWER_SERVICE) as PowerManager).isIgnoringBatteryOptimizations(c.packageName) } catch (_: Exception) { false }
    fun all(c: Context) = notifications(c) && location(c) && battery(c)

    fun notificationSettings(c: Context) = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, c.packageName)
    fun appSettings(c: Context) = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", c.packageName, null))
    /** The battery optimisation list (no extra permission needed, unlike the direct "ignore" dialog). */
    fun batterySettings() = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
}

/** Wiring: reads the real status (again each time the app comes back from the settings), launches the runtime requests, or opens the exact settings page. */
@Composable
fun AccessSetupScreen(onDone: () -> Unit, onBack: () -> Unit) {
    val context = LocalContext.current
    var ui by remember { mutableStateOf(AccessUi(AccessStatus.notifications(context), AccessStatus.location(context), AccessStatus.battery(context))) }
    var askedNotif by remember { mutableStateOf(false) }; var askedLoc by remember { mutableStateOf(false) }
    fun refresh() { ui = ui.copy(notifications = AccessStatus.notifications(context), location = AccessStatus.location(context), battery = AccessStatus.battery(context)) }
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val o = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) refresh() }
        owner.lifecycle.addObserver(o); onDispose { owner.lifecycle.removeObserver(o) }
    }
    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { askedNotif = true; refresh() }
    val locLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { askedLoc = true; refresh() }
    fun open(i: AccessItem) { ui = ui.copy(sheet = i, sheetActionIsSettings = when (i) { AccessItem.NOTIFICATIONS -> askedNotif || Build.VERSION.SDK_INT < 33; AccessItem.LOCATION -> askedLoc; AccessItem.BATTERY -> true }) }
    fun safeStart(i: Intent) { try { context.startActivity(i) } catch (_: Exception) { try { context.startActivity(AccessStatus.appSettings(context)) } catch (_: Exception) { } } }
    AccessSetupContent(ui, AccessActions(
        onBack = onBack, onOpen = ::open, onSheetClose = { ui = ui.copy(sheet = null) },
        onSheetAction = { i ->
            when (i) {
                AccessItem.NOTIFICATIONS -> if (Build.VERSION.SDK_INT >= 33 && !askedNotif) notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) else safeStart(AccessStatus.notificationSettings(context))
                AccessItem.LOCATION -> if (!askedLoc) locLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)) else safeStart(AccessStatus.appSettings(context))
                AccessItem.BATTERY -> safeStart(AccessStatus.batterySettings())
            }
            ui = ui.copy(sheet = null)
        },
        onDone = onDone, onLater = onDone,
    ))
}
