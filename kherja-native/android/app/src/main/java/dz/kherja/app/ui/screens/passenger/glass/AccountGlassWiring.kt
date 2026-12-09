package dz.kherja.app.ui.screens.passenger.glass

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.navigation.NavController
import dz.kherja.app.BuildConfig
import dz.kherja.app.R
import dz.kherja.app.data.model.Language
import dz.kherja.app.data.model.NotificationType
import dz.kherja.app.data.model.Payment
import dz.kherja.app.data.model.PaymentStatus
import dz.kherja.app.data.model.RideStatus
import dz.kherja.app.data.model.SavedAddress
import dz.kherja.app.data.model.SupportTicket
import dz.kherja.app.data.model.Transaction
import dz.kherja.app.data.model.UpdateProfileRequest
import dz.kherja.app.ui.glass.BubuStatus
import dz.kherja.app.ui.glass.BubuTheme
import dz.kherja.app.ui.glass.BubuValidation
import dz.kherja.app.ui.glass.BubuFormat
import dz.kherja.app.ui.glass.bubuLang
import dz.kherja.app.ui.navigation.AppState
import dz.kherja.app.ui.navigation.Routes
import dz.kherja.app.ui.shared.formatIsoDate
import dz.kherja.app.ui.shared.rideStatusLabelRes
import dz.kherja.app.ui.shared.supportCategoryLabelRes
import dz.kherja.app.ui.shared.supportStatusLabelRes
import dz.kherja.app.ui.viewmodel.LegalViewModel
import dz.kherja.app.ui.viewmodel.PassengerViewModel
import dz.kherja.app.ui.viewmodel.SavedPlacesViewModel
import dz.kherja.app.ui.viewmodel.SettingsViewModel
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date

private fun rideBadge(s: RideStatus) = when (s) { RideStatus.COMPLETED -> BubuStatus.Success; RideStatus.CANCELLED, RideStatus.NO_DRIVER_FOUND -> BubuStatus.Danger; else -> BubuStatus.Info }
private fun fmtDate(ms: Long): String = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(ms))
private fun ticketBadge(s: String) = when (s) { "resolved", "closed" -> BubuStatus.Success; "in_progress" -> BubuStatus.Warning; else -> BubuStatus.Info }

// ---- P49
@Composable
fun MyTripsScreenGlass(vm: PassengerViewModel, nav: NavController) {
    val history by vm.history.collectAsState(initial = null)
    var filter by remember { mutableStateOf(0) }; var refreshed by remember { mutableStateOf(false) }; val online by rememberOnline()
    LaunchedEffect(Unit) { vm.refreshHistory(); kotlinx.coroutines.delay(1500); refreshed = true }
    val all = history.orEmpty()
    val shown = all.filter { when (filter) { 1 -> it.status == RideStatus.COMPLETED; 2 -> it.status == RideStatus.CANCELLED || it.status == RideStatus.NO_DRIVER_FOUND; else -> it.status != RideStatus.COMPLETED && it.status != RideStatus.CANCELLED && it.status != RideStatus.NO_DRIVER_FOUND } }
    val items = shown.map { TripListItem(it.id, "${it.pickupName} → ${it.destinationName}", fmtDate(it.createdAtMillis),
        when (it.syncState) { dz.kherja.app.data.model.SyncState.PENDING_SYNC -> stringResource(R.string.ob_waiting_network); dz.kherja.app.data.model.SyncState.SYNC_FAILED -> stringResource(R.string.ob_not_sent); else -> stringResource(rideStatusLabelRes(it.status)) },
        when (it.syncState) { dz.kherja.app.data.model.SyncState.PENDING_SYNC -> BubuStatus.Warning; dz.kherja.app.data.model.SyncState.SYNC_FAILED -> BubuStatus.Danger; else -> rideBadge(it.status) }, it.fareDzd, if (it.vehicleType.equals("motorcycle", true)) "motorcycle" else "car") }
    BubuTheme {
        MyTripsContent(MyTripsUiState(loading = history == null || (all.isEmpty() && !refreshed), items = items, filter = filter, offline = !online),
            MyTripsActions(onFilter = { filter = it }, onOpen = { nav.navigate("trip_details/$it") }, onRetry = { vm.refreshHistory() }, onBook = { nav.navigate(Routes.BOOK_RIDE) }, onBell = { nav.navigate(Routes.NOTIFICATIONS) }))
    }
}

