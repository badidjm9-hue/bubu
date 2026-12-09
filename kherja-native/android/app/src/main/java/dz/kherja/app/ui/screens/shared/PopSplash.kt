package dz.kherja.app.ui.screens.shared

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dz.kherja.app.ui.glass.BotMood
import dz.kherja.app.ui.glass.BubuBot
import dz.kherja.app.ui.glass.BubuColor
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val PopViolet = Color(0xFF5B3DF5)
private val PopLime = Color(0xFFC7F25E)
private val PopInk = Color(0xFF1E1A3C)

/**
 * Fresh Pop splash: lilac page, violet and lime circles spring in, the B tile pops,
 * BUBU the robot rises and waves, the word BUBU staggers in, then the tagline.
 * Calls [onFinished] after about 2.4 s. Under reduce motion it shows the final frame and finishes after 900 ms.
 */
@Composable
fun BubuPopSplash(onFinished: () -> Unit, reduced: Boolean = dz.kherja.app.ui.glass.motion.bubuMotion().reduced) {
    val still = reduced || LocalInspectionMode.current
    val circles = remember { Animatable(if (still) 1f else 0f) }
    val tile = remember { Animatable(if (still) 1f else 0f) }
    val bot = remember { Animatable(if (still) 1f else 0f) }
    val letters = remember { List(4) { Animatable(if (still) 1f else 0f) } }
    val tag = remember { Animatable(if (still) 1f else 0f) }
    LaunchedEffect(Unit) {
        if (still) { delay(900); onFinished(); return@LaunchedEffect }
        launch { circles.animateTo(1f, spring(dampingRatio = 0.62f, stiffness = Spring.StiffnessLow)) }
        delay(160)
        launch { tile.animateTo(1f, spring(dampingRatio = 0.48f, stiffness = 420f)) }
        delay(260)
        launch { bot.animateTo(1f, spring(dampingRatio = 0.58f, stiffness = 260f)) }
        delay(220)
        letters.forEach { a -> launch { a.animateTo(1f, spring(dampingRatio = 0.5f, stiffness = 520f)) }; delay(70) }
        launch { tag.animateTo(1f, tween(420, easing = FastOutSlowInEasing)) }
        delay(1250)
        onFinished()
    }
    Box(Modifier.fillMaxSize().background(BubuColor.Background), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val c = circles.value
            drawCircle(PopLime.copy(alpha = .75f), radius = size.width * .36f * c, center = Offset(size.width * .95f, size.height * .12f))
            drawCircle(Color(0xFFE2DBFF), radius = size.width * .44f * c, center = Offset(size.width * .02f, size.height * .30f))
            drawCircle(PopViolet.copy(alpha = .14f), radius = size.width * .55f * c, center = Offset(size.width * .55f, size.height * 1.02f))
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(contentAlignment = Alignment.Center) {
                BubuBot(BotMood.Wave, size = 170.dp, modifier = Modifier.graphicsLayer {
                    alpha = bot.value.coerceIn(0f, 1f); translationY = (1f - bot.value) * 140f
                })
                Box(
                    Modifier.align(Alignment.BottomEnd).size(54.dp)
                        .graphicsLayer { scaleX = tile.value; scaleY = tile.value; rotationZ = (1f - tile.value) * -90f }
                        .background(PopViolet, RoundedCornerShape(16.dp)),
                    contentAlignment = Alignment.Center
                ) { Text("B", color = PopLime, fontSize = 30.sp, fontWeight = FontWeight.ExtraBold) }
            }
            Spacer(Modifier.height(18.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                "BUBU".forEachIndexed { i, ch ->
                    val v = letters[i].value
                    Text(ch.toString(), color = PopInk, fontSize = 44.sp, fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier.graphicsLayer { alpha = v.coerceIn(0f, 1f); translationY = (1f - v) * 60f; scaleY = 0.6f + 0.4f * v })
                }
            }
            Spacer(Modifier.height(6.dp))
            Text("Move. Deliver. Enjoy.", color = PopViolet, fontSize = 16.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.graphicsLayer { alpha = tag.value; translationY = (1f - tag.value) * 20f })
        }
    }
}
