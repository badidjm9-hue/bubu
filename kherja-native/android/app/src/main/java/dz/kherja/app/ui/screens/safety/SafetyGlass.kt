package dz.kherja.app.ui.screens.safety

import androidx.compose.ui.draw.drawBehind
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import dz.kherja.app.ui.glass.NBRoundButton
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dz.kherja.app.R
import dz.kherja.app.data.model.EmergencyContact
import dz.kherja.app.data.model.SosChannel
import dz.kherja.app.data.repository.SosChannelState
import dz.kherja.app.data.repository.SosLogic
import dz.kherja.app.ui.glass.BubuBackground
import dz.kherja.app.ui.glass.BubuBottomSheet
import dz.kherja.app.ui.glass.BubuButton
import dz.kherja.app.ui.glass.BubuButtonStyle
import dz.kherja.app.ui.glass.BubuColor
import dz.kherja.app.ui.glass.BubuIcon
import dz.kherja.app.ui.glass.BubuIllustration
import dz.kherja.app.ui.glass.BubuNoticeBanner
import dz.kherja.app.ui.glass.BubuRadius
import dz.kherja.app.ui.glass.BubuStatus
import dz.kherja.app.ui.glass.BubuTextField
import dz.kherja.app.ui.glass.BubuType
import dz.kherja.app.ui.glass.EmptyState
import dz.kherja.app.ui.glass.ErrorState
import dz.kherja.app.ui.glass.GlassIconButton
import dz.kherja.app.ui.glass.SkeletonCard
import dz.kherja.app.ui.glass.Text
import dz.kherja.app.ui.glass.bubuShadow
import dz.kherja.app.ui.glass.motion.bubuMotion
import dz.kherja.app.ui.glass.pressScale
import dz.kherja.app.ui.screens.passenger.glass.StitchHeader
import dz.kherja.app.ui.screens.passenger.glass.StitchPage
import kotlinx.coroutines.launch

// ============================================================================ split apps — "wrong app" screen
/**
 * Shown when an account of the other role signs in (CONTRACTS_V2 §5). [driverAccount] = a driver signed in to
 * the passenger app (points to BUBU Driver); false = a rider signed in to BUBU Driver (points to BUBU).
 */
@Composable
fun WrongAppContent(driverAccount: Boolean, onOpenOtherApp: () -> Unit, onSignOut: () -> Unit) {
    StitchPage(
        footer = {
            BubuButton(stringResource(if (driverAccount) R.string.v2_open_driver_app else R.string.v2_open_passenger_app), onOpenOtherApp, trailingIcon = "arrow_forward")
            Text(stringResource(R.string.v2_wrong_app_store_note), style = BubuType.bodySm, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            BubuButton(stringResource(R.string.v2_sign_out_other), onSignOut, style = BubuButtonStyle.Glass, height = 48.dp)
        },
    ) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
            AppMark(driver = driverAccount)
            Text(stringResource(if (driverAccount) R.string.v2_wrong_app_driver_title else R.string.v2_wrong_app_rider_title), style = BubuType.title, textAlign = TextAlign.Center)
            Text(
                stringResource(if (driverAccount) R.string.v2_wrong_app_driver_body else R.string.v2_wrong_app_rider_body),
                style = BubuType.body.copy(color = BubuColor.TextSecondary), textAlign = TextAlign.Center
            )
        }
    }
}

/** The app logo (same adaptive layers as the launcher icon) — used by the wrong-app screen and the icon snapshot. */
@Composable
fun AppMark(driver: Boolean, size: Dp = 112.dp) {
    val shape = RoundedCornerShape(size * 0.28f)
    Box(Modifier.size(size).bubuShadow(y = 14.dp, blur = 30.dp, shape = shape, color = BubuColor.Blue, alpha = 0.25f).clip(shape)) {
        Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(BubuColor.NavyMid, BubuColor.NavyDeep))), contentAlignment = Alignment.Center) { dz.kherja.app.ui.glass.BubuMark(size * 0.74f) }
    }
}