// ---- P50
@Composable
fun TripDetailsScreenGlass(rideId: String, vm: PassengerViewModel, nav: NavController) {
    val history by vm.history.collectAsState(initial = null)
    val r = history?.firstOrNull { it.id == rideId }
    val tripCtx = androidx.compose.ui.platform.LocalContext.current
    val memory = remember { RideMemory(tripCtx) }
    BubuTheme {
        TripDetailsContent(
            if (history == null) TripDetailsUiState(loading = true) else if (r == null) TripDetailsUiState(notFound = true) else TripDetailsUiState(
                pickup = r.pickupName, dropoff = r.destinationName, statusText = when (r.syncState) { dz.kherja.app.data.model.SyncState.PENDING_SYNC -> stringResource(R.string.ob_waiting_network); dz.kherja.app.data.model.SyncState.SYNC_FAILED -> stringResource(R.string.ob_not_sent); else -> stringResource(rideStatusLabelRes(r.status)) },
                status = when (r.syncState) { dz.kherja.app.data.model.SyncState.PENDING_SYNC -> BubuStatus.Warning; dz.kherja.app.data.model.SyncState.SYNC_FAILED -> BubuStatus.Danger; else -> rideBadge(r.status) }, fareDzd = r.fareDzd,
                vehicle = stringResource(if (r.vehicleType.equals("motorcycle", true)) R.string.gp_vehicle_moto else R.string.gp_vehicle_car), driverName = r.driverName, date = fmtDate(r.createdAtMillis), paymentCash = r.paymentMethod == "cash"),
            TripDetailsActions(onBack = { nav.popBackStack() }, onSupport = { nav.navigate(Routes.SUPPORT) }, onBookAgain = {
                // Same destination, from where the passenger is NOW (GPS). The stored trip only has names, so the coordinates come
                // from the remembered recent places when that destination was requested from this phone.
                r?.let {
                    startRideRequest(vm, memory)
                    val known = memory.recents().firstOrNull { p -> p.displayName == it.destinationName || p.addressText == it.destinationName }
                    vm.setDestination(known ?: dz.kherja.app.data.model.Place(addressText = it.destinationName))
                    nav.navigate(Routes.RIDE_FARE)
                } ?: nav.navigate(Routes.RIDE_DESTINATION)
            })
        )
    }
}

// ---- P55 / P56
@Composable
private fun txTitle(t: Transaction) = stringResource(when (t.kind) { "ride_fare" -> R.string.gs_tx_ride; "parcel_fee" -> R.string.gs_tx_parcel; "refund" -> R.string.gs_tx_refund; else -> R.string.gs_tx_other })

@Composable
fun WalletScreenGlass(nav: NavController) {
    val c = rememberContainer(); val online by rememberOnline(); var state by remember { mutableStateOf("loading") }; var list by remember { mutableStateOf(emptyList<Transaction>()) }
    var reload by remember { mutableStateOf(0) }
    LaunchedEffect(reload) { state = "loading"; try { list = c.api.listPayments().data; state = "ok" } catch (e: Exception) { state = "error" } }
    val lang = bubuLang()
    val items = list.map { t -> val neg = t.kind != "refund"; PaymentItem(t.id ?: t.createdAt.orEmpty(), txTitle(t), formatIsoDate(t.createdAt), (if (neg) "-" else "+") + BubuFormat.money(t.amountDzd, lang), !neg) }
    BubuTheme {
        WalletContent(WalletUiState(loading = state == "loading", error = state == "error", items = items, offline = !online),
            WalletActions(onBack = { nav.popBackStack() }, onOpen = { nav.navigate("payment_details/$it") }, onRetry = { reload++ }, onMethods = { nav.navigate(Routes.PAYMENT_METHODS) }))
    }
}

