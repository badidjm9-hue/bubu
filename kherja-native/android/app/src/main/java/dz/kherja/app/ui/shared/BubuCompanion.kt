package dz.kherja.app.ui.shared

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dz.kherja.app.R
import dz.kherja.app.ui.glass.BubuColor
import dz.kherja.app.ui.glass.BubuIcon
import dz.kherja.app.ui.glass.BubuMotionSpec
import dz.kherja.app.ui.glass.BubuType
import dz.kherja.app.ui.glass.Text
import dz.kherja.app.ui.glass.bubuShadow
import dz.kherja.app.ui.glass.pressScale
import dz.kherja.app.ui.screens.shared.BubuAiMark
import dz.kherja.app.ui.viewmodel.SettingsViewModel

/**
 * The BUBU assistant button (Aqua): a 56 dp aqua disc with the sparkle mark that floats gently (BubuMotionSpec float token,
 * frozen under Reduce Motion / the in-app animations switch) and a small labelled-for-TalkBack "hide" control. It replaces
 * the pre-Aqua pastel mascot bitmap. Never covers navigation (MainActivity lifts it above the bottom bar).
 */
@Composable
fun BubuCompanion(
    settingsVm: SettingsViewModel,
    onDismiss: () -> Unit,
    onChatClick: (() -> Unit)? = null,
    tipRes: Int = R.string.bubu_tip
) {
    var showTip by remember { mutableStateOf(false) }
    val animationsAllowed = settingsVm.animationsAllowed
    val float = rememberInfiniteTransition(label = "bubu-float")
    val bob by float.animateFloat(
        initialValue = 0f, targetValue = if (animationsAllowed) BubuMotionSpec.FloatAmplitudeY else 0f,
        animationSpec = infiniteRepeatable(tween((BubuMotionSpec.FloatPeriodMs / 2).toInt()), RepeatMode.Reverse), label = "bubu-float-y"
    )
    Column(horizontalAlignment = Alignment.End) {
        if (showTip) {
            val shape = RoundedCornerShape(16.dp)
            Text(
                stringResource(tipRes), style = BubuType.labelMd,
                modifier = Modifier.padding(bottom = 8.dp).widthIn(max = 220.dp).bubuShadow(y = 6.dp, blur = 16.dp, shape = shape, color = BubuColor.Blue, alpha = 0.14f)
                    .clip(shape).background(BubuColor.Card).border(1.dp, BubuColor.Hairline, shape).padding(12.dp)
            )
        }
        Box(Modifier.size(72.dp)) {
            val openChatLabel = stringResource(R.string.bubu_chat_open)
            Box(
                Modifier.align(Alignment.BottomStart).size(56.dp).graphicsLayer { translationY = bob * density }
                    .pressScale({ onChatClick?.invoke() ?: run { showTip = !showTip } })
                    .semantics { contentDescription = openChatLabel },
                contentAlignment = Alignment.Center
            ) { BubuAiMark(56.dp) }
            val dismissLabel = stringResource(R.string.bubu_dismiss)
            // 48 dp touch target around a small visual badge
            Box(
                Modifier.align(Alignment.TopEnd).size(48.dp).offset(x = 12.dp, y = (-12).dp).pressScale(onDismiss, ripple = false)
                    .semantics { contentDescription = dismissLabel },
                contentAlignment = Alignment.Center
            ) {
                Box(Modifier.size(22.dp).clip(CircleShape).background(BubuColor.Card).border(1.dp, BubuColor.OutlineVariant, CircleShape), contentAlignment = Alignment.Center) {
                    BubuIcon("close", size = 14.dp, tint = BubuColor.Navy)
                }
            }
        }
    }
}
