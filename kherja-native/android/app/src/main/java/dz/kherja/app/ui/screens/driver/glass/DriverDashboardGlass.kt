package dz.kherja.app.ui.screens.driver.glass

import dz.kherja.app.ui.glass.BubuColor
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import dz.kherja.app.ui.glass.motion.BubuEnterItem
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dz.kherja.app.R
import dz.kherja.app.data.model.DriverApprovalStatus
import dz.kherja.app.ui.glass.*
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.geometry.Offset
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.PaddingValues as NbPaddingValues
import dz.kherja.app.ui.glass.motion.AnimatedAmount
import dz.kherja.app.ui.glass.motion.bubuMotion

// ============================================================================ D18 / D19 / D20 — driver home (Stitch d18_driver_home_dashboard)
data class DriverDashboardState(
    val name: String = "",
    val rating: Double? = null,
    val verified: Boolean = false,
    val todayDzd: Double? = null,
    val weekDzd: Double? = null,
    val ridesToday: Int? = null,
    val commissionWeekDzd: Double? = null,
    val loadingStats: Boolean = false,
    val statsError: Boolean = false,
    val online: Boolean = false,
    val busy: Boolean = false,
    val approval: DriverApprovalStatus = DriverApprovalStatus.APPROVED,
    val rejectionReason: String? = null,
    /** Overdue commission (DZD) when the server blocks the driver; null = not blocked. */
    val commissionBlockedDzd: Double? = null,
    /** Go-online was refused by the server for a reason other than commission / approval. */
    val onlineRefused: Boolean = false,
    val offline: Boolean = false,
    val unread: Int = 0,
    /** Open requests from GET /drivers/requests; null while unknown. */
    val nearbyRequests: Int? = null,
    val zone: String? = null,
    val docsVerified: Boolean = false,
    /** 0 none, 1 an accepted ride is in progress, 2 an accepted delivery / parcel is in progress. */
    val activeJob: Int = 0,
    /** night_dispatch is on: show the Tomorrow's rides entry. */
    val scheduledEntry: Boolean = false,
    /** A commission payment waits for the driver's answer (needs_info): ACTION REQUIRED. */
    val commissionActionRequired: Boolean = false,
    /** Bluetooth mesh is available: the offline card sits on the dashboard itself, not in Profile. */
    val showMesh: Boolean = false,
    /** Wallet V3: the server's wallet summary (null while unknown) and whether it blocks going online. */
    val wallet: dz.kherja.app.data.model.WalletSummary? = null,
    val walletBlocked: Boolean = false,
)

data class DriverDashboardActions(
    val onToggleOnline: () -> Unit = {}, val onBell: () -> Unit = {}, val onRequests: () -> Unit = {}, val onDeliveries: () -> Unit = {},
    val onBalance: () -> Unit = {}, val onProfile: () -> Unit = {}, val onPayCommission: () -> Unit = {}, val onDocuments: () -> Unit = {},
    val onTopUp: () -> Unit = {}, val onAccess: () -> Unit = {}, val onCommissionAction: () -> Unit = {}, val onScheduled: () -> Unit = {}, val onEarnings: () -> Unit = {}, val onRetryStats: () -> Unit = {}, val onResume: () -> Unit = {}, val onMesh: () -> Unit = {},
)


// Stage palette of the driver home (names kept for the cards below).
private val NbPanel = Color(0xFFFFFFFF)
private val NbEdge = BubuColor.Lavender
private val NbMuted = BubuColor.TextSecondary
private val NbGreen = Color(0xFF15803D)

/**
 * Driver home (stage): a deep purple stage on top (logo, "En ligne" + the lime switch, "Prêt à / rouler." and the REAL day
 * stats counting up), then a white 32 dp sheet with the notices, commission, shortcuts and the deep "Voir les demandes (N)"
 * pill. Every number is the server's; unknown values show "—".
 */
