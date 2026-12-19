package dz.kherja.app.ui.glass

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dz.kherja.app.ui.glass.motion.BubuEnterItem
import dz.kherja.app.ui.glass.motion.LocalReduceMotion
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

// Night Blue sign-in / first-run anatomy: a dark hero (BubuMark + BUBU wordmark) with a white sheet (radius 36) that springs up and holds the form.

val NBDarkBrush: Brush = Brush.verticalGradient(listOf(Color(0xFFFFFFFF), Color(0xFFF3F1EC)))
val NBPanelLine = Color(0xFFE7E4DF)
val NBBoxBg = Color(0xFFFAF9F7)
val NBBoxLine = Color(0xFFE7E4DF)
val NBBoxActive = Color(0xFFF3F1EC)
val NBErrorOnDark = Color(0xFFC0262D)

/** True when nothing should move (system Reduce Motion, previews, still frames). */
@Composable
fun nbStatic(frame: Long? = null): Boolean = frame != null || LocalReduceMotion.current || LocalInspectionMode.current

/** Progress of the hero film: ring sweep, wordmark slide, sheet spring. */
class NBHeroAnim(val ring: Float, val word: Float, val sheet: Float)

@Composable
fun rememberNBHeroAnim(static: Boolean): NBHeroAnim {
    val ring = remember { Animatable(if (static) 1f else 0f) }
    val word = remember { Animatable(if (static) 1f else 0f) }
    val sheet = remember { Animatable(if (static) 1f else 0f) }
    LaunchedEffect(static) {
        if (static) { ring.snapTo(1f); word.snapTo(1f); sheet.snapTo(1f); return@LaunchedEffect }
        coroutineScope {
            launch { ring.animateTo(1f, tween(800, easing = FastOutSlowInEasing)) }
            launch { delay(260); word.animateTo(1f, tween(520, easing = FastOutSlowInEasing)) }
            launch { delay(120); sheet.animateTo(1f, spring(dampingRatio = 0.8f, stiffness = 200f)) }
        }
    }
    return NBHeroAnim(ring.value, word.value, sheet.value)
}

/** The blue light band that sweeps behind the hero (artboard path, scaled to the width). */
@Composable
fun NBSwoosh(modifier: Modifier = Modifier, bottom: Boolean = false) {
    Canvas(modifier) {
        val k = size.width / 390f
        val p = Path().apply {
            if (!bottom) { moveTo(-20f * k, 250f * k); cubicTo(110f * k, 210f * k, 250f * k, 150f * k, 410f * k, 80f * k); lineTo(410f * k, 130f * k); cubicTo(260f * k, 200f * k, 120f * k, 260f * k, -20f * k, 310f * k) }
            else { moveTo(-20f * k, size.height - 144f * k); cubicTo(120f * k, size.height - 194f * k, 260f * k, size.height - 284f * k, 410f * k, size.height - 374f * k); lineTo(410f * k, size.height - 324f * k); cubicTo(270f * k, size.height - 234f * k, 130f * k, size.height - 154f * k, -20f * k, size.height - 74f * k) }
            close()
        }
        drawPath(p, Brush.linearGradient(listOf(Color(0xFF111416).copy(alpha = 0f), Color(0xFF5F646A).copy(alpha = 0.10f)), Offset(0f, size.height), Offset(size.width, 0f)))
    }
}

