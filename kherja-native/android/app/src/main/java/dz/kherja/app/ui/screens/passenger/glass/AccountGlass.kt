@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package dz.kherja.app.ui.screens.passenger.glass

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import dz.kherja.app.ui.glass.BubuRadius
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.background
import androidx.compose.ui.draw.clip
import dz.kherja.app.R
import dz.kherja.app.ui.glass.*
import dz.kherja.app.ui.glass.Text

// ============================================================================ P49 — my trips
data class TripListItem(val id: String, val title: String, val subtitle: String, val statusText: String, val status: BubuStatus, val fareDzd: Double, val vehicleIcon: String)
data class MyTripsUiState(val loading: Boolean = false, val error: Boolean = false, val items: List<TripListItem> = emptyList(), val filter: Int = 0, val offline: Boolean = false)
data class MyTripsActions(val onFilter: (Int) -> Unit = {}, val onOpen: (String) -> Unit = {}, val onRetry: () -> Unit = {}, val onBook: () -> Unit = {}, val onBell: () -> Unit = {})

@Composable
fun MyTripsContent(state: MyTripsUiState, actions: MyTripsActions, bottomInset: Dp = 104.dp) {
    // Stitch p49: headline-lg title + circle button · segmented Active/Completed/Cancelled · stacked trip cards
    StitchPage(
        centered = false, gap = 16.dp, bottomPad = 0.dp,
        header = {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Text(stringResource(R.string.gs_tab_trips), style = BubuType.title)
                dz.kherja.app.ui.glass.GlassIconButton("notifications", actions.onBell, dot = false)
            }
        },
    ) {
        OfflineStrip(state.offline)
        BubuSegmentedTabs(listOf(stringResource(R.string.gs_filter_active), stringResource(R.string.gs_filter_done), stringResource(R.string.gs_filter_cancelled)), state.filter, actions.onFilter)
        Reveal(state.loading) {
          when {
              state.loading -> { SkeletonCard(lines = 3); SkeletonCard(lines = 3); SkeletonCard(lines = 3) }
              state.error -> ErrorState(stringResource(R.string.gp_list_error), body = stringResource(R.string.gp_list_error_body), retryText = stringResource(R.string.gp_retry), onRetry = actions.onRetry)
              state.items.isEmpty() -> EmptyState(stringResource(R.string.gs_trips_empty), body = stringResource(R.string.gs_trips_empty_body), actionText = stringResource(R.string.home_book_ride), onAction = actions.onBook, illustration = "route_dots")
              else -> state.items.forEach { t ->
                  GlassCard(Modifier.fillMaxWidth(), onClick = { actions.onOpen(t.id) }, contentPadding = 16.dp) {
                      Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                          StatusBadge(t.statusText, t.status)
                          Text(money(t.fareDzd) + " • " + stringResource(R.string.gs_cash), style = BubuType.label)
                      }
                      Text(t.title, style = BubuType.section, modifier = Modifier.padding(top = 10.dp), maxLines = 2)
                      Text(t.subtitle, style = BubuType.body.copy(color = BubuColor.TextSecondary), modifier = Modifier.padding(top = 2.dp), maxLines = 2)
                  }
              }
          }
        }
        Spacer(Modifier.height(bottomInset))
    }
}

// ============================================================================ P50 — trip details
data class TripDetailsUiState(
    val loading: Boolean = false, val notFound: Boolean = false, val pickup: String = "", val dropoff: String = "", val statusText: String = "", val status: BubuStatus = BubuStatus.Info,
    val fareDzd: Double = 0.0, val vehicle: String = "", val driverName: String? = null, val date: String? = null, val paymentCash: Boolean = true, val canReceipt: Boolean = false,
)
data class TripDetailsActions(val onBack: () -> Unit = {}, val onBookAgain: () -> Unit = {}, val onSupport: () -> Unit = {})

@Composable
fun TripDetailsContent(state: TripDetailsUiState, actions: TripDetailsActions) {
    BubuPage(stringResource(R.string.gs_trip_details), onBack = actions.onBack, backDescription = stringResource(R.string.gp_back),
        footer = { if (!state.loading && !state.notFound) BubuButton(stringResource(R.string.gs_book_again), actions.onBookAgain, trailingIcon = "chevron_right") }) {
        Reveal(state.loading) {
          when {
              state.loading -> { SkeletonCard(lines = 4); SkeletonCard(lines = 3) }
              state.notFound -> EmptyState(stringResource(R.string.gs_trip_not_found), body = stringResource(R.string.gs_trip_not_found_body), illustration = "empty_box")
              else -> {
                  GlassCard(Modifier.fillMaxWidth()) {
                      Row(verticalAlignment = Alignment.CenterVertically) { Text(state.date ?: stringResource(R.string.gp_dash), style = BubuType.label, modifier = Modifier.weight(1f)); StatusBadge(state.statusText, state.status) }
                      BubuDivider(Modifier.padding(vertical = 8.dp))
                      BubuRouteCard(state.pickup, state.dropoff)
                  }
                  GlassCard(Modifier.fillMaxWidth()) {
                      BubuInfoRow(stringResource(R.string.gp_vehicle), state.vehicle)
                      if (state.driverName != null) BubuInfoRow(stringResource(R.string.gp_driver), state.driverName)
                      BubuInfoRow(stringResource(R.string.gp_payment), stringResource(if (state.paymentCash) R.string.gp_pay_cash else R.string.gp_status_pending))
                      BubuDivider(Modifier.padding(vertical = 6.dp))
                      BubuInfoRow(stringResource(R.string.gp_total), money(state.fareDzd), emphasize = true)
                  }
                  BubuTextButton(stringResource(R.string.gp_report_problem), actions.onSupport, modifier = Modifier.fillMaxWidth())
              }
          }
        }
    }
}

