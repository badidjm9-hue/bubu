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

// Stage palette under the old names (the ride / safety / chat screens read these).
internal val NBDarkTop = Color(0xFFFFFFFF)
internal val NBDarkBottom = Color(0xFFFAF9F7)
internal val NBPanel = Color(0xFFFFFFFF)
internal val NBPanelBorder = Color(0xFFF3F1EC)
internal val NBPanelHigh = Color(0xFFF3F1EC)
internal val NBMuted = Color(0xFF5F646A)
internal val NBHandle = Color(0xFFF3F1EC)
internal val NBBlue = Color(0xFF111416)
internal val NBSky = Color(0xFFA8AEB4)
internal val NBTrack = Color(0xFFF3F1EC)
internal val NBPage = Color(0xFFFAF9F7)
internal val NBFieldBorder = Color(0xFFF3F1EC)
internal val NBDanger = Color(0xFFC0262D)

internal fun nbDarkBrush(): Brush = Brush.verticalGradient(listOf(NBDarkTop, NBDarkBottom))

// Light liquid-glass ride palette (white / grey / navy): hero pages, map, muted text, the small blue accent.
internal val NBLightTop = Color.White
internal val NBLightBottom = Color(0xFFFAF9F7)
internal val NBMap = Color(0xFFF3F1EC)
internal val NBMapBlock = Color(0xFFE7E4DF)
internal val NBInkMuted = Color(0xFF5F646A)
internal val NBGrey3 = Color(0xFFA8AEB4)
internal fun nbLightBrush(): Brush = Brush.verticalGradient(listOf(NBLightTop, NBLightBottom))

/** Staggered entrance of a sheet row (prototype `.stag`): fade + 14 dp rise, 70 ms apart. Reduce Motion / snapshots: final frame. */
@Composable
internal fun NBStagger(index: Int, modifier: Modifier = Modifier, content: @Composable () -> Unit) =
    dz.kherja.app.ui.glass.motion.BubuEnterItem(index, modifier, content = content)

/** True when nothing should loop or travel (Reduce Motion, previews, screenshot tests). */
@Composable
internal fun nbStill(): Boolean = bubuMotion().reduced || LocalInspectionMode.current

// ============================================================================ white sheet with a handle
/** Stage white sheet over a map / stage: 32 dp top corners, 42 x 5 lavender handle, slides up once with spring.sheet. */
@Composable
internal fun NBSheet(modifier: Modifier = Modifier, handle: Boolean = true, content: @Composable ColumnScope.() -> Unit) {
    val still = nbStill()
    val rise = remember { Animatable(if (still) 1f else 0f) }
    LaunchedEffect(Unit) { if (!still) rise.animateTo(1f, dz.kherja.app.ui.glass.motion.StageMotion.sheet()) }
    Column(
        modifier.fillMaxWidth()
            .graphicsLayer { translationY = (1f - rise.value) * 360.dp.toPx(); alpha = rise.value.coerceIn(0f, 1f) }
            .glassSheet().padding(top = 10.dp),
    ) {
        if (handle) StageHandle(Modifier.align(Alignment.CenterHorizontally))
        content()
    }
}

