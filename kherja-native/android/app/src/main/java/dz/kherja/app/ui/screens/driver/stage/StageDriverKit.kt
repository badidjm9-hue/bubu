package dz.kherja.app.ui.screens.driver.stage

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dz.kherja.app.R
import dz.kherja.app.ui.glass.BubuColor
import dz.kherja.app.ui.glass.BubuIcon
import dz.kherja.app.ui.glass.BubuSpinner
import dz.kherja.app.ui.glass.BubuType
import dz.kherja.app.ui.glass.StageBackground
import dz.kherja.app.ui.glass.StageGlassCircle
import dz.kherja.app.ui.glass.Text
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import dz.kherja.app.ui.glass.pressScale
import dz.kherja.app.ui.glass.motion.bubuMotion

// =====================================================================================================================
// Shared pieces of the driver "purple stage" pages (vehicle wizard, access set-up, wallet, profile). Pure presentation.
// Body text is 16 sp or more, buttons are 52 dp, lime only marks the chosen thing or a compact action.
// =====================================================================================================================

internal val StageButtonHeight = 52.dp
internal val StageSheetTop = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp)

internal val StageBody @Composable get() = BubuType.bodyLg.copy(color = BubuColor.Ink, fontSize = 16.sp, lineHeight = 24.sp)
internal val StageBodyMuted @Composable get() = BubuType.bodyLg.copy(color = BubuColor.TextSecondary, fontSize = 16.sp, lineHeight = 24.sp)
internal val StageLabel @Composable get() = BubuType.label.copy(color = BubuColor.Ink, fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold)

/**
 * Deep stage on top (back, "n sur 3", help and close, thin progress bar, two-line white title), then a white 32 dp sheet that scrolls,
 * with the footer buttons pinned at the bottom of the sheet.
 */
@Composable
fun StagePage(
    title: String,
    onBack: (() -> Unit)?,
    modifier: Modifier = Modifier,
    eyebrow: String? = null,
    step: Pair<Int, Int>? = null,
    onClose: (() -> Unit)? = null,
    onHelp: (() -> Unit)? = null,
    footer: (@Composable ColumnScope.() -> Unit)? = null,
    notice: (@Composable ColumnScope.() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    StageBackground(modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            Column(Modifier.statusBarsPadding().padding(horizontal = 12.dp).padding(top = 6.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    if (onBack != null) StageGlassCircle("arrow_back", onBack, stringResource(R.string.dp_back), mirror = true) else Spacer(Modifier.size(48.dp))
                    Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                        if (step != null) Text(stringResource(R.string.dp_step_of, step.first, step.second), style = StageBody.copy(color = BubuColor.Lavender, fontWeight = FontWeight.SemiBold), maxLines = 1)
                    }
                    if (onHelp != null) StageGlassCircle("help", onHelp, stringResource(R.string.dp_help))
                    if (onClose != null) StageGlassCircle("close", onClose, stringResource(R.string.dp_close))
                    if (onHelp == null && onClose == null) Spacer(Modifier.size(48.dp))
                }
                if (step != null) StageProgress(step.first, step.second, Modifier.padding(horizontal = 4.dp, vertical = 6.dp))
            }
            Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(top = 8.dp, bottom = 18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (eyebrow != null) dz.kherja.app.ui.glass.StageEyebrow(eyebrow, onDark = true)
                Text(title, modifier = Modifier.semantics { heading() }, style = BubuType.displayLg.copy(fontSize = 30.sp, lineHeight = 34.sp, color = Color.White), maxLines = 3, overflow = TextOverflow.Ellipsis)
            }
            Column(Modifier.weight(1f).fillMaxWidth().clip(StageSheetTop).background(Color.White)) {
                Column(
                    Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(top = 22.dp, bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    notice?.invoke(this)
                    content()
                }
                if (footer != null) Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(top = 6.dp, bottom = 14.dp).navigationBarsPadding(), verticalArrangement = Arrangement.spacedBy(8.dp)) { footer() }
            }
        }
    }
}