// ============================================================================ P55 — payments ("wallet"): real cash history, NO balance
data class PaymentItem(val id: String, val title: String, val dateText: String, val amountText: String, val positive: Boolean)
data class WalletUiState(val loading: Boolean = false, val error: Boolean = false, val items: List<PaymentItem> = emptyList(), val offline: Boolean = false)
data class WalletActions(val onBack: () -> Unit = {}, val onOpen: (String) -> Unit = {}, val onRetry: () -> Unit = {}, val onMethods: () -> Unit = {})

@Composable
fun WalletContent(state: WalletUiState, actions: WalletActions) {
    BubuPage(stringResource(R.string.gs_wallet_title), onBack = actions.onBack, backDescription = stringResource(R.string.gp_back)) {
        OfflineStrip(state.offline)
        // Honest explainer card in the blue wallet style: BUBU has no passenger balance or top-up.
        val shape = androidx.compose.foundation.shape.RoundedCornerShape(BubuRadius.Card)
        Box(Modifier.fillMaxWidth().bubuShadow(shape = shape, color = BubuColor.Blue, alpha = 0.30f).clip(shape).background(BubuGradient.walletCard())) {
            Row(Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(stringResource(R.string.gs_wallet_cash_title), style = BubuType.heading.copy(color = androidx.compose.ui.graphics.Color.White))
                    Text(stringResource(R.string.gs_wallet_cash_body), style = BubuType.bodySm.copy(color = androidx.compose.ui.graphics.Color.White.copy(alpha = 0.92f)))
                }
                BubuIcon("cash", size = 44.dp, tint = androidx.compose.ui.graphics.Color.White)
            }
        }
        GlassListRow(stringResource(R.string.gs_payment_methods), subtitle = stringResource(R.string.gs_payment_methods_sub), icon = "payment", onClick = actions.onMethods, showChevron = true)
        SectionHeader(stringResource(R.string.gs_recent_payments))
        Reveal(state.loading) {
          when {
              state.loading -> { SkeletonCard(); SkeletonCard(); SkeletonCard() }
              state.error -> ErrorState(stringResource(R.string.gp_list_error), body = stringResource(R.string.gp_list_error_body), retryText = stringResource(R.string.gp_retry), onRetry = actions.onRetry)
              state.items.isEmpty() -> EmptyState(stringResource(R.string.gs_payments_empty), body = stringResource(R.string.gs_payments_empty_body), illustration = "money_cash")
              else -> state.items.forEach { p -> GlassListRow(p.title, subtitle = p.dateText, icon = "receipt", onClick = { actions.onOpen(p.id) }, trailing = { AmountPill(p.amountText, p.positive) }) }
          }
        }
    }
}

// ============================================================================ P56 — payment details
data class PaymentDetailsUiState(
    val loading: Boolean = false, val error: Boolean = false, val title: String = "", val amountText: String = "", val dateText: String = "", val description: String? = null,
    val method: String? = null, val statusText: String? = null, val reference: String? = null,
)
data class PaymentDetailsActions(val onBack: () -> Unit = {}, val onRetry: () -> Unit = {}, val onSupport: () -> Unit = {})

@Composable
fun PaymentDetailsContent(state: PaymentDetailsUiState, actions: PaymentDetailsActions) {
    BubuPage(stringResource(R.string.gs_payment_details), onBack = actions.onBack, backDescription = stringResource(R.string.gp_back)) {
        Reveal(state.loading) {
          when {
              state.loading -> SkeletonCard(lines = 4)
              state.error -> ErrorState(stringResource(R.string.gp_tracking_error), body = stringResource(R.string.gp_tracking_error_body), retryText = stringResource(R.string.gp_retry), onRetry = actions.onRetry)
              else -> {
                  GlassCard(Modifier.fillMaxWidth(), strong = true) {
                      Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                          GlassIconTile("receipt", size = 56.dp)
                          Text(state.amountText, style = BubuType.price)
                          Text(state.title, style = BubuType.bodySm)
                      }
                      BubuDivider(Modifier.padding(vertical = 10.dp))
                      BubuInfoRow(stringResource(R.string.gp_date), state.dateText)
                      if (state.description != null) BubuInfoRow(stringResource(R.string.gs_description), state.description)
                      if (state.method != null) BubuInfoRow(stringResource(R.string.gp_payment), state.method)
                      if (state.statusText != null) BubuInfoRow(stringResource(R.string.gp_status), state.statusText)
                      if (state.reference != null) BubuInfoRow(stringResource(R.string.gs_reference), state.reference)
                  }
                  BubuTextButton(stringResource(R.string.gp_report_problem), actions.onSupport, modifier = Modifier.fillMaxWidth())
              }
          }
        }
    }
}

// payment methods: cash only (no digital payment entry exists in the app, so none is listed)
data class PaymentMethodsActions(val onBack: () -> Unit = {})

@Composable
fun PaymentMethodsContent(actions: PaymentMethodsActions) {
    BubuPage(stringResource(R.string.gs_payment_methods), onBack = actions.onBack, backDescription = stringResource(R.string.gp_back)) {
        GlassListRow(stringResource(R.string.gp_pay_cash), subtitle = stringResource(R.string.gs_cash_method_body), icon = "cash", trailing = { StatusBadge(stringResource(R.string.gs_active), BubuStatus.Success) })
        Text(stringResource(R.string.payment_no_charge), style = BubuType.caption)
    }
}

