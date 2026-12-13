@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package dz.kherja.app.ui.screens.passenger.glass

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dz.kherja.app.R
import dz.kherja.app.ui.glass.*
import dz.kherja.app.ui.glass.Text
import dz.kherja.app.ui.glass.motion.bubuMotion

// ---- shared pieces of this file ------------------------------------------------------------------------------
/** Stagger index of the n-th list item (capped so long lists do not take seconds to appear). */
private fun stag(i: Int): Int = (i + 1).coerceAtMost(8)

/** Bold 15 sp route text used by the trip card and the trip details. */
@Composable
private fun routeTextStyle() = BubuType.bodyLg.copy(fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.Bold)

/** The profile avatar pops in with a spring (static for Reduce Motion, previews and pinned frames). */
@Composable
private fun PopIn(content: @Composable () -> Unit) {
    val still = LocalInspectionMode.current || bubuMotion().reduced || LocalEnterFrame.current != null
    val scale = remember { Animatable(if (still) 1f else 0.55f) }
    LaunchedEffect(Unit) { if (!still) scale.animateTo(1f, spring(dampingRatio = 0.5f, stiffness = 300f)) }
    Box(Modifier.graphicsLayer { scaleX = scale.value; scaleY = scale.value }) { content() }
}

// ============================================================================ P49 — my trips
data class TripListItem(val id: String, val title: String, val subtitle: String, val statusText: String, val status: BubuStatus, val fareDzd: Double, val vehicleIcon: String)
data class MyTripsUiState(val loading: Boolean = false, val error: Boolean = false, val items: List<TripListItem> = emptyList(), val filter: Int = 0, val offline: Boolean = false)
data class MyTripsActions(val onFilter: (Int) -> Unit = {}, val onOpen: (String) -> Unit = {}, val onRetry: () -> Unit = {}, val onBook: () -> Unit = {}, val onBell: () -> Unit = {})

@Composable
fun MyTripsContent(state: MyTripsUiState, actions: MyTripsActions, bottomInset: Dp = 104.dp) {
    // Trips.dc: big title + bell · Active / Completed / Cancelled segments · white trip cards (route line, price, status, rebook)
    BubuPage(stringResource(R.string.gs_tab_trips), trailingIcon = "notifications", onTrailing = actions.onBell) {
        AuthEnter(0) {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OfflineStrip(state.offline)
                BubuSegmentedTabs(listOf(stringResource(R.string.gs_filter_active), stringResource(R.string.gs_filter_done), stringResource(R.string.gs_filter_cancelled)), state.filter, actions.onFilter)
            }
        }
        Reveal(state.loading) {
            when {
                state.loading -> { SkeletonCard(lines = 3); SkeletonCard(lines = 3); SkeletonCard(lines = 3) }
                state.error -> ErrorState(stringResource(R.string.gp_list_error), body = stringResource(R.string.gp_list_error_body), retryText = stringResource(R.string.gp_retry), onRetry = actions.onRetry)
                state.items.isEmpty() -> EmptyState(stringResource(R.string.gs_trips_empty), body = stringResource(R.string.gs_trips_empty_body), actionText = stringResource(R.string.home_book_ride), onAction = actions.onBook, illustration = "route_dots")
                else -> state.items.forEachIndexed { i, t ->
                    AuthEnter(stag(i)) { TripCard(t, showRebook = state.filter != 0, onOpen = { actions.onOpen(t.id) }, onRebook = actions.onBook) }
                }
            }
        }
        Spacer(Modifier.height(bottomInset))
    }
}

