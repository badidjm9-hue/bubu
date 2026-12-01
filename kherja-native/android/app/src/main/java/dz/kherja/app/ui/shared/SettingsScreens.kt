package dz.kherja.app.ui.shared

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Payment
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material.icons.filled.SupportAgent
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
import dz.kherja.app.ui.theme.Burgundy
import dz.kherja.app.ui.theme.BubuBloomToggle
import dz.kherja.app.ui.theme.BubuPaperPlaneSendButton
import dz.kherja.app.ui.theme.KherjaCard
import dz.kherja.app.ui.theme.KherjaChip
import dz.kherja.app.ui.theme.KherjaPrimaryButton
import dz.kherja.app.ui.theme.KherjaSecondaryButton
import dz.kherja.app.ui.theme.KherjaSectionHeader
import dz.kherja.app.ui.theme.KherjaStatusPill
import dz.kherja.app.ui.theme.KherjaTextButton
import dz.kherja.app.ui.theme.LightGray
import dz.kherja.app.ui.theme.RoyalBlue
import dz.kherja.app.ui.theme.SecondaryGray
import dz.kherja.app.ui.theme.screenBackground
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
    var showDeleteDialog by remember { mutableStateOf(false) }

    LazyColumn(modifier = Modifier.fillMaxSize().screenBackground().padding(16.dp)) {
        item { OfflineBanner() }
        item {
            KherjaSectionHeader(stringResource(R.string.settings_language))
            KherjaCard {
                Language.entries.forEach { lang ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clickable { settingsVm.setLanguage(lang) },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(lang.displayName, modifier = Modifier.weight(1f))
                        if (language == lang) {
                            Icon(
                                imageVector = Icons.Filled.Check,
                                contentDescription = null,
                                tint = RoyalBlue
                            )
                        }
                    }
                }
            }
        }
        item {
            KherjaSectionHeader(stringResource(R.string.settings_bubu))
            KherjaCard {
                // Bloom Toggle moment (UI Moments): six petals open in
                // sequence when the BUBU companion is switched on.
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        stringResource(R.string.settings_bubu_enabled),
                        modifier = Modifier.weight(1f)
                    )
                    BubuBloomToggle(
                        checked = bubuEnabled,
                        onCheckedChange = { settingsVm.setBubuEnabled(it) }
                    )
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
        }
        item {
            KherjaSectionHeader(stringResource(R.string.settings_notifications))
            KherjaCard {
                SettingRow(stringResource(R.string.settings_notifications_enabled), notificationsEnabled) {
                    settingsVm.setNotificationsEnabled(it)
                }
            }
        }
        item {
            // About: the real app version (BuildConfig.VERSION_NAME from
            // app/build.gradle.kts) — never a hardcoded string.
            KherjaCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(stringResource(R.string.settings_version), modifier = Modifier.weight(1f))
                    Text(BuildConfig.VERSION_NAME, color = Color.Gray)
                }
            }
        }
        item {
            KherjaSectionHeader(stringResource(R.string.support_category_account))
            KherjaCard {
                AccountRow(
                    icon = Icons.Filled.Sync,
                    title = stringResource(R.string.sync_title),
                    onClick = { navController.navigate(Routes.SYNC_LIST) }
                )
                AccountRow(
                    icon = Icons.Filled.SupportAgent,
                    title = stringResource(R.string.profile_support),
                    onClick = { navController.navigate(Routes.SUPPORT) }
                )
                AccountRow(
                    icon = Icons.Filled.Place,
                    title = stringResource(R.string.saved_places_title),
                    onClick = { navController.navigate(Routes.SAVED_PLACES) }
                )
                AccountRow(
                    icon = Icons.Filled.Payment,
                    title = stringResource(R.string.payment_methods_title),
                    onClick = { navController.navigate(Routes.PAYMENT_METHODS) }
                )
                AccountRow(
                    icon = Icons.Filled.PrivacyTip,
                    title = stringResource(R.string.legal_privacy_title),
                    onClick = { navController.navigate(Routes.PRIVACY) }
                )
                AccountRow(
                    icon = Icons.Filled.Description,
                    title = stringResource(R.string.legal_terms_title),
                    onClick = { navController.navigate(Routes.TERMS) }
                )
                AccountDestructiveRow(
                    title = stringResource(R.string.profile_delete_account),
                    onClick = { showDeleteDialog = true }
                )
                AccountDestructiveRow(
                    title = stringResource(R.string.settings_sign_out),
                    onClick = {
                        appState.signOut()
                        // Leave the app: back to phone entry with the whole
                        // back stack cleared (AUTH_PHONE is the graph start
                        // destination, so this works for rider and driver).
                        navController.navigate(Routes.AUTH_PHONE) {
                            popUpTo(Routes.AUTH_PHONE) { inclusive = true }
                        }
                    }
                )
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

/** List row inside the Account card: icon in a grey square + label + chevron. */
@Composable
private fun AccountRow(icon: ImageVector, title: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clickable(onClick = onClick),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .background(LightGray, RoundedCornerShape(10.dp)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = RoyalBlue,
                modifier = Modifier.size(20.dp)
            )
        }
        Text(
            title,
            modifier = Modifier.weight(1f).padding(start = 12.dp),
            style = MaterialTheme.typography.titleSmall
        )
        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = SecondaryGray
        )
    }
}