// ============================================================================ round icon button (48 dp touch target)
@Composable
internal fun NBRoundButton(
    icon: String, description: String, onClick: () -> Unit, modifier: Modifier = Modifier,
    bg: Color = Color.White, tint: Color = BubuColor.StageDeep, border: Color? = null, shadow: Boolean = false, size: Dp = 48.dp,
) {
    val shape = CircleShape
    Box(
        modifier.size(size).let { if (shadow) it.bubuShadow(y = 12.dp, blur = 26.dp, shape = shape, color = BubuColor.StageDeep, alpha = 0.22f) else it }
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
internal fun NBPinIcon(modifier: Modifier = Modifier, size: Dp = 26.dp, color: Color = BubuColor.StageDeep, dot: Color = BubuColor.Lime, key: Any? = Unit) {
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
        drawRoundRect(Color(0xFF06080A), Offset(38f, 116f), Size(40f, 36f), CornerRadius(11f)); drawRoundRect(Color(0xFF06080A), Offset(282f, 116f), Size(40f, 36f), CornerRadius(11f))
        val cabin = Path().apply { moveTo(92f, 80f); lineTo(112f, 40f); quadraticBezierTo(116f, 33f, 125f, 33f); lineTo(235f, 33f); quadraticBezierTo(244f, 33f, 248f, 40f); lineTo(268f, 80f); close() }
        drawPath(cabin, Color(0xFFFAF9F7))
        val glass = Path().apply { moveTo(104f, 78f); lineTo(120f, 44f); quadraticBezierTo(122f, 41f, 127f, 41f); lineTo(233f, 41f); quadraticBezierTo(238f, 41f, 240f, 44f); lineTo(256f, 78f); close() }
        drawPath(glass, Brush.verticalGradient(listOf(Color(0xFF2B3137), Color(0xFF111416)), 41f, 78f))
        val body = Path().apply { moveTo(30f, 118f); cubicTo(30f, 96f, 40f, 83f, 64f, 78f); lineTo(296f, 78f); cubicTo(320f, 83f, 330f, 96f, 330f, 118f); lineTo(330f, 132f); quadraticBezierTo(330f, 138f, 324f, 138f); lineTo(36f, 138f); quadraticBezierTo(30f, 138f, 30f, 132f); close() }
        drawPath(body, Brush.verticalGradient(listOf(Color.White, Color(0xFFF3F1EC), Color(0xFFE7E4DF)), 78f, 138f))
        val hood = Path().apply { moveTo(62f, 78f); lineTo(92f, 63f); lineTo(268f, 63f); lineTo(298f, 78f) }
        drawPath(hood, Color(0xFFE7E4DF), style = Stroke(2f))
        fun light() {
            val p = Path().apply { moveTo(42f, 96f); quadraticBezierTo(74f, 86f, 118f, 95f); lineTo(113f, 109f); quadraticBezierTo(74f, 104f, 44f, 108f); close() }
            drawPath(p, Color.White); drawPath(p, Color(0xFFA8AEB4), style = Stroke(1.5f))
            val q = Path().apply { moveTo(52f, 98f); quadraticBezierTo(78f, 92f, 106f, 98f); lineTo(104f, 103f); quadraticBezierTo(78f, 100f, 53f, 103f); close() }
            drawPath(q, Color(0xFFE7E4DF))
        }
        light(); withTransform({ translate(360f, 0f); scale(-1f, 1f, pivot = Offset.Zero) }) { light() }
        if (glow > 0f) {
            val r = 30f * glow
            listOf(82f, 278f).forEach { cx -> drawCircle(Brush.radialGradient(listOf(Color.White.copy(alpha = 0.95f), Color(0xFFEFECE6).copy(alpha = 0.55f), NBSky.copy(alpha = 0f)), Offset(cx, 101f), r), r, Offset(cx, 101f)) }
        }
        drawRoundRect(Color(0xFF111416), Offset(128f, 100f), Size(104f, 24f), CornerRadius(9f))
        drawCircle(Color(0xFFE7E4DF), 8f, Offset(180f, 94f)); drawCircle(Color(0xFFA8AEB4), 8f, Offset(180f, 94f), style = Stroke(1.5f))
        drawRoundRect(Color.White, Offset(148f, 125f), Size(64f, 15f), CornerRadius(2.5f)); drawRoundRect(Color(0xFFA8AEB4), Offset(148f, 125f), Size(64f, 15f), CornerRadius(2.5f), style = Stroke(1.2f))
    }
}

/** The car drives in from the left over ~1.1 s, then its headlights flare. Still → parked with lights on. */
@Composable
internal fun NBArrivingCar(modifier: Modifier = Modifier, key: Any? = Unit) {
    Box(modifier.fillMaxWidth().aspectRatio(240f / 130f).vehicleWell(RoundedCornerShape(24.dp)), contentAlignment = Alignment.Center) {
        BoardArrivingVehicle(BoardVehicle.Car, Modifier.fillMaxWidth(0.7f), key)
    }
}

// ============================================================================ radar (search screen)
private fun DrawScope.nbCar(c: Offset, angle: Float, s: Float) {
    rotate(angle, c) {
        val w = 22.dp.toPx() * s; val h = 48.dp.toPx() * s
        drawRoundRect(BubuColor.StageDeep, Offset(c.x - w / 2f, c.y - h / 2f), Size(w, h), CornerRadius(9.dp.toPx() * s))
        val gp = Path().apply {
            moveTo(c.x - w * 0.32f, c.y - h * 0.16f); lineTo(c.x + w * 0.32f, c.y - h * 0.16f)
            lineTo(c.x + w * 0.27f, c.y + h * 0.10f); lineTo(c.x - w * 0.27f, c.y + h * 0.10f); close()
        }
        drawPath(gp, BubuColor.Lilac)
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
            drawCarTop(c, 30.dp.toPx(), lime = true)
        }
    }
}