@Composable
fun PaymentDetailsScreenGlass(id: String, nav: NavController) {
    val c = rememberContainer(); var tx by remember { mutableStateOf<Transaction?>(null) }; var pay by remember { mutableStateOf<Payment?>(null) }; var err by remember { mutableStateOf(false) }; var reload by remember { mutableStateOf(0) }
    LaunchedEffect(reload) { err = false; try { tx = c.api.listPayments().data.firstOrNull { (it.id ?: it.createdAt) == id }; if (tx == null) err = true; tx?.paymentId?.let { pay = try { c.api.getPayment(it) } catch (e: Exception) { null } } } catch (e: Exception) { err = true } }
    val t = tx; val lang = bubuLang()
    BubuTheme {
        PaymentDetailsContent(
            if (t == null) PaymentDetailsUiState(loading = !err, error = err) else PaymentDetailsUiState(
                title = txTitle(t), amountText = BubuFormat.money(t.amountDzd, lang), dateText = formatIsoDate(t.createdAt), description = t.description,
                method = pay?.let { stringResource(if (it.method == dz.kherja.app.data.model.PaymentMethod.CASH) R.string.gp_pay_cash else R.string.gs_digital_method) },
                statusText = pay?.let { stringResource(if (it.status == PaymentStatus.PAID) R.string.gp_status_paid else R.string.gp_status_pending) }, reference = pay?.providerReference),
            PaymentDetailsActions(onBack = { nav.popBackStack() }, onRetry = { reload++ }, onSupport = { nav.navigate(Routes.SUPPORT) })
        )
    }
}

@Composable
fun PaymentMethodsScreenGlass(nav: NavController) { BubuTheme { PaymentMethodsContent(PaymentMethodsActions { nav.popBackStack() }) } }

// ---- P57
@Composable
fun NotificationsScreenGlass(nav: NavController) {
    val c = rememberContainer(); val online by rememberOnline(); val scope = rememberCoroutineScope()
    val list by c.database.notificationDao().observeAll().collectAsState(initial = emptyList())
    var loading by remember { mutableStateOf(true) }
    val liveData = remember { mutableMapOf<String, kotlinx.serialization.json.JsonObject?>() } // ids for deep links (the Room cache stores no payload)
    fun refresh() { scope.launch { loading = true; try { c.database.notificationDao().insertAll(c.api.listNotifications().data.also { l -> l.forEach { liveData[it.id] = it.data } }.map { dz.kherja.app.data.local.StoredNotification(it.id, it.type.name, it.title, it.body, it.isRead, System.currentTimeMillis()) }) } catch (_: Exception) {}; loading = false } }
    LaunchedEffect(Unit) { refresh() }
    val items = list.map { NotificationItem(it.id, it.title, it.body, it.isRead, when (runCatching { NotificationType.valueOf(it.kindRaw) }.getOrNull()) { NotificationType.PARCEL_UPDATE -> "parcel"; NotificationType.SCHEDULED_DRIVER_ASSIGNED, NotificationType.AI_BOOKING_CONFIRMED -> "check_circle"; NotificationType.SCHEDULED_DRIVER_LOST, NotificationType.SCHEDULED_NO_DRIVER, NotificationType.SCHEDULED_NO_REPLACEMENT -> "warning"; NotificationType.SCHEDULED_RIDE_REMINDER, NotificationType.SCHEDULED_SEARCHING -> "schedule"; NotificationType.ROUTINE_GENERATED -> "sync"; NotificationType.PAYMENT -> "payment"; NotificationType.SUPPORT_REPLY -> "support"; NotificationType.RATING -> "star"; else -> "notifications" }) }
    fun read(id: String) { scope.launch { try { c.api.markNotificationRead(id) } catch (_: Exception) {}; c.database.notificationDao().markRead(id) } }
    BubuTheme {
        NotificationsContent(NotificationsUiState(items, loading, !online), NotificationsActions(onBack = { nav.popBackStack() }, onRead = { id -> read(id); list.firstOrNull { it.id == id }?.let { n -> dz.kherja.app.ui.screens.passenger.ai.aiNotificationRoute(n.kindRaw, liveData[id])?.let { r -> if (PassengerFeatures(c.capabilities.capabilities.value).scheduledRides) nav.navigate(r) } } }, onRefresh = ::refresh, onReadAll = { list.filter { !it.isRead }.forEach { read(it.id) } }))
    }
}