/** BubuMark (ring draws in) over the BUBU wordmark: BU in white, BU in blue, italic 800, the two halves slide in from both sides. */
@Composable
fun NBHero(anim: NBHeroAnim, markSize: Dp = 104.dp, wordSize: TextUnit = 44.sp, modifier: Modifier = Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        val tail = ((anim.ring - 0.35f) / 0.65f).coerceIn(0f, 1f)
        // light theme: the white mark sits on a navy glass disc so it stays visible on the white page
        Box(Modifier.size(markSize).bubuShadow(y = 10.dp, blur = 24.dp, shape = CircleShape, color = BubuColor.Navy, alpha = 0.25f).clip(CircleShape)
            .background(Brush.radialGradient(listOf(Color(0xFF2B3137), BubuColor.Navy))), contentAlignment = Alignment.Center) {
            BubuMark(markSize * 0.82f, ring = anim.ring, car = tail, swoosh = tail)
        }
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            val st = BubuType.displayLg.copy(fontSize = wordSize, lineHeight = wordSize, fontWeight = FontWeight.W800, fontStyle = FontStyle.Italic, letterSpacing = (-0.03f * wordSize.value).sp)
            Row(Modifier.graphicsLayer { alpha = anim.word }) {
                Text("BU", color = BubuColor.Navy, style = st.copy(color = BubuColor.Navy), modifier = Modifier.graphicsLayer { translationX = -(1f - anim.word) * 40.dp.toPx() })
                Text("BU", color = BubuColor.Blue, style = st.copy(color = BubuColor.Blue), modifier = Modifier.graphicsLayer { translationX = (1f - anim.word) * 40.dp.toPx() })
            }
        }
    }
}

@Composable
fun NBDarkBackButton(onBack: () -> Unit, description: String?, modifier: Modifier = Modifier) {
    Box(
        modifier.size(48.dp).clip(CircleShape).background(NBPanel).border(1.dp, NBPanelLine, CircleShape).pressScale(onBack)
            .semantics { if (description != null) contentDescription = description },
        contentAlignment = Alignment.Center
    ) { BubuIcon("arrow_back", size = 24.dp, tint = BubuColor.Navy, mirror = true) }
}

/**
 * Dark hero + white sheet page (login, language, consent). [footer] stays pinned under the scrolling [content] inside the sheet.
 * [compact] shrinks the hero for screens that need the room (language chooser, consent).
 */
@Composable
fun NBHeroSheetPage(
    onBack: (() -> Unit)?, backDescription: String?, modifier: Modifier = Modifier, compact: Boolean = false, frame: Long? = null,
    footer: (@Composable ColumnScope.() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit,
) {
    // board "Connexion": violet gradient header (rounded 40 dp bottom) holding the white B and the spaced BUBU word; the form sits on lavender.
    val anim = rememberNBHeroAnim(nbStatic(frame))
    BoardBackground(modifier) {
        Column(Modifier.fillMaxSize()) {
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(bottomStart = 40.dp, bottomEnd = 40.dp))
                    .background(Brush.horizontalGradient(listOf(BubuColor.NavyMid, BubuColor.Navy)))
                    .statusBarsPadding().padding(top = if (compact) 20.dp else 52.dp, bottom = if (compact) 22.dp else 36.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                BubuBLogo(if (compact) 72.dp else 110.dp, Modifier.graphicsLayer { val k = 0.7f + 0.3f * anim.ring; scaleX = k; scaleY = k; alpha = anim.ring.coerceIn(0f, 1f) })
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    Text("BUBU", style = BubuType.label.copy(color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.W600, letterSpacing = 4.8.sp),
                        modifier = Modifier.padding(top = 14.dp).graphicsLayer { alpha = anim.word; translationY = (1f - anim.word) * 16.dp.toPx() })
                }
            }
            Column(
                Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, top = 24.dp, bottom = 8.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp), content = content
            )
            if (footer != null) BubuEnterItem(8, frameMs = frame) {
                Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp), content = footer)
            }
        }
        if (onBack != null) Box(Modifier.align(Alignment.TopStart).statusBarsPadding().padding(start = 16.dp, top = 8.dp)) { BoardBackOrb(onBack, backDescription) }
    }
}