// ============================================================================ 6-digit PIN — sender side (design-reference p45)
/** Read-only PIN boxes (p45: light-aqua boxes, aqua/30 border, mono navy digits). Works for 4 (legacy) and 6 digits. */
@Composable
fun BubuPinDigits(pin: String, modifier: Modifier = Modifier) {
    val six = pin.length > 4
    val w = if (six) 44.dp else 56.dp
    val shape = RoundedCornerShape(BubuRadius.Input)
    Row(modifier.fillMaxWidth().semantics { contentDescription = pin.toList().joinToString(" ") }, horizontalArrangement = Arrangement.spacedBy(if (six) 8.dp else 12.dp, Alignment.CenterHorizontally)) {
        pin.forEach { ch ->
            Box(
                Modifier.width(w).height(if (six) 60.dp else 66.dp).clip(shape).background(BubuColor.LightBlue),
                contentAlignment = Alignment.Center
            ) { Text(ch.toString(), style = BubuType.title.copy(color = BubuColor.OnLightBlue, fontFamily = dz.kherja.app.ui.glass.BubuMonoFamily)) }
        }
    }
}

data class DeliveryPinCardState(val pin: String?, val loading: Boolean = false, val title: String? = null, val subtitle: String? = null)

/** p45 — the parcel/order header + the PIN card + copy / share. [pin] null → honest "can't show it" + retry. */
@Composable
fun DeliveryPinCard(state: DeliveryPinCardState, onCopy: () -> Unit, onShare: () -> Unit, onRetry: () -> Unit, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(BubuRadius.Card)
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        if (state.title != null) {
            Row(
                Modifier.fillMaxWidth().bubuShadow(y = 14.dp, blur = 36.dp, shape = shape, color = BubuColor.Aqua, alpha = 0.14f).clip(shape)
                    .background(Color.White).padding(20.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // TEMPORARY art: photo_parcel_panel until the owner re-exports the reference 3D parcel image.
                BubuIllustration("photo_parcel_panel", Modifier.size(64.dp).clip(RoundedCornerShape(BubuRadius.Md)), androidx.compose.ui.layout.ContentScale.Crop)
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Box(Modifier.clip(RoundedCornerShape(BubuRadius.Pill)).background(BubuColor.LightBlue).padding(horizontal = 10.dp, vertical = 2.dp)) {
                        Text(stringResource(R.string.v2_pin_only), style = BubuType.labelSm.copy(color = BubuColor.OnLightBlue))
                    }
                    Text(state.title, style = BubuType.heading)
                    if (state.subtitle != null) Text(state.subtitle, style = BubuType.bodySm)
                }
            }
        }
        Column(
            Modifier.fillMaxWidth().bubuShadow(y = 16.dp, blur = 40.dp, shape = shape, color = BubuColor.NavyMid, alpha = 0.12f).clip(shape)
                .background(Color.White).padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            val m = bubuMotion()
            AnimatedContent(state.pin to state.loading, transitionSpec = m.stateTransform(), label = "pin") { (pin, loading) ->
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    when {
                        pin != null -> {
                            Text(stringResource(R.string.v2_pin_share_with_driver, pin.length), style = BubuType.labelMd.copy(color = BubuColor.TextSecondary), textAlign = TextAlign.Center)
                            BubuPinDigits(pin)
                            Text(stringResource(R.string.v2_pin_driver_must), style = BubuType.bodySm, textAlign = TextAlign.Center)
                        }
                        loading -> {
                            Text(stringResource(R.string.v2_pin_loading), style = BubuType.labelMd.copy(color = BubuColor.TextSecondary))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { repeat(6) { Box(Modifier.width(40.dp).height(60.dp).clip(RoundedCornerShape(BubuRadius.Input)).then(Modifier.background(BubuColor.SurfaceLow))) } }
                        }
                        else -> {
                            BubuIcon("lock", size = 28.dp, tint = BubuColor.TextSecondary)
                            Text(stringResource(R.string.v2_pin_unavailable), style = BubuType.body.copy(color = BubuColor.TextSecondary), textAlign = TextAlign.Center)
                        }
                    }
                }
            }
        }
        if (state.pin != null) {
            BubuButton(stringResource(R.string.v2_pin_copy_cta), onCopy, height = 52.dp)
            BubuButton(stringResource(R.string.v2_pin_share), onShare, style = BubuButtonStyle.Glass, leadingIcon = "share", height = 48.dp)
        } else if (!state.loading) BubuButton(stringResource(R.string.v2_pin_retry), onRetry, style = BubuButtonStyle.Glass, height = 48.dp)
    }
}

