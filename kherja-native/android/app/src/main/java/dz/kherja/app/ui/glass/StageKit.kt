package dz.kherja.app.ui.glass

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// =====================================================================================================================
// "Purple stage" kit: the small pieces every stage screen shares (logo lockup, eyebrow, two-tone display title, glass
// circle on a deep stage, the lime ride-code card, the from → to card). Pure presentation: every value is passed in.
// =====================================================================================================================

/** Stage logo lockup (`.logo`): lime 30 dp rounded square with a deep "B", then the "bubu" wordmark. */
@Composable
fun StageLogo(modifier: Modifier = Modifier, onDark: Boolean = false) {
    Row(modifier.semantics(mergeDescendants = true) { contentDescription = "BUBU" }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.size(30.dp).clip(RoundedCornerShape(10.dp)).background(BubuColor.Lime), contentAlignment = Alignment.Center) {
            BubuBLogo(17.dp, color = BubuColor.StageDeep)
        }
        Text("bubu", style = BubuType.heading.copy(fontSize = 21.sp, lineHeight = 22.sp, letterSpacing = (-0.6).sp, color = if (onDark) Color.White else BubuColor.StageDeep), maxLines = 1)
    }
}

/** Stage eyebrow: Space Mono, uppercase, electric (or lilac on a deep stage). */
@Composable
fun StageEyebrow(text: String, modifier: Modifier = Modifier, onDark: Boolean = false, color: Color? = null) {
    Text(eyebrowText(text), style = BubuType.eyebrow.copy(color = color ?: if (onDark) BubuColor.Lilac else BubuColor.Electric), modifier = modifier, maxLines = 2, overflow = TextOverflow.Ellipsis)
}

/**
 * Two-tone display title (`.display`): [first] in white (on a stage) or ink, [second] in lilac (on a stage) or electric.
 * [size] 40-44 sp. A null [second] shows one line only.
 */
@Composable
fun StageDisplay(first: String, second: String?, modifier: Modifier = Modifier, onDark: Boolean = true, size: Int = 42) {
    val base = BubuType.displayLg.copy(fontSize = size.sp, lineHeight = (size * 1.02f).sp)
    Column(modifier.semantics(mergeDescendants = true) { heading() }) {
        Text(first, style = base.copy(color = if (onDark) Color.White else BubuColor.Ink))
        if (second != null) Text(second, style = base.copy(color = if (onDark) BubuColor.Lilac else BubuColor.Electric))
    }
}

/** Glass circle on a deep stage (`.circ.gl`): white 18 %, white 22 % edge, white glyph; 48 dp touch target. */
@Composable
fun StageGlassCircle(icon: String, onClick: () -> Unit, description: String?, modifier: Modifier = Modifier, mirror: Boolean = false) {
    Box(modifier.size(48.dp).pressScale(onClick).semantics { if (description != null) contentDescription = description }, contentAlignment = Alignment.Center) {
        Box(Modifier.size(42.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.18f)).border(1.dp, Color.White.copy(alpha = 0.22f), CircleShape), contentAlignment = Alignment.Center) {
            BubuIcon(icon, size = 20.dp, tint = Color.White, mirror = mirror)
        }
    }
}

/** The lime ride-code card (`CODE DE COURSE … 4827`): ink text on lime, the code large with wide tabular spacing. Only for a REAL code. */
@Composable
fun StageCodeCard(title: String, hint: String, code: String, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(BubuColor.Lime).padding(horizontal = 18.dp, vertical = 14.dp)
            .semantics(mergeDescendants = true) { contentDescription = "$title. $hint. " + code.toList().joinToString(" ") },
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f)) {
            StageEyebrow(title, color = BubuColor.Ink)
            Text(hint, style = BubuType.caption.copy(color = BubuColor.Ink), maxLines = 2)
        }
        Text(code, style = BubuType.displayLg.copy(fontSize = 34.sp, lineHeight = 36.sp, letterSpacing = 4.sp, color = BubuColor.Ink, fontFeatureSettings = "tnum"), maxLines = 1)
    }
}

/**
 * From → to card on a deep stage: white-ringed dot for the start, lime dot for the end, a lilac link between. [end] may carry the
 * real fare (" · 450 DA"); nothing here is sample data.
 */
@Composable
fun StageRouteCard(start: String, end: String, modifier: Modifier = Modifier) {
    // Lives on the white trip sheet now, so it reads in ink on a warm surface. It used to be white
    // text at 12 % white — correct on the old dark stage, invisible the moment the sheet turned white.
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(BubuColor.SurfaceContainer).border(1.dp, BubuColor.OutlineVariant, RoundedCornerShape(22.dp))
            .padding(horizontal = 18.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.size(10.dp).clip(CircleShape).background(Color.White).border(3.dp, BubuColor.Ink, CircleShape))
            Text(start, style = BubuType.label.copy(color = BubuColor.Ink, fontWeight = FontWeight.Bold), maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        Box(Modifier.padding(start = 4.dp).width(2.dp).height(10.dp).background(BubuColor.Outline.copy(alpha = 0.5f)))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.size(10.dp).clip(CircleShape).background(BubuColor.Success))
            Text(end, style = BubuType.label.copy(color = BubuColor.Ink, fontWeight = FontWeight.Bold), maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** A number that slides up when it changes (stage motion 8: the arriving minutes). Reduce Motion → 150 ms crossfade. */
@Composable
fun StageRollingText(value: Int, text: String, style: androidx.compose.ui.text.TextStyle, modifier: Modifier = Modifier) {
    AnimatedContent(value, modifier, transitionSpec = dz.kherja.app.ui.glass.motion.bubuMotion().odometerTransform(), label = "roll") { _ ->
        Text(text, style = style, maxLines = 1)
    }
}

/** Stage white card (`.card` on a stage): white, 24 dp, ink text. */
@Composable
fun StageWhiteCard(modifier: Modifier = Modifier, padding: Dp = 16.dp, content: @Composable () -> Unit) {
    Box(modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Color.White).padding(padding)) { content() }
}

/** Minimum touch row helper for text links on a stage ("Annuler", "Plus tard"). */
@Composable
fun StageLink(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, onDark: Boolean = false) {
    Box(modifier.heightIn(min = 48.dp).pressScale(onClick).padding(horizontal = 12.dp), contentAlignment = Alignment.Center) {
        Text(text, style = BubuType.button.copy(fontSize = 15.sp, color = if (onDark) Color.White else BubuColor.StageDeep), maxLines = 2)
    }
}