/** Thin progress bar of the wizard: white 20 % track, lime fill that grows (220 ms), "n sur m" is spoken for TalkBack. */
@Composable
fun StageProgress(n: Int, of: Int, modifier: Modifier = Modifier) {
    val f by animateFloatAsState((n.toFloat() / of.coerceAtLeast(1)).coerceIn(0f, 1f), bubuMotion().state(), label = "stageProgress")
    val desc = stringResource(R.string.dp_step_of, n, of)
    Box(modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)).background(Color.White.copy(alpha = 0.22f)).semantics { contentDescription = desc }) {
        Box(Modifier.fillMaxWidth(f).fillMaxHeight().clip(RoundedCornerShape(2.dp)).background(BubuColor.Lime))
    }
}

/** Full-width 52 dp action. Primary = deep pill, Glass = white pill with lavender edge; [lime] = compact lime rectangle (Accepter, Recharger, Paramétrer). */
@Composable
fun StageButton(
    text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, loading: Boolean = false,
    kind: StageButtonKind = StageButtonKind.Primary, trailingIcon: String? = null, leadingIcon: String? = null, fill: Boolean = true,
) {
    val shape = if (kind == StageButtonKind.Lime) RoundedCornerShape(4.dp) else RoundedCornerShape(999.dp)
    val bg = if (!enabled) BubuColor.Lavender else when (kind) {
        StageButtonKind.Primary -> BubuColor.StageDeep; StageButtonKind.Lime -> BubuColor.Ink; StageButtonKind.Glass -> Color.White; StageButtonKind.OnDeep -> Color.White
    }
    val fg = if (!enabled) BubuColor.TextSecondary else when (kind) {
        StageButtonKind.Primary -> Color.White; StageButtonKind.Lime -> BubuColor.OnPrimary; StageButtonKind.Glass -> BubuColor.StageDeep; StageButtonKind.OnDeep -> BubuColor.StageDeep
    }
    Row(
        modifier.let { if (fill) it.fillMaxWidth() else it }.heightIn(min = StageButtonHeight).clip(shape).background(bg)
            .let { if (kind == StageButtonKind.Glass && enabled) it.border(1.dp, BubuColor.Lavender, shape) else it }
            .pressScale({ if (enabled && !loading) onClick() }, enabled = enabled).semantics { role = Role.Button }.padding(horizontal = 22.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
    ) {
        if (loading) BubuSpinner(size = 20.dp, color = fg)
        else {
            if (leadingIcon != null) BubuIcon(leadingIcon, size = 20.dp, tint = fg)
            Text(text, style = BubuType.button.copy(color = fg, fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.Bold), maxLines = 2, textAlign = TextAlign.Center)
            if (trailingIcon != null) BubuIcon(trailingIcon, size = 20.dp, tint = fg, mirror = true)
        }
    }
}

enum class StageButtonKind { Primary, Glass, Lime, OnDeep }

/** Text link row (48 dp tall): "Ignorer", "Plus tard", "Choisir dans la galerie". */
@Composable
fun StageTextLink(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().heightIn(min = 48.dp).pressScale(onClick).semantics { role = Role.Button }, contentAlignment = Alignment.Center) {
        Text(text, style = StageLabel.copy(color = BubuColor.StageDeep, fontWeight = FontWeight.Bold), maxLines = 2, textAlign = TextAlign.Center)
    }
}