// ============================================================================ SOS chip (d33) + hold-to-confirm button (m07)
/** The red "SOS" pill of d33 / passenger trip screens. Opens the SOS screen (the hold-to-confirm lives there). */
@Composable
fun SosChip(onClick: () -> Unit, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(BubuRadius.Pill)
    val a11y = stringResource(R.string.v2_sos_open_a11y)
    Row(
        modifier.height(44.dp).bubuShadow(y = 10.dp, blur = 24.dp, shape = shape, color = BubuColor.Danger, alpha = 0.35f).clip(shape)
            .background(BubuColor.Danger).pressScale(onClick).padding(horizontal = 16.dp).semantics { contentDescription = a11y },
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        BubuIcon("sos", size = 20.dp, tint = Color.White)
        Text(stringResource(R.string.v2_sos), style = BubuType.label.copy(color = Color.White))
    }
}

/**
 * Sos.dc — the big glossy SOS button on its ring. Press AND HOLD for [SosLogic.HOLD_MS]: the ring fills; releasing early cancels.
 * Reduce Motion: the ring still shows progress (it is information, not decoration) but the press scale and the glow pulse are off.
 * [holdProgressOverride] lets snapshot tests render a mid-hold frame.
 */
@Composable
fun SosHoldButton(enabled: Boolean, busy: Boolean, onConfirmed: () -> Unit, modifier: Modifier = Modifier, holdProgressOverride: Float? = null) {
    val progress = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val m = bubuMotion()
    var holding by remember { mutableStateOf(false) }
    val label = when {
        busy -> stringResource(R.string.v2_sos_sending)
        holding -> stringResource(R.string.v2_sos_holding)
        else -> stringResource(R.string.v2_sos_hold)
    }
    val sub = when {
        busy -> stringResource(R.string.v2_sos_sending)
        holding -> stringResource(R.string.v2_sos_holding)
        else -> stringResource(R.string.nbr_seconds_short, SosLogic.HOLD_MS / 1000)
    }
    val p = holdProgressOverride ?: progress.value
    val glow = if (m.reduced || androidx.compose.ui.platform.LocalInspectionMode.current || !enabled) 1f else {
        val t = androidx.compose.animation.core.rememberInfiniteTransition(label = "sosGlow")
        val v by t.animateFloat(0.7f, 1f, androidx.compose.animation.core.infiniteRepeatable(tween(1400), androidx.compose.animation.core.RepeatMode.Reverse), label = "g"); v
    }
    val red = Color(0xFFFF4D57)
    Box(modifier.size(264.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val c = center
            drawCircle(Brush.radialGradient(listOf(red.copy(alpha = 0.5f * glow), Color.Transparent), c, size.minDimension / 2f), size.minDimension / 2f, c)
            drawCircle(red.copy(alpha = 0.35f), 128.dp.toPx(), c, style = Stroke(2.dp.toPx()))
            drawCircle(Color(0xFFE3E7EF), 108.dp.toPx(), c, style = Stroke(10.dp.toPx()))
            if (p > 0f) drawArc(
                Color(0xFFFF6B73), -90f, 360f * p, false, topLeft = Offset(c.x - 108.dp.toPx(), c.y - 108.dp.toPx()),
                size = Size(216.dp.toPx(), 216.dp.toPx()), style = Stroke(10.dp.toPx(), cap = StrokeCap.Round)
            )
        }
        Box(
            Modifier.size(180.dp)
                .graphicsLayer { val s = if (holding && !m.reduced) dz.kherja.app.ui.glass.BubuMotionSpec.PressScale else 1f; scaleX = s; scaleY = s }
                .bubuShadow(y = 20.dp, blur = 50.dp, shape = CircleShape, color = red, alpha = 0.45f)
                .clip(CircleShape)
                .background(if (enabled) Brush.linearGradient(listOf(Color(0xFFFF6B73), Color(0xFFC0262D))) else Brush.linearGradient(listOf(Color(0xFFB8BFCC), Color(0xFF9AA3B5))))
                .semantics {
                    role = Role.Button; contentDescription = label
                    // Accessibility: a deliberate double-tap action sends immediately (TalkBack users cannot "hold").
                    onClick(label) { if (enabled && !busy) onConfirmed(); true }
                }
                .pointerInput(enabled, busy) {
                    if (!enabled || busy) return@pointerInput
                    awaitEachGesture {
                        awaitFirstDown()
                        holding = true
                        val job = scope.launch {
                            progress.snapTo(0f)
                            progress.animateTo(1f, tween(SosLogic.HOLD_MS, easing = LinearEasing))
                            holding = false
                            onConfirmed()
                        }
                        waitForUpOrCancellation()
                        if (job.isActive) { job.cancel(); holding = false; scope.launch { progress.animateTo(0f, m.surfaceOut()) } }
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            Canvas(Modifier.fillMaxSize()) {
                drawOval(Color.White.copy(alpha = 0.22f), Offset(size.width * 0.16f, size.height * 0.05f), Size(size.width * 0.68f, size.height * 0.36f))
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(stringResource(R.string.v2_sos), style = BubuType.title.copy(color = Color.White, fontSize = 50.sp, lineHeight = 54.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.sp), maxLines = 1)
                Text(sub, style = BubuType.labelMd.copy(color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold), textAlign = TextAlign.Center, maxLines = 2, modifier = Modifier.padding(horizontal = 20.dp))
            }
        }
    }
}

// ============================================================================ SOS screen (Sos.dc: dark red theme)
enum class SosPhase { IDLE, SENDING, SENT, OFFLINE_STORED, FAILED, CANCELLED }

data class SosFix(val lat: Double, val lng: Double, val accuracyM: Int, val capturedAtIso: String)

data class SosUiState(
    val phase: SosPhase = SosPhase.IDLE,
    val eventLabel: String? = null,
    val locating: Boolean = false,
    val fix: SosFix? = null,
    val channels: List<SosChannel> = emptyList(),
    val contactsCount: Int = 0,
    val smsOpened: Boolean = false,
    val meshAvailable: Boolean = false,
    val meshQueued: Boolean = false,
    val offline: Boolean = false,
    val cancelling: Boolean = false,
)

data class SosActions(
    val onBack: () -> Unit = {}, val onContacts: () -> Unit = {}, val onSend: () -> Unit = {}, val onSms: () -> Unit = {},
    val onCancelSos: () -> Unit = {}, val onCall17: () -> Unit = {}, val onCall14: () -> Unit = {},
)

private val SosPanel = Color(0xFFFFFFFF)
private val SosPanelLine = Color(0xFFE3E7EF)
private val SosPanelHigh = Color(0xFFEEF1F6)
private val SosMuted = Color(0xFF5B6782)
private val SosChipBg = Color(0xFFFFFFFF)
private val SosChipLine = Color(0xFFE3E7EF)

@Composable
fun SosContent(s: SosUiState, a: SosActions, holdProgressOverride: Float? = null) {
    val m = bubuMotion()
    val density = LocalDensity.current
    // board "SOS": pink glow at the button, lavender below
    Box(Modifier.fillMaxSize().background(BubuColor.Background).drawBehind {
        drawRect(Brush.radialGradient(listOf(Color(0xFFFFE1E5), BubuColor.Background), center = Offset(size.width / 2f, size.height * 0.38f), radius = size.width * 0.9f))
    }) {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                dz.kherja.app.ui.glass.BoardBackOrb(a.onBack, stringResource(R.string.v2_back))
                Spacer(Modifier.weight(1f))
                NBRoundButton("contacts", stringResource(R.string.v2_sos_contacts), a.onContacts, bg = SosChipBg, tint = BubuColor.Navy, border = SosChipLine)
            }
            Column(
                Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(top = 8.dp, bottom = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(stringResource(R.string.nbr_sos_help), style = BubuType.title.copy(color = BubuColor.Navy, fontSize = 28.sp, fontWeight = FontWeight.ExtraBold), textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                Text(stringResource(R.string.nbr_sos_body), style = BubuType.body.copy(color = SosMuted, fontSize = 15.sp, lineHeight = 22.sp), textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp))
                AnimatedVisibility(s.offline || s.phase == SosPhase.OFFLINE_STORED, enter = m.expandEnter(), exit = m.collapseExit()) {
                    BubuNoticeBanner(stringResource(R.string.v2_sos_offline), BubuStatus.Warning, icon = "wifi_off")
                }
                if (s.eventLabel != null) Text(stringResource(R.string.v2_sos_event, s.eventLabel), style = BubuType.mono.copy(color = SosMuted))
                AnimatedContent(s.phase == SosPhase.SENT || s.phase == SosPhase.CANCELLED, transitionSpec = m.stateTransform(), label = "sosTrigger") { done ->
                    if (!done) Box(contentAlignment = Alignment.Center) {
                        // board: a red ring pings out of the SOS button every 2.4 s (still under Reduce Motion)
                        dz.kherja.app.ui.glass.BoardRadar(Modifier.size(260.dp), active = s.phase == SosPhase.IDLE, color = Color(0xFFD7263D), dot = false)
                        SosHoldButton(enabled = s.phase != SosPhase.SENDING, busy = s.phase == SosPhase.SENDING, onConfirmed = a.onSend, holdProgressOverride = holdProgressOverride)
                    }
                    else Column(Modifier.height(264.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterVertically)) {
                        Box(Modifier.size(132.dp).clip(CircleShape).background(if (s.phase == SosPhase.SENT) BubuColor.DangerSoft else BubuColor.SuccessSoft), contentAlignment = Alignment.Center) {
                            BubuIcon(if (s.phase == SosPhase.SENT) "sos" else "check_circle", size = 52.dp, tint = if (s.phase == SosPhase.SENT) BubuColor.Danger else BubuColor.Success)
                        }
                        Text(stringResource(if (s.phase == SosPhase.SENT) R.string.v2_sos_sent else R.string.v2_sos_cancelled), style = BubuType.section.copy(color = BubuColor.Navy, fontWeight = FontWeight.ExtraBold))
                    }
                }
                // GPS fix row
                Row(Modifier.fillMaxWidth().bubuShadow(y = 8.dp, blur = 22.dp, shape = RoundedCornerShape(22.dp), color = BubuColor.ShadowNavy, alpha = 0.08f).clip(RoundedCornerShape(22.dp)).background(Color.White).padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.v2_sos_gps), style = BubuType.labelSm.copy(color = SosMuted))
                        Text(
                            when {
                                s.fix != null -> stringResource(R.string.v2_sos_gps_value, SosLogic.coords(s.fix.lat, s.fix.lng), s.fix.accuracyM)
                                s.locating -> stringResource(R.string.v2_sos_gps_waiting)
                                else -> stringResource(R.string.v2_sos_gps_none)
                            },
                            style = BubuType.labelMd.copy(color = BubuColor.Navy)
                        )
                    }
                    if (s.fix != null) Text(SosLogic.utcClock(s.fix.capturedAtIso), style = BubuType.labelSm.copy(color = SosMuted))
                }
                if (s.phase == SosPhase.FAILED) BubuNoticeBanner(stringResource(R.string.v2_sos_failed), BubuStatus.Danger, icon = "error")
                // Fallbacks: SMS from this phone (explicit — the user presses Send in their SMS app) + official numbers
                if (s.phase == SosPhase.OFFLINE_STORED || s.phase == SosPhase.FAILED || s.offline) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        BubuButton(stringResource(R.string.v2_sos_sms_button), a.onSms, style = BubuButtonStyle.Destructive, danger = true, leadingIcon = "sms", enabled = s.contactsCount > 0)
                        Text(stringResource(if (s.contactsCount > 0) R.string.v2_sos_sms_explain else R.string.v2_sos_no_contacts), style = BubuType.bodySm.copy(color = SosMuted), textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                    }
                }
                if (s.contactsCount == 0 && s.phase == SosPhase.IDLE) BubuNoticeBanner(stringResource(R.string.v2_sos_no_contacts), BubuStatus.Info, icon = "contacts", actionText = stringResource(R.string.v2_ec_add), onAction = a.onContacts)
                // Actual delivery status, one dark row per channel
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.v2_sos_delivery_status), style = BubuType.section.copy(color = BubuColor.Navy, fontWeight = FontWeight.ExtraBold))
                    Text(stringResource(R.string.v2_sos_status_body), style = BubuType.bodySm.copy(color = SosMuted))
                    val smsRelevant = s.phase == SosPhase.OFFLINE_STORED || s.phase == SosPhase.FAILED || s.offline || s.smsOpened || s.phase == SosPhase.IDLE
                    if (smsRelevant) ChannelRow("sms", stringResource(R.string.v2_sos_ch_phone_sms, s.contactsCount),
                        when { s.contactsCount == 0 -> stringResource(R.string.v2_sos_st_no_contacts) to BubuStatus.Neutral; s.smsOpened -> stringResource(R.string.v2_sos_st_opened) to BubuStatus.Info; else -> stringResource(R.string.v2_sos_st_pending_tap) to BubuStatus.Warning })
                    if (s.channels.isEmpty()) {
                        ChannelRow("admin_panel_settings", stringResource(R.string.v2_sos_ch_admin),
                            if (s.phase == SosPhase.OFFLINE_STORED) stringResource(R.string.v2_sos_st_stored) to BubuStatus.Info else stringResource(R.string.v2_sos_ready) to BubuStatus.Neutral)
                    } else s.channels.forEachIndexed { i, ch ->
                        AnimatedVisibility(true, enter = m.cardEnter(i, density)) {
                            ChannelRow(
                                when (ch.channel) { "push_contacts" -> "notifications"; "sms_contacts" -> "chat"; else -> "admin_panel_settings" },
                                when (ch.channel) { "push_contacts" -> stringResource(R.string.v2_sos_ch_push); "sms_contacts" -> stringResource(R.string.v2_sos_ch_sms); else -> stringResource(R.string.v2_sos_ch_admin) },
                                channelBadge(SosLogic.channelState(ch.status))
                            )
                        }
                    }
                    ChannelRow("bluetooth_searching", stringResource(R.string.v2_sos_ch_mesh),
                        when { s.meshQueued -> stringResource(R.string.v2_sos_st_queued) to BubuStatus.Info; s.meshAvailable -> stringResource(R.string.v2_sos_ready) to BubuStatus.Info; else -> stringResource(R.string.v2_sos_st_not_available) to BubuStatus.Neutral })
                }
                Text(stringResource(R.string.v2_sos_disclaimer), style = BubuType.bodySm.copy(color = SosMuted), textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                if (s.phase == SosPhase.SENT) SosDarkButton(stringResource(R.string.v2_sos_cancel), a.onCancelSos, loading = s.cancelling)
                BubuButton(stringResource(R.string.v2_sos_call_17), a.onCall17, style = BubuButtonStyle.Destructive, danger = true, leadingIcon = "call", height = 50.dp)
                SosDarkButton(stringResource(R.string.v2_sos_call_14), a.onCall14, icon = "call")
            }
        }
    }
}

