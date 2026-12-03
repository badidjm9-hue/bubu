package dz.kherja.app.ui.glass

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

// Components lifted 1:1 from the Stitch Passenger Home (design/stitch_reference/html/p13_passenger_home_dashboard.html).

/** "Ask BUBU AI" entry: rounded-xl card, 40px blue circle with sparkle glyph, title + caption, light-blue 'Open →' chip. */
@Composable
fun BubuAiEntryCard(title: String, caption: String, openText: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(BubuRadius.Card)
    Row(
        modifier.fillMaxWidth().bubuShadow(y = 12.dp, blur = 28.dp, shape = shape, color = BubuColor.Blue, alpha = 0.14f)
            .clip(shape).background(Color.White.copy(alpha = 0.90f)).border(1.dp, Color.White, shape).pressScale(onClick, pressed = 0.98f).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            Modifier.size(40.dp).bubuShadow(y = 8.dp, blur = 18.dp, shape = CircleShape, color = BubuColor.Blue, alpha = 0.40f)
                .clip(CircleShape).background(BubuColor.Blue), contentAlignment = Alignment.Center
        ) { BubuIcon("auto_awesome", size = 20.dp, tint = Color.White) }
        Column(Modifier.weight(1f)) {
            Text(title, style = BubuType.label)
            Text(caption, style = BubuType.bodySm.copy(color = BubuColor.TextSecondary), maxLines = 2)
        }
        Row(
            Modifier.clip(RoundedCornerShape(BubuRadius.Pill)).background(BubuColor.LightBlue).padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(openText, style = BubuType.labelSm.copy(color = BubuColor.OnLightBlue))
            BubuIcon("arrow_forward", size = 14.dp, tint = BubuColor.OnLightBlue, mirror = true)
        }
    }
}

/** Core service shortcut: rounded-20 card p10, 48px rounded-16 art, label-md caption (grid of 4, gap 12). */
@Composable
fun BubuServiceShortcut(label: String, art: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(BubuRadius.Lg)
    Column(
        modifier.bubuShadow(y = 10.dp, blur = 24.dp, shape = shape, color = BubuColor.Blue, alpha = 0.10f)
            .clip(shape).background(Color.White.copy(alpha = 0.85f)).border(1.dp, Color.White, shape).pressScale(onClick, pressed = 0.96f).padding(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(Modifier.size(48.dp).clip(RoundedCornerShape(BubuRadius.Md))) { BubuIllustration(art, Modifier.size(48.dp), ContentScale.Crop) }
        Text(label, style = BubuType.labelMd, maxLines = 1, textAlign = TextAlign.Center)
    }
}

/** Popular-service card: rounded-24 p14, 96px art, label-lg title, body-sm caption, tinted price + 28px '+' circle. */
@Composable
fun BubuServiceCard(
    title: String, caption: String, price: String, art: String, onClick: () -> Unit, modifier: Modifier = Modifier,
    accent: Color = BubuColor.Blue, accentSoft: Color = BubuColor.LightBlue, onAccentSoft: Color = BubuColor.OnLightBlue,
) {
    val shape = RoundedCornerShape(BubuRadius.Card)
    Column(
        modifier.bubuShadow(y = 12.dp, blur = 28.dp, shape = shape, color = BubuColor.Blue, alpha = 0.12f)
            .clip(shape).background(Color.White.copy(alpha = 0.90f)).border(1.dp, Color.White, shape).pressScale(onClick, pressed = 0.98f).padding(14.dp)
    ) {
        Box(Modifier.fillMaxWidth().height(96.dp).clip(RoundedCornerShape(BubuRadius.Md))) { BubuIllustration(art, Modifier.fillMaxWidth().height(96.dp), ContentScale.Crop) }
        Spacer(Modifier.height(12.dp))
        Text(title, style = BubuType.label, maxLines = 1)
        Text(caption, style = BubuType.bodySm.copy(color = BubuColor.TextSecondary), maxLines = 1)
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Text(price, style = BubuType.labelMd.copy(color = accent), maxLines = 1, modifier = Modifier.weight(1f))
            Box(Modifier.size(28.dp).clip(CircleShape).background(accentSoft), contentAlignment = Alignment.Center) { BubuIcon("add", size = 16.dp, tint = onAccentSoft) }
        }
    }
}