/** Large selectable row (vehicle choice, method choice): the chosen one turns lime with a tick badge that pops in. */
@Composable
fun StageChoiceRow(
    title: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, sub: String? = null,
    leading: (@Composable BoxScope.() -> Unit)? = null,
) {
    val shape = RoundedCornerShape(22.dp)
    val bg by androidx.compose.animation.animateColorAsState(if (selected) BubuColor.Lime else BubuColor.Tint, bubuMotion().state(), label = "choiceBg")
    val pop by animateFloatAsState(if (selected) 1f else 0f, bubuMotion().pop(), label = "choicePop")
    Row(
        modifier.fillMaxWidth().heightIn(min = 72.dp).clip(shape).background(bg).border(1.dp, if (selected) BubuColor.Lime else BubuColor.Lavender, shape)
            .pressScale(onClick).semantics(mergeDescendants = true) { role = Role.RadioButton; this.selected = selected }.padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        if (leading != null) Box(Modifier.size(56.dp), contentAlignment = Alignment.Center) { leading() }
        Column(Modifier.weight(1f)) {
            Text(title, style = StageLabel.copy(fontWeight = FontWeight.Bold, fontSize = 18.sp, lineHeight = 24.sp), maxLines = 2)
            if (sub != null) Text(sub, style = StageBody.copy(color = if (selected) BubuColor.Ink else BubuColor.TextSecondary, fontSize = 16.sp), maxLines = 3)
        }
        Box(Modifier.size(28.dp).clip(CircleShape).background(if (selected) BubuColor.StageDeep else Color.White).border(1.5.dp, if (selected) BubuColor.StageDeep else BubuColor.Lilac, CircleShape), contentAlignment = Alignment.Center) {
            if (pop > 0.01f) BubuIcon("check", size = 16.dp, tint = BubuColor.OnPrimary, modifier = Modifier.scale(pop))
        }
    }
}

/** Tinted field-like row that opens a bottom sheet (brand, colour, certificate, capacity). Shows [value] or the [placeholder]. */
@Composable
fun StageSelectField(label: String, value: String?, placeholder: String, onClick: () -> Unit, modifier: Modifier = Modifier, error: String? = null, leadingDot: Color? = null) {
    val shape = RoundedCornerShape(18.dp)
    Column(modifier.fillMaxWidth()) {
        Text(label, style = StageLabel.copy(color = BubuColor.TextSecondary, fontWeight = FontWeight.Medium), modifier = Modifier.padding(start = 4.dp, bottom = 6.dp))
        Row(
            Modifier.fillMaxWidth().heightIn(min = StageButtonHeight).clip(shape).background(Color.White).border(if (error != null) 2.dp else 1.dp, if (error != null) BubuColor.Danger else BubuColor.Lavender, shape)
                .pressScale(onClick).semantics { role = Role.DropdownList }.padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (leadingDot != null) ColourDot(leadingDot, 22.dp)
            Text(value ?: placeholder, style = if (value != null) StageBody else StageBodyMuted, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            BubuIcon("chevron_right", size = 22.dp, tint = BubuColor.TextSecondary, modifier = Modifier.rotate(90f))
        }
        if (error != null) Text(error, style = StageBody.copy(color = BubuColor.Danger, fontSize = 14.sp, lineHeight = 20.sp), modifier = Modifier.padding(start = 4.dp, top = 4.dp))
    }
}

@Composable
fun ColourDot(color: Color, size: Dp = 28.dp) {
    Box(Modifier.size(size).clip(CircleShape).background(color).border(1.dp, BubuColor.Hairline, CircleShape))
}

/** Bold white card with lavender edge for grouped rows. */
@Composable
fun StageCard(modifier: Modifier = Modifier, tint: Boolean = true, content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(24.dp)
    Column(modifier.fillMaxWidth().clip(shape).background(if (tint) BubuColor.Tint else Color.White).border(1.dp, BubuColor.Lavender, shape).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp), content = content)
}

/** Round status tick (lime + ink check when done, lavender ring when not). */
@Composable
fun StageTick(done: Boolean, size: Dp = 32.dp) {
    Box(Modifier.size(size).clip(CircleShape).background(if (done) BubuColor.Success else Color.White).border(1.5.dp, if (done) BubuColor.Success else BubuColor.Lilac, CircleShape), contentAlignment = Alignment.Center) {
        if (done) BubuIcon("check", size = size * 0.56f, tint = Color.White)
    }
}

