package dz.kherja.app.ui.glass

import dz.kherja.app.ui.screens.shared.drawSkyline
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.draw.drawBehind
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dz.kherja.app.ui.glass.motion.bubuMotion
import dz.kherja.app.ui.glass.motion.drawTrimmedPath
import dz.kherja.app.ui.glass.motion.rememberRouteDraw

// =====================================================================================================================
// Night Blue ride art + small helpers shared by the ride journey, safety and chat screens (internal to the ride area).
// Everything here is decoration or layout: it never draws a price, a route or a driver that has no data behind it.
// =====================================================================================================================

internal val NBDarkTop = Color(0xFFFFFFFF)
internal val NBDarkBottom = Color(0xFFEEF1F6)
internal val NBPanel = Color(0xFFFFFFFF)
internal val NBPanelBorder = Color(0xFFE3E7EF)
internal val NBPanelHigh = Color(0xFFEEF1F6)
internal val NBMuted = Color(0xFF5B6782)
internal val NBHandle = Color(0xFFE3E7EF)
internal val NBBlue = Color(0xFF1F4FD1)
internal val NBSky = Color(0xFF4DA3FF)
internal val NBTrack = Color(0xFFE3E7EF)
internal val NBPage = Color(0xFFF5F7FA)
internal val NBFieldBorder = Color(0xFFE3E7EF)
internal val NBDanger = Color(0xFFC0262D)

internal fun nbDarkBrush(): Brush = Brush.verticalGradient(listOf(NBDarkTop, NBDarkBottom))

// Light liquid-glass ride palette (white / grey / navy): hero pages, map, muted text, the small blue accent.
internal val NBLightTop = Color.White
internal val NBLightBottom = Color(0xFFEEF1F6)
internal val NBMap = Color(0xFFEEF1F6)
internal val NBMapBlock = Color(0xFFE2E6EE)
internal val NBInkMuted = Color(0xFF5B6782)
internal val NBGrey3 = Color(0xFF9AA3B5)
internal fun nbLightBrush(): Brush = Brush.verticalGradient(listOf(NBLightTop, NBLightBottom))

/** Staggered entrance of a sheet row (prototype `.stag`): fade + 14 dp rise, 70 ms apart. Reduce Motion / snapshots: final frame. */
@Composable
internal fun NBStagger(index: Int, modifier: Modifier = Modifier, content: @Composable () -> Unit) =
    dz.kherja.app.ui.glass.motion.BubuEnterItem(index, modifier, content = content)

/** True when nothing should loop or travel (Reduce Motion, previews, screenshot tests). */
@Composable
internal fun nbStill(): Boolean = bubuMotion().reduced || LocalInspectionMode.current

// ============================================================================ white sheet with a handle
/** White bottom sheet over a map / dark hero: 34 dp top corners, 44 x 5 handle, springs up once when it first appears. */
@Composable
internal fun NBSheet(modifier: Modifier = Modifier, handle: Boolean = true, content: @Composable ColumnScope.() -> Unit) {
    val still = nbStill()
    val rise = remember { Animatable(if (still) 1f else 0f) }
    // prototype sheet: cubic-bezier(.22,1.25,.36,1) 700 ms -> an under-damped spring (small overshoot)
    LaunchedEffect(Unit) { if (!still) rise.animateTo(1f, tween(800, easing = BubuBoardEase.Spring)) }
    val shape = RoundedCornerShape(topStart = 34.dp, topEnd = 34.dp)
    Column(
        modifier.fillMaxWidth()
            .graphicsLayer { translationY = (1f - rise.value) * 360.dp.toPx(); alpha = rise.value.coerceIn(0f, 1f) }
            .glassSheet().padding(top = 14.dp),
    ) {
        if (handle) Box(Modifier.align(Alignment.CenterHorizontally).size(width = 44.dp, height = 5.dp).clip(RoundedCornerShape(3.dp)).background(NBHandle))
        content()
    }
}

