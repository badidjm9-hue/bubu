package dz.kherja.app.ui.shared

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dz.kherja.app.R
import dz.kherja.app.ui.theme.BubuGlass
import dz.kherja.app.ui.theme.BubuRadius
import dz.kherja.app.ui.theme.BubuShadow
import dz.kherja.app.ui.theme.DarkNavy
import dz.kherja.app.ui.theme.PremiumCardCorner
import dz.kherja.app.ui.theme.premiumGlassBackground
import dz.kherja.app.ui.theme.premiumSoftShadow
import dz.kherja.app.ui.viewmodel.SettingsViewModel

/**
 * BUBU — the app's mascot. Fully light-blue shy fluffy hooded blob
 * (fur #8EC5EE, face/hands #8FAFFF, dot eyes, tiny smile, blush, clasped
 * hands — user-approved 2026-11-29).
 *
 * The artwork is `res/drawable/bubu.png`: the generated light-blue shy
 * character sheet, copied unchanged from
 * `ios/Assets.xcassets/BUBU.imageset/bubu.png`
 * (== `~/workspace/bubu/media-generation-bubu-blue-shy-3d-…png`).
 * `bubu_hero.png` is the earlier 3D hero and `bubu_shades.png` the shade
 * variants — kept as references, not used in the UI.
 *
 * Small (64dp), non-intrusive, dismissible with the × button, tap for a
 * tip. Animations stop when the system reduce-motion setting is on or the
 * user disables them in Settings → BUBU, and BUBU can be hidden globally
 * there too. It never blocks content, navigation, buttons or maps.
 *
 * Premium restyle (Phase 4, 2026-12-02): the tip bubble is a glass card
 * (`premiumGlassBackground` + `premiumSoftShadow`, dark-navy text) with a
 * matching translucent tail, and the mascot wears a fine white rim +
 * premium shadow. Behaviour and wiring are unchanged — only the surfaces
 * changed.
 */
@Composable
fun BubuCompanion(
    settingsVm: SettingsViewModel,
    onDismiss: () -> Unit,
    onChatClick: (() -> Unit)? = null,
    tipRes: Int = R.string.bubu_tip
) {
    // The tip bubble is kept for the pre-sign-in case (MainActivity only
    // shows the companion once authenticated, so onChatClick is the normal
    // path): tapping BUBU opens the BUBU AI chat; the × dismisses it.
    var showTip by remember { mutableStateOf(false) }
    val animationsAllowed = settingsVm.animationsAllowed
    // Gentle bob; frozen at 0 when animations are disabled (user setting or
    // system reduce-motion) so BUBU is never animated against the user's wish.
    val infiniteTransition = rememberInfiniteTransition(label = "bubu-bob")
    val bobOffset by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = if (animationsAllowed) -4f else 0f,
        animationSpec = infiniteRepeatable(tween(1600), RepeatMode.Reverse),
        label = "bubu-bob-offset"
    )
    Column(horizontalAlignment = Alignment.End) {
        if (showTip) {
            // Speech bubble: premium glass card with a small tail pointing
            // down at BUBU, as on the prototype (P-12 BUBU tip). The tail
            // is a 45° translucent-white square tucked under the bubble's
            // bottom-end corner, matching the glass fill; mascot colours
            // and the bob animation are untouched.
            Box(modifier = Modifier.padding(bottom = 6.dp, end = 4.dp)) {
                Text(
                    text = stringResource(tipRes),
                    style = MaterialTheme.typography.labelMedium,
                    color = DarkNavy,
                    modifier = Modifier
                        .premiumGlassBackground(corner = PremiumCardCorner)
                        .premiumSoftShadow()
                        .width(180.dp)
                        .padding(10.dp)
                )
                Box(
                    modifier = Modifier
                        .size(12.dp)
                        .rotate(45f)
                        .background(Color.White.copy(alpha = BubuGlass.Alpha))
                        .align(Alignment.BottomEnd)
                        .offset(x = (-16).dp, y = 6.dp)
                )
            }
        }
        Box {
            val openChatLabel = stringResource(R.string.bubu_chat_open)
            IconButton(
                onClick = {
                    // Signed-in: open the BUBU AI chat. The companion is
                    // only shown once authenticated (see MainActivity), so
                    // this is the normal path; the tip is the fallback
                    // when no chat handler is wired.
                    onChatClick?.invoke() ?: run { showTip = !showTip }
                },
                modifier = Modifier
                    .size(64.dp)
                    .offset(y = bobOffset.dp)
                    .semantics { contentDescription = openChatLabel }
            ) {
                Image(
                    painter = painterResource(R.drawable.bubu),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(64.dp)
                        .premiumSoftShadow(elevation = BubuShadow.floating, corner = BubuRadius.pill)
                        .border(2.dp, Color.White.copy(alpha = BubuGlass.borderAlpha), CircleShape)
                        .clip(CircleShape)
                )
            }
            val dismissLabel = stringResource(R.string.bubu_dismiss)
            IconButton(
                onClick = onDismiss,
                modifier = Modifier
                    .size(24.dp)
                    .align(Alignment.TopEnd)
                    .semantics { contentDescription = dismissLabel }
            ) {
                Text("×", style = MaterialTheme.typography.titleMedium, color = DarkNavy)
            }
        }
    }
}