/** Inline notice (warning / info / danger) with a 16 sp message and an optional compact action. */
@Composable
fun StageNotice(text: String, modifier: Modifier = Modifier, danger: Boolean = false, actionText: String? = null, onAction: (() -> Unit)? = null, icon: String = if (danger) "warning" else "info") {
    val shape = RoundedCornerShape(20.dp)
    val tone = if (danger) BubuColor.Danger else BubuColor.Electric
    Column(
        modifier.fillMaxWidth().clip(shape).background(if (danger) BubuColor.DangerSoft else BubuColor.Tint).border(1.dp, if (danger) BubuColor.Danger.copy(alpha = 0.5f) else BubuColor.Lavender, shape).padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            BubuIcon(icon, size = 22.dp, tint = tone)
            Text(text, style = StageBody, modifier = Modifier.weight(1f), maxLines = 5)
        }
        if (actionText != null && onAction != null) Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) { StageButton(actionText, onAction, fill = false, kind = StageButtonKind.Lime) }
    }
}

/**
 * The shared bottom sheet: a scrim over the page and a white sheet that slides up (spring.sheet). Drawn in the page itself (no dialog window) so it is
 * identical in the app and in the snapshot tests; back press closes it. [content] is the sheet body.
 */
@Composable
fun StageSheet(visible: Boolean, onDismiss: () -> Unit, title: String, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val m = bubuMotion()
    androidx.compose.animation.AnimatedVisibility(visible, enter = androidx.compose.animation.fadeIn(m.state()), exit = androidx.compose.animation.fadeOut(m.state())) {
        androidx.activity.compose.BackHandler(onBack = onDismiss)
        Box(Modifier.fillMaxSize().background(BubuColor.Ink.copy(alpha = 0.55f)).clickable(interactionSource = null, indication = null, onClick = onDismiss))
    }
    androidx.compose.animation.AnimatedVisibility(
        visible, modifier, enter = m.sheetEnter(), exit = m.sheetExit(),
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) { StageSheetBody(title, onDismiss, content = content) }
    }
}

/** The sheet body alone (used by [StageSheet] and by the snapshot tests). */
@Composable
fun StageSheetBody(title: String, onDismiss: () -> Unit, modifier: Modifier = Modifier, maxHeight: Dp = 560.dp, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier.fillMaxWidth().heightIn(max = maxHeight).clip(StageSheetTop).background(Color.White).clickable(interactionSource = null, indication = null) {}.navigationBarsPadding().padding(top = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.width(44.dp).height(5.dp).clip(RoundedCornerShape(3.dp)).background(BubuColor.Lilac))
        Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = BubuType.heading.copy(fontSize = 22.sp, lineHeight = 28.sp, color = BubuColor.Ink), modifier = Modifier.weight(1f).padding(vertical = 10.dp).semantics { heading() }, maxLines = 3)
            val close = stringResource(R.string.dp_close)
            Box(Modifier.size(48.dp).pressScale(onDismiss).semantics { contentDescription = close; role = Role.Button }, contentAlignment = Alignment.Center) { BubuIcon("close", size = 22.dp, tint = BubuColor.StageDeep) }
        }
        Column(Modifier.weight(1f, fill = false).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 18.dp), verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
    }
}

/** One option row of a sheet list (certificate type, capacity): label + lime tick when chosen. */
@Composable
fun StageSheetOption(label: String, selected: Boolean, onClick: () -> Unit, leadingDot: Color? = null, sub: String? = null) {
    val shape = RoundedCornerShape(18.dp)
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).clip(shape).background(if (selected) BubuColor.Lime else Color.Transparent)
            .pressScale(onClick).semantics(mergeDescendants = true) { role = Role.RadioButton; this.selected = selected }.padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        if (leadingDot != null) ColourDot(leadingDot)
        Column(Modifier.weight(1f)) {
            Text(label, style = StageLabel.copy(fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium), maxLines = 2)
            if (sub != null) Text(sub, style = StageBodyMuted.copy(fontSize = 14.sp, lineHeight = 20.sp), maxLines = 2)
        }
        if (selected) BubuIcon("check", size = 22.dp, tint = BubuColor.Ink)
    }
}
