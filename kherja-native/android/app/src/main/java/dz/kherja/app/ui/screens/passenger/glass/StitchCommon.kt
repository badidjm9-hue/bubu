package dz.kherja.app.ui.screens.passenger.glass

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import dz.kherja.app.ui.glass.bubuShadow
import dz.kherja.app.ui.glass.bubuDeblur
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dz.kherja.app.ui.glass.BubuBackground
import dz.kherja.app.ui.glass.BubuColor
import dz.kherja.app.ui.glass.BubuIcon
import dz.kherja.app.ui.glass.BubuRadius
import dz.kherja.app.ui.glass.BubuType
import dz.kherja.app.ui.glass.GlassIconButton
import dz.kherja.app.ui.glass.Text

/**
 * Stitch screen anatomy (every Stitch passenger frame): `px-page-margin pt-6 pb-8 flex flex-col justify-between` =
 * header row, `main my-auto` (content vertically centred between header and footer) and a footer with the CTA.
 * [centered] = false gives the list-style frames (My Trips, Profile, Wallet…) where content starts under the header.
 */
@Composable
fun StitchPage(
    modifier: Modifier = Modifier,
    topPad: Dp = 24.dp,
    bottomPad: Dp = 32.dp,
    gap: Dp = 24.dp,
    centered: Boolean = true,
    header: (@Composable () -> Unit)? = null,
    footer: (@Composable ColumnScope.() -> Unit)? = null,
    footerGap: Dp = 12.dp,
    /** Screen-specific canvas (e.g. m07's error-container wash); null = the standard BubuBackground. */
    canvas: androidx.compose.ui.graphics.Brush? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val bg: @Composable (@Composable BoxScope.() -> Unit) -> Unit = { inner ->
        if (canvas == null) BubuBackground(modifier, content = inner) else Box(modifier.fillMaxSize().background(canvas), content = inner)
    }
    bg {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(start = 16.dp, end = 16.dp, top = topPad, bottom = bottomPad)) {
            if (header != null) header()
            val body = Modifier.weight(1f).fillMaxWidth()
            Box(body, contentAlignment = if (centered) Alignment.Center else Alignment.TopStart) {
                Column(
                    Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(vertical = if (header != null) 16.dp else 0.dp),
                    verticalArrangement = Arrangement.spacedBy(gap), content = content
                )
            }
            if (footer != null) Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(footerGap), content = footer)
        }
    }
}

/** Stitch header row: 44 px glass back circle · centred headline-sm title (or any centre content) · 44 px end slot. */
@Composable
fun StitchHeader(
    onBack: (() -> Unit)?,
    backDescription: String? = null,
    title: String? = null,
    center: (@Composable () -> Unit)? = null,
    endIcon: String? = null,
    onEnd: (() -> Unit)? = null,
    endDescription: String? = null,
    endBadge: Int = 0,
) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
        if (onBack != null) GlassIconButton("arrow_back", onBack, mirror = true, contentDescription = backDescription) else Spacer(Modifier.size(44.dp))
        if (center != null) center() else if (title != null) Text(title, style = BubuType.section, maxLines = 1)
        if (endIcon != null && onEnd != null) GlassIconButton(endIcon, onEnd, contentDescription = endDescription, badge = endBadge) else Spacer(Modifier.size(44.dp))
    }
}

/** Small tinted pill (`rounded-full px-3 py-1 label-md`), optional leading glyph. */
@Composable
fun StitchPill(text: String, bg: Color, fg: Color, modifier: Modifier = Modifier, icon: String? = null) {
    Row(
        modifier.clip(RoundedCornerShape(BubuRadius.Pill)).background(bg).padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (icon != null) BubuIcon(icon, size = 16.dp, tint = fg)
        Text(text, style = BubuType.labelMd.copy(color = fg), maxLines = 1)
    }
}