/** Dark pill of Sos.dc ("Annuler"): near-black fill, warm hairline, white label. */
@Composable
private fun SosDarkButton(text: String, onClick: () -> Unit, icon: String? = null, loading: Boolean = false) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).clip(RoundedCornerShape(29.dp)).background(Color.White).border(1.dp, SosChipLine, RoundedCornerShape(29.dp))
            .pressScale({ if (!loading) onClick() }).semantics { contentDescription = text }.padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
    ) {
        if (loading) dz.kherja.app.ui.glass.BubuSpinner(color = BubuColor.Navy, size = 20.dp)
        else {
            if (icon != null) BubuIcon(icon, size = 20.dp, tint = BubuColor.Navy)
            Text(text, style = BubuType.bodyLg.copy(color = BubuColor.Navy, fontSize = 17.sp, fontWeight = FontWeight.Bold), textAlign = TextAlign.Center, maxLines = 2)
        }
    }
}

@Composable
private fun channelBadge(state: SosChannelState): Pair<String, BubuStatus> = when (state) {
    SosChannelState.SENT -> stringResource(R.string.v2_sos_st_sent) to BubuStatus.Success
    SosChannelState.QUEUED -> stringResource(R.string.v2_sos_st_queued) to BubuStatus.Info
    SosChannelState.NOT_CONFIGURED -> stringResource(R.string.v2_sos_st_not_configured) to BubuStatus.Warning
    SosChannelState.FAILED -> stringResource(R.string.v2_sos_st_failed) to BubuStatus.Danger
    SosChannelState.UNKNOWN -> stringResource(R.string.v2_sos_st_unknown) to BubuStatus.Neutral
}