@Composable
fun DriverDashboardContent(state: DriverDashboardState, actions: DriverDashboardActions, bottomInset: Dp = dz.kherja.app.ui.glass.bubuNavClearance()) {
    val blocked = state.commissionBlockedDzd != null || state.walletBlocked
    val approved = state.approval == DriverApprovalStatus.APPROVED
    Box(Modifier.fillMaxSize().background(Color.White)) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = bottomInset)) {
            item { StageHero(state, actions, blocked, approved) }
            item {
                Column(
                    Modifier.fillMaxWidth().offset(y = (-28).dp).clip(RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp)).background(Color.White)
                        .padding(horizontal = 20.dp).padding(top = 22.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    BubuEnterItem(0) { Notices(state, actions, blocked) }
                    BubuEnterItem(1) { dz.kherja.app.ui.screens.driver.stage.WalletDashCard(state.wallet, actions.onBalance, actions.onTopUp) }
                    BubuEnterItem(2) {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                ShortcutTile(
                                    stringResource(R.string.gd_tile_requests), "s_list", actions.onRequests, Modifier.weight(1f),
                                    sub = when {
                                        !state.online -> stringResource(R.string.gd_tile_requests_offline)
                                        state.nearbyRequests == null -> stringResource(R.string.gd_dash)
                                        state.nearbyRequests == 0 -> stringResource(R.string.gd_tile_requests_none)
                                        else -> stringResource(R.string.gd_tile_requests_nearby, state.nearbyRequests)
                                    },
                                    subColor = if (state.online && (state.nearbyRequests ?: 0) > 0) BubuColor.Electric else NbMuted
                                )
                                if (dz.kherja.app.ui.screens.passenger.glass.LaunchConfig.DELIVERY) ShortcutTile(
                                    stringResource(R.string.gd_tile_deliveries), "two_wheeler", actions.onDeliveries, Modifier.weight(1f),
                                    sub = stringResource(R.string.gd_tile_deliveries_sub), subColor = NbMuted
                                ) else ShortcutTile(
                                    stringResource(R.string.gd_tile_balance), "account_balance_wallet", actions.onBalance, Modifier.weight(1f),
                                    sub = stringResource(R.string.dp_tile_wallet_sub), subColor = NbMuted
                                )
                            }
                            if (dz.kherja.app.ui.screens.passenger.glass.LaunchConfig.DELIVERY) ShortcutTile(
                                stringResource(R.string.gd_tile_balance), "account_balance_wallet", actions.onBalance, Modifier.fillMaxWidth(),
                                sub = stringResource(R.string.dp_tile_wallet_sub), subColor = NbMuted
                            )
                            DocsRow(state.docsVerified, actions.onProfile)
                        }
                    }
                    BubuEnterItem(3) {
                        val n = state.nearbyRequests
                        BubuButton(
                            if (state.online && n != null && n > 0) stringResource(R.string.stage_see_requests, n) else stringResource(R.string.gd_tile_requests),
                            actions.onRequests, trailingIcon = "arrow_forward"
                        )
                    }
                }
            }
        }
    }
}

