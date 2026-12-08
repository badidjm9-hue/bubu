package dz.kherja.app.ui.screens.mesh

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dz.kherja.app.R
import dz.kherja.app.mesh.ble.MeshRadioStatus
import dz.kherja.app.mesh.core.MeshMessageType
import dz.kherja.app.mesh.core.MeshRequestState
import dz.kherja.app.ui.glass.BubuColor
import dz.kherja.app.ui.glass.BubuIcon
import dz.kherja.app.ui.glass.BubuMotionSpec
import dz.kherja.app.ui.glass.BubuType
import dz.kherja.app.ui.glass.Text
import dz.kherja.app.ui.glass.bubuShadow
import dz.kherja.app.ui.glass.motion.LocalReduceMotion
import dz.kherja.app.ui.glass.pressScale

// Shared building blocks for the Aqua mesh frames (design-reference/screens/m01–m06.html).
// Tailwind → dp: 1 unit = 4 dp; rounded-xl 24, rounded-lg 20, rounded-md 16, rounded 12, rounded-sm 8.

internal val CardShape = RoundedCornerShape(24.dp)
internal val InnerShape = RoundedCornerShape(20.dp)
internal val PillShape = RoundedCornerShape(999.dp)

/** Stitch "body-md" (16 / 24, regular). */
internal val bodyMd @Composable get() = BubuType.bodyLg.copy(fontWeight = FontWeight.W400, color = BubuColor.TextPrimary)
/** "headline-sm" (title of headers / sections). */
internal val headlineSm @Composable get() = BubuType.heading.copy(color = BubuColor.TextPrimary)
/** "label-lg" (16 semibold), "label-md" (14 semibold), "label-sm" (12 medium). */
internal val labelLg @Composable get() = BubuType.label.copy(fontSize = 16.sp, lineHeight = 22.sp, color = BubuColor.TextPrimary)
internal val labelMd @Composable get() = BubuType.label.copy(color = BubuColor.TextPrimary)
internal val labelSm @Composable get() = BubuType.labelSm.copy(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.W500)
internal val bodySm @Composable get() = BubuType.body.copy(color = BubuColor.TextSecondary)

/** Page: Stitch gradient from-light-blue/70 via background, scrollable column with 16 dp gutters and gap 16. */
@Composable
internal fun MeshPage(
    header: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    plainBackground: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    val bg = if (plainBackground) Brush.verticalGradient(listOf(BubuColor.Background, BubuColor.Background))
    else Brush.verticalGradient(0f to BubuColor.LightBlue.copy(alpha = 0.7f), 0.45f to BubuColor.Background, 1f to BubuColor.Background)
    Box(modifier.fillMaxSize().background(bg)) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).statusBarsPadding().padding(bottom = 40.dp)) {
            header()
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(16.dp), content = content)
        }
    }
}

@Composable
internal fun MeshHeader(title: String, onBack: () -> Unit, subtitle: String? = null, trailing: @Composable () -> Unit = { Spacer(Modifier.size(44.dp)) }) {
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 24.dp, bottom = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        RoundIcon("arrow_back", onBack, stringResource(R.string.mesh_back), mirror = true)
        Column(Modifier.weight(1f).padding(horizontal = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(title, style = headlineSm, maxLines = 1, textAlign = TextAlign.Center)
            if (subtitle != null) Text(subtitle, style = labelSm.copy(color = BubuColor.Burgundy), maxLines = 1)
        }
        trailing()
    }
}

/** 44 dp circle: glass (back) or filled (SOS red / refresh blue). */
@Composable
internal fun RoundIcon(icon: String, onClick: () -> Unit, description: String, fill: Color? = null, tint: Color = BubuColor.TextPrimary, mirror: Boolean = false, size: Dp = 44.dp, glassOnDark: Boolean = false) {
    val base = Modifier.size(size)
    val m = when {
        glassOnDark -> base.background(BubuColor.Card.copy(alpha = 0.15f), CircleShape).border(1.dp, BubuColor.Hairline.copy(alpha = 0.25f), CircleShape)
        fill != null -> base.bubuShadow(y = 8.dp, blur = 20.dp, shape = CircleShape, color = fill, alpha = 0.4f).background(fill, CircleShape)
        else -> base.bubuShadow(y = 8.dp, blur = 20.dp, shape = CircleShape, color = BubuColor.ShadowNavy, alpha = 0.12f)
            .background(BubuColor.Card.copy(alpha = 0.85f), CircleShape).border(1.dp, BubuColor.Hairline, CircleShape)
    }
    Box(m.pressScale(onClick).semantics { contentDescription = description }, contentAlignment = Alignment.Center) {
        BubuIcon(icon, size = 20.dp, tint = tint, mirror = mirror)
    }
}