/** Burgundy text row (Delete account / Sign out) — full width, no pill fill. */
@Composable
private fun AccountDestructiveRow(title: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(onClick = onClick),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            title,
            color = Burgundy,
            fontWeight = FontWeight.SemiBold,
            fontSize = 15.sp
        )
    }
}

/**
 * Account deletion (DELETE /users/me, OTP re-check).
 * Step 1 explains exactly what is erased. Step 2 sends a fresh 4-digit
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
                        onValueChange = { otp = it.filter { c -> c.isDigit() }.take(4) },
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
                    enabled = !busy && otp.length == 4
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

    LazyColumn(modifier = Modifier.fillMaxSize().screenBackground().padding(16.dp)) {
        item { OfflineBanner() }
        if (pending.isEmpty()) {
            item { Text(stringResource(R.string.sync_none_pending), color = Color.Gray) }
        }
        items(pending) { record ->
            KherjaCard(modifier = Modifier.padding(vertical = 6.dp)) {
                Text(record.operation.raw, style = MaterialTheme.typography.titleSmall)
                Spacer(modifier = Modifier.height(4.dp))
                SyncStateBadge(record.syncState)
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    stringResource(R.string.sync_attempts_format, record.attempts),
                    style = MaterialTheme.typography.labelSmall, color = Color.Gray
                )
                record.lastError?.let {
                    Text(it, style = MaterialTheme.typography.labelSmall, color = Burgundy)
                }
            }
        }
        item {
            Spacer(modifier = Modifier.height(12.dp))
            KherjaPrimaryButton(
                text = stringResource(R.string.sync_retry_now),
                onClick = {
                    scope.launch {
                        container.syncService.syncAll()
                        container.syncService.scheduleBackgroundSync()
                    }
                },
                enabled = isOnline
            )
        }
    }
}

private fun ticketStatusColor(status: String): Color = when (status) {
    "resolved", "closed" -> Color(0xFF15803D)
    "in_progress" -> Color(0xFFED8A00)
    else -> RoyalBlue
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

    LazyColumn(modifier = Modifier.fillMaxSize().screenBackground().padding(16.dp)) {
        item {
            OfflineBanner()
            KherjaSectionHeader(stringResource(R.string.profile_support_new))
            Text(stringResource(R.string.support_category), style = MaterialTheme.typography.titleSmall)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(vertical = 8.dp)
            ) {
                listOf(
                    "ride" to R.string.support_category_ride,
                    "parcel" to R.string.support_category_parcel,
                    "payment" to R.string.support_category_payment,
                    "account" to R.string.support_category_account,
                    "driver" to R.string.support_category_driver,
                    "other" to R.string.support_category_other
                ).forEach { (value, labelRes) ->
                    KherjaChip(
                        selected = category == value,
                        onClick = { category = value },
                        label = stringResource(labelRes),
                        modifier = Modifier.padding(end = 8.dp)
                    )
                }
            }
            KherjaCard {
                OutlinedTextField(
                    value = subject, onValueChange = { subject = it },
                    label = { Text(stringResource(R.string.profile_support_subject)) },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = message, onValueChange = { message = it },
                    label = { Text(stringResource(R.string.profile_support_message)) },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 4
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
            // Paper Plane Send moment (UI Moments): the plane flies off
            // and the label reads "Sent" — the ticket is created at once,
            // the flight is feedback only.
            BubuPaperPlaneSendButton(
                text = stringResource(R.string.common_confirm),
                sentText = stringResource(R.string.profile_support_sent),
                onSend = {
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
                enabled = subject.isNotBlank() && message.isNotBlank()
            )
            if (sent) Text(stringResource(R.string.profile_support_sent))
            error?.let { Text(it, color = Burgundy) }
            Spacer(modifier = Modifier.height(16.dp))
            KherjaSectionHeader(stringResource(R.string.support_my_tickets))
            if (tickets.isEmpty()) {
                Text(stringResource(R.string.support_ticket_empty), color = Color.Gray)
            }
        }
        items(tickets) { ticket ->
            KherjaCard(modifier = Modifier.padding(vertical = 6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(ticket.subject, style = MaterialTheme.typography.titleSmall)
                        Text(
                            "${supportCategoryLabelRes(ticket.category)?.let { stringResource(it) } ?: ticket.category} · ${supportStatusLabelRes(ticket.status)?.let { stringResource(it) } ?: ticket.status}",
                            style = MaterialTheme.typography.bodySmall, color = Color.Gray
                        )
                    }
                    KherjaStatusPill(
                        text = supportStatusLabelRes(ticket.status)?.let { stringResource(it) } ?: ticket.status,
                        color = ticketStatusColor(ticket.status)
                    )
                }
            }
        }
    }
}

/** Payment methods: cash works; digital is clearly marked "coming soon" — no real charge. */
@Composable
fun PaymentMethodsScreen() {
    Column(modifier = Modifier.fillMaxSize().screenBackground().padding(16.dp)) {
        OfflineBanner()
        Text(stringResource(R.string.payment_methods_title), style = MaterialTheme.typography.headlineSmall)
        Spacer(modifier = Modifier.height(12.dp))
        KherjaCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Filled.CheckCircle,
                    contentDescription = null,
                    tint = Color(0xFF15803D),
                    modifier = Modifier.size(24.dp)
                )
                Column(modifier = Modifier.padding(start = 12.dp)) {
                    Text(stringResource(R.string.payment_cash), style = MaterialTheme.typography.titleMedium)
                    Text(stringResource(R.string.payment_cash_working), style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
        Spacer(modifier = Modifier.height(12.dp))
        KherjaCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Filled.CreditCard,
                    contentDescription = null,
                    tint = SecondaryGray,
                    modifier = Modifier.size(24.dp)
                )
                Column(modifier = Modifier.padding(start = 12.dp)) {
                    Text(
                        stringResource(R.string.payment_card),
                        style = MaterialTheme.typography.titleMedium,
                        color = SecondaryGray
                    )
                    Text(
                        stringResource(R.string.payment_digital_soon),
                        style = MaterialTheme.typography.bodyMedium,
                        color = SecondaryGray
                    )
                    Text(stringResource(R.string.payment_edahabia), color = Color.Gray)
                }
            }
        }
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
    LazyColumn(modifier = Modifier.fillMaxSize().screenBackground().padding(16.dp)) {
        item {
            OfflineBanner()
            KherjaSectionHeader(stringResource(R.string.notifications_settings_title))
            KherjaCard {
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
        }
        if (notifications.isEmpty()) {
            item { Text(stringResource(R.string.notifications_empty), color = Color.Gray) }
        } else {
            // P-13 activity list: the notifications sit in ONE white card
            // as stacked rows separated by dividers (title, body, time is
            // the notification's own text), not one card per row.
            item {
                KherjaCard(modifier = Modifier.padding(vertical = 6.dp)) {
                    Column {
                        notifications.forEachIndexed { index, n ->
                            if (index > 0) {
                                HorizontalDivider(
                                    color = LightGray,
                                    modifier = Modifier.padding(vertical = 8.dp)
                                )
                            }
                            Text(n.title, style = MaterialTheme.typography.titleSmall)
                            Text(n.body, style = MaterialTheme.typography.bodySmall, color = Color.Gray)
                            Row {
                                KherjaTextButton(
                                    text = stringResource(R.string.notifications_mark_read),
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
                                )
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
                }
            }
        }
        item {
            Spacer(modifier = Modifier.height(12.dp))
            KherjaSecondaryButton(
                text = stringResource(R.string.common_refresh),
                onClick = { refreshNotifications() }
            )
        }
    }
}