// ============================================================================ round icon button (48 dp touch target)
@Composable
internal fun NBRoundButton(
    icon: String, description: String, onClick: () -> Unit, modifier: Modifier = Modifier,
    bg: Color = Color.White, tint: Color = BubuColor.Navy, border: Color? = null, shadow: Boolean = false, size: Dp = 48.dp,
) {
    val shape = CircleShape
    Box(
        modifier.size(size).let { if (shadow) it.bubuShadow(y = 4.dp, blur = 14.dp, shape = shape, color = BubuColor.Navy, alpha = 0.12f) else it }
            .clip(shape).background(bg)
            .let { if (border != null) it.border(1.dp, border, shape) else it }
            .pressScale(onClick).semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) { BubuIcon(icon, size = 24.dp, tint = tint, mirror = icon == "arrow_back" || icon == "chevron_left") }
}

// ============================================================================ a teardrop map pin
/** Pin whose circle is centred on [c]: navy / white teardrop with a dot, like the artboards. */
internal fun DrawScope.nbPin(c: Offset, r: Float, color: Color, dot: Color) {
    val p = Path().apply {
        moveTo(c.x - r, c.y)
        arcTo(Rect(c.x - r, c.y - r, c.x + r, c.y + r), 180f, 180f, false)
        cubicTo(c.x + r, c.y + 0.75f * r, c.x, c.y + 1.75f * r, c.x, c.y + 1.75f * r)
        cubicTo(c.x, c.y + 1.75f * r, c.x - r, c.y + 0.75f * r, c.x - r, c.y)
        close()
    }
    drawPath(p, color)
    drawCircle(dot, r * 0.38f, c)
}

/** 1 → 0 once per [key] with a small bounce (the pin falls onto the map). Still → 0 immediately. */
@Composable
internal fun rememberPinDrop(key: Any?, delayMs: Long = 0L): Float {
    val still = nbStill()
    val a = remember(key) { Animatable(if (still) 0f else 1f) }
    LaunchedEffect(key) { if (!still) { if (delayMs > 0) kotlinx.coroutines.delay(delayMs); a.animateTo(0f, spring(dampingRatio = 0.42f, stiffness = 380f)) } }
    return a.value
}

/** A decorative pin icon (drops in once). */
@Composable
internal fun NBPinIcon(modifier: Modifier = Modifier, size: Dp = 26.dp, color: Color = BubuColor.Navy, dot: Color = Color.White, key: Any? = Unit) {
    val drop = rememberPinDrop(key, dz.kherja.app.ui.glass.motion.BubuMotionTokens.SURFACE_IN_MS * 3L)
    Canvas(modifier.size(size, size * 1.2f)) {
        val r = this.size.width * 0.34f
        nbPin(Offset(this.size.width / 2f, r + 3.dp.toPx() + drop * -26.dp.toPx()), r, color, dot)
    }
}