@Composable
internal fun SosButton(onClick: () -> Unit, size: Dp = 44.dp) =
    RoundIcon("sos", onClick, stringResource(R.string.mesh_sos), fill = BubuColor.Error, tint = Color.White, size = size)

/** rounded-xl glass card: white/90, 1 px white border, aqua-tinted shadow 0 14 34 (or navy 0 10 28). */
@Composable
internal fun MeshCard(
    modifier: Modifier = Modifier,
    aquaShadow: Boolean = true,
    alpha: Float = 0.9f,
    padding: Dp = 16.dp,
    gap: Dp = 12.dp,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val m = modifier.fillMaxWidth()
        .bubuShadow(y = 14.dp, blur = 34.dp, shape = CardShape, color = if (aquaShadow) BubuColor.Aqua else BubuColor.ShadowNavy, alpha = if (aquaShadow) 0.14f else 0.08f)
        .background(BubuColor.Card.copy(alpha = alpha), CardShape).border(1.dp, BubuColor.Hairline, CardShape)
        .let { if (onClick != null) it.pressScale(onClick) else it }
        .padding(padding)
    Column(m, verticalArrangement = Arrangement.spacedBy(gap), content = content)
}

/** rounded-lg surface-container-low panel with outline-variant/40 border. */
@Composable
internal fun InnerPanel(modifier: Modifier = Modifier, padding: Dp = 12.dp, gap: Dp = 8.dp, bordered: Boolean = true, content: @Composable ColumnScope.() -> Unit) {
    val m = modifier.background(BubuColor.SurfaceLow, InnerShape)
        .let { if (bordered) it.border(1.dp, BubuColor.OutlineVariant.copy(alpha = 0.4f), InnerShape) else it }
        .padding(padding)
    Column(m, verticalArrangement = Arrangement.spacedBy(gap), content = content)
}

enum class ChipTone { WARNING, SUCCESS, INFO, BURGUNDY, NEUTRAL, DANGER }

@Composable
internal fun MeshChip(text: String, tone: ChipTone, modifier: Modifier = Modifier, icon: String? = null, mono: Boolean = false, hPad: Dp = 10.dp, vPad: Dp = 4.dp) {
    val (bg, fg) = when (tone) {
        ChipTone.WARNING -> BubuColor.WarningSoft to BubuColor.OnWarningSoft
        ChipTone.SUCCESS -> BubuColor.SuccessSoft to BubuColor.OnSuccessSoft
        ChipTone.INFO -> BubuColor.LightBlue to BubuColor.OnLightBlue
        ChipTone.BURGUNDY -> BubuColor.LightBurgundy to BubuColor.OnLightBurgundy
        ChipTone.NEUTRAL -> BubuColor.SurfaceContainer to BubuColor.TextSecondary
        ChipTone.DANGER -> BubuColor.ErrorContainer to BubuColor.OnDangerSoft
    }
    Row(modifier.background(bg, PillShape).padding(horizontal = hPad, vertical = vPad), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        if (icon != null) BubuIcon(icon, size = 14.dp, tint = fg)
        Text(text, style = if (mono) BubuType.mono.copy(color = fg) else labelSm.copy(color = fg), maxLines = 1)
    }
}

@Composable
internal fun Chevron() = BubuIcon("chevron_right", size = 20.dp, tint = BubuColor.TextSecondary, mirror = true)

@Composable
internal fun SpacerRow(content: @Composable RowScope.() -> Unit) =
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, content = content)

/** Stitch `bubu-anim-radar`: scale 1 → 1.015 → 1 over 2.2 s (transform only — text contrast never changes). Off under Reduce Motion. */
internal fun Modifier.meshRadar(active: Boolean = true): Modifier = composed {
    if (!active || LocalReduceMotion.current) return@composed this
    val t = rememberInfiniteTransition(label = "radar")
    val s by t.animateFloat(1f, BubuMotionSpec.RadarScale,
        infiniteRepeatable(tween((BubuMotionSpec.RadarPeriodMs / 2).toInt(), easing = LinearEasing), RepeatMode.Reverse), label = "radarScale")
    this.graphicsLayer { scaleX = s; scaleY = s }
}


// ------------------------------------------------------------------ honest labels
@Composable
internal fun stateLabel(state: MeshRequestState, relayed: Int, failure: String?): String = when (state) {
    MeshRequestState.CREATED_LOCALLY -> stringResource(R.string.mesh_state_created)
    MeshRequestState.WAITING_FOR_PEERS -> stringResource(R.string.mesh_state_waiting)
    MeshRequestState.RELAYED -> stringResource(R.string.mesh_state_relayed, relayed)
    MeshRequestState.DRIVER_ACK_RECEIVED -> stringResource(R.string.mesh_state_ack)
    MeshRequestState.WAITING_FOR_SYNC -> stringResource(R.string.mesh_state_wait_sync)
    MeshRequestState.CONFIRMED_BY_BACKEND -> stringResource(R.string.mesh_state_confirmed)
    MeshRequestState.EXPIRED -> stringResource(R.string.mesh_state_expired)
    MeshRequestState.FAILED -> stringResource(R.string.mesh_state_failed, failure ?: "?")
}