/** Board lavender page with the glass back orb (OTP): content scrolls, footer pinned. */
@Composable
fun NBDarkPage(
    onBack: (() -> Unit)?, backDescription: String?, modifier: Modifier = Modifier,
    footer: (@Composable ColumnScope.() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit,
) = NBLightPage(onBack, backDescription, modifier, footer, content)

/** Light page (registration, profile, permissions, OTP): board lavender ground, glass back orb, scrolling content, pinned footer. */
@Composable
fun NBLightPage(
    onBack: (() -> Unit)?, backDescription: String?, modifier: Modifier = Modifier,
    footer: (@Composable ColumnScope.() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit,
) {
    BoardBackground(modifier) {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            Box(Modifier.padding(start = 16.dp, top = 8.dp).size(48.dp)) { if (onBack != null) BoardBackOrb(onBack, backDescription) }
            Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(14.dp), content = content)
            if (footer != null) BubuEnterItem(8) { Column(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp), content = footer) }
        }
    }
}

/** Four big dark boxes (84 dp); the active one has a blue 2 dp border, a glow ring and a blinking caret. One hidden field drives them. */
@Composable
fun NBDarkCodeBoxes(value: String, onChange: (String) -> Unit, modifier: Modifier = Modifier, length: Int = 4, error: Boolean = false, enabled: Boolean = true, frame: Long? = null) {
    val static = nbStatic(frame)
    val caret = if (static) 1f else {
        val t = rememberInfiniteTransition(label = "caret")
        t.animateFloat(1f, 0f, infiniteRepeatable(tween(530, easing = LinearEasing), RepeatMode.Reverse), label = "caretA").value
    }
    BasicTextField(
        value = value, onValueChange = { onChange(it.filter(Char::isDigit).take(length)) }, enabled = enabled,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword), singleLine = true,
        cursorBrush = SolidColor(Color.Transparent), textStyle = BubuType.title.copy(color = Color.Transparent),
        modifier = modifier.fillMaxWidth(),
        decorationBox = { _ ->
            Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                for (i in 0 until length) {
                    val c = value.getOrNull(i)
                    val active = i == value.length && enabled
                    val shape = RoundedCornerShape(22.dp)
                    // board "Code SMS": white glass boxes (20 dp corners); the active one gets a 2 dp violet edge and lifts 3 dp
                    val sh = RoundedCornerShape(20.dp)
                    Box(
                        Modifier.weight(1f).height(72.dp).graphicsLayer { translationY = if (active && !error) -3.dp.toPx() else 0f }
                            .whiteGlass(sh).then(if (active || error) Modifier.border(2.dp, if (error) NBErrorOnDark else BubuColor.Navy, sh) else Modifier),
                        contentAlignment = Alignment.Center
                    ) {
                        if (c != null) Text(c.toString(), color = BubuColor.TextPrimary, style = BubuType.displayLg.copy(fontSize = 28.sp, fontWeight = FontWeight.W800, color = BubuColor.TextPrimary))
                        else if (active) Box(Modifier.size(width = 2.dp, height = 30.dp).graphicsLayer { alpha = caret }.background(BubuColor.Navy))
                    }
                }
            }
        }
    )
}

// ---------------------------------------------------------------------------- intro art (skyline + vehicle at night)

private fun DrawScope.nbSkyline(k: Float, lit: Float) {
    val b = listOf(floatArrayOf(6f, 90f, 44f), floatArrayOf(56f, 60f, 30f), floatArrayOf(92f, 108f, 40f), floatArrayOf(138f, 40f, 34f), floatArrayOf(178f, 96f, 46f), floatArrayOf(230f, 70f, 36f), floatArrayOf(272f, 112f, 42f), floatArrayOf(320f, 52f, 32f), floatArrayOf(356f, 100f, 40f))
    scale(k, k, pivot = Offset.Zero) {
        drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color(0xFF5F646A).copy(alpha = 0.55f)), 0f, 230f), size = Size(390f, 230f))
        b.forEach { r -> drawRect(Color(0xFF111416), Offset(r[0], r[1]), Size(r[2], 230f - r[1])) }
        b.forEachIndexed { bi, r ->
            var y = r[1] + 10f
            while (y < 218f) {
                var x = r[0] + 6f
                while (x < r[0] + r[2] - 6f) {
                    if (((x * 7f + y * 13f + bi * 5f).toInt() % 5) < 2) {
                        val order = (((x * 3f + y * 11f).toInt()) % 97) / 97f
                        val a = ((lit - order) * 8f).coerceIn(0f, 1f) * 0.9f
                        if (a > 0f) drawRect((if (bi % 2 == 0) Color(0xFFFBE3D9) else Color(0xFFEFECE6)).copy(alpha = a), Offset(x, y), Size(4f, 6f))
                    }
                    x += 10f
                }
                y += 14f
            }
        }
    }
}

