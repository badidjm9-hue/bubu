package dz.kherja.app.ui.shared

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import dz.kherja.app.BuildConfig
import dz.kherja.app.KherjaApp
import dz.kherja.app.R
import dz.kherja.app.data.model.Language
import dz.kherja.app.data.model.SupportTicket
import dz.kherja.app.ui.navigation.AppState
import dz.kherja.app.ui.navigation.Routes
import dz.kherja.app.ui.shared.supportCategoryLabelRes
import dz.kherja.app.ui.shared.supportStatusLabelRes
import dz.kherja.app.ui.viewmodel.SettingsViewModel
import kotlinx.coroutines.launch

/** Settings: language AR/FR/EN, BUBU on/off + animations, notifications (mirrors iOS SettingsView). */
@Composable
fun SettingsScreen(appState: AppState, settingsVm: SettingsViewModel, navController: NavController) {
    val context = LocalContext.current
    val container = (context.applicationContext as KherjaApp).container
    val language by settingsVm.language.collectAsState()
    val bubuEnabled by settingsVm.bubuEnabled.collectAsState()
    val bubuAnimationsDisabled by settingsVm.bubuAnimationsDisabled.collectAsState()
    val notificationsEnabled by settingsVm.notificationsEnabled.collectAsState()
    val scope = rememberCoroutineScope()
    var showDeleteDialog by remember { mutableStateOf(false) }

    LazyColumn(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        item {
            Text(stringResource(R.string.settings_language), style = MaterialTheme.typography.titleMedium)
            Language.entries.forEach { lang ->
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(lang.displayName, modifier = Modifier.weight(1f))
                    Switch(
                        checked = language == lang,
                        onCheckedChange = { if (it) settingsVm.setLanguage(lang) }
                    )
                }
            }
        }
        item {
            Text(stringResource(R.string.settings_bubu), style = MaterialTheme.typography.titleMedium)
            SettingRow(stringResource(R.string.settings_bubu_enabled), bubuEnabled) {
                settingsVm.setBubuEnabled(it)
            }
            SettingRow(stringResource(R.string.settings_bubu_animations), !bubuAnimationsDisabled) {
                settingsVm.setBubuAnimationsEnabled(it)
            }
            if (settingsVm.systemReduceMotionOn) {
                Text(
                    stringResource(R.string.settings_reduced_motion_on),
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.Gray
                )
            }
        }
        item {
            Text(stringResource(R.string.settings_notifications), style = MaterialTheme.typography.titleMedium)
            SettingRow(stringResource(R.string.settings_notifications_enabled), notificationsEnabled) {
                settingsVm.setNotificationsEnabled(it)
            }
        }
        item {
            // About: the real app version (BuildConfig.VERSION_NAME from
            // app/build.gradle.kts) — never a hardcoded string.
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(stringResource(R.string.settings_version), modifier = Modifier.weight(1f))
                Text(BuildConfig.VERSION_NAME, color = Color.Gray)
            }
        }
        item {
            Button(onClick = { navController.navigate(Routes.SYNC_LIST) }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                Text(stringResource(R.string.sync_title))
            }
            Button(onClick = { navController.navigate(Routes.SUPPORT) }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                Text(stringResource(R.string.profile_support))
            }
            Button(onClick = { navController.navigate(Routes.SAVED_PLACES) }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                Text(stringResource(R.string.saved_places_title))
            }
            Button(onClick = { navController.navigate(Routes.PAYMENT_METHODS) }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                Text(stringResource(R.string.payment_methods_title))
            }
            Button(onClick = { navController.navigate(Routes.PRIVACY) }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                Text(stringResource(R.string.legal_privacy_title))
            }
            Button(onClick = { navController.navigate(Routes.TERMS) }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                Text(stringResource(R.string.legal_terms_title))
            }
            Button(
                onClick = { showDeleteDialog = true },
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
            ) {
                Text(stringResource(R.string.profile_delete_account))
            }
            Button(onClick = { appState.signOut() }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                Text(stringResource(R.string.settings_sign_out))
            }
        }
    }

    if (showDeleteDialog) {
        DeleteAccountDialog(
            phone = appState.currentUser?.phone ?: "",
            onDismiss = { showDeleteDialog = false },
            onDeleted = {
                showDeleteDialog = false
                appState.signOut()
                navController.navigate(Routes.AUTH_PHONE) {
                    popUpTo(Routes.PASSENGER_HOME) { inclusive = true }
                }
            }
        )
    }
}

/**
 * Account deletion (DELETE /users/me, OTP re-check).
 * Step 1 explains exactly what is erased. Step 2 sends a fresh 6-digit
 * code to the user's phone. Step 3 deletes with that code; on success the
 * tokens are cleared and the user is signed out. Deletion cannot be undone.
 */