@Composable
private fun TripCard(t: TripListItem, showRebook: Boolean, onOpen: () -> Unit, onRebook: () -> Unit) {
    // the wiring builds the title as "pickup -> destination": split it back into the two route lines
    val parts = t.title.split(" → ", limit = 2)
    val from = parts[0]
    val to = parts.getOrNull(1)
    GlassCard(Modifier.fillMaxWidth(), shape = RoundedCornerShape(26.dp), onClick = onOpen, contentPadding = 0.dp) {
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).padding(horizontal = 16.dp, vertical = 14.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            NBRouteLine(Modifier.fillMaxHeight(), key = t.id)
            Column(Modifier.weight(1f).heightIn(min = 94.dp)) {
                Text(from, style = routeTextStyle(), maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (to != null) {
                    Spacer(Modifier.height(22.dp))
                    Text(to, style = routeTextStyle(), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Spacer(Modifier.weight(1f))
                Text(t.subtitle, style = BubuType.body.copy(color = BubuColor.TextSecondary, fontSize = 12.5.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(money(t.fareDzd), style = BubuType.section.copy(fontWeight = FontWeight.ExtraBold), maxLines = 1)
                Spacer(Modifier.height(6.dp))
                StatusBadge(t.statusText, t.status)
                Spacer(Modifier.weight(1f))
                if (showRebook) Text(
                    stringResource(R.string.gs_book_again), style = BubuType.label.copy(color = BubuColor.Blue, fontSize = 13.sp, fontWeight = FontWeight.Bold), maxLines = 1,
                    modifier = Modifier.heightIn(min = 48.dp).wrapContentHeight(Alignment.CenterVertically).pressScale(onRebook)
                )
            }
        }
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
        footer = { if (!state.loading && !state.notFound) BubuButton(stringResource(R.string.gs_book_again), actions.onBookAgain, trailingIcon = "arrow_forward") }) {
        Reveal(state.loading) {
            when {
                state.loading -> { SkeletonCard(lines = 4); SkeletonCard(lines = 3) }
                state.notFound -> EmptyState(stringResource(R.string.gs_trip_not_found), body = stringResource(R.string.gs_trip_not_found_body), illustration = "empty_box")
                else -> {
                    AuthEnter(0) {
                        GlassCard(Modifier.fillMaxWidth(), shape = RoundedCornerShape(26.dp), contentPadding = 18.dp) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(state.date ?: stringResource(R.string.gp_dash), style = BubuType.body.copy(color = BubuColor.TextSecondary, fontSize = 13.sp), modifier = Modifier.weight(1f))
                                StatusBadge(state.statusText, state.status)
                            }
                            Spacer(Modifier.height(14.dp))
                            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                                NBRouteLine(Modifier.fillMaxHeight(), key = "details")
                                Column(Modifier.weight(1f)) {
                                    Text(state.pickup, style = routeTextStyle(), maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    Spacer(Modifier.height(22.dp))
                                    Text(state.dropoff, style = routeTextStyle(), maxLines = 2, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                    AuthEnter(1) {
                        GlassCard(Modifier.fillMaxWidth(), shape = RoundedCornerShape(26.dp), contentPadding = 18.dp) {
                            BubuInfoRow(stringResource(R.string.gp_vehicle), state.vehicle)
                            if (state.driverName != null) BubuInfoRow(stringResource(R.string.gp_driver), state.driverName)
                            BubuInfoRow(stringResource(R.string.gp_payment), stringResource(if (state.paymentCash) R.string.gp_pay_cash else R.string.gp_status_pending))
                            BubuDivider(Modifier.padding(vertical = 8.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(stringResource(R.string.gp_total), style = BubuType.label, modifier = Modifier.weight(1f))
                                androidx.compose.material3.Text(nbMoney(money(state.fareDzd), 24), style = BubuType.heading)
                            }
                        }
                    }
                    AuthEnter(2) { BubuTextButton(stringResource(R.string.gp_report_problem), actions.onSupport, modifier = Modifier.fillMaxWidth()) }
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
        // Wallet.dc: navy card with a faint mark watermark. Honest content: BUBU has no passenger balance or top-up, so the card
        // explains cash payment and offers the payment methods instead of Top up / History.
        AuthEnter(0) {
            val shape = RoundedCornerShape(32.dp)
            val rtl = androidx.compose.ui.platform.LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl
            Box(Modifier.fillMaxWidth().bubuShadow(y = 18.dp, blur = 36.dp, shape = shape, color = BubuColor.Navy, alpha = 0.28f).clip(shape).background(BubuGradient.walletCard())) {
                Box(Modifier.matchParentSize().clipToBounds(), contentAlignment = Alignment.TopEnd) {
                    BubuMark(190.dp, Modifier.requiredSize(190.dp).offset(x = if (rtl) (-30).dp else 30.dp, y = (-20).dp).graphicsLayer { alpha = 0.14f })
                }
                Column(Modifier.fillMaxWidth().padding(24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.gs_wallet_cash_title), style = BubuType.heading.copy(color = Color.White, fontWeight = FontWeight.ExtraBold))
                    Text(stringResource(R.string.gs_wallet_cash_body), style = BubuType.body.copy(color = Color(0xFFC5D1E8), fontSize = 14.sp))
                    Spacer(Modifier.height(10.dp))
                    BubuButton(stringResource(R.string.gs_payment_methods), actions.onMethods, style = BubuButtonStyle.Accent, height = 48.dp, leadingIcon = "payment")
                }
            }
        }
        AuthEnter(1) { SectionHeader(stringResource(R.string.gs_recent_payments)) }
        Reveal(state.loading) {
            when {
                state.loading -> { SkeletonCard(); SkeletonCard(); SkeletonCard() }
                state.error -> ErrorState(stringResource(R.string.gp_list_error), body = stringResource(R.string.gp_list_error_body), retryText = stringResource(R.string.gp_retry), onRetry = actions.onRetry)
                state.items.isEmpty() -> EmptyState(stringResource(R.string.gs_payments_empty), body = stringResource(R.string.gs_payments_empty_body), illustration = "money_cash")
                else -> AuthEnter(2) {
                    NBGroup {
                        state.items.forEachIndexed { i, p ->
                            NBRow(
                                p.title, subtitle = p.dateText, icon = if (p.positive) "plus" else "receipt", onClick = { actions.onOpen(p.id) }, divider = i > 0, tileSize = 46.dp,
                                tileBg = if (p.positive) BubuColor.SuccessSoft else BubuColor.LightBlue, tileFg = if (p.positive) BubuColor.OnSuccessSoft else BubuColor.OnLightBlue,
                                trailing = { Text(p.amountText, style = BubuType.bodyLg.copy(color = if (p.positive) BubuColor.OnSuccessSoft else BubuColor.Navy, fontWeight = FontWeight.ExtraBold), maxLines = 1) }
                            )
                        }
                    }
                }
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
                    AuthEnter(0) {
                        GlassCard(Modifier.fillMaxWidth(), contentPadding = 20.dp) {
                            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                NBTile("receipt", size = 56.dp, round = true)
                                androidx.compose.material3.Text(nbMoney(state.amountText, 40), style = BubuType.displayLg, textAlign = TextAlign.Center)
                                Text(state.title, style = BubuType.body.copy(color = BubuColor.TextSecondary), textAlign = TextAlign.Center)
                            }
                            BubuDivider(Modifier.padding(vertical = 12.dp))
                            BubuInfoRow(stringResource(R.string.gp_date), state.dateText)
                            if (state.description != null) BubuInfoRow(stringResource(R.string.gs_description), state.description)
                            if (state.method != null) BubuInfoRow(stringResource(R.string.gp_payment), state.method)
                            if (state.statusText != null) BubuInfoRow(stringResource(R.string.gp_status), state.statusText)
                            if (state.reference != null) BubuInfoRow(stringResource(R.string.gs_reference), state.reference)
                        }
                    }
                    AuthEnter(1) { BubuTextButton(stringResource(R.string.gp_report_problem), actions.onSupport, modifier = Modifier.fillMaxWidth()) }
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
        AuthEnter(0) {
            NBGroup { NBRow(stringResource(R.string.gp_pay_cash), subtitle = stringResource(R.string.gs_cash_method_body), icon = "cash", tileSize = 46.dp, trailing = { StatusBadge(stringResource(R.string.gs_active), BubuStatus.Success) }) }
        }
        AuthEnter(1) { Text(stringResource(R.string.payment_no_charge), style = BubuType.caption, modifier = Modifier.padding(horizontal = 8.dp)) }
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
                else -> AuthEnter(0) {
                    NBGroup {
                        state.items.forEachIndexed { i, n ->
                            NBRow(
                                n.title, subtitle = n.body, icon = n.icon, onClick = { actions.onRead(n.id) }, divider = i > 0, bold = !n.read,
                                trailing = { if (!n.read) Box(Modifier.size(10.dp).clip(CircleShape).background(BubuColor.Blue)) }
                            )
                        }
                    }
                }
            }
        }
    }
}

// ============================================================================ P58 — profile (Profile.dc)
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
    val rows = buildList<Triple<String, String, () -> Unit>> {
        add(Triple("favorite", stringResource(R.string.gp_saved_places), actions.onSaved))
        add(Triple("payments", stringResource(R.string.gs_payment_methods), actions.onPayments))
        actions.onEmergencyContacts?.let { add(Triple("contacts", stringResource(R.string.v2_ec_title), it)) }
        actions.onMesh?.let { add(Triple("bluetooth_searching", stringResource(R.string.mesh_hub_title), it)) }
        actions.onScheduled?.let { add(Triple("schedule", stringResource(R.string.ai_menu_scheduled), it)) }
        actions.onRoutines?.let { add(Triple("sync", stringResource(R.string.ai_menu_routines), it)) }
        actions.onMemory?.let { add(Triple("auto_awesome", stringResource(R.string.ai_menu_memory), it)) }
        add(Triple("settings", stringResource(R.string.gs_settings_title), actions.onSettings))
        add(Triple("help", stringResource(R.string.gs_help_support), actions.onSupport))
    }
    val navyTop = Color(0xFF0E1A33)
    Box(Modifier.fillMaxSize().background(BubuColor.Background)) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            AuthEnter(0) {
                // navy rounded header; the floating stats card straddles its bottom edge (navy stops at the card's vertical centre)
                Column(Modifier.fillMaxWidth().drawBehind {
                    val r = 36.dp.toPx()
                    drawRoundRect(
                        Brush.verticalGradient(listOf(navyTop, BubuColor.Navy)), topLeft = Offset(0f, -r),
                        size = Size(size.width, size.height - 44.dp.toPx() + r), cornerRadius = CornerRadius(r, r)
                    )
                }) {
                    Row(
                        Modifier.fillMaxWidth().statusBarsPadding().padding(start = 24.dp, end = 8.dp, top = 12.dp, bottom = 24.dp),
                        verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        PopIn {
                            Box(Modifier.size(92.dp).pressScale(actions.onEdit).clip(CircleShape).background(Color.White).padding(4.dp), contentAlignment = Alignment.Center) {
                                BubuAvatar(state.name, size = 84.dp)
                            }
                        }
                        Column(Modifier.weight(1f).padding(top = 4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(state.name, style = BubuType.title.copy(color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.ExtraBold), maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text(state.phone, style = BubuType.body.copy(color = Color(0xFFC5D1E8)), maxLines = 1)
                            FlowRow(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                if (state.rating != null && state.ratingsCount > 0) ProfileChip {
                                    BubuIcon("star", size = 15.dp, tint = BubuColor.Star)
                                    Text(stringResource(R.string.gs_rating_count, state.rating.toString().take(3), state.ratingsCount), style = BubuType.labelMd.copy(color = Color.White, fontSize = 13.sp), maxLines = 1)
                                }
                                ProfileChip {
                                    BubuIcon("verified", size = 15.dp, tint = BubuColor.BlueSoft)
                                    Text(stringResource(R.string.gs_phone_verified), style = BubuType.labelMd.copy(color = Color.White, fontSize = 13.sp), maxLines = 1)
                                }
                            }
                        }
                        GlassIconButton("notifications", actions.onBell, badge = state.unread, contentDescription = stringResource(R.string.gs_notifications_title))
                    }
                    // floating white card: the three real lists of the account
                    val cardShape = RoundedCornerShape(26.dp)
                    Row(
                        Modifier.padding(horizontal = 20.dp).fillMaxWidth().heightIn(min = 88.dp)
                            .bubuShadow(y = 10.dp, blur = 26.dp, shape = cardShape, color = BubuColor.Navy, alpha = 0.12f).clip(cardShape).background(BubuColor.Card),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ProfileShortcut("directions_car", stringResource(R.string.gs_tab_trips), actions.onTrips, Modifier.weight(1f))
                        if (LaunchConfig.DELIVERY) {
                            Box(Modifier.width(1.dp).height(42.dp).background(BubuColor.Hairline))
                            ProfileShortcut("local_shipping", stringResource(R.string.gs_tab_deliveries), actions.onDeliveries, Modifier.weight(1f))
                            Box(Modifier.width(1.dp).height(42.dp).background(BubuColor.Hairline))
                            ProfileShortcut("inventory_2", stringResource(R.string.gp_my_parcels), actions.onParcels, Modifier.weight(1f))
                        }
                    }
                }
            }
            Column(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = bottomInset), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                AuthEnter(1) {
                    NBGroup {
                        rows.forEachIndexed { i, (icon, title, click) -> NBRow(title, icon = icon, onClick = click, showChevron = true, divider = i > 0) }
                    }
                }
                AuthEnter(2) { NBPillButton(stringResource(R.string.gs_sign_out), "logout", BubuColor.Card, BubuColor.Danger, actions.onSignOut) }
            }
        }
    }
}

@Composable
private fun ProfileChip(content: @Composable () -> Unit) {
    Row(
        Modifier.heightIn(min = 28.dp).clip(RoundedCornerShape(BubuRadius.Pill)).background(Color.White.copy(alpha = 0.12f)).padding(horizontal = 12.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) { content() }
}

@Composable
private fun ProfileShortcut(icon: String, label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.heightIn(min = 72.dp).pressScale(onClick).padding(horizontal = 6.dp, vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically)) {
        NBTile(icon)
        Text(label, style = BubuType.labelMd.copy(color = BubuColor.Navy, fontSize = 12.5.sp), maxLines = 2, textAlign = TextAlign.Center)
    }
}

// ============================================================================ P59 — edit profile
data class EditProfileUiState(val name: String, val email: String, val phone: String, val nameError: Boolean = false, val emailError: Boolean = false, val saving: Boolean = false, val saved: Boolean = false, val failed: Boolean = false, val gender: String? = null, val showGender: Boolean = false)
data class EditProfileActions(val onBack: () -> Unit = {}, val onName: (String) -> Unit = {}, val onEmail: (String) -> Unit = {}, val onSave: () -> Unit = {}, val onGender: (String) -> Unit = {})

@Composable
fun EditProfileContent(state: EditProfileUiState, actions: EditProfileActions) {
    BubuPage(stringResource(R.string.gs_edit_profile), onBack = actions.onBack, backDescription = stringResource(R.string.gp_back),
        footer = { BubuButton(stringResource(R.string.gs_save), actions.onSave, loading = state.saving) }) {
        AuthEnter(0) { Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) { PopIn { BubuAvatar(state.name, size = 96.dp) } } }
        AuthEnter(1) {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                BubuTextField(state.name, actions.onName, label = stringResource(R.string.gs_full_name), leadingIcon = "profile", error = if (state.nameError) stringResource(R.string.gp_name_invalid) else null)
                BubuTextField(state.email, actions.onEmail, label = stringResource(R.string.gs_email_optional), placeholder = "name@example.com", leadingIcon = "info", error = if (state.emailError) stringResource(R.string.gs_email_invalid) else null)
                BubuTextField(state.phone, {}, label = stringResource(R.string.gs_phone), leadingIcon = "phone", enabled = false)
                Text(stringResource(R.string.gs_phone_locked), style = BubuType.caption)
            }
        }
        if (state.showGender) AuthEnter(2) { GenderPicker(state.gender, actions.onGender) }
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
            AuthEnter(0) {
                GlassCard(Modifier.fillMaxWidth(), contentPadding = 18.dp) {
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
        }
        if (state.messageKey != null) BubuInlineError(stringResource(R.string.error_generic))
        Reveal(state.loading) {
            when {
                state.loading && state.items.isEmpty() -> { SkeletonCard(); SkeletonCard() }
                state.error && state.items.isEmpty() -> ErrorState(stringResource(R.string.gp_saved_error), body = stringResource(R.string.gp_saved_error_body), retryText = stringResource(R.string.gp_retry), onRetry = actions.onRetry)
                state.items.isEmpty() && !state.formOpen -> EmptyState(stringResource(R.string.gs_saved_empty_title), body = stringResource(R.string.gs_saved_empty_body), illustration = "map_pin")
                state.items.isEmpty() -> Unit
                else -> AuthEnter(1) {
                    NBGroup {
                        state.items.forEachIndexed { i, p ->
                            NBRow(
                                p.title, subtitle = p.address, icon = if (p.label == "home") "home" else if (p.label == "work") "business" else "favorites", divider = i > 0,
                                trailing = {
                                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        GlassIconButton("edit", { actions.onEdit(p) }, size = 40.dp, contentDescription = stringResource(R.string.gs_edit_place))
                                        GlassIconButton("trash", { actions.onDelete(p) }, size = 40.dp, contentDescription = stringResource(R.string.gs_delete))
                                    }
                                }
                            )
                        }
                    }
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
        AuthEnter(0) {
            GlassCard(Modifier.fillMaxWidth(), contentPadding = 20.dp) {
                NBTile("support_agent", size = 44.dp)
                Text(stringResource(R.string.gs_help_how), style = BubuType.heading, modifier = Modifier.padding(top = 12.dp))
                Text(stringResource(R.string.gs_help_how_sub), style = BubuType.body.copy(color = BubuColor.TextSecondary), modifier = Modifier.padding(top = 4.dp))
            }
        }
        actions.onBubu?.let { AuthEnter(1) { NBGroup { NBRow(stringResource(R.string.gs_ask_bubu), subtitle = stringResource(R.string.gs_ask_bubu_sub), icon = "chat", onClick = it, showChevron = true) } } }
        AuthEnter(2) { NBSectionLabel(stringResource(R.string.gs_my_tickets)) }
        Reveal(state.loading) {
            when {
                state.loading -> { SkeletonCard(); SkeletonCard() }
                state.error -> ErrorState(stringResource(R.string.gp_list_error), body = stringResource(R.string.gp_list_error_body), retryText = stringResource(R.string.gp_retry), onRetry = actions.onRetry)
                state.tickets.isEmpty() -> EmptyState(stringResource(R.string.gs_tickets_empty), body = stringResource(R.string.gs_tickets_empty_body), illustration = "empty_box")
                else -> AuthEnter(3) {
                    NBGroup {
                        state.tickets.forEachIndexed { i, t ->
                            NBRow(t.subject, subtitle = t.categoryText, icon = "support", onClick = { actions.onOpen(t.id) }, divider = i > 0, trailing = { StatusBadge(t.statusText, t.status) })
                        }
                    }
                }
            }
        }
    }
}

data class NewTicketUiState(val category: String = "other", val subject: String = "", val message: String = "", val subjectError: Boolean = false, val messageError: Boolean = false, val sending: Boolean = false, val failed: Boolean = false)
data class NewTicketActions(val onBack: () -> Unit = {}, val onCategory: (String) -> Unit = {}, val onSubject: (String) -> Unit = {}, val onMessage: (String) -> Unit = {}, val onSend: () -> Unit = {})

@Composable
fun NewTicketContent(state: NewTicketUiState, actions: NewTicketActions) {
    BubuPage(stringResource(R.string.gs_new_ticket), onBack = actions.onBack, backDescription = stringResource(R.string.gp_back),
        footer = { BubuButton(stringResource(R.string.gs_send), actions.onSend, loading = state.sending, trailingIcon = "arrow_forward") }) {
        AuthEnter(0) {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                NBSectionLabel(stringResource(R.string.support_category))
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("ride" to R.string.support_category_ride, "parcel" to R.string.support_category_parcel, "payment" to R.string.support_category_payment, "account" to R.string.support_category_account, "other" to R.string.support_category_other)
                        .forEach { (k, r) -> BubuChoiceChip(stringResource(r), state.category == k, { actions.onCategory(k) }) }
                }
            }
        }
        AuthEnter(1) { BubuTextField(state.subject, actions.onSubject, label = stringResource(R.string.profile_support_subject), error = if (state.subjectError) stringResource(R.string.gs_field_required) else null) }
        AuthEnter(2) { BubuTextField(state.message, actions.onMessage, label = stringResource(R.string.profile_support_message), singleLine = false, minHeight = 140.dp, error = if (state.messageError) stringResource(R.string.gs_field_required) else null) }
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
                BubuButton(stringResource(R.string.gs_send), actions.onSend, loading = state.sending, enabled = state.reply.isNotBlank(), trailingIcon = "arrow_forward")
            }
        }) {
        Reveal(state.loading) {
            when {
                state.loading -> { SkeletonCard(); SkeletonCard() }
                state.error -> ErrorState(stringResource(R.string.gp_tracking_error), body = stringResource(R.string.gp_tracking_error_body), retryText = stringResource(R.string.gp_retry), onRetry = actions.onRetry)
                else -> {
                    AuthEnter(0) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) { Text(stringResource(R.string.gp_status), style = BubuType.label, modifier = Modifier.weight(1f)); StatusBadge(state.statusText, state.status) }
                    }
                    state.messages.forEachIndexed { i, m ->
                        AuthEnter(stag(i)) {
                            // the passenger's bubble is navy, the BUBU team's is white
                            val shape = RoundedCornerShape(22.dp)
                            Box(Modifier.fillMaxWidth(), contentAlignment = if (m.fromUser) Alignment.CenterEnd else Alignment.CenterStart) {
                                Column(
                                    Modifier.fillMaxWidth(0.84f).bubuShadow(y = 4.dp, blur = 16.dp, shape = shape, color = BubuColor.Navy, alpha = 0.08f).clip(shape)
                                        .background(if (m.fromUser) BubuColor.Navy else BubuColor.Card).padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(stringResource(if (m.fromUser) R.string.gs_you else R.string.gs_bubu_team), style = BubuType.caption.copy(color = if (m.fromUser) BubuColor.BlueSoft else BubuColor.Blue, fontWeight = FontWeight.Bold))
                                    Text(m.text, style = BubuType.body.copy(color = if (m.fromUser) Color.White else BubuColor.Navy))
                                    Text(m.dateText, style = BubuType.caption.copy(color = if (m.fromUser) Color(0xFFC5D1E8) else BubuColor.TextSecondary))
                                }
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
)
data class SettingsActions(
    val onBack: () -> Unit = {}, val onLanguage: () -> Unit = {}, val onNotifications: (Boolean) -> Unit = {}, val onNotifRides: (Boolean) -> Unit = {}, val onNotifParcels: (Boolean) -> Unit = {},
    val onNotifSupport: (Boolean) -> Unit = {}, val onBubu: (Boolean) -> Unit = {}, val onBubuAnim: (Boolean) -> Unit = {}, val onSync: () -> Unit = {}, val onPrivacy: () -> Unit = {},
    val onSaved: () -> Unit = {}, val onPayments: () -> Unit = {}, val onSupport: () -> Unit = {}, val onSignOut: () -> Unit = {},
)

@Composable
fun SettingsContent(state: SettingsUiState, actions: SettingsActions) {
    BubuPage(stringResource(R.string.gs_settings_title), onBack = actions.onBack, backDescription = stringResource(R.string.gp_back)) {
        AuthEnter(0) { NBGroup { NBRow(stringResource(R.string.settings_language), icon = "language", value = state.languageName, onClick = actions.onLanguage, showChevron = true) } }
        AuthEnter(1) {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                NBSectionLabel(stringResource(R.string.settings_notifications))
                NBGroup {
                    NBToggleRow(stringResource(R.string.settings_notifications_enabled), state.notificationsEnabled, actions.onNotifications, icon = "notifications")
                    NBToggleRow(stringResource(R.string.notifications_rides), state.notifRides, actions.onNotifRides, icon = "ride", divider = true)
                    NBToggleRow(stringResource(R.string.notifications_parcels), state.notifParcels, actions.onNotifParcels, icon = "parcel", divider = true)
                    NBToggleRow(stringResource(R.string.notifications_support_tickets), state.notifSupport, actions.onNotifSupport, icon = "support", divider = true)
                }
            }
        }
        AuthEnter(2) {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                NBSectionLabel(stringResource(R.string.settings_bubu))
                NBGroup {
                    NBToggleRow(stringResource(R.string.settings_bubu_enabled), state.bubuEnabled, actions.onBubu, icon = "chat")
                    NBToggleRow(stringResource(R.string.settings_bubu_animations), state.bubuAnimations, actions.onBubuAnim, icon = "speed", divider = true)
                }
            }
        }
        AuthEnter(3) {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                NBSectionLabel(stringResource(R.string.support_category_account))
                NBGroup {
                    NBRow(stringResource(R.string.gp_saved_places), icon = "favorites", onClick = actions.onSaved, showChevron = true)
                    NBRow(stringResource(R.string.gs_payment_methods), icon = "payment", onClick = actions.onPayments, showChevron = true, divider = true)
                    NBRow(stringResource(R.string.sync_title), subtitle = if (state.pendingSync > 0) stringResource(R.string.gs_sync_pending_n, state.pendingSync) else null, icon = "history", onClick = actions.onSync, showChevron = true, divider = true)
                    NBRow(stringResource(R.string.gs_privacy_security), icon = "security", onClick = actions.onPrivacy, showChevron = true, divider = true)
                    NBRow(stringResource(R.string.gs_help_support), icon = "support", onClick = actions.onSupport, showChevron = true, divider = true)
                    NBRow(stringResource(R.string.settings_version), icon = "info", value = state.version, divider = true)
                }
            }
        }
        AuthEnter(4) { NBPillButton(stringResource(R.string.gs_sign_out), "logout", BubuColor.Card, BubuColor.Danger, actions.onSignOut) }
    }
}

// ============================================================================ P07 / settings — language
data class LanguageItem(val code: String, val name: String)
data class LanguageUiState(val items: List<LanguageItem>, val selected: String, val showContinue: Boolean = false)
data class LanguageActions(val onBack: (() -> Unit)? = null, val onSelect: (String) -> Unit = {}, val onContinue: () -> Unit = {})

@Composable
fun LanguageContent(state: LanguageUiState, actions: LanguageActions) {
    BubuPage(stringResource(R.string.gs_language_title), onBack = actions.onBack, backDescription = stringResource(R.string.gp_back), subtitle = stringResource(R.string.gs_language_sub),
        footer = { if (state.showContinue) BubuButton(stringResource(R.string.gp_continue), actions.onContinue, trailingIcon = "arrow_forward") }) {
        AuthEnter(0) {
            NBGroup {
                state.items.forEachIndexed { i, l ->
                    NBRow(
                        l.name, icon = "language", onClick = { actions.onSelect(l.code) }, divider = i > 0, modifier = Modifier.semantics { selected = l.code == state.selected },
                        trailing = { BubuRadio(l.code == state.selected) }
                    )
                }
            }
        }
    }
}

// ============================================================================ P63 — privacy & security
data class PrivacySecurityActions(val onBack: () -> Unit = {}, val onPrivacy: () -> Unit = {}, val onTerms: () -> Unit = {}, val onDelete: () -> Unit = {}, val onSignOut: () -> Unit = {})

@Composable
fun PrivacySecurityContent(actions: PrivacySecurityActions) {
    BubuPage(stringResource(R.string.gs_privacy_security), onBack = actions.onBack, backDescription = stringResource(R.string.gp_back)) {
        AuthEnter(0) {
            GlassCard(Modifier.fillMaxWidth(), contentPadding = 18.dp) {
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    NBTile("shield", size = 48.dp)
                    Column(Modifier.weight(1f)) { Text(stringResource(R.string.gs_security_title), style = BubuType.section); Text(stringResource(R.string.gs_security_body), style = BubuType.bodySm) }
                }
            }
        }
        AuthEnter(1) {
            NBGroup {
                Column(Modifier.padding(horizontal = 18.dp, vertical = 8.dp)) {
                    BubuInfoRow(stringResource(R.string.gs_sec_login), stringResource(R.string.gs_sec_login_value))
                    BubuInfoRow(stringResource(R.string.gs_sec_location), stringResource(R.string.gs_sec_location_value))
                    BubuInfoRow(stringResource(R.string.gs_sec_payments), stringResource(R.string.gs_sec_payments_value))
                    BubuInfoRow(stringResource(R.string.gs_sec_pin), stringResource(R.string.gs_sec_pin_value))
                }
            }
        }
        AuthEnter(2) {
            NBGroup {
                NBRow(stringResource(R.string.legal_privacy_title), icon = "privacy", onClick = actions.onPrivacy, showChevron = true)
                NBRow(stringResource(R.string.legal_terms_title), icon = "document", onClick = actions.onTerms, showChevron = true, divider = true)
            }
        }
        AuthEnter(3) {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                NBPillButton(stringResource(R.string.gs_sign_out), "logout", BubuColor.Card, BubuColor.Danger, actions.onSignOut)
                NBPillButton(stringResource(R.string.profile_delete_account), "trash", BubuColor.DangerSoft, BubuColor.OnDangerSoft, actions.onDelete, shadow = false)
            }
        }
    }
}

// ============================================================================ P64 — delete account
data class DeleteAccountUiState(val phone: String, val codeSent: Boolean = false, val otp: String = "", val busy: Boolean = false, val error: Boolean = false, val sendFailed: Boolean = false)
data class DeleteAccountActions(val onBack: () -> Unit = {}, val onSendCode: () -> Unit = {}, val onOtp: (String) -> Unit = {}, val onDelete: () -> Unit = {})

@Composable
fun DeleteAccountContent(state: DeleteAccountUiState, actions: DeleteAccountActions) {
    // back + title · warning card (red tile, title, phone) · "what will be erased" list · OTP · red CTA + Keep
    BubuPage(stringResource(R.string.delete_account_title), onBack = actions.onBack, backDescription = stringResource(R.string.gp_back),
        footer = {
            if (!state.codeSent) BubuButton(stringResource(R.string.gs_delete_permanently), actions.onSendCode, loading = state.busy, enabled = state.phone.isNotBlank(), style = BubuButtonStyle.Destructive, danger = true)
            else BubuButton(stringResource(R.string.gs_delete_permanently), actions.onDelete, loading = state.busy, enabled = BubuValidation.otp(state.otp), style = BubuButtonStyle.Destructive, danger = true)
            Box(Modifier.fillMaxWidth().heightIn(min = 52.dp).clip(RoundedCornerShape(BubuRadius.Pill)).background(BubuColor.LightBlue).pressScale(actions.onBack), contentAlignment = Alignment.Center) {
                Text(stringResource(R.string.gs_keep_account), style = BubuType.label.copy(fontSize = 15.sp, color = BubuColor.OnLightBlue))
            }
        }) {
        AuthEnter(0) {
            GlassCard(Modifier.fillMaxWidth(), contentPadding = 24.dp) {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    NBTile("warning", size = 56.dp, bg = BubuColor.ErrorContainer, fg = BubuColor.OnDangerSoft, round = true)
                    Text(stringResource(R.string.gs_delete_title), style = BubuType.section, textAlign = TextAlign.Center)
                    Text(stringResource(R.string.gs_delete_body, state.phone), style = BubuType.body.copy(color = BubuColor.TextSecondary), textAlign = TextAlign.Center)
                }
            }
        }
        AuthEnter(1) {
            GlassCard(Modifier.fillMaxWidth(), contentPadding = 20.dp) {
                Text(stringResource(R.string.gs_delete_erased), style = BubuType.labelMd)
                Spacer(Modifier.height(12.dp))
                listOf(R.string.gs_delete_i1, R.string.gs_delete_i2, R.string.gs_delete_i3).forEach {
                    Row(Modifier.padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        BubuIcon("close", size = 18.dp, tint = BubuColor.Danger); Text(stringResource(it), style = BubuType.body.copy(color = BubuColor.TextSecondary))
                    }
                }
                Text(stringResource(R.string.delete_account_otp_hint), style = BubuType.bodySm.copy(color = BubuColor.TextSecondary))
            }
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
                else -> AuthEnter(0) {
                    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        if (state.cached) BubuNoticeBanner(stringResource(R.string.legal_cached), BubuStatus.Info, icon = "info")
                        if (state.updated != null) Text(stringResource(R.string.legal_updated, state.updated), style = BubuType.caption)
                        GlassCard(Modifier.fillMaxWidth(), contentPadding = 20.dp) { Text(state.body, style = BubuType.body) }
                    }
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
        else AuthEnter(0) {
            NBGroup {
                state.items.forEachIndexed { i, s ->
                    NBRow(
                        s.title, subtitle = listOfNotNull(stringResource(R.string.sync_attempts_format, s.attempts), s.error).joinToString(" · "), icon = "history", divider = i > 0,
                        trailing = { StatusBadge(s.statusText, s.status) }
                    )
                }
            }
        }
    }
}