// ============================================================================ P57 — notifications
data class NotificationItem(val id: String, val title: String, val body: String, val read: Boolean, val icon: String)
data class NotificationsUiState(val items: List<NotificationItem> = emptyList(), val loading: Boolean = false, val offline: Boolean = false)
data class NotificationsActions(val onBack: () -> Unit = {}, val onRead: (String) -> Unit = {}, val onRefresh: () -> Unit = {}, val onReadAll: () -> Unit = {})

@Composable
fun NotificationsContent(state: NotificationsUiState, actions: NotificationsActions) {
    BubuPage(stringResource(R.string.gs_notifications_title), onBack = actions.onBack, backDescription = stringResource(R.string.gp_back),
        footer = { if (state.items.any { !it.read }) BubuButton(stringResource(R.string.gs_mark_all_read), actions.onReadAll, style = BubuButtonStyle.Glass, height = 48.dp) }) {
        OfflineStrip(state.offline)
        Reveal(state.loading) {
          when {
              state.loading && state.items.isEmpty() -> { SkeletonCard(); SkeletonCard(); SkeletonCard() }
              state.items.isEmpty() -> EmptyState(stringResource(R.string.gs_notifications_empty), body = stringResource(R.string.gs_notifications_empty_body), actionText = stringResource(R.string.gp_refresh), onAction = actions.onRefresh, illustration = "empty_box")
              else -> state.items.forEach { n ->
                  GlassListRow(n.title, subtitle = n.body, icon = n.icon, onClick = { actions.onRead(n.id) }, trailing = { if (!n.read) BubuBadge(1) })
              }
          }
        }
    }
}

// ============================================================================ P58 — profile (reference profile phone)
data class ProfileUiState(val name: String, val phone: String, val rating: Double? = null, val ratingsCount: Int = 0, val unread: Int = 0)
data class ProfileActions(
    val onEdit: () -> Unit = {}, val onTrips: () -> Unit = {}, val onDeliveries: () -> Unit = {}, val onParcels: () -> Unit = {}, val onPayments: () -> Unit = {}, val onSaved: () -> Unit = {},
    val onSettings: () -> Unit = {}, val onSupport: () -> Unit = {}, val onBell: () -> Unit = {}, val onSignOut: () -> Unit = {},
    val onEmergencyContacts: (() -> Unit)? = null,
    val onMesh: (() -> Unit)? = null,
    /** BUBU AI account entries; null = hidden (server reports bubu_ai off). */
    val onScheduled: (() -> Unit)? = null, val onRoutines: (() -> Unit)? = null, val onMemory: (() -> Unit)? = null,
)

@Composable
fun ProfileContent(state: ProfileUiState, actions: ProfileActions, bottomInset: Dp = 104.dp) {
    BubuPage(stringResource(R.string.gs_tab_profile), trailingIcon = "notifications", onTrailing = actions.onBell, trailingBadge = state.unread, scroll = false) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(bottom = bottomInset), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Box(Modifier.pressScale(actions.onEdit)) { BubuAvatar(state.name, size = 96.dp) }
                Text(state.name, style = BubuType.heading)
                Text(state.phone, style = BubuType.bodySm)
                if (state.rating != null && state.ratingsCount > 0) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    BubuIcon("star", size = 15.dp, tint = BubuColor.Star); Text(stringResource(R.string.gs_rating_count, state.rating.toString().take(3), state.ratingsCount), style = BubuType.bodySm)
                }
                StatusBadge(stringResource(R.string.gs_phone_verified), BubuStatus.Success)
            }
            GlassCard(Modifier.fillMaxWidth(), contentPadding = 6.dp) {
                MenuRow("directions_car", stringResource(R.string.gs_tab_trips), actions.onTrips)
                MenuRow("local_shipping", stringResource(R.string.gs_tab_deliveries), actions.onDeliveries)
                MenuRow("inventory_2", stringResource(R.string.gp_my_parcels), actions.onParcels)
                MenuRow("favorite", stringResource(R.string.gp_saved_places), actions.onSaved)
                MenuRow("payments", stringResource(R.string.gs_payment_methods), actions.onPayments)
                actions.onEmergencyContacts?.let { MenuRow("contacts", stringResource(R.string.v2_ec_title), it) }
                actions.onMesh?.let { MenuRow("bluetooth_searching", stringResource(R.string.mesh_hub_title), it) }
                actions.onScheduled?.let { MenuRow("schedule", stringResource(R.string.ai_menu_scheduled), it) }
                actions.onRoutines?.let { MenuRow("sync", stringResource(R.string.ai_menu_routines), it) }
                actions.onMemory?.let { MenuRow("auto_awesome", stringResource(R.string.ai_menu_memory), it) }
                MenuRow("settings", stringResource(R.string.gs_settings_title), actions.onSettings)
                MenuRow("help", stringResource(R.string.gs_help_support), actions.onSupport)
            }
            BubuButton(stringResource(R.string.gs_sign_out), actions.onSignOut, style = BubuButtonStyle.Destructive, height = 50.dp, leadingIcon = "logout")
        }
    }
}