// ============================================================================ numbers and stars
/** Counts 0 → [target] once (money roll on the completed screen). Still → the target at once. */
@Composable
internal fun rememberCountUp(target: Double, key: Any? = Unit): Double {
    val still = nbStill()
    val a = remember(key) { Animatable(if (still) target.toFloat() else 0f) }
    LaunchedEffect(key, target) { if (!still) a.animateTo(target.toFloat(), tween(dz.kherja.app.ui.glass.motion.StageMotion.LONG_MS, easing = dz.kherja.app.ui.glass.motion.StageMotion.EaseStage)) else a.snapTo(target.toFloat()) }
    return a.value.toDouble()
}

/** Five stage stars (electric when on, lavender when off). On tap they fill one after another, 50 ms apart, each with a small spring. */
@Composable
internal fun NBPopStars(filledUpTo: Int, size: Dp, onPick: ((Int) -> Unit)?, description: @Composable (Int) -> String, modifier: Modifier = Modifier) {
    val still = nbStill()
    Row(modifier, horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
        for (i in 1..5) {
            val on = i <= filledUpTo
            val desc = description(i)
            val lit = remember { Animatable(if (on) 1f else 0f) }
            val bump = remember { Animatable(1f) }
            LaunchedEffect(on) {
                if (still) { lit.snapTo(if (on) 1f else 0f); return@LaunchedEffect }
                kotlinx.coroutines.delay(dz.kherja.app.ui.glass.motion.StageMotion.STAR_STAGGER_MS.toLong() * (i - 1))
                lit.animateTo(if (on) 1f else 0f, tween(dz.kherja.app.ui.glass.motion.StageMotion.SHORT_MS))
                if (on) { bump.snapTo(0.7f); bump.animateTo(1f, dz.kherja.app.ui.glass.motion.StageMotion.pop()) }
            }
            Box(
                Modifier.size(maxOf(size, 48.dp)).let { m -> if (onPick != null) m.pressScale({ onPick(i) }) else m }.semantics { contentDescription = desc },
                contentAlignment = Alignment.Center,
            ) {
                val l = lit.value.coerceIn(0f, 1f)
                BubuIcon("star", size = size * 0.8f, filled = true, tint = androidx.compose.ui.graphics.lerp(BubuColor.Lavender, BubuColor.Electric, l),
                    modifier = Modifier.graphicsLayer { scaleX = bump.value; scaleY = bump.value })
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
        nbPin(Offset(cx, r + 6.dp.toPx() + drop * -20.dp.toPx()), r, BubuColor.StageDeep, BubuColor.Lime)
        val y0 = 38.dp.toPx(); val y1 = size.height - 34.dp.toPx()
        val dash = Path().apply { moveTo(cx, y0); lineTo(cx, y1.coerceAtLeast(y0 + 1f)) }
        drawTrimmedPath(dash, draw, NBGrey3, 2.dp.toPx())
        drawCircle(NBBlue, 8.dp.toPx(), Offset(cx, size.height - 20.dp.toPx()))
    }
}

/** Round initials avatar: lilac disc with deep initials (stage), or deep disc with white initials ([gradient] = false). */
@Composable
internal fun NBAvatar(name: String, size: Dp, modifier: Modifier = Modifier, gradient: Boolean = true, ring: Boolean = false) {
    val initials = name.trim().split(" ").filter { it.isNotEmpty() }.take(2).joinToString("") { it.first().uppercase() }.ifEmpty { "B" }
    Box(
        modifier.size(size).clip(CircleShape).background(if (gradient) BubuColor.Lilac else BubuColor.StageDeep).let { if (ring) it.border(3.dp, Color.White, CircleShape) else it },
        contentAlignment = Alignment.Center,
    ) { Text(initials, style = BubuType.heading.copy(color = if (gradient) BubuColor.StageDeep else Color.White, fontSize = (size.value * 0.34f).sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold), maxLines = 1) }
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
            Text((if (online) "● " else "") + status, style = BubuType.labelMd.copy(color = if (online) Color(0xFF0F6E5C) else BubuColor.Warning, fontSize = 12.sp), maxLines = 1)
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
        for (i in 0..2) {
            val on = !still && phase.toInt() == i
            Box(Modifier.size(9.dp).clip(CircleShape).background(if (on) BubuColor.StageDeep else BubuColor.Lilac))
        }
    }
}

/** Suggestion chip with the blue edge (48 dp high at least). */
@Composable
internal fun NBChatChip(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, accent: Boolean = true) {
    val shape = RoundedCornerShape(21.dp)
    Box(
        modifier.heightIn(min = 48.dp).clip(shape).background(if (accent) BubuColor.Lavender else NBPanel)
            .border(1.dp, if (accent) BubuColor.Lavender else NBPanelBorder, shape).pressScale(onClick).padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, style = BubuType.label.copy(color = if (accent) BubuColor.StageDeep else NBMuted, fontSize = 14.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold), maxLines = 2) }
}