/** The deep stage at the top: logo · "En ligne" + switch, the two-tone title and the three real day stats. */
@Composable
private fun StageHero(s: DriverDashboardState, a: DriverDashboardActions, blocked: Boolean, approved: Boolean) {
    val click = when {
        s.online -> a.onToggleOnline
        blocked -> if (s.walletBlocked) a.onTopUp else a.onPayCommission
        !approved -> a.onDocuments
        else -> a.onToggleOnline
    }
    val label = stringResource(if (s.online) R.string.gd_status_online else R.string.gd_status_offline)
    val sub = when {
        s.online -> s.zone?.takeIf { it.isNotBlank() }?.let { it + " \u00B7 " + stringResource(R.string.gd_zone_online) } ?: stringResource(R.string.gd_zone_online)
        blocked -> stringResource(if (s.walletBlocked) R.string.dp_blocked_short else R.string.gd_settle_to_go_online)
        !approved -> stringResource(R.string.gd_finish_verification)
        else -> stringResource(R.string.gd_go_online)
    }
    StageBackground(Modifier.fillMaxWidth().height(androidx.compose.foundation.layout.IntrinsicSize.Min)) {
        Column(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 20.dp).padding(top = 14.dp, bottom = 52.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                StageLogo(onDark = true)
                Spacer(Modifier.weight(1f))
                val bellDesc = stringResource(R.string.gd_notifications)
                Box(Modifier.size(DriverTouchMin).pressScale(a.onBell).semantics { contentDescription = bellDesc; role = Role.Button }, contentAlignment = Alignment.Center) {
                    BubuIcon("notifications", size = 22.dp, tint = Color.White)
                    if (s.unread > 0) Box(Modifier.align(Alignment.TopEnd).padding(top = 10.dp, end = 10.dp).size(9.dp).clip(CircleShape).background(BubuColor.Lime))
                }
            }
            dz.kherja.app.ui.glass.ModeSwitchPill(Modifier.padding(top = 8.dp), onDark = true)
            Row(
                Modifier.fillMaxWidth().padding(top = 8.dp).heightIn(min = DriverTouchMin).alpha(if (s.busy) 0.85f else 1f).pressScale({ if (!s.busy) click() })
                    .semantics(mergeDescendants = true) { role = Role.Switch; contentDescription = "$label. $sub"; stateDescription = label },
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(sub, style = BubuType.bodySm.copy(color = BubuColor.Lavender), modifier = Modifier.weight(1f), maxLines = 2)
                Text(label, style = BubuType.label.copy(color = Color.White, fontWeight = FontWeight.Bold), maxLines = 1)
                StageOnlineSwitch(s.online, s.busy)
            }
            StageDisplay(
                stringResource(if (s.online) R.string.stage_ready_1 else R.string.stage_offline_1),
                stringResource(if (s.online) R.string.stage_ready_2 else R.string.stage_offline_2),
                Modifier.padding(top = 18.dp).boardStagger(0), size = 42,
            )
            Box(Modifier.padding(top = 20.dp).boardStagger(1).bubuDeblur(s.loadingStats && s.todayDzd == null).pressScale(a.onEarnings)) {
                if (s.statsError) Row(Modifier.heightIn(min = DriverTouchMin).pressScale(a.onRetryStats), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    BubuIcon("refresh", size = 18.dp, tint = Color.White)
                    Text(stringResource(R.string.gd_stats_error), style = BubuType.bodySm.copy(color = Color.White))
                } else Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val lang = bubuLang()
                    HeroStat(s.ridesToday?.toDouble(), { BubuFormat.number(it.toLong(), lang) }, stringResource(R.string.gd_rides), Modifier.weight(1f))
                    HeroStat(s.todayDzd, { BubuFormat.number(it.toLong(), lang) }, stringResource(R.string.gd_today_earnings) + " (" + BubuFormat.currency(lang) + ")", Modifier.weight(1.3f))
                    HeroStat(s.rating?.takeIf { it > 0 }, { "%.1f".format(java.util.Locale.US, it) }, stringResource(R.string.stage_rating_label), Modifier.weight(1f))
                }
            }
        }
    }
}

/** One hero number (28 sp bold, tabular) that counts up over 600 ms, with its lilac caption; "—" when unknown. */
@Composable
private fun HeroStat(value: Double?, format: (Double) -> String, caption: String, modifier: Modifier) {
    Column(modifier) {
        val style = BubuType.title.copy(color = Color.White, fontFeatureSettings = "tnum")
        if (value == null) Text(stringResource(R.string.gd_dash), style = style)
        else dz.kherja.app.ui.glass.motion.AnimatedCounter(value, format, style)
        Text(caption, style = BubuType.caption.copy(color = BubuColor.Lilac), maxLines = 2)
    }
}

/**
 * Stage online switch: lime track + deep knob when online (knob springs across with spring.pop, and a lime ring pulses around it
 * every 2.4 s), lavender-on-deep when offline. Decorative: the row carries the switch semantics.
 */
@Composable
private fun StageOnlineSwitch(on: Boolean, busy: Boolean) {
    val m = bubuMotion()
    val x by animateFloatAsState(if (on) 1f else 0f, m.pop(), label = "swX")
    val still = m.reduced || LocalInspectionMode.current || !on
    val pulse = if (still) 0f else {
        val t = rememberInfiniteTransition(label = "onlineRing")
        val v by t.animateFloat(0f, 1f, infiniteRepeatable(tween(dz.kherja.app.ui.glass.motion.StageMotion.PULSE_MS, easing = androidx.compose.animation.core.LinearEasing), RepeatMode.Restart), label = "ring"); v
    }
    Box(Modifier.size(width = 54.dp, height = 32.dp).clip(RoundedCornerShape(16.dp)).background(if (on) BubuColor.Lime else Color.White.copy(alpha = 0.22f))) {
        Box(Modifier.offset(x = 3.dp + 22.dp * x, y = 3.dp).size(26.dp), contentAlignment = Alignment.Center) {
            if (pulse > 0f) androidx.compose.foundation.Canvas(Modifier.size(26.dp)) {
                drawCircle(BubuColor.Lime.copy(alpha = 0.65f * (1f - pulse)), radius = size.minDimension / 2f + 16.dp.toPx() * pulse, style = androidx.compose.ui.graphics.drawscope.Stroke(3.dp.toPx()))
            }
            Box(Modifier.size(26.dp).clip(CircleShape).background(if (on) BubuColor.StageDeep else Color.White), contentAlignment = Alignment.Center) {
                if (busy) BubuSpinner(size = 14.dp, color = if (on) BubuColor.Lime else BubuColor.StageDeep)
            }
        }
    }
}