@Composable
private fun MenuRow(icon: String, title: String, onClick: () -> Unit) {
    Column {
        Row(Modifier.fillMaxWidth().pressScale(onClick).padding(horizontal = 14.dp, vertical = 16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            val id3d = dz.kherja.app.ui.glass.Bubu3D.id(icon)
            if (id3d != null) dz.kherja.app.ui.glass.Bubu3DImage(id3d, 40.dp) else BubuIcon(icon, size = 24.dp, tint = BubuColor.Blue)
            Text(title, style = BubuType.label.copy(fontSize = 16.sp), modifier = Modifier.weight(1f))
            BubuIcon("chevron_right", size = 18.dp, mirror = true, tint = BubuColor.TextSecondary)
        }
        dz.kherja.app.ui.glass.BubuDivider(Modifier.padding(horizontal = 2.dp))
    }
}

// ============================================================================ P59 — edit profile
data class EditProfileUiState(val name: String, val email: String, val phone: String, val nameError: Boolean = false, val emailError: Boolean = false, val saving: Boolean = false, val saved: Boolean = false, val failed: Boolean = false, val gender: String? = null, val showGender: Boolean = false)
data class EditProfileActions(val onBack: () -> Unit = {}, val onName: (String) -> Unit = {}, val onEmail: (String) -> Unit = {}, val onSave: () -> Unit = {}, val onGender: (String) -> Unit = {})

@Composable
fun EditProfileContent(state: EditProfileUiState, actions: EditProfileActions) {
    BubuPage(stringResource(R.string.gs_edit_profile), onBack = actions.onBack, backDescription = stringResource(R.string.gp_back),
        footer = { BubuButton(stringResource(R.string.gs_save), actions.onSave, loading = state.saving) }) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) { BubuAvatar(state.name, size = 96.dp) }
        BubuTextField(state.name, actions.onName, label = stringResource(R.string.gs_full_name), leadingIcon = "profile", error = if (state.nameError) stringResource(R.string.gp_name_invalid) else null)
        BubuTextField(state.email, actions.onEmail, label = stringResource(R.string.gs_email_optional), placeholder = "name@example.com", leadingIcon = "info", error = if (state.emailError) stringResource(R.string.gs_email_invalid) else null)
        BubuTextField(state.phone, {}, label = stringResource(R.string.gs_phone), leadingIcon = "phone", enabled = false)
        Text(stringResource(R.string.gs_phone_locked), style = BubuType.caption)
        if (state.showGender) GenderPicker(state.gender, actions.onGender)
        if (state.saved) BubuNoticeBanner(stringResource(R.string.gs_profile_saved), BubuStatus.Success, icon = "success_circle")
        if (state.failed) BubuInlineError(stringResource(R.string.error_generic))
    }
}

// ============================================================================ P60 — saved places (list + inline add/edit form)
data class SavedPlaceItem(val id: String, val label: String, val title: String, val address: String)
data class SavedPlacesUiState(
    val loading: Boolean = false, val error: Boolean = false, val items: List<SavedPlaceItem> = emptyList(), val formOpen: Boolean = false, val editingId: String? = null,
    val formLabel: String = "home", val formName: String = "", val formAddress: String = "", val addressError: Boolean = false, val saving: Boolean = false, val messageKey: String? = null, val offline: Boolean = false,
)
data class SavedPlacesActions(
    val onBack: () -> Unit = {}, val onRetry: () -> Unit = {}, val onAdd: () -> Unit = {}, val onEdit: (SavedPlaceItem) -> Unit = {}, val onDelete: (SavedPlaceItem) -> Unit = {},
    val onLabel: (String) -> Unit = {}, val onName: (String) -> Unit = {}, val onAddress: (String) -> Unit = {}, val onSave: () -> Unit = {}, val onCancelForm: () -> Unit = {},
)

@Composable
fun SavedPlacesContent(state: SavedPlacesUiState, actions: SavedPlacesActions) {
    BubuPage(stringResource(R.string.gp_saved_places), onBack = actions.onBack, backDescription = stringResource(R.string.gp_back),
        footer = { if (!state.formOpen) BubuButton(stringResource(R.string.gs_add_place), actions.onAdd, leadingIcon = "plus") }) {
        OfflineStrip(state.offline)
        if (state.formOpen) {
            GlassCard(Modifier.fillMaxWidth(), strong = true) {
                Text(stringResource(if (state.editingId == null) R.string.gs_add_place else R.string.gs_edit_place), style = BubuType.section)
                Spacer(Modifier.height(10.dp))
                if (state.editingId == null) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("home" to R.string.gs_label_home, "work" to R.string.gs_label_work, "other" to R.string.gs_label_other).forEach { (k, r) -> BubuChoiceChip(stringResource(r), state.formLabel == k, { actions.onLabel(k) }) }
                }
                Spacer(Modifier.height(10.dp))
                BubuTextField(state.formName, actions.onName, label = stringResource(R.string.gs_place_name), placeholder = stringResource(R.string.gs_place_name_hint))
                Spacer(Modifier.height(10.dp))
                BubuTextField(state.formAddress, actions.onAddress, label = stringResource(R.string.gs_address), placeholder = stringResource(R.string.gp_destination_hint), leadingIcon = "map_pin", error = if (state.addressError) stringResource(R.string.gp_location_required) else null)
                Spacer(Modifier.height(12.dp))
                BubuButton(stringResource(R.string.gs_save), actions.onSave, loading = state.saving)
                BubuTextButton(stringResource(R.string.gp_cancel), actions.onCancelForm, modifier = Modifier.fillMaxWidth())
            }
        }
        if (state.messageKey != null) BubuInlineError(stringResource(R.string.error_generic))
        Reveal(state.loading) {
          when {
              state.loading && state.items.isEmpty() -> { SkeletonCard(); SkeletonCard() }
              state.error && state.items.isEmpty() -> ErrorState(stringResource(R.string.gp_saved_error), body = stringResource(R.string.gp_saved_error_body), retryText = stringResource(R.string.gp_retry), onRetry = actions.onRetry)
              state.items.isEmpty() && !state.formOpen -> EmptyState(stringResource(R.string.gs_saved_empty_title), body = stringResource(R.string.gs_saved_empty_body), illustration = "map_pin")
              else -> state.items.forEach { p ->
                  GlassListRow(p.title, subtitle = p.address, icon = if (p.label == "home") "home" else if (p.label == "work") "business" else "favorites", trailing = {
                      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                          GlassIconButton("edit", { actions.onEdit(p) }, size = 40.dp, contentDescription = stringResource(R.string.gs_edit_place))
                          GlassIconButton("trash", { actions.onDelete(p) }, size = 40.dp, contentDescription = stringResource(R.string.gs_delete))
                      }
                  })
              }
          }
        }
    }
}