internal fun stateTone(state: MeshRequestState): ChipTone = when (state) {
    MeshRequestState.CREATED_LOCALLY, MeshRequestState.WAITING_FOR_PEERS -> ChipTone.WARNING
    MeshRequestState.RELAYED -> ChipTone.INFO
    MeshRequestState.DRIVER_ACK_RECEIVED, MeshRequestState.WAITING_FOR_SYNC -> ChipTone.BURGUNDY
    MeshRequestState.CONFIRMED_BY_BACKEND -> ChipTone.SUCCESS
    MeshRequestState.EXPIRED -> ChipTone.NEUTRAL
    MeshRequestState.FAILED -> ChipTone.DANGER
}

@Composable
internal fun typeLabel(t: MeshMessageType): String = stringResource(when (t) {
    MeshMessageType.RIDE_REQUEST -> R.string.mesh_type_ride
    MeshMessageType.DELIVERY_REQUEST -> R.string.mesh_type_delivery
    MeshMessageType.DRIVER_ACK -> R.string.mesh_type_ack
    MeshMessageType.BOOKING_CONFIRM -> R.string.mesh_type_confirm
    MeshMessageType.SOS_ALERT -> R.string.mesh_type_sos
    MeshMessageType.CANCEL -> R.string.mesh_type_cancel
})

/** Chip text + tone for the radio status (m01 card, m03 scanner). */
@Composable
internal fun radioChip(r: MeshRadioStatus, online: Boolean): Pair<String, ChipTone> = when (r) {
    MeshRadioStatus.RUNNING -> stringResource(if (online) R.string.mesh_status_running_online else R.string.mesh_status_running_offline) to ChipTone.WARNING
    MeshRadioStatus.STARTING -> stringResource(R.string.mesh_status_starting) to ChipTone.INFO
    MeshRadioStatus.STOPPED -> stringResource(R.string.mesh_status_stopped) to ChipTone.NEUTRAL
    MeshRadioStatus.PAUSED_BATTERY -> stringResource(R.string.mesh_status_battery) to ChipTone.WARNING
    MeshRadioStatus.BLUETOOTH_OFF -> stringResource(R.string.mesh_status_bt_off) to ChipTone.DANGER
    MeshRadioStatus.PERMISSION_DENIED -> stringResource(R.string.mesh_status_permission) to ChipTone.DANGER
    MeshRadioStatus.LOCATION_OFF -> stringResource(R.string.mesh_status_location_off) to ChipTone.DANGER
    MeshRadioStatus.UNSUPPORTED -> stringResource(R.string.mesh_status_unsupported) to ChipTone.DANGER
    MeshRadioStatus.CONSENT_REQUIRED -> stringResource(R.string.mesh_status_consent) to ChipTone.NEUTRAL
    MeshRadioStatus.ERROR -> stringResource(R.string.mesh_status_error) to ChipTone.DANGER
}

/** Honest notice card (info glyph, warning tint) used for the OS / battery limitation. */
@Composable
internal fun NoticeCard(title: String, body: String, icon: String = "info") {
    Row(Modifier.fillMaxWidth().background(BubuColor.SurfaceLow, CardShape).border(1.dp, BubuColor.OutlineVariant.copy(alpha = 0.4f), CardShape).padding(16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        BubuIcon(icon, size = 20.dp, tint = BubuColor.Warning, modifier = Modifier.padding(top = 2.dp))
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, style = labelMd)
            Text(body, style = bodySm)
        }
    }
}

/** Blocker banner with a fix action (permission / Bluetooth / location / start relay). */
@Composable
internal fun RadioFixRow(text: String, action: String, onAction: () -> Unit) {
    Row(Modifier.fillMaxWidth().background(BubuColor.WarningSoft, InnerShape).padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        BubuIcon("error", size = 18.dp, tint = BubuColor.OnWarningSoft)
        Text(text, style = bodySm.copy(color = BubuColor.OnWarningSoft), modifier = Modifier.weight(1f))
        Box(Modifier.background(BubuColor.Blue, PillShape).pressScale(onAction).padding(horizontal = 14.dp, vertical = 6.dp)) {
            Text(action, style = labelSm.copy(color = Color.White))
        }
    }
}

@Composable
internal fun HSpace(w: Dp) = Spacer(Modifier.width(w))