@Composable
fun DeleteAccountDialog(phone: String, onDismiss: () -> Unit, onDeleted: () -> Unit) {
    val context = LocalContext.current
    val container = (context.applicationContext as KherjaApp).container
    val scope = rememberCoroutineScope()
    var codeSent by remember { mutableStateOf(false) }
    var otp by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.delete_account_title)) },
        text = {
            Column {
                Text(stringResource(R.string.delete_account_what_erased))
                Spacer(modifier = Modifier.height(8.dp))
                Text(stringResource(R.string.delete_account_otp_hint), color = Color.Gray)
                if (codeSent) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(stringResource(R.string.delete_account_otp_prompt, phone))
                    OutlinedTextField(
                        value = otp,
                        onValueChange = { otp = it.filter { c -> c.isDigit() }.take(6) },
                        label = { Text(stringResource(R.string.auth_otp_title)) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                error?.let {
                    Text(it, color = Color(0xFF85003F), modifier = Modifier.padding(top = 8.dp))
                }
            }
        },
        confirmButton = {
            if (!codeSent) {
                TextButton(
                    onClick = {
                        busy = true
                        scope.launch {
                            val sent = container.authService.sendDeleteOtp(phone)
                            busy = false
                            if (sent) {
                                codeSent = true
                                error = null
                            } else {
                                error = context.getString(R.string.error_generic)
                            }
                        }
                    },
                    enabled = !busy && phone.isNotBlank()
                ) { Text(stringResource(R.string.delete_account_send_code)) }
            } else {
                TextButton(
                    onClick = {
                        busy = true
                        scope.launch {
                            val deleted = container.authService.deleteAccount(otp)
                            busy = false
                            if (deleted) onDeleted()
                            else error = context.getString(R.string.delete_account_failed)
                        }
                    },
                    enabled = !busy && otp.length == 6
                ) { Text(stringResource(R.string.delete_account_confirm_delete)) }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_cancel)) }
        }
    )
}

@Composable
private fun SettingRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

/** Pending-sync list screen (mirrors iOS PendingSyncListView). */
@Composable
fun SyncListScreen() {
    val context = LocalContext.current
    val container = (context.applicationContext as KherjaApp).container
    val pending by container.syncService.pending.collectAsState()
    val isOnline by container.networkMonitor.isOnline.collectAsState()
    val scope = rememberCoroutineScope()
    Column(modifier = Modifier.fillMaxSize()) {
        OfflineBanner()
        PendingSyncList(
            records = pending,
            canRetry = isOnline,
            onRetry = {
                scope.launch {
                    container.syncService.syncAll()
                    container.syncService.scheduleBackgroundSync()
                }
            }
        )
    }
}

/** Support: open a ticket (POST /support/tickets) and list own tickets. */
@Composable
fun SupportScreen() {
    val context = LocalContext.current
    val container = (context.applicationContext as KherjaApp).container
    val scope = rememberCoroutineScope()
    var subject by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("other") }
    var sent by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var tickets by remember { mutableStateOf<List<SupportTicket>>(emptyList()) }

    LaunchedEffect(Unit) {
        tickets = try {
            container.api.listSupportTickets().data
        } catch (e: Exception) {
            emptyList()
        }
    }

    LazyColumn(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        item {
            OfflineBanner()
            Text(stringResource(R.string.profile_support_new), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(R.string.support_category), style = MaterialTheme.typography.titleSmall)
            Row {
                listOf(
                    "ride" to R.string.support_category_ride,
                    "parcel" to R.string.support_category_parcel,
                    "payment" to R.string.support_category_payment,
                    "account" to R.string.support_category_account,
                    "driver" to R.string.support_category_driver,
                    "other" to R.string.support_category_other
                ).forEach { (value, labelRes) ->
                    FilterChip(
                        selected = category == value,
                        onClick = { category = value },
                        label = { Text(stringResource(labelRes)) },
                        modifier = Modifier.padding(end = 4.dp)
                    )
                }
            }
            OutlinedTextField(
                value = subject, onValueChange = { subject = it },
                label = { Text(stringResource(R.string.profile_support_subject)) },
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)
            )
            OutlinedTextField(
                value = message, onValueChange = { message = it },
                label = { Text(stringResource(R.string.profile_support_message)) },
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                minLines = 4
            )
            Button(
                onClick = {
                    scope.launch {
                        try {
                            val created = container.api.createSupportTicket(
                                java.util.UUID.randomUUID().toString(),
                                dz.kherja.app.data.model.CreateSupportTicketRequest(
                                    subject = subject, category = category, message = message
                                )
                            )
                            tickets = listOf(created) + tickets
                            sent = true
                            error = null
                            subject = ""
                            message = ""
                        } catch (e: Exception) {
                            error = e.message
                        }
                    }
                },
                enabled = subject.isNotBlank() && message.isNotBlank(),
                modifier = Modifier.fillMaxWidth()
            ) { Text(stringResource(R.string.common_confirm)) }
            if (sent) Text(stringResource(R.string.profile_support_sent))
            error?.let { Text(it, color = Color(0xFF85003F)) }
            Spacer(modifier = Modifier.height(16.dp))
            Text(stringResource(R.string.support_my_tickets), style = MaterialTheme.typography.titleMedium)
            if (tickets.isEmpty()) {
                Text(stringResource(R.string.support_ticket_empty), color = Color.Gray)
            }
        }
        items(tickets) { ticket ->
            Column(modifier = Modifier.padding(vertical = 8.dp)) {
                Text(ticket.subject, style = MaterialTheme.typography.titleSmall)
                Text(
                    "${supportCategoryLabelRes(ticket.category)?.let { stringResource(it) } ?: ticket.category} · ${supportStatusLabelRes(ticket.status)?.let { stringResource(it) } ?: ticket.status}",
                    style = MaterialTheme.typography.bodySmall, color = Color.Gray
                )
            }
        }
    }
}