// ============================================================================ P61 / X12 — help & support (tickets)
data class TicketItem(val id: String, val subject: String, val categoryText: String, val statusText: String, val status: BubuStatus)
data class SupportUiState(val loading: Boolean = false, val error: Boolean = false, val tickets: List<TicketItem> = emptyList(), val offline: Boolean = false)
data class SupportActions(val onBack: () -> Unit = {}, val onNew: () -> Unit = {}, val onOpen: (String) -> Unit = {}, val onRetry: () -> Unit = {}, val onBubu: (() -> Unit)? = {})

@Composable
fun SupportContent(state: SupportUiState, actions: SupportActions) {
    BubuPage(stringResource(R.string.gs_help_support), onBack = actions.onBack, backDescription = stringResource(R.string.gp_back),
        footer = { BubuButton(stringResource(R.string.gs_new_ticket), actions.onNew, leadingIcon = "plus") }) {
        OfflineStrip(state.offline)
        GlassCard(Modifier.fillMaxWidth(), contentPadding = 20.dp) {
            StitchIconBox("support_agent", size = 44.dp)
            Text(stringResource(R.string.gs_help_how), style = BubuType.heading, modifier = Modifier.padding(top = 12.dp))
            Text(stringResource(R.string.gs_help_how_sub), style = BubuType.body.copy(color = BubuColor.TextSecondary), modifier = Modifier.padding(top = 4.dp))
        }
        actions.onBubu?.let { GlassListRow(stringResource(R.string.gs_ask_bubu), subtitle = stringResource(R.string.gs_ask_bubu_sub), icon = "chat", onClick = it, showChevron = true) }
        SectionHeader(stringResource(R.string.gs_my_tickets))
        Reveal(state.loading) {
          when {
              state.loading -> { SkeletonCard(); SkeletonCard() }
              state.error -> ErrorState(stringResource(R.string.gp_list_error), body = stringResource(R.string.gp_list_error_body), retryText = stringResource(R.string.gp_retry), onRetry = actions.onRetry)
              state.tickets.isEmpty() -> EmptyState(stringResource(R.string.gs_tickets_empty), body = stringResource(R.string.gs_tickets_empty_body), illustration = "empty_box")
              else -> state.tickets.forEach { t -> GlassListRow(t.subject, subtitle = t.categoryText, icon = "support", onClick = { actions.onOpen(t.id) }, trailing = { StatusBadge(t.statusText, t.status) }) }
          }
        }
    }
}

data class NewTicketUiState(val category: String = "other", val subject: String = "", val message: String = "", val subjectError: Boolean = false, val messageError: Boolean = false, val sending: Boolean = false, val failed: Boolean = false)
data class NewTicketActions(val onBack: () -> Unit = {}, val onCategory: (String) -> Unit = {}, val onSubject: (String) -> Unit = {}, val onMessage: (String) -> Unit = {}, val onSend: () -> Unit = {})

@Composable
fun NewTicketContent(state: NewTicketUiState, actions: NewTicketActions) {
    BubuPage(stringResource(R.string.gs_new_ticket), onBack = actions.onBack, backDescription = stringResource(R.string.gp_back),
        footer = { BubuButton(stringResource(R.string.gs_send), actions.onSend, loading = state.sending, trailingIcon = "chevron_right") }) {
        SectionHeader(stringResource(R.string.support_category))
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("ride" to R.string.support_category_ride, "parcel" to R.string.support_category_parcel, "payment" to R.string.support_category_payment, "account" to R.string.support_category_account, "other" to R.string.support_category_other)
                .forEach { (k, r) -> BubuChoiceChip(stringResource(r), state.category == k, { actions.onCategory(k) }) }
        }
        BubuTextField(state.subject, actions.onSubject, label = stringResource(R.string.profile_support_subject), error = if (state.subjectError) stringResource(R.string.gs_field_required) else null)
        BubuTextField(state.message, actions.onMessage, label = stringResource(R.string.profile_support_message), singleLine = false, minHeight = 140.dp, error = if (state.messageError) stringResource(R.string.gs_field_required) else null)
        if (state.failed) BubuInlineError(stringResource(R.string.error_generic))
    }
}

data class TicketMessageItem(val fromUser: Boolean, val text: String, val dateText: String)
data class TicketDetailUiState(
    val loading: Boolean = false, val error: Boolean = false, val subject: String = "", val statusText: String = "", val status: BubuStatus = BubuStatus.Info, val closed: Boolean = false,
    val messages: List<TicketMessageItem> = emptyList(), val reply: String = "", val sending: Boolean = false, val failed: Boolean = false,
)
data class TicketDetailActions(val onBack: () -> Unit = {}, val onReply: (String) -> Unit = {}, val onSend: () -> Unit = {}, val onClose: () -> Unit = {}, val onRetry: () -> Unit = {})