@Composable
private fun ChannelRow(icon: String, title: String, badge: Pair<String, BubuStatus>) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 60.dp).bubuShadow(y = 8.dp, blur = 22.dp, shape = RoundedCornerShape(22.dp), color = BubuColor.ShadowNavy, alpha = 0.08f).clip(RoundedCornerShape(22.dp)).background(Color.White).padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        dz.kherja.app.ui.glass.BubuOrb(icon, 40.dp)
        Text(title, style = BubuType.label.copy(color = BubuColor.Navy, fontSize = 15.sp, fontWeight = FontWeight.Bold), modifier = Modifier.weight(1f), maxLines = 2)
        dz.kherja.app.ui.glass.StatusBadge(badge.first, badge.second)
    }
}

// ============================================================================ Emergency contacts (m08)
data class EmergencyContactsUiState(
    val loading: Boolean = false,
    val error: Boolean = false,
    val contacts: List<EmergencyContact> = emptyList(),
    val offlineCached: Boolean = false,
    val adding: Boolean = false,
    val showAddSheet: Boolean = false,
    val name: String = "", val phone: String = "", val relation: String = "",
    val showErrors: Boolean = false,
    val serverError: String? = null,
    val deletingId: String? = null,
)

data class EmergencyContactsActions(
    val onBack: () -> Unit = {}, val onAdd: () -> Unit = {}, val onDismissSheet: () -> Unit = {}, val onName: (String) -> Unit = {},
    val onPhone: (String) -> Unit = {}, val onRelation: (String) -> Unit = {}, val onSave: () -> Unit = {}, val onDelete: (EmergencyContact) -> Unit = {},
    val onRetry: () -> Unit = {},
)