/** Soft tinted square holding a glyph (`h-11 w-11 rounded-md bg-light-blue`). */
@Composable
fun StitchIconBox(icon: String, modifier: Modifier = Modifier, size: Dp = 44.dp, bg: Color = BubuColor.LightBlue, fg: Color = BubuColor.OnLightBlue, round: Boolean = false, filled: Boolean = false) {
    Box(
        modifier.size(size).clip(if (round) androidx.compose.foundation.shape.CircleShape else RoundedCornerShape(BubuRadius.Md)).background(bg),
        contentAlignment = Alignment.Center
    ) { BubuIcon(icon, size = size * 0.5f, tint = fg, filled = filled) }
}

@Composable
fun BoxScope.StitchCenter(content: @Composable () -> Unit) = Box(Modifier.align(Alignment.Center)) { content() }

/**
 * Welcome / login / registration / OTP / profile-setup anatomy: the curved Aqua header the splash sweeps in (`AquaCurveHeader`,
 * logo tile at `AquaHeader.LogoCenterDp` scaled `LogoScale`, exactly where the language chooser leaves it), the content cascading
 * below it (`BubuEnterItem(index)` per block, 60 ms stagger) and the footer (CTA) last at [footerIndex].
 */
@Composable
fun AquaAuthPage(
    onBack: (() -> Unit)?,
    backDescription: String? = null,
    footerIndex: Int = 3,
    footer: (@Composable ColumnScope.() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val top = androidx.compose.foundation.layout.WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    BubuBackground {
        dz.kherja.app.ui.glass.AquaCurveHeader()
        Box(
            Modifier.align(Alignment.TopCenter).offset(y = top + dz.kherja.app.ui.glass.AquaHeader.LogoCenterDp.dp - 75.dp).size(150.dp)
                .graphicsLayer { scaleX = dz.kherja.app.ui.glass.AquaHeader.LogoScale; scaleY = dz.kherja.app.ui.glass.AquaHeader.LogoScale },
            contentAlignment = Alignment.Center
        ) {
            Box(Modifier.size(150.dp).bubuShadow(y = 16.dp, blur = 40.dp, shape = RoundedCornerShape(42.dp), color = BubuColor.Blue, alpha = 0.18f).clip(RoundedCornerShape(42.dp)).background(BubuColor.Card.copy(alpha = 0.94f)))
            dz.kherja.app.ui.screens.safety.AppMark(driver = dz.kherja.app.AppFlavor.IS_DRIVER_APP, size = 120.dp)
        }
        if (onBack != null) Box(Modifier.align(Alignment.TopStart).statusBarsPadding().padding(start = 16.dp, top = 8.dp)) {
            GlassIconButton("arrow_back", onBack, mirror = true, contentDescription = backDescription)
        }
        Column(Modifier.fillMaxSize().navigationBarsPadding().padding(top = top + dz.kherja.app.ui.glass.AquaHeader.HeightDp.dp)) {
            Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(16.dp), content = content)
            if (footer != null) AuthEnter(footerIndex) {
                Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp), content = footer)
            }
        }
    }
}

/** Skeleton -> content reveal: while [loading] the region is blurred, it de-blurs (state/surface tokens) when the data arrives. */
@Composable
fun Reveal(loading: Boolean, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.bubuDeblur(loading), verticalArrangement = Arrangement.spacedBy(14.dp), content = content)
}

/** Spring slide-up (`BubuSheetSlideUp`) the first time the block is composed: offers list, driver / status card. Static in previews. */
@Composable
fun SlideUpOnEnter(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val inspect = androidx.compose.ui.platform.LocalInspectionMode.current || LocalEnterFrame.current != null
    var shown by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(inspect) }
    androidx.compose.runtime.LaunchedEffect(Unit) { shown = true }
    dz.kherja.app.ui.glass.BubuSheetSlideUp(shown, modifier.fillMaxWidth(), content)
}

/** Pins the cascade clock (ms) for still renders; null = real time. Tests only. */
val LocalEnterFrame = androidx.compose.runtime.staticCompositionLocalOf<Long?> { null }

/** One block of the staggered cascade (60 ms per index, CTA last). */
@Composable
fun AuthEnter(index: Int, content: @Composable () -> Unit) = dz.kherja.app.ui.glass.motion.BubuEnterItem(index, frameMs = LocalEnterFrame.current, content = content)