@Composable
fun TicketDetailContent(state: TicketDetailUiState, actions: TicketDetailActions) {
    BubuPage(state.subject.ifBlank { stringResource(R.string.gs_help_support) }, onBack = actions.onBack, backDescription = stringResource(R.string.gp_back),
        footer = {
            if (!state.closed && !state.loading && !state.error) {
                BubuTextField(state.reply, actions.onReply, placeholder = stringResource(R.string.gs_reply_hint))
                BubuButton(stringResource(R.string.gs_send), actions.onSend, loading = state.sending, enabled = state.reply.isNotBlank())
            }
        }) {
        Reveal(state.loading) {
          when {
              state.loading -> { SkeletonCard(); SkeletonCard() }
              state.error -> ErrorState(stringResource(R.string.gp_tracking_error), body = stringResource(R.string.gp_tracking_error_body), retryText = stringResource(R.string.gp_retry), onRetry = actions.onRetry)
              else -> {
                  Row(verticalAlignment = Alignment.CenterVertically) { Text(stringResource(R.string.gp_status), style = BubuType.label, modifier = Modifier.weight(1f)); StatusBadge(state.statusText, state.status) }
                  state.messages.forEach { m ->
                      Box(Modifier.fillMaxWidth(), contentAlignment = if (m.fromUser) Alignment.CenterEnd else Alignment.CenterStart) {
                          GlassCard(Modifier.fillMaxWidth(0.84f), strong = m.fromUser, contentPadding = 12.dp) {
                              Text(stringResource(if (m.fromUser) R.string.gs_you else R.string.gs_bubu_team), style = BubuType.caption.copy(color = if (m.fromUser) BubuColor.Blue else BubuColor.Burgundy))
                              Text(m.text, style = BubuType.body); Text(m.dateText, style = BubuType.caption)
                          }
                      }
                  }
                  if (state.failed) BubuInlineError(stringResource(R.string.error_generic))
                  if (!state.closed) BubuButton(stringResource(R.string.gs_close_ticket), actions.onClose, style = BubuButtonStyle.Destructive, height = 46.dp)
                  else Text(stringResource(R.string.gs_ticket_closed), style = BubuType.caption, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
              }
          }
        }
    }
}

// ============================================================================ P62 — settings
data class SettingsUiState(
    val languageName: String, val notificationsEnabled: Boolean, val notifRides: Boolean, val notifParcels: Boolean, val notifSupport: Boolean,
    val bubuEnabled: Boolean, val bubuAnimations: Boolean, val version: String, val pendingSync: Int = 0,
    val splashClassic: Boolean = false, val splashSound: Boolean = true, val themeKey: String = "pop",
)
data class SettingsActions(
    val onBack: () -> Unit = {}, val onLanguage: () -> Unit = {}, val onNotifications: (Boolean) -> Unit = {}, val onNotifRides: (Boolean) -> Unit = {}, val onNotifParcels: (Boolean) -> Unit = {},
    val onNotifSupport: (Boolean) -> Unit = {}, val onBubu: (Boolean) -> Unit = {}, val onBubuAnim: (Boolean) -> Unit = {}, val onSync: () -> Unit = {}, val onPrivacy: () -> Unit = {},
    val onSaved: () -> Unit = {}, val onPayments: () -> Unit = {}, val onSupport: () -> Unit = {}, val onSignOut: () -> Unit = {},
    val onSplashClassic: (Boolean) -> Unit = {}, val onSplashSound: (Boolean) -> Unit = {}, val onTheme: (String) -> Unit = {},
)

@Composable
fun SettingsContent(state: SettingsUiState, actions: SettingsActions) {
    BubuPage(stringResource(R.string.gs_settings_title), onBack = actions.onBack, backDescription = stringResource(R.string.gp_back)) {
        GlassListRow(stringResource(R.string.settings_language), subtitle = state.languageName, icon = "language", onClick = actions.onLanguage, showChevron = true)
        SectionHeader(stringResource(R.string.settings_notifications))
        GlassToggleRow(stringResource(R.string.settings_notifications_enabled), state.notificationsEnabled, actions.onNotifications, icon = "notifications")
        GlassToggleRow(stringResource(R.string.notifications_rides), state.notifRides, actions.onNotifRides, icon = "ride")
        GlassToggleRow(stringResource(R.string.notifications_parcels), state.notifParcels, actions.onNotifParcels, icon = "parcel")
        GlassToggleRow(stringResource(R.string.notifications_support_tickets), state.notifSupport, actions.onNotifSupport, icon = "support")
        SectionHeader(stringResource(R.string.settings_bubu))
        GlassToggleRow(stringResource(R.string.settings_bubu_enabled), state.bubuEnabled, actions.onBubu, icon = "chat")
        GlassToggleRow(stringResource(R.string.settings_bubu_animations), state.bubuAnimations, actions.onBubuAnim, icon = "speed")
        SectionHeader(stringResource(R.string.settings_theme))
        GlassOptionCard(selected = state.themeKey == "pop", onClick = { actions.onTheme("pop") }) { Text(stringResource(R.string.settings_theme_pop), style = BubuType.section) }
        GlassOptionCard(selected = state.themeKey == "aqua", onClick = { actions.onTheme("aqua") }) { Text(stringResource(R.string.settings_theme_aqua), style = BubuType.section) }
        GlassOptionCard(selected = state.themeKey == "night", onClick = { actions.onTheme("night") }) { Text(stringResource(R.string.settings_theme_night), style = BubuType.section) }
        SectionHeader(stringResource(R.string.settings_splash_style))
        GlassOptionCard(selected = !state.splashClassic, onClick = { actions.onSplashClassic(false) }) { Text(stringResource(R.string.settings_splash_aqua), style = BubuType.section) }
        GlassOptionCard(selected = state.splashClassic, onClick = { actions.onSplashClassic(true) }) { Text(stringResource(R.string.settings_splash_classic), style = BubuType.section) }
        if (state.splashClassic) GlassToggleRow(stringResource(R.string.settings_splash_sound), state.splashSound, actions.onSplashSound, icon = "notifications")
        SectionHeader(stringResource(R.string.support_category_account))
        GlassListRow(stringResource(R.string.gp_saved_places), icon = "favorites", onClick = actions.onSaved, showChevron = true)
        GlassListRow(stringResource(R.string.gs_payment_methods), icon = "payment", onClick = actions.onPayments, showChevron = true)
        GlassListRow(stringResource(R.string.sync_title), subtitle = if (state.pendingSync > 0) stringResource(R.string.gs_sync_pending_n, state.pendingSync) else null, icon = "history", onClick = actions.onSync, showChevron = true)
        GlassListRow(stringResource(R.string.gs_privacy_security), icon = "security", onClick = actions.onPrivacy, showChevron = true)
        GlassListRow(stringResource(R.string.gs_help_support), icon = "support", onClick = actions.onSupport, showChevron = true)
        BubuInfoRow(stringResource(R.string.settings_version), state.version)
        BubuButton(stringResource(R.string.gs_sign_out), actions.onSignOut, style = BubuButtonStyle.Destructive, height = 50.dp, leadingIcon = "logout")
    }
}

// ============================================================================ P07 / settings — language
data class LanguageItem(val code: String, val name: String)
data class LanguageUiState(val items: List<LanguageItem>, val selected: String, val showContinue: Boolean = false)
data class LanguageActions(val onBack: (() -> Unit)? = null, val onSelect: (String) -> Unit = {}, val onContinue: () -> Unit = {})

@Composable
fun LanguageContent(state: LanguageUiState, actions: LanguageActions) {
    BubuPage(stringResource(R.string.gs_language_title), onBack = actions.onBack, backDescription = stringResource(R.string.gp_back), subtitle = stringResource(R.string.gs_language_sub),
        footer = { if (state.showContinue) BubuButton(stringResource(R.string.gp_continue), actions.onContinue, trailingIcon = "chevron_right") }) {
        state.items.forEach { l ->
            GlassOptionCard(selected = l.code == state.selected, onClick = { actions.onSelect(l.code) }) { Text(l.name, style = BubuType.section) }
        }
    }
}

// ============================================================================ P63 — privacy & security
data class PrivacySecurityActions(val onBack: () -> Unit = {}, val onPrivacy: () -> Unit = {}, val onTerms: () -> Unit = {}, val onDelete: () -> Unit = {}, val onSignOut: () -> Unit = {})

@Composable
fun PrivacySecurityContent(actions: PrivacySecurityActions) {
    BubuPage(stringResource(R.string.gs_privacy_security), onBack = actions.onBack, backDescription = stringResource(R.string.gp_back)) {
        GlassCard(Modifier.fillMaxWidth()) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                GlassIconTile("shield", size = 52.dp)
                Column { Text(stringResource(R.string.gs_security_title), style = BubuType.section); Text(stringResource(R.string.gs_security_body), style = BubuType.bodySm) }
            }
        }
        GlassCard(Modifier.fillMaxWidth()) {
            BubuInfoRow(stringResource(R.string.gs_sec_login), stringResource(R.string.gs_sec_login_value))
            BubuInfoRow(stringResource(R.string.gs_sec_location), stringResource(R.string.gs_sec_location_value))
            BubuInfoRow(stringResource(R.string.gs_sec_payments), stringResource(R.string.gs_sec_payments_value))
            BubuInfoRow(stringResource(R.string.gs_sec_pin), stringResource(R.string.gs_sec_pin_value))
        }
        GlassListRow(stringResource(R.string.legal_privacy_title), icon = "privacy", onClick = actions.onPrivacy, showChevron = true)
        GlassListRow(stringResource(R.string.legal_terms_title), icon = "document", onClick = actions.onTerms, showChevron = true)
        BubuButton(stringResource(R.string.gs_sign_out), actions.onSignOut, style = BubuButtonStyle.Glass, height = 50.dp, leadingIcon = "logout")
        BubuButton(stringResource(R.string.profile_delete_account), actions.onDelete, style = BubuButtonStyle.Destructive, height = 50.dp, leadingIcon = "trash")
    }
}