/** The pill input of the chat: text field, optional round mic, round blue send button. */
@Composable
internal fun NBChatInput(
    value: String, onChange: (String) -> Unit, placeholder: String, sendDescription: String, onSend: () -> Unit,
    modifier: Modifier = Modifier, enabled: Boolean = true, canSend: Boolean = true, maxLines: Int = 4,
    onMic: (() -> Unit)? = null, micDescription: String? = null,
) {
    // stage composer: white, 18 dp corners, the 2 dp lilac ring and the soft lilac glow
    val shape = RoundedCornerShape(18.dp)
    Row(
        modifier.fillMaxWidth().heightIn(min = 58.dp).stageField(shape, focused = true, error = false).padding(start = 18.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(10.dp),
    ) {
        Box(Modifier.weight(1f).heightIn(min = 48.dp), contentAlignment = Alignment.CenterStart) {
            if (value.isEmpty()) Text(placeholder, style = BubuType.bodyLg.copy(color = NBMuted.copy(alpha = 0.8f)), maxLines = 1)
            androidx.compose.foundation.text.BasicTextField(
                value = value, onValueChange = onChange, enabled = enabled, maxLines = maxLines,
                textStyle = BubuType.bodyLg.copy(color = BubuColor.TextPrimary), cursorBrush = androidx.compose.ui.graphics.SolidColor(BubuColor.Electric), modifier = Modifier.fillMaxWidth(),
            )
        }
        if (onMic != null && micDescription != null) NBRoundButton("mic", micDescription, onMic, bg = NBPanelHigh, tint = BubuColor.StageDeep)
        Box(Modifier.graphicsLayer { alpha = if (canSend) 1f else 0.45f }) {
            GlassIconButton("send", { if (canSend) onSend() }, size = 42.dp, active = true, contentDescription = sendDescription, mirror = true)
        }
    }
}