@Composable
fun EmergencyContactsContent(s: EmergencyContactsUiState, a: EmergencyContactsActions) {
    val m = bubuMotion()
    val density = LocalDensity.current
    StitchPage(
        centered = false, gap = 16.dp,
        header = { StitchHeader(a.onBack, stringResource(R.string.v2_back), title = stringResource(R.string.v2_ec_title)) },
    ) {
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(BubuColor.LightBlue).padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            BubuIcon("privacy_tip", size = 20.dp, tint = BubuColor.OnLightBlue)
            Column {
                Text(stringResource(R.string.v2_ec_what), style = BubuType.labelMd.copy(color = BubuColor.OnLightBlue))
                Text(stringResource(R.string.v2_ec_what_body), style = BubuType.bodySm.copy(color = BubuColor.OnLightBlue))
            }
        }
        if (s.offlineCached) BubuNoticeBanner(stringResource(R.string.v2_ec_offline_cached), BubuStatus.Warning, icon = "wifi_off")
        when {
            s.loading && s.contacts.isEmpty() -> repeat(2) { SkeletonCard(lines = 2) }
            s.error && s.contacts.isEmpty() -> ErrorState(stringResource(R.string.v2_ec_error), retryText = stringResource(R.string.v2_retry), onRetry = a.onRetry)
            s.contacts.isEmpty() -> EmptyState(stringResource(R.string.v2_ec_empty), body = stringResource(R.string.v2_ec_empty_body))
            else -> Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                s.contacts.forEachIndexed { i, c ->
                    androidx.compose.runtime.key(c.id) {
                        AnimatedVisibility(true, enter = m.cardEnter(i, density)) { ContactRow(c, s.deletingId == c.id, a.onDelete) }
                    }
                }
            }
        }
        val full = !SosLogic.canAddContact(s.contacts.size)
        BubuButton(stringResource(R.string.v2_ec_add), a.onAdd, leadingIcon = "person_add", enabled = !full && !s.offlineCached)
        Text(stringResource(if (full) R.string.v2_ec_full else R.string.v2_ec_max), style = BubuType.bodySm, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
    }
    if (s.showAddSheet) AddContactSheet(s, a)
}