// ============================================================================ P64 — delete account
data class DeleteAccountUiState(val phone: String, val codeSent: Boolean = false, val otp: String = "", val busy: Boolean = false, val error: Boolean = false, val sendFailed: Boolean = false)
data class DeleteAccountActions(val onBack: () -> Unit = {}, val onSendCode: () -> Unit = {}, val onOtp: (String) -> Unit = {}, val onDelete: () -> Unit = {})

@Composable
fun DeleteAccountContent(state: DeleteAccountUiState, actions: DeleteAccountActions) {
    // Stitch p64: back + title (start) · warning card (error circle, title, phone) · "what will be erased" list · confirm · red CTA + Keep
    StitchPage(
        centered = false, gap = 16.dp, topPad = 24.dp, bottomPad = 32.dp,
        header = { StitchHeader(actions.onBack, stringResource(R.string.gp_back), title = stringResource(R.string.delete_account_title)) },
        footer = {
            if (!state.codeSent) BubuButton(stringResource(R.string.gs_delete_permanently), actions.onSendCode, loading = state.busy, enabled = state.phone.isNotBlank(), style = BubuButtonStyle.Destructive, danger = true)
            else BubuButton(stringResource(R.string.gs_delete_permanently), actions.onDelete, loading = state.busy, enabled = BubuValidation.otp(state.otp), style = BubuButtonStyle.Destructive, danger = true)
            Box(Modifier.fillMaxWidth().height(52.dp).clip(RoundedCornerShape(BubuRadius.Pill)).background(BubuColor.LightBlue).pressScale(actions.onBack), contentAlignment = Alignment.Center) {
                Text(stringResource(R.string.gs_keep_account), style = BubuType.label.copy(fontSize = 15.sp))
            }
        }
    ) {
        GlassCard(Modifier.fillMaxWidth(), contentPadding = 24.dp) {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                StitchIconBox("warning", size = 56.dp, bg = BubuColor.ErrorContainer, fg = BubuColor.OnDangerSoft, round = true, filled = true)
                Text(stringResource(R.string.gs_delete_title), style = BubuType.section, textAlign = TextAlign.Center)
                Text(stringResource(R.string.gs_delete_body, state.phone), style = BubuType.body.copy(color = BubuColor.TextSecondary), textAlign = TextAlign.Center)
            }
        }
        GlassCard(Modifier.fillMaxWidth(), contentPadding = 20.dp) {
            Text(stringResource(R.string.gs_delete_erased), style = BubuType.labelMd)
            Spacer(Modifier.height(12.dp))
            listOf(R.string.gs_delete_i1, R.string.gs_delete_i2, R.string.gs_delete_i3).forEach {
                Row(Modifier.padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    BubuIcon("close", size = 18.dp, tint = BubuColor.Burgundy); Text(stringResource(it), style = BubuType.body.copy(color = BubuColor.TextSecondary))
                }
            }
            Text(stringResource(R.string.delete_account_otp_hint), style = BubuType.bodySm.copy(color = BubuColor.TextSecondary))
        }
        if (state.codeSent) {
            Text(stringResource(R.string.delete_account_otp_prompt, state.phone), style = BubuType.body)
            BubuCodeBoxes(state.otp, actions.onOtp, error = state.error)
        }
        if (state.sendFailed) BubuInlineError(stringResource(R.string.error_generic))
        if (state.error) BubuInlineError(stringResource(R.string.delete_account_failed))
    }
}