// ---- P58
@Composable
fun ProfileScreenGlass(appState: AppState, nav: NavController, outerNav: NavController) {
    val c = rememberContainer(); val u = appState.currentUser
    val features = PassengerFeatures(c.capabilities.capabilities.collectAsState().value)
    val notes by c.database.notificationDao().observeAll().collectAsState(initial = emptyList())
    BubuTheme {
        ProfileContent(ProfileUiState(u?.fullName.orEmpty(), u?.phone.orEmpty(), u?.averageRating, u?.ratingsCount ?: 0, notes.count { !it.isRead }),
            ProfileActions(onScheduled = if (features.scheduledRides) ({ nav.navigate(dz.kherja.app.ui.screens.passenger.ai.AiRoutes.scheduled()) }) else null, onRoutines = if (features.routines) ({ nav.navigate(dz.kherja.app.ui.screens.passenger.ai.AiRoutes.ROUTINES) }) else null, onMemory = if (features.assistant) ({ nav.navigate(dz.kherja.app.ui.screens.passenger.ai.AiRoutes.MEMORY) }) else null, onEmergencyContacts = { nav.navigate(Routes.EMERGENCY_CONTACTS) }, onMesh = if (features.mesh) ({ nav.navigate(dz.kherja.app.ui.screens.mesh.MeshEntry.PASSENGER_HUB) }) else null, onEdit = { nav.navigate(Routes.EDIT_PROFILE) }, onTrips = { nav.navigate(Routes.MY_RIDES) }, onDeliveries = { nav.navigate(Routes.ACTIVITY) }, onParcels = { nav.navigate("my_parcels") },
                onPayments = { nav.navigate(Routes.WALLET) }, onSaved = { nav.navigate(Routes.SAVED_PLACES) }, onSettings = { nav.navigate(Routes.SETTINGS) }, onSupport = { nav.navigate(Routes.SUPPORT) },
                onBell = { nav.navigate(Routes.NOTIFICATIONS) }, onSignOut = { appState.signOut(); outerNav.navigate(Routes.AUTH_PHONE) { popUpTo(0) { inclusive = true } } }))
    }
}

// ---- P59
@Composable
fun EditProfileScreenGlass(appState: AppState, nav: NavController) {
    val c = rememberContainer(); val scope = rememberCoroutineScope(); val u = appState.currentUser
    var name by remember { mutableStateOf(u?.fullName.orEmpty()) }; var email by remember { mutableStateOf("") }
    var gender by remember { mutableStateOf(u?.gender) }
    var ne by remember { mutableStateOf(false) }; var ee by remember { mutableStateOf(false) }; var saving by remember { mutableStateOf(false) }; var saved by remember { mutableStateOf(false) }; var failed by remember { mutableStateOf(false) }
    BubuTheme {
        EditProfileContent(EditProfileUiState(name, email, u?.phone.orEmpty(), ne, ee, saving, saved, failed, gender, !dz.kherja.app.AppFlavor.IS_DRIVER_APP), EditProfileActions(
            onGender = { gender = it; saved = false },
            onBack = { nav.popBackStack() }, onName = { name = it; ne = false; saved = false }, onEmail = { email = it; ee = false; saved = false },
            onSave = {
                ne = !BubuValidation.name(name); ee = !BubuValidation.email(email)
                if (!ne && !ee) scope.launch { saving = true; failed = false
                    try { val updated = c.api.updateMyProfile(UpdateProfileRequest(fullName = name.trim(), email = email.trim().ifBlank { null }, gender = gender.takeIf { it != u?.gender })); appState.signIn(updated); saved = true } catch (e: Exception) { failed = true }
                    saving = false }
            }))
    }
}