@Composable
private fun ContactRow(c: EmergencyContact, deleting: Boolean, onDelete: (EmergencyContact) -> Unit) {
    val shape = RoundedCornerShape(24.dp)
    val initials = c.name.trim().split(" ").filter { it.isNotEmpty() }.take(2).joinToString("") { it.first().uppercase() }.ifEmpty { "B" }
    Row(
        Modifier.fillMaxWidth().heightIn(min = 68.dp).clip(shape).background(Color.White).padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(Modifier.size(44.dp).clip(CircleShape).background(BubuColor.LightBlue), contentAlignment = Alignment.Center) {
            Text(initials, style = BubuType.bodyLg.copy(color = BubuColor.Blue, fontWeight = FontWeight.ExtraBold), maxLines = 1)
        }
        Column(Modifier.weight(1f)) {
            Text(if (c.relation.isNullOrBlank()) c.name else "${c.name} (${c.relation})", style = BubuType.bodyLg.copy(fontSize = 16.sp, fontWeight = FontWeight.Bold), maxLines = 2)
            Text(c.phone, style = BubuType.mono.copy(color = BubuColor.TextSecondary))
        }
        dz.kherja.app.ui.glass.StatusBadge(stringResource(R.string.v2_ec_enabled), BubuStatus.Success)
        val desc = stringResource(R.string.v2_ec_delete, c.name)
        Box(Modifier.size(48.dp).clip(CircleShape).pressScale({ if (!deleting) onDelete(c) }).semantics { contentDescription = desc }, contentAlignment = Alignment.Center) {
            if (deleting) dz.kherja.app.ui.glass.BubuSpinner(size = 18.dp) else BubuIcon("delete", size = 22.dp, tint = BubuColor.TextSecondary)
        }
    }
}