// ============================================================================ the white car driving in (copied from the splash film)
internal fun DrawScope.nbDrawCarFront(k: Float, glow: Float) {
    scale(k, k, pivot = Offset.Zero) {
        drawOval(Brush.verticalGradient(listOf(NBSky.copy(alpha = 0.30f), Color.Transparent), 139f, 165f), Offset(10f, 139f), Size(340f, 26f))
        drawOval(Color.Black.copy(alpha = 0.35f), Offset(30f, 143f), Size(300f, 14f))
        drawRoundRect(Color(0xFF070B14), Offset(38f, 116f), Size(40f, 36f), CornerRadius(11f)); drawRoundRect(Color(0xFF070B14), Offset(282f, 116f), Size(40f, 36f), CornerRadius(11f))
        val cabin = Path().apply { moveTo(92f, 80f); lineTo(112f, 40f); quadraticBezierTo(116f, 33f, 125f, 33f); lineTo(235f, 33f); quadraticBezierTo(244f, 33f, 248f, 40f); lineTo(268f, 80f); close() }
        drawPath(cabin, Color(0xFFF4F7FC))
        val glass = Path().apply { moveTo(104f, 78f); lineTo(120f, 44f); quadraticBezierTo(122f, 41f, 127f, 41f); lineTo(233f, 41f); quadraticBezierTo(238f, 41f, 240f, 44f); lineTo(256f, 78f); close() }
        drawPath(glass, Brush.verticalGradient(listOf(Color(0xFF1B2A4A), Color(0xFF0B1426)), 41f, 78f))
        val body = Path().apply { moveTo(30f, 118f); cubicTo(30f, 96f, 40f, 83f, 64f, 78f); lineTo(296f, 78f); cubicTo(320f, 83f, 330f, 96f, 330f, 118f); lineTo(330f, 132f); quadraticBezierTo(330f, 138f, 324f, 138f); lineTo(36f, 138f); quadraticBezierTo(30f, 138f, 30f, 132f); close() }
        drawPath(body, Brush.verticalGradient(listOf(Color.White, Color(0xFFEEF2F8), Color(0xFFC9D2E2)), 78f, 138f))
        val hood = Path().apply { moveTo(62f, 78f); lineTo(92f, 63f); lineTo(268f, 63f); lineTo(298f, 78f) }
        drawPath(hood, Color(0xFFD2DAE8), style = Stroke(2f))
        fun light() {
            val p = Path().apply { moveTo(42f, 96f); quadraticBezierTo(74f, 86f, 118f, 95f); lineTo(113f, 109f); quadraticBezierTo(74f, 104f, 44f, 108f); close() }
            drawPath(p, Color.White); drawPath(p, Color(0xFFBCC7DB), style = Stroke(1.5f))
            val q = Path().apply { moveTo(52f, 98f); quadraticBezierTo(78f, 92f, 106f, 98f); lineTo(104f, 103f); quadraticBezierTo(78f, 100f, 53f, 103f); close() }
            drawPath(q, Color(0xFFCFE6FF))
        }
        light(); withTransform({ translate(360f, 0f); scale(-1f, 1f, pivot = Offset.Zero) }) { light() }
        if (glow > 0f) {
            val r = 30f * glow
            listOf(82f, 278f).forEach { cx -> drawCircle(Brush.radialGradient(listOf(Color.White.copy(alpha = 0.95f), Color(0xFF9CCBFF).copy(alpha = 0.55f), NBSky.copy(alpha = 0f)), Offset(cx, 101f), r), r, Offset(cx, 101f)) }
        }
        drawRoundRect(Color(0xFF0F172A), Offset(128f, 100f), Size(104f, 24f), CornerRadius(9f))
        drawCircle(Color(0xFFD5DCE9), 8f, Offset(180f, 94f)); drawCircle(Color(0xFF9AA6BD), 8f, Offset(180f, 94f), style = Stroke(1.5f))
        drawRoundRect(Color.White, Offset(148f, 125f), Size(64f, 15f), CornerRadius(2.5f)); drawRoundRect(Color(0xFF9AA6BD), Offset(148f, 125f), Size(64f, 15f), CornerRadius(2.5f), style = Stroke(1.2f))
    }
}

/** The car drives in from the left over ~1.1 s, then its headlights flare. Still → parked with lights on. */
@Composable
internal fun NBArrivingCar(modifier: Modifier = Modifier, key: Any? = Unit) {
    Box(modifier.fillMaxWidth().aspectRatio(240f / 130f).whiteGlass(RoundedCornerShape(34.dp)).vehicleWell(RoundedCornerShape(34.dp)), contentAlignment = Alignment.BottomCenter) {
        BoardArrivingVehicle(BoardVehicle.Car, Modifier.fillMaxWidth(0.8f).padding(bottom = 10.dp), key)
    }
}