/** Payment methods: cash works; digital is clearly marked "coming soon" — no real charge. */
@Composable
fun PaymentMethodsScreen() {
    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        OfflineBanner()
        Text(stringResource(R.string.payment_methods_title), style = MaterialTheme.typography.headlineSmall)
        Spacer(modifier = Modifier.height(12.dp))
        Text(stringResource(R.string.payment_cash), style = MaterialTheme.typography.titleMedium)
        Text(stringResource(R.string.payment_cash_working), style = MaterialTheme.typography.bodyMedium)
        Spacer(modifier = Modifier.height(12.dp))
        Text(stringResource(R.string.payment_card), style = MaterialTheme.typography.titleMedium)
        Text(stringResource(R.string.payment_digital_soon), style = MaterialTheme.typography.bodyMedium)
        Text(stringResource(R.string.payment_edahabia), color = Color.Gray)
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            stringResource(R.string.payment_no_charge),
            style = MaterialTheme.typography.bodySmall, color = Color.Gray
        )
    }
}

/** Notifications: in-app list from GET /notifications + Room cache, with per-category toggles. */
@Composable
fun NotificationsScreen(settingsVm: SettingsViewModel) {
    val context = LocalContext.current
    val container = (context.applicationContext as KherjaApp).container
    val notifications by container.database.notificationDao().observeAll().collectAsState(initial = emptyList())
    val notifRides by settingsVm.notifRides.collectAsState()
    val notifParcels by settingsVm.notifParcels.collectAsState()
    val notifSupport by settingsVm.notifSupport.collectAsState()
    val scope = rememberCoroutineScope()
    // Fetches the server list on open (GET /notifications) and caches it in
    // Room; offline the cached list above is what the user sees.
    fun refreshNotifications() {
        scope.launch {
            try {
                val response = container.api.listNotifications()
                val stored = response.data.map {
                    dz.kherja.app.data.local.StoredNotification(
                        id = it.id, kindRaw = it.type.name, title = it.title,
                        body = it.body, isRead = it.isRead,
                        createdAtMillis = System.currentTimeMillis()
                    )
                }
                container.database.notificationDao().insertAll(stored)
            } catch (e: Exception) {
                // Offline: the cached list above is what the user sees.
            }
        }
    }
    LaunchedEffect(Unit) { refreshNotifications() }
    LazyColumn(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        item {
            OfflineBanner()
            Text(stringResource(R.string.notifications_settings_title), style = MaterialTheme.typography.titleMedium)
            SettingRow(stringResource(R.string.notifications_rides), notifRides) {
                settingsVm.setNotifRides(it)
            }
            SettingRow(stringResource(R.string.notifications_parcels), notifParcels) {
                settingsVm.setNotifParcels(it)
            }
            SettingRow(stringResource(R.string.notifications_support_tickets), notifSupport) {
                settingsVm.setNotifSupport(it)
            }
        }
        if (notifications.isEmpty()) {
            item { Text(stringResource(R.string.notifications_empty), color = Color.Gray) }
        }
        items(notifications) { n ->
            Column(modifier = Modifier.padding(vertical = 8.dp)) {
                Text(n.title, style = MaterialTheme.typography.titleSmall)
                Text(n.body, style = MaterialTheme.typography.bodySmall, color = Color.Gray)
                Row {
                    TextButton(
                        onClick = {
                            scope.launch {
                                try {
                                    container.api.markNotificationRead(n.id)
                                } catch (e: Exception) {
                                    // Offline: the local mark still applies.
                                }
                                container.database.notificationDao().markRead(n.id)
                            }
                        },
                        enabled = !n.isRead
                    ) { Text(stringResource(R.string.notifications_mark_read)) }
                    if (n.isRead) {
                        Text(
                            stringResource(R.string.notifications_marked_read),
                            style = MaterialTheme.typography.bodySmall, color = Color.Gray,
                            modifier = Modifier.padding(vertical = 12.dp)
                        )
                    }
                }
            }
        }
        item {
            Button(onClick = { refreshNotifications() }, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.common_refresh))
            }
        }
    }
}