// ---- P60
@Composable
fun SavedPlacesScreenGlass(vm: SavedPlacesViewModel, nav: NavController) {
    val places by vm.places.collectAsState(); val loading by vm.loading.collectAsState(); val failed by vm.loadFailed.collectAsState(); val msg by vm.message.collectAsState(); val online by rememberOnline()
    var form by remember { mutableStateOf(false) }; var editing by remember { mutableStateOf<SavedAddress?>(null) }
    var label by remember { mutableStateOf("home") }; var name by remember { mutableStateOf("") }; var addr by remember { mutableStateOf("") }; var addrErr by remember { mutableStateOf(false) }; var saving by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { vm.refresh() }
    BubuTheme {
        SavedPlacesContent(
            SavedPlacesUiState(loading, failed, places.map { SavedPlaceItem(it.id.orEmpty(), it.label, it.name?.takeIf { n -> n.isNotBlank() } ?: it.label.replaceFirstChar { c -> c.uppercase() }, it.addressText) },
                form, editing?.id, label, name, addr, addrErr, saving, if (msg != null && msg != "saved" && msg != "deleted") msg else null, !online),
            SavedPlacesActions(
                onBack = { nav.popBackStack() }, onRetry = { vm.refresh() }, onAdd = { editing = null; label = "home"; name = ""; addr = ""; form = true },
                onEdit = { p -> editing = places.firstOrNull { it.id == p.id }; name = editing?.name.orEmpty(); addr = p.address; form = true },
                onDelete = { p -> places.firstOrNull { it.id == p.id }?.let(vm::delete) }, onLabel = { label = it }, onName = { name = it }, onAddress = { addr = it; addrErr = false },
                onCancelForm = { form = false },
                onSave = { if (addr.isBlank()) addrErr = true else { saving = true; val done = { saving = false; form = false }; val e = editing; if (e == null) vm.add(label, name.ifBlank { null }, addr.trim(), done) else vm.update(e, name.ifBlank { null }, addr.trim(), done) } }
            )
        )
    }
}

// ---- P61 / X12
@Composable
fun SupportScreenGlass(nav: NavController) {
    val c = rememberContainer(); val online by rememberOnline(); var state by remember { mutableStateOf("loading") }; var list by remember { mutableStateOf(emptyList<SupportTicket>()) }; var reload by remember { mutableStateOf(0) }
    LaunchedEffect(reload) { state = "loading"; try { list = c.api.listSupportTickets().data; state = "ok" } catch (e: Exception) { state = "error" } }
    val items = list.map { t -> TicketItem(t.id.orEmpty(), t.subject, supportCategoryLabelRes(t.category)?.let { stringResource(it) } ?: t.category, supportStatusLabelRes(t.status)?.let { stringResource(it) } ?: t.status, ticketBadge(t.status)) }
    BubuTheme {
        SupportContent(SupportUiState(state == "loading", state == "error", items, !online), SupportActions(onBack = { nav.popBackStack() }, onNew = { nav.navigate("support_new") }, onOpen = { nav.navigate("support_ticket/$it") }, onRetry = { reload++ }, onBubu = if (PassengerFeatures(c.capabilities.capabilities.collectAsState().value).assistant) ({ nav.navigate(Routes.BUBU_CHAT) }) else null))
    }
}

@Composable
fun NewTicketScreenGlass(nav: NavController) {
    val c = rememberContainer(); val scope = rememberCoroutineScope()
    var cat by remember { mutableStateOf("other") }; var subject by remember { mutableStateOf("") }; var message by remember { mutableStateOf("") }
    var se by remember { mutableStateOf(false) }; var me by remember { mutableStateOf(false) }; var sending by remember { mutableStateOf(false) }; var failed by remember { mutableStateOf(false) }
    BubuTheme {
        NewTicketContent(NewTicketUiState(cat, subject, message, se, me, sending, failed), NewTicketActions(
            onBack = { nav.popBackStack() }, onCategory = { cat = it }, onSubject = { subject = it; se = false }, onMessage = { message = it; me = false },
            onSend = {
                se = subject.isBlank(); me = message.isBlank()
                if (!se && !me) scope.launch { sending = true; failed = false
                    try { c.api.createSupportTicket(java.util.UUID.randomUUID().toString(), dz.kherja.app.data.model.CreateSupportTicketRequest(subject = subject.trim(), category = cat, message = message.trim())); nav.popBackStack() } catch (e: Exception) { failed = true }
                    sending = false }
            }))
    }
}