// ============================================================================ radar (search screen)
private fun DrawScope.nbCar(c: Offset, angle: Float, s: Float) {
    rotate(angle, c) {
        val w = 22.dp.toPx() * s; val h = 48.dp.toPx() * s
        drawRoundRect(BubuColor.Navy, Offset(c.x - w / 2f, c.y - h / 2f), Size(w, h), CornerRadius(9.dp.toPx() * s))
        val gp = Path().apply {
            moveTo(c.x - w * 0.32f, c.y - h * 0.16f); lineTo(c.x + w * 0.32f, c.y - h * 0.16f)
            lineTo(c.x + w * 0.27f, c.y + h * 0.10f); lineTo(c.x - w * 0.27f, c.y + h * 0.10f); close()
        }
        drawPath(gp, Color(0xFFDCE4F5))
    }
}

/** Light radar: rings pulse out of the user dot and four cars converge on it. Still → rings and cars drawn at rest. */
@Composable
internal fun NBRadar(modifier: Modifier = Modifier, active: Boolean = true) {
    BoardRadar(modifier, active = active)
}

/** An indeterminate "searching" bar: a blue segment slides along a light track. Still → a calm static segment. */
@Composable
internal fun NBSearchBar(modifier: Modifier = Modifier) {
    val still = nbStill()
    val p = if (still) 0.2f else {
        val t = rememberInfiniteTransition(label = "nbBar")
        val v by t.animateFloat(0f, 1f, infiniteRepeatable(tween(1500, easing = FastOutSlowInEasing), RepeatMode.Restart), label = "bar"); v
    }
    Canvas(modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(NBTrack)) {
        val seg = size.width * 0.38f
        val x = -seg + (size.width + seg) * p
        drawRoundRect(NBBlue, Offset(x.coerceAtLeast(0f), 0f), Size((x + seg).coerceAtMost(size.width) - x.coerceAtLeast(0f), size.height), CornerRadius(size.height / 2f))
    }
}

// ============================================================================ dark map for the trip in progress
/** Dark schematic map: street grid, glowing blue route that draws itself, white car at [progress] along it, white destination pin. */
@Composable
internal fun NBDarkMap(modifier: Modifier = Modifier, progress: Float = 0f) {
    Box(modifier) {
        BoardMap(Modifier.fillMaxSize(), route = BOARD_ROUTE_TRIP)
        val path = remember { androidx.compose.ui.graphics.vector.PathParser().parsePathString(BOARD_ROUTE_TRIP).toPath() }
        Canvas(Modifier.fillMaxSize()) {
            val k = maxOf(size.width / 390f, size.height / 844f)
            val ox = (size.width - 390f * k) / 2f; val oy = boardMapOffsetY(size.width, size.height, path)
            val m = PathMeasure().apply { setPath(path, false) }
            val pos = m.getPosition(m.length * progress.coerceIn(0f, 1f))
            val c = Offset(ox + pos.x * k, oy + pos.y * k)
            drawCircle(Color.White, 12.dp.toPx(), c); drawCircle(BubuColor.Navy, 8.dp.toPx(), c)
        }
    }
}

// ============================================================================ numbers and stars
/** Counts 0 → [target] once (money roll on the completed screen). Still → the target at once. */
@Composable
internal fun rememberCountUp(target: Double, key: Any? = Unit): Double {
    val still = nbStill()
    val a = remember(key) { Animatable(if (still) target.toFloat() else 0f) }
    LaunchedEffect(key, target) { if (!still) a.animateTo(target.toFloat(), tween(900, easing = FastOutSlowInEasing)) else a.snapTo(target.toFloat()) }
    return a.value.toDouble()
}