@Composable
private fun AddContactSheet(s: EmergencyContactsUiState, a: EmergencyContactsActions) {
    BubuBottomSheet(onDismiss = a.onDismissSheet) { AddContactForm(s, a) }
}

/** Body of the add-contact sheet (public so it renders in snapshots without the sheet window). */
@Composable
fun AddContactForm(s: EmergencyContactsUiState, a: EmergencyContactsActions) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text(stringResource(R.string.v2_ec_add), style = BubuType.heading)
        BubuTextField(s.name, a.onName, label = stringResource(R.string.v2_ec_name), leadingIcon = "person", error = if (s.showErrors && s.name.trim().length < 2) stringResource(R.string.v2_ec_name_invalid) else null)
        BubuTextField(s.phone, a.onPhone, label = stringResource(R.string.v2_ec_phone), placeholder = "+213 555 123 456", leadingIcon = "call",
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), error = if (s.showErrors && !SosLogic.validPhone(s.phone)) stringResource(R.string.v2_ec_phone_invalid) else null)
        BubuTextField(s.relation, a.onRelation, label = stringResource(R.string.v2_ec_relation), placeholder = stringResource(R.string.v2_ec_relation_hint), leadingIcon = "group")
        if (s.serverError != null) dz.kherja.app.ui.glass.BubuInlineError(s.serverError)
        BubuButton(stringResource(R.string.v2_ec_save), a.onSave, loading = s.adding)
    }
}