/** "Documents à jour" row (tint, lavender edge, lime check) or the to-do variant; opens the profile / documents. */
@Composable
private fun DocsRow(ok: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(24.dp)
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).clip(shape).background(BubuColor.Tint).border(1.dp, BubuColor.Lavender, shape).pressScale(onClick).padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(Modifier.size(34.dp).clip(CircleShape).background(if (ok) BubuColor.Lime else BubuColor.WarningSoft), contentAlignment = Alignment.Center) {
            BubuIcon(if (ok) "check" else "description", size = 17.dp, tint = if (ok) BubuColor.Ink else BubuColor.OnWarningSoft)
        }
        Text(stringResource(if (ok) R.string.gd_tile_docs_ok else R.string.gd_tile_docs_todo), style = BubuType.label.copy(fontWeight = FontWeight.Bold, color = BubuColor.Ink), modifier = Modifier.weight(1f), maxLines = 2)
        BubuIcon("arrow_forward", size = 20.dp, tint = BubuColor.TextSecondary, mirror = true)
    }
}

@Composable
private fun StatusDot(online: Boolean) {
    val still = LocalInspectionMode.current || bubuMotion().reduced
    val pulse = if (online && !still) rememberInfiniteTransition(label = "dot").animateFloat(0.15f, 0.35f, infiniteRepeatable(tween(1200), RepeatMode.Reverse), label = "halo").value else 0.2f
    val c = if (online) NbGreen else Color(0xFF5B6782)
    Box(Modifier.size(26.dp), contentAlignment = Alignment.Center) {
        if (online) Box(Modifier.size(26.dp).clip(CircleShape).background(c.copy(alpha = pulse)))
        Box(Modifier.size(14.dp).clip(CircleShape).background(c))
    }
}

/** 60 x 34 blue switch: the white thumb slides with a spring (reduce motion = snaps). Decorative: the card carries the semantics. */
@Composable
private fun SpringSwitch(on: Boolean, busy: Boolean) {
    val m = bubuMotion()
    val x by animateFloatAsState(if (on) 1f else 0f, if (m.reduced) tween(0) else spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessMedium), label = "swX")
    Box(
        Modifier.size(width = 60.dp, height = 34.dp).clip(RoundedCornerShape(17.dp)).background(if (on) BubuColor.Navy else BubuColor.OutlineVariant)
    ) {
        Box(
            Modifier.offset(x = 4.dp + 26.dp * x, y = 4.dp).size(26.dp).clip(CircleShape).background(Color.White),
            contentAlignment = Alignment.Center
        ) { if (busy) BubuSpinner(size = 14.dp) }
    }
}

@Composable
private fun EarningsCard(s: DriverDashboardState, a: DriverDashboardActions) {
    val shape = RoundedCornerShape(30.dp)
    Column(
        Modifier.fillMaxWidth().violetGlass(shape)
            .pressScale(a.onEarnings).padding(22.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(stringResource(R.string.gd_today_earnings), style = BubuType.label.copy(color = Color(0xFFE4DCFF)), maxLines = 1)
        Box(Modifier.bubuDeblur(s.loadingStats && s.todayDzd == null)) {
            if (s.loadingStats && s.todayDzd == null) SkeletonBox(Modifier.size(width = 170.dp, height = 44.dp), 44.dp)
            else if (s.todayDzd == null) Text(stringResource(R.string.gd_dash), style = BubuType.display.copy(color = Color.White, fontSize = 44.sp, fontWeight = FontWeight.ExtraBold))
            else Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AnimatedAmount(s.todayDzd, BubuFormat.number(s.todayDzd.toLong(), bubuLang()), BubuType.display.copy(color = Color.White, fontSize = 44.sp, lineHeight = 48.sp, fontWeight = FontWeight.ExtraBold))
                Text(BubuFormat.currency(bubuLang()), style = BubuType.section.copy(color = Color(0xFFE4DCFF), fontSize = 22.sp), modifier = Modifier.padding(bottom = 6.dp), maxLines = 1)
            }
        }
        Spacer(Modifier.height(8.dp))
        if (s.statsError) Row(
            Modifier.heightIn(min = DriverTouchMin).pressScale(a.onRetryStats), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            BubuIcon("refresh", size = 18.dp, tint = Color.White)
            Text(stringResource(R.string.gd_stats_error), style = BubuType.bodySm.copy(color = Color.White))
        } else Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatPill("payments", stringResource(R.string.gd_weekly), s.weekDzd?.let { money(it) }, Modifier.weight(1f))
            StatPill("directions_car", stringResource(R.string.gd_rides), s.ridesToday?.toString(), Modifier.weight(1f))
            StatPill("account_balance_wallet", stringResource(R.string.gd_commission), s.commissionWeekDzd?.let { money(it) }, Modifier.weight(1f))
        }
    }
}

