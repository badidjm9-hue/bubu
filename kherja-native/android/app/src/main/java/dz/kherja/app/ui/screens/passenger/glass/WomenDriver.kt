package dz.kherja.app.ui.screens.passenger.glass

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dz.kherja.app.R
import dz.kherja.app.data.api.ApiCodes
import dz.kherja.app.data.model.UserGender
import dz.kherja.app.ui.glass.BubuColor
import dz.kherja.app.ui.glass.BubuInlineError
import dz.kherja.app.ui.glass.BubuSwitch
import dz.kherja.app.ui.glass.BubuType
import dz.kherja.app.ui.glass.BubuStatus
import dz.kherja.app.ui.glass.GlassCard
import dz.kherja.app.ui.glass.StatusBadge
import dz.kherja.app.ui.glass.Text
import androidx.compose.ui.semantics.contentDescription

/** Women-driver option rules (pure, unit-tested). The option exists only for passengers who declared gender = female. */
object WomenDriver {
    fun visible(gender: String?, capabilityOn: Boolean = true): Boolean = capabilityOn && gender == UserGender.FEMALE
    /** What is sent: the remembered choice, but never for a profile that is not female (a stale choice cannot leak through). */
    fun effective(gender: String?, remembered: Boolean, capabilityOn: Boolean = true): Boolean = visible(gender, capabilityOn) && remembered
    fun isNotAllowed(code: String?): Boolean = code != null && code in ApiCodes.FEMALE_NOT_ALLOWED
}

/** The toggle on the ride-confirm screen. Honest: says it can take longer. [notAllowed] = the server refused (403). */
@Composable
fun WomenDriverCard(on: Boolean, onChange: (Boolean) -> Unit, notAllowed: Boolean = false, modifier: Modifier = Modifier) {
    val title = stringResource(R.string.wd_title)
    GlassCard(modifier.fillMaxWidth(), contentPadding = 14.dp) {
        Row(Modifier.defaultMinSize(minHeight = 56.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, style = BubuType.label)
                Text(stringResource(R.string.wd_note), style = BubuType.bodySm)
                if (on) Text(stringResource(R.string.wd_on_hint), style = BubuType.caption.copy(color = BubuColor.Burgundy))
            }
            BubuSwitch(on, onChange, Modifier.semantics { contentDescription = title })
        }
        if (notAllowed) BubuInlineError(stringResource(R.string.wd_not_allowed))
    }
}

/** Small badge shown on the request / offers when the passenger asked for a woman driver. */
@Composable
fun WomenBadge(offers: Boolean = false, modifier: Modifier = Modifier) {
    StatusBadge(stringResource(if (offers) R.string.wd_badge_offers else R.string.wd_badge), BubuStatus.Info, modifier)
}

/** Optional, self-declared gender question with its one-line privacy note. [selected] null = not answered (nothing is sent). */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun GenderPicker(selected: String?, onSelect: (String) -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.gender_title), style = BubuType.labelMd)
        androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(UserGender.FEMALE to R.string.gender_female, UserGender.MALE to R.string.gender_male, UserGender.UNSPECIFIED to R.string.gender_skip).forEach { (v, r) ->
                dz.kherja.app.ui.glass.BubuChoiceChip(stringResource(r), selected == v, { onSelect(v) })
            }
        }
        Text(stringResource(R.string.gender_privacy), style = BubuType.caption)
    }
}