/** Five stars that pop in one after the other. [filledUpTo] stars are gold, the rest are grey outlines. */
@Composable
internal fun NBPopStars(filledUpTo: Int, size: Dp, onPick: ((Int) -> Unit)?, description: @Composable (Int) -> String, modifier: Modifier = Modifier) {
    val still = nbStill()
    Row(modifier, horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        for (i in 1..5) {
            val pop = remember { Animatable(if (still) 1f else 0f) }
            LaunchedEffect(Unit) { if (!still) { kotlinx.coroutines.delay(350L + i * 90L); pop.animateTo(1f, spring(dampingRatio = 0.4f, stiffness = Spring.StiffnessLow)) } }
            val on = i <= filledUpTo
            val desc = description(i)
            val lit = remember { Animatable(if (on) 1f else 0f) }
            LaunchedEffect(on) { if (still) lit.snapTo(if (on) 1f else 0f) else { kotlinx.coroutines.delay(60L * (i - 1)); lit.animateTo(if (on) 1f else 0f, spring(dampingRatio = 0.5f, stiffness = 500f)) } }
            Box(
                Modifier.size(maxOf(size, 48.dp)).graphicsLayer { scaleX = pop.value; scaleY = pop.value; alpha = pop.value.coerceIn(0f, 1f) }
                    .let { m -> if (onPick != null) m.pressScale({ onPick(i) }) else m }.semantics { contentDescription = desc },
                contentAlignment = Alignment.Center,
            ) {
                val l = lit.value.coerceIn(0f, 1f)
                Box(
                    Modifier.size(size + 10.dp).graphicsLayer { val k = 1f + 0.08f * lit.value; scaleX = k; scaleY = k }
                        .clip(CircleShape).background(androidx.compose.ui.graphics.lerp(NBPage, BubuColor.Navy, l)).border(1.dp, NBHandle.copy(alpha = 1f - l), CircleShape),
                    contentAlignment = Alignment.Center,
                ) { BubuIcon("star", size = size * 0.55f, filled = true, tint = androidx.compose.ui.graphics.lerp(NBGrey3, Color.White, l)) }
            }
        }
    }
}

/** Dotted route used by the arriving sheet: navy pin (drops in), dotted line (draws itself), blue dot. Give it fillMaxHeight(). */
@Composable
internal fun NBRouteGlyph(modifier: Modifier = Modifier, key: Any? = Unit) {
    val draw = rememberRouteDraw(key)
    val drop = rememberPinDrop(key)
    Canvas(modifier.width(26.dp)) {
        val cx = size.width / 2f
        val r = 9.dp.toPx()
        nbPin(Offset(cx, r + 6.dp.toPx() + drop * -20.dp.toPx()), r, BubuColor.Navy, Color.White)
        val y0 = 38.dp.toPx(); val y1 = size.height - 34.dp.toPx()
        val dash = Path().apply { moveTo(cx, y0); lineTo(cx, y1.coerceAtLeast(y0 + 1f)) }
        drawTrimmedPath(dash, draw, NBGrey3, 2.dp.toPx())
        drawCircle(NBBlue, 8.dp.toPx(), Offset(cx, size.height - 20.dp.toPx()))
    }
}

/** Round initials avatar: blue gradient (driver, with a white ring) or solid navy (offers). */
@Composable
internal fun NBAvatar(name: String, size: Dp, modifier: Modifier = Modifier, gradient: Boolean = true, ring: Boolean = false) {
    val initials = name.trim().split(" ").filter { it.isNotEmpty() }.take(2).joinToString("") { it.first().uppercase() }.ifEmpty { "B" }
    val fill = if (gradient) Brush.linearGradient(listOf(BubuColor.BlueSoft, BubuColor.Navy)) else Brush.linearGradient(listOf(BubuColor.Navy, BubuColor.Navy))
    Box(
        modifier.size(size).clip(CircleShape).background(fill).let { if (ring) it.border(3.dp, Color.White, CircleShape) else it },
        contentAlignment = Alignment.Center,
    ) { Text(initials, style = BubuType.heading.copy(color = Color.White, fontSize = (size.value * 0.36f).sp, fontWeight = androidx.compose.ui.text.font.FontWeight.ExtraBold), maxLines = 1) }
}

