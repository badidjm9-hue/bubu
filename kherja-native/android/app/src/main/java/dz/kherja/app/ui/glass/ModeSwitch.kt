package dz.kherja.app.ui.glass

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dz.kherja.app.AppFlavor
import dz.kherja.app.R

/**
 * The button that moves one account between the passenger side and the driver side of the app.
 * [hasDriverProfile] false means the account is a rider only: the button then starts driver registration ("Devenir conducteur").
 * Set once by the root of the app (MainActivity) through [ModeSwitchState]; when nothing is provided (previews, snapshot tests) the pill is not drawn.
 */
data class ModeSwitchSpec(val hasDriverProfile: Boolean, val onSwitch: (toDriver: Boolean) -> Unit)

object ModeSwitchState { var spec: ModeSwitchSpec? by mutableStateOf(null) }

/** @param onDark true over the deep purple stage (glass pill), false over the map / white (white glass pill). */
@Composable
fun ModeSwitchPill(modifier: Modifier = Modifier, onDark: Boolean = false) {
    val spec = ModeSwitchState.spec ?: return
    val driver = AppFlavor.driverMode
    val label = stringResource(
        when {
            driver -> R.string.mode_passenger
            spec.hasDriverProfile -> R.string.mode_driver
            else -> R.string.mode_become_driver
        }
    )
    val desc = stringResource(
        when {
            driver -> R.string.mode_switch_passenger_desc
            spec.hasDriverProfile -> R.string.mode_switch_driver_desc
            else -> R.string.mode_become_driver_desc
        }
    )
    val icon = if (driver) "person" else "directions_car"
    val fill = if (onDark) Color.White.copy(alpha = 0.18f) else Color.White.copy(alpha = 0.88f)
    val ink = if (onDark) Color.White else BubuColor.StageDeep
    val circle = if (onDark) BubuColor.Lime else BubuColor.StageDeep
    val glyph = if (onDark) BubuColor.Ink else Color.White
    Row(
        modifier.heightIn(min = 48.dp)
            .bubuShadow(y = 12.dp, blur = 26.dp, shape = RoundedCornerShape(30.dp), color = BubuColor.StageDeep, alpha = if (onDark) 0f else 0.25f)
            .clip(RoundedCornerShape(30.dp)).background(fill).pressScale({ spec.onSwitch(!driver) })
            .semantics(mergeDescendants = true) { contentDescription = "$label. $desc"; role = Role.Button }
            .padding(start = 6.dp, end = 16.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(Modifier.size(36.dp).clip(CircleShape).background(circle), contentAlignment = Alignment.Center) { BubuIcon(icon, size = 18.dp, tint = glyph) }
        Text(label, style = BubuType.label.copy(color = ink, fontSize = 14.sp, fontWeight = FontWeight.Bold), maxLines = 1)
    }
}