@Composable
fun TicketDetailScreenGlass(id: String, nav: NavController) {
    val c = rememberContainer(); val scope = rememberCoroutineScope()
    var ticket by remember { mutableStateOf<SupportTicket?>(null) }; var err by remember { mutableStateOf(false) }; var reply by remember { mutableStateOf("") }; var sending by remember { mutableStateOf(false) }; var failed by remember { mutableStateOf(false) }; var reload by remember { mutableStateOf(0) }
    LaunchedEffect(reload) { err = false; try { ticket = c.api.getSupportTicket(id) } catch (e: Exception) { err = true } }
    val t = ticket
    BubuTheme {
        TicketDetailContent(
            if (t == null) TicketDetailUiState(loading = !err, error = err) else TicketDetailUiState(
                subject = t.subject, statusText = supportStatusLabelRes(t.status)?.let { stringResource(it) } ?: t.status, status = ticketBadge(t.status), closed = t.status == "closed",
                messages = t.messages.map { TicketMessageItem(it.author == "user", it.message, formatIsoDate(it.createdAt)) }, reply = reply, sending = sending, failed = failed),
            TicketDetailActions(onBack = { nav.popBackStack() }, onReply = { reply = it }, onRetry = { reload++ },
                onSend = { scope.launch { sending = true; failed = false; try { ticket = c.api.replyMyTicket(id, dz.kherja.app.data.model.ReplyTicketRequest(reply.trim())); reply = "" } catch (e: Exception) { failed = true }; sending = false } },
                onClose = { scope.launch { try { ticket = c.api.closeMyTicket(id) } catch (e: Exception) { failed = true } } })
        )
    }
}

// ---- P62
@Composable
fun SettingsScreenGlass(appState: AppState, settingsVm: SettingsViewModel, nav: NavController, outerNav: NavController) {
    val c = rememberContainer(); val themeCtx = androidx.compose.ui.platform.LocalContext.current
    val lang by settingsVm.language.collectAsState(); val ne by settingsVm.notificationsEnabled.collectAsState(); val nr by settingsVm.notifRides.collectAsState()
    val np by settingsVm.notifParcels.collectAsState(); val ns by settingsVm.notifSupport.collectAsState(); val be by settingsVm.bubuEnabled.collectAsState(); val bad by settingsVm.bubuAnimationsDisabled.collectAsState()
    val splashStyle by settingsVm.splashStyle.collectAsState(); val splashSound by settingsVm.splashSound.collectAsState()
    val pending by c.syncService.pending.collectAsState()
    BubuTheme {
        SettingsContent(SettingsUiState(lang.displayName, ne, nr, np, ns, be, !bad, BuildConfig.VERSION_NAME, pending.size, splashStyle == dz.kherja.app.ui.screens.shared.SplashStyle.CLASSIC, splashSound, dz.kherja.app.ui.screens.shared.ThemePrefs(themeCtx).style.key), SettingsActions(
            onTheme = { key -> dz.kherja.app.ui.screens.shared.ThemeSwitch.set(themeCtx, dz.kherja.app.ui.screens.shared.ThemeStyle.fromKey(key)) },
            onSplashClassic = { settingsVm.setSplashStyle(if (it) dz.kherja.app.ui.screens.shared.SplashStyle.CLASSIC else dz.kherja.app.ui.screens.shared.SplashStyle.AQUA) }, onSplashSound = settingsVm::setSplashSound,
            onBack = { nav.popBackStack() }, onLanguage = { nav.navigate(Routes.LANGUAGE) }, onNotifications = settingsVm::setNotificationsEnabled, onNotifRides = settingsVm::setNotifRides,
            onNotifParcels = settingsVm::setNotifParcels, onNotifSupport = settingsVm::setNotifSupport, onBubu = settingsVm::setBubuEnabled, onBubuAnim = { settingsVm.setBubuAnimationsEnabled(it) },
            onSync = { nav.navigate(Routes.SYNC_LIST) }, onPrivacy = { nav.navigate(Routes.PRIVACY_SECURITY) }, onSaved = { nav.navigate(Routes.SAVED_PLACES) }, onPayments = { nav.navigate(Routes.PAYMENT_METHODS) },
            onSupport = { nav.navigate(Routes.SUPPORT) }, onSignOut = { appState.signOut(); outerNav.navigate(Routes.AUTH_PHONE) { popUpTo(0) { inclusive = true } } }))
    }
}