/** Light grey pill "x  Cancel": the quiet destructive action of the artboards (red cross, label in [textColor]). */
@Composable
internal fun NBCancelPill(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, textColor: Color = NBDanger, bg: Color = NBPage, enabled: Boolean = true) {
    Row(
        modifier.fillMaxWidth().heightIn(min = 56.dp).clip(RoundedCornerShape(28.dp)).background(bg)
            .pressScale({ if (enabled) onClick() }).semantics { contentDescription = text }.padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
    ) {
        BubuIcon("close", size = 20.dp, tint = NBDanger)
        Text(text, style = BubuType.bodyLg.copy(color = textColor, fontSize = 16.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold), maxLines = 2, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
    }
}

/** Fills a round tinted tile with an icon (list rows, results). */
@Composable
internal fun NBTile(icon: String, bg: Color, tint: Color, modifier: Modifier = Modifier, size: Dp = 44.dp, round: Boolean = true, iconSize: Dp = 22.dp) {
    Box(modifier.size(size).clip(if (round) CircleShape else RoundedCornerShape(14.dp)).background(bg), contentAlignment = Alignment.Center) { BubuIcon(icon, size = iconSize, tint = tint) }
}

// ============================================================================ light map for the ride request
/** Light schematic map: tilted street grid, white-cased blue route that draws itself, start dot, navy pin that drops. Decoration only. */
@Composable
internal fun NBLightMap(modifier: Modifier = Modifier, showRoute: Boolean = true) {
    BoardMap(modifier, route = if (showRoute) BOARD_ROUTE else null)
}

// ============================================================================ dark chat (Ai.dc)
/** Dark chat page: the navy gradient with the faint blue swoosh climbing from the bottom-left. */
@Composable
internal fun NBChatBackdrop(modifier: Modifier = Modifier, content: @Composable androidx.compose.foundation.layout.BoxScope.() -> Unit) =
    BoardBackground(modifier, content)

/** Header of the chat: round back, the BUBU mark, "BUBU AI" and a status line (green when online). */
@Composable
internal fun NBChatHeader(title: String, status: String, online: Boolean, backDescription: String, onBack: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        // board "BUBU AI": back orb, violet AI orb, title + "● online" in dark lime-green
        modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 16.dp).padding(top = 8.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(10.dp),
    ) {
        BoardBackOrb(onBack, backDescription)
        BubuOrb("auto_awesome", 40.dp, active = true)
        Column(Modifier.weight(1f)) {
            Text(title, style = BubuType.label.copy(color = BubuColor.TextPrimary, fontSize = 15.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold), maxLines = 1)
            Text((if (online) "● " else "") + status, style = BubuType.labelMd.copy(color = if (online) Color(0xFF4D7C0F) else BubuColor.Warning, fontSize = 12.sp), maxLines = 1)
        }
    }
}

/** A chat bubble: glass-dark for BUBU (tail at the start corner), BUBU blue for you (tail at the end corner). */
@Composable
internal fun NBChatBubble(text: String, fromUser: Boolean, modifier: Modifier = Modifier) {
    val shape = if (fromUser) RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomEnd = 6.dp, bottomStart = 20.dp)
    else RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomEnd = 20.dp, bottomStart = 6.dp)
    // message slides in from its own side and fades up once (spring); still -> in place
    val still = nbStill()
    val inP = remember { Animatable(if (still) 1f else 0f) }
    LaunchedEffect(Unit) { if (!still) inP.animateTo(1f, spring(dampingRatio = 0.78f, stiffness = 320f)) }
    val rtl = androidx.compose.ui.platform.LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl
    Box(
        modifier.graphicsLayer {
            val side = (if (fromUser) 1f else -1f) * (if (rtl) -1f else 1f)
            translationX = (1f - inP.value) * 24.dp.toPx() * side; translationY = (1f - inP.value) * 10.dp.toPx(); alpha = inP.value.coerceIn(0f, 1f)
        }.widthIn(max = 310.dp).then(if (fromUser) Modifier.violetGlass(shape) else Modifier.whiteGlass(shape))
            .padding(12.dp),
    ) { Text(text, style = BubuType.bodyLg.copy(color = if (fromUser) Color.White else BubuColor.TextPrimary, fontSize = 15.sp, lineHeight = 22.sp)) }
}

