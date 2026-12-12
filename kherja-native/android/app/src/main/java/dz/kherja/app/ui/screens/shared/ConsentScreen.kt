package dz.kherja.app.ui.screens.shared

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dz.kherja.app.R
import dz.kherja.app.ui.glass.BubuButton
import dz.kherja.app.ui.glass.BubuButtonStyle
import dz.kherja.app.ui.glass.BubuColor
import dz.kherja.app.ui.glass.BubuIcon
import dz.kherja.app.ui.glass.BubuRadius
import dz.kherja.app.ui.glass.BubuType
import dz.kherja.app.ui.glass.Text
import dz.kherja.app.ui.glass.NBHeroSheetPage
import dz.kherja.app.ui.screens.passenger.glass.LegalActions
import dz.kherja.app.ui.screens.passenger.glass.LegalContent
import dz.kherja.app.ui.screens.passenger.glass.LegalUiState
import dz.kherja.app.ui.screens.passenger.glass.StitchPage

/**
 * First-run privacy consent: a short plain-language summary, a link to the full policy (backend text in the app language,
 * cached; a bundled offline summary when neither is available), a 48 dp checkbox and a Continue that stays disabled until it is
 * ticked. Acceptance is stored with the policy version ([dz.kherja.app.data.local.ConsentStore]).
 */
/** Policy text state for the in-screen reader (body null = not loaded -> the bundled offline summary is shown). */
data class ConsentPolicyState(val body: String? = null, val updated: String? = null, val loading: Boolean = false, val cached: Boolean = false)

@Composable
fun BubuConsentScreen(onAccept: () -> Unit, policy: ConsentPolicyState = ConsentPolicyState(), onLoadPolicy: () -> Unit = {}, initialChecked: Boolean = false, showPolicy: Boolean = false) {
    var checked by rememberSaveable { mutableStateOf(initialChecked) }
    var reading by rememberSaveable { mutableStateOf(showPolicy) }
    if (reading) {
        androidx.compose.runtime.LaunchedEffect(Unit) { onLoadPolicy() }
        val bundled = stringResource(R.string.privacy_bundled_body).replace("\\n", "\n")
        LegalContent(LegalUiState(true, policy.loading && policy.body == null, false, policy.body ?: bundled, policy.updated, policy.cached, false), LegalActions(onBack = { reading = false }, onRetry = onLoadPolicy))
        return
    }
    NBHeroSheetPage(
        onBack = null, backDescription = null, compact = true,
        footer = {
            Row(
                Modifier.fillMaxWidth().heightIn(min = 56.dp).clip(RoundedCornerShape(BubuRadius.Md)).background(if (checked) BubuColor.LightBlue else BubuColor.Background).border(1.5.dp, if (checked) BubuColor.Blue else BubuColor.OutlineVariant, RoundedCornerShape(BubuRadius.Md))
                    .toggleable(value = checked, role = Role.Checkbox, onValueChange = { checked = it }).padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(Modifier.size(28.dp).clip(RoundedCornerShape(8.dp)).background(if (checked) BubuColor.Blue else Color.White).border(2.dp, if (checked) BubuColor.Blue else BubuColor.Outline, RoundedCornerShape(8.dp)), contentAlignment = Alignment.Center) {
                    if (checked) BubuIcon("check", size = 20.dp, tint = Color.White)
                }
                Text(stringResource(R.string.consent_checkbox), style = BubuType.body.copy(color = BubuColor.Navy), modifier = Modifier.weight(1f))
            }
            BubuButton(stringResource(R.string.gs_continue), onAccept, enabled = checked, trailingIcon = "arrow_forward", height = 60.dp)
        },
    ) {
        Text(stringResource(R.string.consent_title), style = BubuType.display.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.W800, color = BubuColor.Navy), textAlign = TextAlign.Start, modifier = Modifier.fillMaxWidth())
        Text(stringResource(R.string.consent_summary), style = BubuType.bodyLg.copy(color = BubuColor.TextSecondary))
        BubuButton(stringResource(R.string.consent_read), { reading = true }, style = BubuButtonStyle.Glass, leadingIcon = "description")
    }
}