// ============================================================================ P65 — legal text
data class LegalUiState(val privacy: Boolean, val loading: Boolean = false, val error: Boolean = false, val body: String? = null, val updated: String? = null, val cached: Boolean = false, val offline: Boolean = false)
data class LegalActions(val onBack: () -> Unit = {}, val onRetry: () -> Unit = {})

@Composable
fun LegalContent(state: LegalUiState, actions: LegalActions) {
    BubuPage(stringResource(if (state.privacy) R.string.legal_privacy_title else R.string.legal_terms_title), onBack = actions.onBack, backDescription = stringResource(R.string.gp_back)) {
        OfflineStrip(state.offline)
        Reveal(state.loading) {
          when {
              state.loading && state.body == null -> { SkeletonCard(lines = 4); SkeletonCard(lines = 4) }
              state.error || state.body == null -> ErrorState(stringResource(R.string.gs_legal_error), body = stringResource(R.string.gp_list_error_body), retryText = stringResource(R.string.gp_retry), onRetry = actions.onRetry)
              else -> {
                  if (state.cached) BubuNoticeBanner(stringResource(R.string.legal_cached), BubuStatus.Info, icon = "info")
                  if (state.updated != null) Text(stringResource(R.string.legal_updated, state.updated), style = BubuType.caption)
                  GlassCard(Modifier.fillMaxWidth()) { Text(state.body, style = BubuType.body) }
              }
          }
        }
    }
}

// ============================================================================ X03 — pending sync list
data class SyncItem(val title: String, val statusText: String, val status: BubuStatus, val attempts: Int, val error: String?)
data class SyncUiState(val items: List<SyncItem> = emptyList(), val online: Boolean = true)
data class SyncActions(val onBack: () -> Unit = {}, val onRetry: () -> Unit = {})

@Composable
fun SyncListContent(state: SyncUiState, actions: SyncActions) {
    BubuPage(stringResource(R.string.sync_title), onBack = actions.onBack, backDescription = stringResource(R.string.gp_back),
        footer = { BubuButton(stringResource(R.string.sync_retry_now), actions.onRetry, enabled = state.online && state.items.isNotEmpty()) }) {
        OfflineStrip(!state.online)
        if (state.items.isEmpty()) EmptyState(stringResource(R.string.sync_none_pending), body = stringResource(R.string.gs_sync_empty_body), illustration = "success_burst")
        else state.items.forEach { i ->
            GlassListRow(i.title, subtitle = listOfNotNull(stringResource(R.string.sync_attempts_format, i.attempts), i.error).joinToString(" · "), icon = "history", trailing = { StatusBadge(i.statusText, i.status) })
        }
    }
}