/**
 * Intro art: night skyline whose windows light up one by one, a road with scrolling dashes and the BUBU vehicle of the page
 * (0 sedan, 1 delivery scooter, 2 parcel + PIN card). Still when [static] (Reduce Motion, previews, [frame]).
 */
@Composable
fun NBIntroArt(kind: Int, modifier: Modifier = Modifier, frame: Long? = null) {
    val static = nbStatic(frame)
    val lit = remember { Animatable(if (static) 1f else 0f) }
    LaunchedEffect(static) { if (static) lit.snapTo(1f) else lit.animateTo(1f, tween(1400, easing = LinearEasing)) }
    val clock = produceState(initialValue = frame ?: 0L, static) {
        if (static) return@produceState
        val t0 = withFrameMillis { it }
        while (true) withFrameMillis { value = it - t0 }
    }
    val t = clock.value
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    Canvas(modifier) {
        val w = size.width; val h = size.height; val d = density
        val roadTop = h * 0.80f
        drawCircle(BubuColor.BlueSoft.copy(alpha = 0.10f), h * 0.42f, Offset(w * 0.5f, h * 0.55f))
        val k = w / 390f
        translate(0f, roadTop - 230f * k) { nbSkyline(k, lit.value) }
        drawRect(Color(0xFF111416), Offset(0f, roadTop), Size(w, h - roadTop))
        drawRect(BubuColor.Navy.copy(alpha = 0.05f), Offset(0f, roadTop), Size(w, 2f * d))
        val dash = 34f * d; val gap = 26f * d
        val y = roadTop + (h - roadTop) * 0.62f
        var x = (if (kind == 2) 0f else ((t * 0.18f * d) % (dash + gap)) * (if (rtl) 1f else -1f)) - (dash + gap)
        while (x < w + dash) { drawLine(Color.White.copy(alpha = 0.6f), Offset(x, y), Offset(x + dash, y), strokeWidth = 4f * d, cap = StrokeCap.Round); x += dash + gap }
        val flip = if (rtl) -1f else 1f
        val spin = t * 0.5f
        val base = roadTop + (h - roadTop) * 0.34f
        when (kind) {
            0 -> translate(w * 0.5f, base) { scale(flip, 1f, pivot = Offset.Zero) { drawBubuCar(w * 0.52f, spin * flip) } }
            1 -> translate(w * 0.5f, base) { scale(flip, 1f, pivot = Offset.Zero) { drawBubuScooter(w * 0.50f, spin * flip) } }
            else -> {
                translate(w * 0.5f, base) { drawBubuParcel(w * 0.34f) }
                val cw = w * 0.34f; val ch = h * 0.17f
                val cx = w * (if (rtl) 0.62f else 0.10f); val cy = h * 0.14f
                drawRoundRect(NBPanel, Offset(cx, cy), Size(cw, ch), CornerRadius(16f * d))
                drawRoundRect(NBPanelLine, Offset(cx, cy), Size(cw, ch), CornerRadius(16f * d), style = Stroke(1.5f * d))
                for (i in 0 until 4) {
                    val px = cx + cw * (0.2f + i * 0.2f)
                    if (i < 3) drawCircle(BubuColor.BlueSoft, 5f * d, Offset(px, cy + ch / 2f)) else drawCircle(NBBoxLine, 5f * d, Offset(px, cy + ch / 2f), style = Stroke(2f * d))
                }
            }
        }
    }
}