@Composable
private fun StatPill(icon: String, label: String, value: String?, modifier: Modifier) {
    Column(
        modifier.heightIn(min = 56.dp).clip(RoundedCornerShape(16.dp)).background(Color.White.copy(alpha = 0.14f)).padding(horizontal = 6.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center
    ) {
        // icon on top, then the amount on its own line (14 sp, may wrap the unit) so "18,400 DZD" never truncates
        BubuIcon(icon, size = 16.dp, tint = Color(0xFFE4DCFF))
        Text(value ?: stringResource(R.string.gd_dash), style = BubuType.label.copy(color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp, lineHeight = 17.sp), maxLines = 2, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        Text(label, style = BubuType.labelSm.copy(color = Color(0xFFE4DCFF)), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun CommissionCard(s: DriverDashboardState, a: DriverDashboardActions, blocked: Boolean) {
    val shape = RoundedCornerShape(26.dp)
    val amount = (s.commissionBlockedDzd ?: s.commissionWeekDzd)?.let { money(it) } ?: stringResource(R.string.gd_dash)
    Row(
        Modifier.fillMaxWidth().heightIn(min = 76.dp).clip(RoundedCornerShape(24.dp)).background(BubuColor.Lavender).border(if (blocked) 2.dp else 0.dp, if (blocked) BubuColor.Danger else BubuColor.Lavender, RoundedCornerShape(24.dp)).pressScale(a.onBalance).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.gd_commission), style = BubuType.section.copy(color = BubuColor.Ink, fontSize = 16.sp), maxLines = 2)
            Text(amount, style = BubuType.priceSm.copy(color = BubuColor.Electric), maxLines = 1)
        }
        Box(
            Modifier.heightIn(min = DriverTouchMin).clip(RoundedCornerShape(24.dp)).background(BubuColor.StageDeep).pressScale(a.onPayCommission).semantics { role = Role.Button }.padding(horizontal = 18.dp),
            contentAlignment = Alignment.Center
        ) { Text(stringResource(R.string.gd_pay_now), style = BubuType.label.copy(color = Color.White, fontWeight = FontWeight.Bold), maxLines = 1) }
    }
}

@Composable
private fun Notices(s: DriverDashboardState, a: DriverDashboardActions, blocked: Boolean) {
    val any = s.commissionActionRequired || s.scheduledEntry || s.activeJob != 0 || s.offline || blocked || s.approval != DriverApprovalStatus.APPROVED || s.onlineRefused || s.online || s.showMesh
    if (!any) return
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (s.showMesh) dz.kherja.app.ui.screens.passenger.glass.OfflineCard(dz.kherja.app.ui.screens.passenger.glass.OfflineEntry.MESH, a.onMesh)
        if (s.scheduledEntry) DarkNotice(stringResource(R.string.sd_home_banner), BubuColor.Electric, "event", stringResource(R.string.dv_view), a.onScheduled)
        if (s.activeJob != 0) DarkNotice(stringResource(R.string.gd_active_job_banner), BubuColor.Electric, "directions_car", stringResource(R.string.gd_resume), a.onResume)
        // Marked online but the phone has no connection: say plainly that no requests can arrive (never keep showing "You are online").
        if (s.offline && s.online) DarkNotice(stringResource(R.string.dv_connection_lost), DangerOnDark, "wifi_off")
        else if (s.offline) DarkNotice(stringResource(R.string.gd_offline_banner), WarnOnDark, "wifi_off")
        if (s.commissionActionRequired) DarkNotice(stringResource(R.string.cp_home_needs_info), DangerOnDark, "error", stringResource(R.string.cp_answer), a.onCommissionAction)
        if (s.walletBlocked) dz.kherja.app.ui.screens.driver.stage.WalletBlockedNotice(a.onTopUp)
        else if (blocked) DarkNotice(
            stringResource(R.string.gd_blocked_banner, money(s.commissionBlockedDzd ?: 0.0)), DangerOnDark, "warning",
            stringResource(R.string.gd_pay_now), a.onPayCommission
        )
        when (s.approval) {
            DriverApprovalStatus.PENDING_DOCUMENTS -> DarkNotice(stringResource(R.string.gd_banner_pending_docs), WarnOnDark, "description", stringResource(R.string.gd_open), a.onDocuments)
            DriverApprovalStatus.UNDER_REVIEW -> DarkNotice(stringResource(R.string.gd_banner_under_review), BubuColor.Electric, "hourglass_top", stringResource(R.string.gd_open), a.onDocuments)
            DriverApprovalStatus.REJECTED -> DarkNotice(
                if (s.rejectionReason.isNullOrBlank()) stringResource(R.string.gd_banner_rejected_plain) else stringResource(R.string.gd_banner_rejected, s.rejectionReason),
                DangerOnDark, "error", stringResource(R.string.gd_open), a.onDocuments
            )
            DriverApprovalStatus.SUSPENDED -> DarkNotice(stringResource(R.string.gd_banner_suspended), DangerOnDark, "warning")
            DriverApprovalStatus.APPROVED -> Unit
        }
        if (s.onlineRefused && !blocked && s.approval == DriverApprovalStatus.APPROVED) DarkNotice(stringResource(if (s.offline) R.string.dv_go_online_failed_network else R.string.gd_online_failed), DangerOnDark, "error")
        // A driver sitting on Home must SEE that a request arrived (the list is polled while online), not discover it by opening the list.
        if (s.offline) Unit
        else if (s.online && !blocked && (s.nearbyRequests ?: 0) > 0) DarkNotice(stringResource(R.string.dv_requests_waiting, s.nearbyRequests ?: 0), BubuColor.Electric, "notifications", stringResource(R.string.dv_view), a.onRequests)
        else if (s.online && !blocked) DarkNotice(stringResource(R.string.gd_online_note), BubuColor.StageDeep, "radio_button_checked")
    }
}

private val DangerOnDark = Color(0xFFC0262D)
private val WarnOnDark = Color(0xFFB45309)

/** Dark panel notice: tinted glyph tile, white text, optional blue action pill (>= 48 dp). */
@Composable
private fun DarkNotice(text: String, tone: Color, icon: String, actionText: String? = null, onAction: (() -> Unit)? = null) {
    val shape = RoundedCornerShape(22.dp)
    Row(
        Modifier.fillMaxWidth().clip(shape).background(BubuColor.Tint).border(1.dp, if (tone == DangerOnDark) tone.copy(alpha = 0.55f) else BubuColor.Lavender, shape).padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(Modifier.size(36.dp).clip(CircleShape).background(tone.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) { BubuIcon(icon, size = 20.dp, tint = tone) }
        Text(text, style = BubuType.body.copy(color = BubuColor.Ink, fontSize = 15.sp), modifier = Modifier.weight(1f), maxLines = 4)
        if (actionText != null && onAction != null) Box(
            Modifier.heightIn(min = DriverTouchMin).clip(RoundedCornerShape(24.dp)).background(BubuColor.StageDeep).pressScale(onAction).semantics { role = Role.Button }.padding(horizontal = 16.dp),
            contentAlignment = Alignment.Center
        ) { Text(actionText, style = BubuType.label.copy(color = Color.White, fontWeight = FontWeight.Bold), maxLines = 1) }
    }
}

@Composable
private fun ShortcutTile(title: String, icon: String, onClick: () -> Unit, modifier: Modifier, sub: String, subColor: Color) {
    val shape = RoundedCornerShape(26.dp)
    Column(
        modifier.heightIn(min = 104.dp).clip(RoundedCornerShape(24.dp)).background(BubuColor.Lavender).pressScale(onClick).padding(16.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Box(Modifier.size(38.dp).clip(CircleShape).background(Color.White), contentAlignment = Alignment.Center) { BubuIcon(icon, size = 19.dp, tint = BubuColor.StageDeep) }
        Spacer(Modifier.height(10.dp))
        Column {
            Text(title, style = BubuType.section.copy(color = BubuColor.Ink, fontSize = 16.sp), maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(sub, style = BubuType.bodySm.copy(color = subColor), maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}