@Composable
fun LanguageScreenGlass(settingsVm: SettingsViewModel, nav: NavController?, onContinue: (() -> Unit)? = null) {
    val lang by settingsVm.language.collectAsState()
    BubuTheme {
        LanguageContent(LanguageUiState(Language.values().map { LanguageItem(it.code, it.displayName) }, lang.code, showContinue = onContinue != null),
            LanguageActions(onBack = nav?.let { n -> { n.popBackStack(); Unit } }, onSelect = { code -> Language.values().firstOrNull { it.code == code }?.let(settingsVm::setLanguage) }, onContinue = { onContinue?.invoke() }))
    }
}

// ---- P63
@Composable
fun PrivacySecurityScreenGlass(appState: AppState, nav: NavController, outerNav: NavController) {
    BubuTheme {
        PrivacySecurityContent(PrivacySecurityActions(onBack = { nav.popBackStack() }, onPrivacy = { nav.navigate(Routes.PRIVACY) }, onTerms = { nav.navigate(Routes.TERMS) },
            onDelete = { nav.navigate("delete_account") }, onSignOut = { appState.signOut(); outerNav.navigate(Routes.AUTH_PHONE) { popUpTo(0) { inclusive = true } } }))
    }
}

// ---- P64
@Composable
fun DeleteAccountScreenGlass(appState: AppState, nav: NavController, outerNav: NavController) {
    val c = rememberContainer(); val scope = rememberCoroutineScope(); val phone = appState.currentUser?.phone.orEmpty()
    var sent by remember { mutableStateOf(false) }; var otp by remember { mutableStateOf("") }; var busy by remember { mutableStateOf(false) }; var err by remember { mutableStateOf(false) }; var sendFailed by remember { mutableStateOf(false) }
    BubuTheme {
        DeleteAccountContent(DeleteAccountUiState(phone, sent, otp, busy, err, sendFailed), DeleteAccountActions(
            onBack = { nav.popBackStack() }, onOtp = { otp = it; err = false },
            onSendCode = { scope.launch { busy = true; sendFailed = false; if (c.authService.sendDeleteOtp(phone)) sent = true else sendFailed = true; busy = false } },
            onDelete = { scope.launch { busy = true; err = false; if (c.authService.deleteAccount(otp)) { appState.signOut(); outerNav.navigate(Routes.AUTH_PHONE) { popUpTo(0) { inclusive = true } } } else err = true; busy = false } }))
    }
}

// ---- P65
@Composable
fun LegalScreenGlass(kind: String, settingsVm: SettingsViewModel, legalVm: LegalViewModel, nav: NavController) {
    val lang by settingsVm.language.collectAsState(); val doc by legalVm.document.collectAsState(); val cached by legalVm.isCachedCopy.collectAsState(); val loading by legalVm.isLoading.collectAsState(); val online by rememberOnline()
    var reload by remember { mutableStateOf(0) }
    LaunchedEffect(kind, lang, reload) { legalVm.load(kind, lang) }
    BubuTheme {
        LegalContent(LegalUiState(kind == "privacy", loading, !loading && doc == null, doc?.body, doc?.updatedAt, cached, !online), LegalActions(onBack = { nav.popBackStack() }, onRetry = { reload++ }))
    }
}

// ---- X03
@Composable
fun SyncListScreenGlass(nav: NavController) {
    val c = rememberContainer(); val scope = rememberCoroutineScope(); val pending by c.syncService.pending.collectAsState(); val online by rememberOnline()
    val items = pending.map { SyncItem(it.operation.raw, stringResource(when (it.syncState) { dz.kherja.app.data.model.SyncState.SYNC_FAILED -> R.string.gs_sync_failed; else -> R.string.gp_status_pending }), if (it.syncState == dz.kherja.app.data.model.SyncState.SYNC_FAILED) BubuStatus.Danger else BubuStatus.Warning, it.attempts, it.lastError) }
    BubuTheme { SyncListContent(SyncUiState(items, online), SyncActions(onBack = { nav.popBackStack() }, onRetry = { scope.launch { c.syncService.syncAll(retryFailed = true); c.syncService.scheduleBackgroundSync() } })) }
}