/** The three typing dots in a BUBU bubble. They pulse in turn unless motion is reduced or [animate] is false. */
@Composable
internal fun NBTypingBubble(description: String, modifier: Modifier = Modifier, animate: Boolean = true) {
    val still = nbStill() || !animate
    val shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp, bottomEnd = 22.dp, bottomStart = 6.dp)
    val t = rememberInfiniteTransition(label = "nbTyping")
    val phase = if (still) 0f else { val v by t.animateFloat(0f, 3f, infiniteRepeatable(tween(1200, easing = LinearEasing), RepeatMode.Restart), label = "ph"); v }
    Row(
        modifier.whiteGlass(shape).padding(horizontal = 18.dp, vertical = 16.dp).semantics { contentDescription = description },
        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        val base = listOf(Color(0xFF8FA0C0), Color(0xFF6B7C9E), Color(0xFF4B5C80))
        for (i in 0..2) {
            val on = !still && phase.toInt() == i
            Box(Modifier.size(9.dp).clip(CircleShape).background(if (on) BubuColor.Navy else base[i]))
        }
    }
}

/** Suggestion chip with the blue edge (48 dp high at least). */
@Composable
internal fun NBChatChip(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, accent: Boolean = true) {
    val shape = RoundedCornerShape(21.dp)
    Box(
        modifier.heightIn(min = 48.dp).clip(shape).background(if (accent) NBPage else NBPanel)
            .border(if (accent) 1.5.dp else 1.dp, if (accent) BubuColor.Navy else NBPanelBorder, shape).pressScale(onClick).padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, style = BubuType.label.copy(color = if (accent) BubuColor.Navy else NBMuted, fontSize = 14.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold), maxLines = 2) }
}

/** The pill input of the chat: text field, optional round mic, round blue send button. */
@Composable
internal fun NBChatInput(
    value: String, onChange: (String) -> Unit, placeholder: String, sendDescription: String, onSend: () -> Unit,
    modifier: Modifier = Modifier, enabled: Boolean = true, canSend: Boolean = true, maxLines: Int = 4,
    onMic: (() -> Unit)? = null, micDescription: String? = null,
) {
    val shape = RoundedCornerShape(28.dp)
    Row(
        modifier.fillMaxWidth().heightIn(min = 56.dp).whiteGlass(shape).padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(10.dp),
    ) {
        Box(Modifier.weight(1f).heightIn(min = 48.dp), contentAlignment = Alignment.CenterStart) {
            if (value.isEmpty()) Text(placeholder, style = BubuType.bodyLg.copy(color = NBMuted.copy(alpha = 0.8f)), maxLines = 1)
            androidx.compose.foundation.text.BasicTextField(
                value = value, onValueChange = onChange, enabled = enabled, maxLines = maxLines,
                textStyle = BubuType.bodyLg.copy(color = BubuColor.TextPrimary), cursorBrush = androidx.compose.ui.graphics.SolidColor(BubuColor.Navy), modifier = Modifier.fillMaxWidth(),
            )
        }
        if (onMic != null && micDescription != null) NBRoundButton("mic", micDescription, onMic, bg = NBPanelHigh, tint = BubuColor.Navy)
        Box(Modifier.graphicsLayer { alpha = if (canSend) 1f else 0.45f }) {
            GlassIconButton("arrow_upward", { if (canSend) onSend() }, size = 40.dp, active = true, contentDescription = sendDescription)
        }
    }
}
